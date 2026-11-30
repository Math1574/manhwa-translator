# Suite « perf » (reprise par ci/e2e.sh) : mesures comparées de plusieurs versions de l'application, sur la même machine et le même émulateur, l'une après l'autre.
#  - trad : un chapitre de 31 images traduit (ML Kit, anglais → français) en faisant défiler la page toutes les 3 s : durée, lecture du texte et dessin par image,
#           images dessinées et saccades pendant le travail (gfxinfo), temps de processeur de l'application, de la page (WebView) et de la composition de l'écran ;
#  - reaff : le même chapitre rouvert, déjà traduit (réaffichage) ;
#  - auto : le même chapitre, langue source « automatique », sans défiler ;
#  - ia / iareaff : six pages au texte posé sur des dessins, avec l'effacement par IA, puis leur réaffichage.
# Versions : publications build-281 (ancienne interface) et build-294 (dans /tmp/ref, voir le workflow), l'APK de la branche (« essai »), l'essai avec l'attente
# active d'ONNX Runtime d'avant (« essai+spin ») et l'essai avec les priorités des fils d'avant (« essai+prio »). Résultats : reports/perf.tsv (et une ligne par mesure dans le journal).
# Variables et fonctions héritées de ci/e2e.sh : PKG, OUT, say.

PERF=$OUT/reports/perf.tsv
# durée maximale d'une scène : une version qui n'a pas fini est notée avec ce qu'elle a fait (images traitées sur le total)
PERF_CAP=600
printf 'version\tscène\tdurée_s\trapport_ms\timages\tlecture_méd_ms\tdessin_méd_ms\tdessin_total_ms\tcpu_appli_s\tcpu_page_s\tcpu_compo_s\timages_écran\tsaccadées_pct\tp50_ms\tp90_ms\tp99_ms\tfil_UI_lent\téchéances_manquées\tdessins_repris\n' > $PERF

perf_install() { # $1 apk
  adb uninstall $PKG >/dev/null 2>&1
  adb install -r "$1" 2>&1 | tail -1 | tee -a $OUT/run.log
  # module d'effacement par IA posé comme après son téléchargement (même modèle pour toutes les versions)
  if [ -f /tmp/inpaint/lama-manga-dynamic.onnx ] && [ -f /tmp/inpaint/inpaint.txt ]; then
    local aisha; aisha=$(grep -v '^#' /tmp/inpaint/inpaint.txt | awk '$1=="lama-manga-dynamic.onnx"{print $3}')
    adb push /tmp/inpaint/lama-manga-dynamic.onnx /data/local/tmp/lama.onnx >/dev/null
    adb shell "run-as $PKG mkdir -p files/models/inpaint"
    adb shell "cat /data/local/tmp/lama.onnx | run-as $PKG sh -c 'cat > files/models/inpaint/lama-manga-dynamic.onnx'"
    adb shell "echo -n $aisha | run-as $PKG sh -c 'cat > files/models/inpaint/lama-manga-dynamic.onnx.ok'"
    adb shell rm -f /data/local/tmp/lama.onnx
  fi
}

perf_run() { # version scène page source(EN|AUTO) défiler(0|1) cache(on|off) [extras...]
  local ver=$1 scene=$2 page=$3 src=$4 scroll=$5 cache=$6; shift 6
  local tag="${ver//+/_}_$scene"
  say "=== perf $ver / $scene ($page, $src, défilement $scroll, cache $cache)"
  adb shell am force-stop $PKG; sleep 1; adb logcat -c
  adb shell "run-as $PKG rm -f files/report.json"
  # cache des traductions (repris au réaffichage) : la commande est posée avant le lancement, l'application la lit dès qu'elle démarre
  adb shell "echo 'testcache $cache' | run-as $PKG sh -c 'cat > files/cmd.txt'"
  adb shell ps -A -o TIME,NAME > $OUT/reports/perf_${tag}.ps0 2>/dev/null
  adb shell am start -n $PKG/app.manhwa.MainActivity --es mt_url "http://10.0.2.2:8000/$page" --es mt_engine MLKIT --es mt_source $src --es mt_target FR \
     --es mt_models fr --es mt_timeout $PERF_CAP --es mt_watch true "$@" >/dev/null
  sleep 2
  adb shell dumpsys gfxinfo $PKG reset >/dev/null 2>&1
  local start=$(date +%s) up=1
  while :; do
    sleep 3
    if adb shell "run-as $PKG ls files/report.json" 2>/dev/null | grep -q report.json; then break; fi
    if [ $(( $(date +%s) - start )) -gt $(( PERF_CAP + 60 )) ]; then say "perf : délai dépassé sans rapport"; break; fi
    # lecture : la page monte puis redescend (même trajet pour toutes les versions)
    if [ "$scroll" = 1 ]; then
      if [ $up = 1 ]; then adb shell input swipe 540 1700 540 900 500; up=0; else adb shell input swipe 540 900 540 1700 500; up=1; fi
    fi
  done
  local secs=$(( $(date +%s) - start ))
  adb shell dumpsys gfxinfo $PKG > $OUT/reports/perf_${tag}.gfx 2>/dev/null
  local pid; pid=$(adb shell pidof $PKG | tr -d '\r' | awk '{print $1}')
  adb shell "run-as $PKG sh -c 'cat /proc/$pid/stat; cat /proc/$pid/task/*/stat'" > $OUT/reports/perf_${tag}.threads 2>/dev/null
  adb shell ps -A -o TIME,NAME > $OUT/reports/perf_${tag}.ps1 2>/dev/null
  adb exec-out "run-as $PKG cat files/report.json" > $OUT/reports/perf_${tag}.json 2>/dev/null
  python3 ci/perf_row.py "$ver" "$scene" $OUT/reports/perf_${tag}.json $OUT/reports/perf_${tag}.gfx $OUT/reports/perf_${tag}.threads \
     $OUT/reports/perf_${tag}.ps0 $OUT/reports/perf_${tag}.ps1 $secs >> $PERF 2>> $OUT/run.log
  tail -1 $PERF | sed 's/^/  [mesure] /' | tee -a $OUT/run.log
  # dessins repris ou non (clé du dessin : partie changée), au plus 12 lignes
  adb logcat -d -s MT 2>/dev/null | grep -a "dessin : " | grep -a "non repris" | head -12 | cut -c1-600 | sed 's/^/  [dessin] /' | tee -a $OUT/run.log
  # le rapport complet (superpositions en images) est lourd : seules les durées sont gardées
  python3 -c "
import json,sys
p=sys.argv[1]
try:
  d=json.load(open(p))
  for i in d.get('images',[]): i.pop('overlay',None); i.pop('overlayUp',None); i.pop('blocks',None)
  json.dump(d,open(p,'w'),ensure_ascii=False)
except Exception: pass" $OUT/reports/perf_${tag}.json
}

perf_version() { # nom apk scènes...
  local ver=$1 apk=$2; shift 2
  if [ ! -f "$apk" ]; then say "perf : $ver absent ($apk)"; return; fi
  say "=== perf : installation de $ver"
  perf_install "$apk"
  local extra=()
  [ "${ver#*+spin}" != "$ver" ] && extra+=(--es mt_spin true)          # attente active d'ONNX Runtime (comme avant)
  [ "${ver#*+prio}" != "$ver" ] && extra+=(--es mt_prio legacy)        # priorités des fils d'avant
  # modèle de traduction téléchargé une fois avant les mesures (sa durée dépend du réseau, elle ne doit compter nulle part)
  perf_run $ver prep index.html EN 0 off "${extra[@]}"
  for sc in "$@"; do
    case $sc in
      trad)    perf_run $ver trad    pc_en_long.html     EN   1 on  "${extra[@]}" ;;
      reaff)   perf_run $ver reaff   pc_en_long.html     EN   1 on  "${extra[@]}" ;;
      auto)    perf_run $ver auto    pc_en_long.html     AUTO 0 off "${extra[@]}" ;;
      ia)      perf_run $ver ia      synth_layouts.html  EN   0 on  "${extra[@]}" ;;
      iareaff) perf_run $ver iareaff synth_layouts.html  EN   0 on  "${extra[@]}" ;;
    esac
  done
}

REF281=$(ls /tmp/ref/281/*.apk 2>/dev/null | head -1); REF294=$(ls /tmp/ref/294/*.apk 2>/dev/null | head -1)
# PERF_PLAN (variable d'environnement) : « dessin » pour ne mesurer que la traduction et le réaffichage de l'essai
if [ "${PERF_PLAN:-}" = dessin ]; then
  perf_version essai apk/app-debug.apk trad reaff ia iareaff
else
  perf_version essai apk/app-debug.apk trad reaff auto ia iareaff
  perf_version essai+spin apk/app-debug.apk trad
  perf_version essai+prio apk/app-debug.apk trad
  perf_version v294 "$REF294" trad
  perf_version v281 "$REF281" trad
fi
say "=== perf : tableau"
column -t -s $'\t' $PERF | tee -a $OUT/run.log
say "toutes les scènes sont terminées"
