#!/usr/bin/env bash
# Scénarios de bout en bout sur émulateur : installe l'APK, charge des pages de test, déclenche la traduction,
# récupère le rapport JSON de l'appli, des captures d'écran et les journaux.
PKG=app.manhwa.translator
OUT=/tmp/e2e; mkdir -p $OUT/shots $OUT/reports
SUITE=${SUITE:-quick}
EXTRA=()
say() { echo "[e2e $(date +%H:%M:%S)] $*" | tee -a $OUT/run.log; case "$1" in "==="*) hostmem;; esac; }
# mémoire de la machine de test (qui fait tourner l'émulateur) : relevée au début de chaque section, pour comprendre une éventuelle disparition de l'émulateur
emurss() { local p; p=$(pgrep -d, -f qemu-system 2>/dev/null); [ -n "$p" ] && ps -o rss= -p "$p" 2>/dev/null | awk '{s+=$1} END {printf "%d", s/1024}'; }
hostmem() { echo "  [machine] mémoire disponible $(free -m | awk '/^Mem:/ {print $7}') Mo ; émulateur $(emurss) Mo" | tee -a $OUT/run.log; }
# Parties du test (variable PART, posée par le travail) : « trad » = scènes de traduction, bloqueur, effacement par IA ; « ui » = toute l'interface, avec ce dont elle
# a besoin (préparation, chapitre 4 de l'œuvre de test) et la paire de scènes qui mesure l'effet des animations sur la durée d'une traduction ; « all » = tout, dans l'ordre.
# Les deux parties tournent en même temps sur deux machines (voir .github/workflows/build.yml) ; un changement d'interface seule n'en lance qu'une.
PART=${PART:-all}
want() { [ "$PART" = all ] || [ "$PART" = "$1" ]; }
# relevé de fond toutes les 30 s (heure, mémoire disponible, mémoire de l'émulateur), dans reports/hostmem_PARTIE.txt
( while true; do echo "$(date +%H:%M:%S) $(free -m | awk '/^Mem:/ {print $7}') $(emurss)" >> $OUT/reports/hostmem_$PART.txt; sleep 30; done ) >/dev/null 2>&1 &
HOSTMEM_PID=$!
LOGCAT_PID=
trap 'kill $HOSTMEM_PID $LOGCAT_PID 2>/dev/null' EXIT

adb wait-for-device
adb shell input keyevent KEYCODE_WAKEUP; adb shell wm dismiss-keyguard 2>/dev/null || true
adb shell settings put secure immersive_mode_confirmations confirmed; adb shell am broadcast -a android.intent.action.CLOSE_SYSTEM_DIALOGS >/dev/null 2>&1; adb shell settings put global window_animation_scale 0; adb shell settings put global transition_animation_scale 0
adb shell settings put global hide_error_dialogs 1 2>/dev/null || true
adb install -r apk/app-debug.apk 2>&1 | tee -a $OUT/run.log
adb shell wm size | tee -a $OUT/run.log

push_model() { # $1 fichier, $2 nom de fichier dans l'appli, $3 somme sha256
  say "envoi du modèle $2 sur l'émulateur"
  adb push "$1" /data/local/tmp/model.bin >/dev/null
  adb shell "run-as $PKG mkdir -p files/models"
  adb shell "cat /data/local/tmp/model.bin | run-as $PKG sh -c 'cat > files/models/$2'"
  adb shell "echo -n $3 | run-as $PKG sh -c 'cat > files/models/$2.ok'"
  adb shell rm -f /data/local/tmp/model.bin
  adb shell "run-as $PKG ls -la files/models" | tee -a $OUT/run.log
}

shot() { # $1 nom, $2 index
  adb exec-out screencap -p | convert - -resize 540x -quality 70 "$OUT/shots/$1-$2.jpg" 2>/dev/null
}

run() { # nom page moteur source cible modèles timeout [lazy]
  local name=$1 page=$2 engine=$3 src=$4 tgt=$5 models=$6 timeout=$7 mode=$8
  say "=== $name ($page, $engine, $src→$tgt)"
  adb shell am force-stop $PKG
  adb shell "run-as $PKG rm -f files/report.json"
  adb logcat -c
  local mdl=(); [ -n "$models" ] && mdl=(--es mt_models "$models")
  local ext=("${EXTRA[@]}")
  adb shell am start -n $PKG/app.manhwa.MainActivity --es mt_url "http://10.0.2.2:8000/$page" --es mt_engine $engine \
     --es mt_source $src --es mt_target $tgt "${mdl[@]}" "${ext[@]}" --es mt_timeout $timeout >/dev/null
  local start=$(date +%s)
  while :; do
    sleep 6
    if adb shell "run-as $PKG ls files/report.json" 2>/dev/null | grep -q report.json; then break; fi
    local extra=180; [ "$name" = prep ] && extra=1500
    if [ $(( $(date +%s) - start )) -gt $((timeout + extra)) ]; then say "délai dépassé sans rapport"; break; fi
    if [ "$mode" = lazy ]; then adb shell input swipe 540 1900 540 800 500; fi
  done
  adb exec-out "run-as $PKG cat files/report.json" > $OUT/reports/$name.json
  adb shell dumpsys meminfo $PKG 2>/dev/null | grep -m3 -E "TOTAL" > $OUT/reports/$name.mem
  adb logcat -d > $OUT/reports/$name.full.log
  # les lignes de l'application (MT, MTTEST) d'abord : elles étaient noyées sous celles du moteur de langage (tflite, litert) et coupées par la limite de lignes
  { grep -E "MTTEST|FATAL|AndroidRuntime|OutOfMemory|ANR| MT +: " $OUT/reports/$name.full.log | head -150; grep -E "litert|LiteRT|tflite" $OUT/reports/$name.full.log | head -30; } > $OUT/reports/$name.log
  rm -f $OUT/reports/$name.full.log
  for i in 1 2 3 4 5 6; do adb shell input swipe 540 700 540 2000 250; done; sleep 1
  shot $name 0
  for i in 1 2 3; do adb shell input swipe 540 1900 540 700 450; sleep 2; shot $name $i; done
  say "terminé : $name ($(( $(date +%s) - start )) s)"
  if grep -q '"total":0' $OUT/reports/$name.json 2>/dev/null && [ "$TRIES" != 1 ] && [ "$name" != prep ]; then say "aucune image traitée : nouvel essai de $name"; TRIES=1 run "$@"; fi
}

lab() { # nom moteur variantes [délai en secondes, 2400 par défaut]
  say "=== banc d'essai de traduction : $1 ($2, variantes $3)"
  adb push ci/lab/lab.json /data/local/tmp/lab.json >/dev/null
  adb shell "cat /data/local/tmp/lab.json | run-as $PKG sh -c 'cat > files/lab.json'"
  adb shell am force-stop $PKG; adb shell "run-as $PKG rm -f files/lab_$1.json"
  adb logcat -c
  adb shell am start -n $PKG/app.manhwa.MainActivity --es mt_lab $1 --es mt_engine $2 --es mt_variants $3 --es mt_series "The Heavenly Demon Wants A Quiet Life" >/dev/null
  local start=$(date +%s) dead=0 limit=${4:-2400}
  while :; do
    sleep 10
    adb shell "run-as $PKG ls files/lab_$1.json" 2>/dev/null | grep -q "lab_$1.json" && break
    if [ -z "$(adb shell pidof $PKG | tr -d '\r')" ]; then dead=$((dead+1)); else dead=0; fi
    [ $dead -ge 3 ] && { say "banc d'essai : l'application s'est arrêtée"; break; }
    [ $(( $(date +%s) - start )) -gt $limit ] && { say "banc d'essai : délai dépassé"; break; }
  done
  adb exec-out "run-as $PKG cat files/lab_$1.json" > $OUT/reports/lab_$1.json 2>/dev/null
  [ -s $OUT/reports/lab_$1.json ] && grep -q '"variants"' $OUT/reports/lab_$1.json || adb exec-out "run-as $PKG cat files/lab_$1.partial.json" > $OUT/reports/lab_$1.json 2>/dev/null
  adb logcat -d | grep -E "MTTEST|FATAL|AndroidRuntime|litert|LiteRT|OutOfMemory|lowmemorykiller|ANR|F DEBUG" | head -80 > $OUT/reports/lab_$1.log
  say "banc d'essai terminé : $1 ($(( $(date +%s) - start )) s)"
}

# --- aides des contrôles d'interface (définies ici : les deux parties du test s'en servent) ---
UI=$OUT/reports/ui.tsv; : > $UI
# l'émulateur peut disparaître en cours de route (processus de l'émulateur arrêté sur la machine de test) : sans lui, chaque contrôle restant attendrait ses délais
# un par un jusqu'à la limite de temps du travail. On le constate une fois (deux essais à 5 s d'écart) et on s'arrête : les résultats déjà réunis sont publiés.
emu_alive() {
  [ "$(adb get-state 2>/dev/null)" = device ] && return 0
  sleep 5; [ "$(adb get-state 2>/dev/null)" = device ] && return 0
  say "ÉMULATEUR PERDU : il ne répond plus à adb ; arrêt du scénario (les contrôles suivants ne sont pas joués)"
  adb devices -l 2>&1 | tee -a $OUT/run.log
  hostmem
  # arrêté par le système faute de mémoire ? (journal du noyau de la machine de test)
  sudo -n dmesg -T 2>/dev/null | grep -i -E "out of memory|killed process|oom|segfault|qemu|traps:|general protection" | tail -12 | sed 's/^/  [noyau] /' | tee -a $OUT/run.log
  # rapports de plantage de l'émulateur (le lanceur les range dans /tmp/android-runner)
  ls -la /tmp/android-runner 2>/dev/null | tail -8 | sed 's/^/  [émulateur] /' | tee -a $OUT/run.log
  find /tmp /home -xdev -mmin -150 -name "*.dmp" 2>/dev/null | head -5 | sed 's/^/  [minidump] /' | tee -a $OUT/run.log
  find /tmp/android-runner -type f -mmin -30 2>/dev/null | head -8 | sed 's/^/  [émulateur, fichiers récents] /' | tee -a $OUT/run.log
  [ -s $OUT/reports/ui_logstream.txt ] && tail -40 $OUT/reports/ui_logstream.txt | cut -c1-240 | sed 's/^/  [journal avant la perte] /' | tee -a $OUT/run.log
  ps -eo pid,rss,comm --sort=-rss 2>/dev/null | head -6 | sed 's/^/  [processus] /' | tee -a $OUT/run.log
  # arrêt sans trace dans le noyau : tueur de mémoire du système (systemd-oomd) ou autre service ? (journal du système, 15 dernières minutes)
  sudo -n journalctl --since "-15 min" --no-pager 2>/dev/null | grep -i -E "oomd|out of memory|killed|qemu|emulator|memory pressure|core dump|segfault" | tail -15 | sed 's/^/  [système] /' | tee -a $OUT/run.log
  # plantage du programme de l'émulateur (qemu, signal 11 vu au run 291) : la pile d'appels enregistrée par systemd-coredump dit quelle partie a planté (rendu graphique ou autre)
  sudo -n coredumpctl --no-pager -1 info 2>/dev/null | grep -E "Signal:|Executable:|Stack trace|^ +#[0-9]+ " | head -45 | cut -c1-220 | sed 's/^/  [plantage] /' | tee -a $OUT/run.log
  exit 3
}
uidump() { emu_alive; adb shell uiautomator dump /sdcard/ui_$1.xml >/dev/null 2>&1; adb exec-out cat /sdcard/ui_$1.xml > "$OUT/reports/ui_$1.xml" 2>/dev/null; }
has() { if grep -qi -- "$2" "$OUT/reports/ui_$1.xml" 2>/dev/null; then echo 1; else echo 0; fi; }
hasnot() { if grep -qi -- "$2" "$OUT/reports/ui_$1.xml" 2>/dev/null; then echo 0; else echo 1; fi; }
chk() { printf '%s\t%s\n' "$1" "$2" >> $UI; }
dismiss_anr() { for k in 1 2 3 4; do if adb shell dumpsys window | grep -q "Application Not Responding"; then say "fenêtre « ne répond plus » du système fermée"; adb shell input keyevent KEYCODE_BACK; sleep 1.5; else break; fi; done; }
tap() { dismiss_anr; adb shell input tap "$@"; }
tapt() { local xy; dismiss_anr; xy=$(python3 ci/ui_tap.py "$OUT/reports/ui_$1.xml" "$2" ${3:-1}) && adb shell input tap $xy; }
# appui long : un « balayage » immobile au centre du nœud (1,1 s par défaut ; 4e argument : durée en ms — le panneau de réglages rapides demande 1,5 s)
holdt() { local xy; dismiss_anr; xy=$(python3 ci/ui_tap.py "$OUT/reports/ui_$1.xml" "$2" ${3:-1}) && adb shell input swipe $xy $xy ${4:-1100}; }
appcmd() { adb shell "echo '$*' | run-as $PKG sh -c 'cat > files/cmd.txt'"; sleep 1.5; }
appstate() { adb shell "run-as $PKG rm -f files/state.json"; adb shell "echo state | run-as $PKG sh -c 'cat > files/cmd.txt'"; local i; for i in 1 2 3 4 5 6 7 8; do sleep 1; adb exec-out "run-as $PKG cat files/state.json" > $OUT/reports/state.json 2>/dev/null; grep -q '"works"' $OUT/reports/state.json 2>/dev/null && break; done; }
stv() { python3 -c "import json;print(json.load(open('$OUT/reports/state.json')).get('$1',''))" 2>/dev/null; }
waitst() { local i; for i in $(seq 1 ${3:-15}); do appstate; [ "$(stv $1)" = "$2" ] && return 0; done; return 1; }
okst() { if "$@"; then echo 1; else echo 0; fi; }

# suite « nav » : changer de chapitre pendant que le vrai modèle Gemma traduit (voir ci/e2e_nav.sh)
if [ "$SUITE" = nav ]; then
  source ci/e2e_nav.sh
  exit 0
fi
# suite « perf » : mesures comparées de plusieurs versions de l'application sur la même machine (voir ci/e2e_perf.sh)
if [ "$SUITE" = perf ]; then
  source ci/e2e_perf.sh
  exit 0
fi

if [ "$SUITE" != lab ]; then
# --- préparation : téléchargement des modèles de traduction ML Kit (première utilisation lente) ---
run prep index.html MLKIT EN FR "fr,ja,ko,zh" 30

# --- suite rapide : ML Kit (OCR + traduction légère) ---
if want trad; then
run pc_en_mlkit          pc_en.html          MLKIT EN FR "fr"      300
run synth_en_caps_mlkit  synth_en_caps.html  MLKIT EN FR "fr"      200
run synth_en_mixed_mlkit synth_en_mixed.html MLKIT EN FR "fr"      200
fi
# fin de chapitre : deux pages, puis des vignettes de séries proposées plus étroites (page de chapitre) : elles ne doivent pas être repérées pour la traduction
# puis en bas de page : le chapitre se déclare terminé, une image apparue ensuite ne repart pas toute seule, le bouton « Traduire » la traduit (voir TestHooks, mt_bottom)
EXTRA=(--es mt_bottom true)
run chapter_end_mlkit comics/test-series-1a2b3c/chapter/4.html MLKIT EN FR "fr" 250
EXTRA=()
if want trad; then
run synth_en_variety_combined synth_en_variety.html MLKIT EN FR "fr" 300
run adblock_mlkit adtest.html MLKIT EN FR "fr" 200
run synth_layouts_combined synth_layouts.html MLKIT EN FR "fr" 400
run synth_atypical_combined synth_atypical.html MLKIT EN FR "fr" 400
EXTRA=(--es mt_enhanced false)
run synth_en_fancy_mlkitonly synth_en_fancy.html MLKIT EN FR "fr" 250
EXTRA=()
run synth_en_fancy_combined  synth_en_fancy.html MLKIT EN FR "fr" 300
# lettrages de couleur (lueur, lettres blanches révélées par leur lueur, dégradé, témoin noir) : la traduction reprend l'effet de l'original (voir Lettering)
run synth_en_styles_mlkit    synth_en_styles.html MLKIT EN FR "fr" 250
run pc_en_ref_mlkit      pc_en_ref.html      MLKIT EN FR "fr"      300
# textes coupés entre deux images collées : avec la jonction (lecture entière de la bulle, posée sur les deux images), puis sans (témoin : fragments)
run seam_mlkit           seam_cut.html       MLKIT EN FR "fr"      300
EXTRA=(--es mt_noseam true)
run seam_off_mlkit       seam_cut.html       MLKIT EN FR "fr"      300
EXTRA=()
fi
# file à deux traitements + regroupement des traductions (ML Kit passe aussi par le regroupeur) : trois pages, puis un long chapitre de 36 images
EXTRA=(--es mt_batch true)
run pc_en_batch_mlkit    pc_en.html          MLKIT EN FR "fr"      300
if want trad; then
run pc_en_long_mlkit     pc_en_long.html     MLKIT EN FR "fr"      900
# lecteur qui bascule sur « Original » puis sur « Traduit » en cours de traduction : aucune image ne doit rester sans traduction (la barre de progression allait jusqu'au bout)
EXTRA=(--es mt_toggle 5000)
run pc_en_toggle_mlkit   pc_en_toggle.html   MLKIT EN FR "fr"      500
EXTRA=()
# images lues dans la WebView : adresses à usage unique (un second téléchargement recevrait 403)
run pc_en_once_mlkit     pc_en_once.html     MLKIT EN FR "fr"      300
# repli : téléchargement séparé seul (lecture par la WebView coupée), avec les en-têtes que la WebView envoie
OLDX=("${EXTRA[@]}"); EXTRA=("${OLDX[@]}" --es mt_nocdp true)
run pc_en_strict_mlkit   pc_en_strict.html   MLKIT EN FR "fr"      300
EXTRA=("${OLDX[@]}")
run pc_en_lazy_mlkit     pc_en_lazy.html     MLKIT EN FR "fr"      300 lazy
run synth_ko_mlkit       synth_ko.html       MLKIT KO FR "ko,fr"   300
run synth_ja_vert_mlkit  synth_ja_vertical.html MLKIT JA FR "ja,fr" 300
run synth_zh_mlkit       synth_zh.html       MLKIT ZH_HANS FR "zh,fr" 300
run pc_ja_mlkit          pc_ja.html          MLKIT JA FR "ja,fr"   300
fi
EXTRA=()

if want trad; then
# --- bloqueur de publicités : page piégée (régies, pop-ups, redirection, superposition invisible, vrais liens), appuis réels dans la WebView ---
say "=== bloqueur de publicités"
adb shell am force-stop $PKG
adb shell "run-as $PKG rm -f files/adtest.json"
adb shell am start -n $PKG/app.manhwa.MainActivity --es mt_adtest 1 --es mt_report adtest.json >/dev/null
for i in $(seq 1 100); do
  sleep 3
  if adb shell "run-as $PKG ls files/adtest.json" 2>/dev/null | grep -q adtest.json; then break; fi
done
adb shell "run-as $PKG cat files/adtest.json" > $OUT/reports/adtest.json 2>/dev/null || true
adb exec-out screencap -p | convert - -resize 540x -quality 70 "$OUT/shots/adtest-0.jpg" 2>/dev/null
say "bloqueur terminé ($(wc -c < $OUT/reports/adtest.json) octets de rapport)"
fi

if want ui; then
# --- interface : plein écran d'un appui, onglets, bouton Original | Traduit, bibliothèque par œuvre, réglages en sections ---
say "=== interface"
# journal de l'émulateur relevé en continu pendant toute l'interface (avertissements et erreurs) : si l'émulateur disparaît, ses dernières lignes disent ce
# qu'il faisait (le journal interne de l'émulateur disparaît avec lui) ; ramené à ses 3000 dernières lignes à la fin de la scène
adb logcat -v time '*:W' > $OUT/reports/ui_logstream.txt 2>/dev/null &
LOGCAT_PID=$!
# l'émulateur affiche parfois « Pixel Launcher ne répond plus » : cette fenêtre absorbe le premier appui, on la ferme avant de commencer
for k in 1 2 3; do
  uidump anr; if grep -q "isn't responding\|not responding" "$OUT/reports/ui_anr.xml" 2>/dev/null; then tapt anr "Wait" || adb shell input keyevent KEYCODE_BACK; sleep 1; else break; fi
done
adb shell am force-stop $PKG
adb shell "run-as $PKG rm -f files/ui.json"
# barres fixes (« mt_hidebars false ») : les contrôles qui suivent posent le doigt à des positions relevées sur l'écran ; dans le test complet, le bloqueur de publicités
# les fixait déjà avant cette scène (la partie « interface » seule ne le joue pas : les barres se rangeaient en lisant et décalaient la page sous le doigt)
adb shell am start -n $PKG/app.manhwa.MainActivity --es mt_url "http://10.0.2.2:8000/comics/test-series-1a2b3c/chapter/1.html" --es mt_engine MLKIT --es mt_source EN \
   --es mt_target FR --es mt_models "fr" --es mt_timeout 200 --es mt_report ui.json --es mt_fullscreen true --es mt_watch true --es mt_undo_ms 20000 --es mt_anilist "http://10.0.2.2:8000/anilist" \
   --es mt_hidebars false >/dev/null
for i in $(seq 1 40); do sleep 6; adb shell "run-as $PKG ls files/ui.json" 2>/dev/null | grep -q ui.json && break; done
adb exec-out "run-as $PKG cat files/ui.json" > $OUT/reports/fs.json
sleep 5
for k in 1 2 3; do
  uidump anr; if grep -q "isn't responding\|not responding" "$OUT/reports/ui_anr.xml" 2>/dev/null; then tapt anr "Wait" || adb shell input keyevent KEYCODE_BACK; sleep 1; else break; fi
done
shot ui 0
uidump fs0; chk "plein écran : rien d'affiché au repos" $(hasnot fs0 'Quitter le plein')
# diagnostic : quelle fenêtre a le focus, et quelle activité est au premier plan, avant le premier appui
adb shell dumpsys window | grep -E "mCurrentFocus" | head -2 | sed 's/^/  [avant appui] /' | tee -a $OUT/run.log
adb shell dumpsys activity activities | grep -E "ResumedActivity" | head -2 | sed 's/^/  [avant appui] /' | tee -a $OUT/run.log
tap 540 1200; sleep 2; adb shell dumpsys window | grep -E "mCurrentFocus" | head -1 | sed 's/^/  [après appui] /' | tee -a $OUT/run.log; uidump fs1; chk "plein écran : un appui ouvre le menu de lecture" $(has fs1 'Quitter le plein'); shot ui 1
chk "plein écran : le menu propose Original | Traduit et les chapitres" $([ "$(has fs1 'Original')" = 1 ] && [ "$(has fs1 'Traduit')" = 1 ] && [ "$(has fs1 'Suivant')" = 1 ] && echo 1 || echo 0)
tap 540 1200; sleep 2; uidump fs2; chk "plein écran : un second appui le referme" $(hasnot fs2 'Quitter le plein')
# réglages rapides depuis le plein écran : appui long sur « Traduit » (ou « Original ») du menu de lecture ; le retour referme le panneau sans quitter le plein écran
tap 540 1200; sleep 1.5; uidump fsq0
{ holdt fsq0 "=Traduit" 1 1500 || holdt fsq0 "=Original" 1 1500; }; sleep 1.5; uidump fsq1; shot ui 13
chk "réglages rapides : un appui long sur Original | Traduit les ouvre aussi en plein écran" $(has fsq1 'glages rapides')
if [ "$(has fsq1 'glages rapides')" = 1 ]; then
  adb shell input keyevent KEYCODE_BACK; sleep 1.5; uidump fsq2
  chk "réglages rapides : le retour referme le panneau et reste en plein écran" $([ "$(hasnot fsq2 'glages rapides')" = 1 ] && [ "$(hasnot fsq2 'Biblioth')" = 1 ] && echo 1 || echo 0)
else
  chk "réglages rapides : le retour referme le panneau et reste en plein écran" 0
  sleep 4   # le menu de lecture se range seul au bout de 5 s : le prochain appui doit le rouvrir
fi
tap 540 1200; sleep 2; uidump fs3; tapt fs3 "Quitter le plein"; sleep 2; uidump nav
chk "plein écran : le bouton du menu le quitte (onglets de retour)" $(has nav 'Biblioth')
chk "onglets : Lecture, Bibliothèque, Réglages" $([ "$(has nav 'Lecture')" = 1 ] && [ "$(has nav 'Biblioth')" = 1 ] && [ "$(has nav 'glages')" = 1 ] && echo 1 || echo 0)
chk "bouton rond Original | Traduit présent hors plein écran" $([ "$(has nav 'Traduction activ')" = 1 ] || [ "$(has nav 'Traduire')" = 1 ] && echo 1 || echo 0)
shot ui 5
adb shell dumpsys window | grep -E "mCurrentFocus|isStatusBarVisible|statusBar.*visible" | head -3 | tee -a $OUT/run.log
# suppression annulable : l'appui long sur une traduction est rejoué par une commande (même proposition « Corriger / supprimer »), puis vrais appuis sur la corbeille et sur « Annuler » ;
# l'état de l'appli (bloc supprimé ou non, corrections) est relevé dans files/state.json. Fait avant les réglages rapides : la langue est encore anglais → français (résultat en cache repris)
appcmd window 20000
appcmd peek; uidump pk; shot ui 14
chk "suppression : un appui long sur une traduction propose de la corriger ou de la supprimer" $([ "$(has pk 'Corriger cette traduction')" = 1 ] && [ "$(has pk 'Supprimer cette traduction')" = 1 ] && echo 1 || echo 0)
chk "suppression : l'état de départ est sain (aucune traduction supprimée, au moins un bloc)" $(okst waitst hidden 0 5)
blocks0=$(stv blocks)
tapt pk "Supprimer cette traduction" 1; sleep 1.5; uidump pk2; shot ui 15
chk "suppression : le bandeau « Annuler » apparaît après la suppression" $(has pk2 'Traduction supprim')
chk "suppression : la proposition « Corriger » disparaît avec la corbeille" $(hasnot pk2 'Corriger cette traduction')
chk "suppression : la traduction est supprimée (original rétabli, correction enregistrée)" $(okst waitst hidden 1 25)
chk "suppression : le bloc reste repérable (même nombre de blocs que avant)" $([ "$(stv blocks)" = "$blocks0" ] && echo 1 || echo 0)
tapt pk2 "Annuler" 1; sleep 1
chk "annulation : « Annuler » rétablit la traduction (plus de bloc supprimé, aucune correction)" $([ "$(okst waitst hidden 0 25)" = 1 ] && [ "$(stv edits)" = 0 ] && echo 1 || echo 0)
uidump pk3; chk "annulation : le bandeau se referme" $(hasnot pk3 'Traduction supprim')
# une correction faite à la main avant la suppression doit revenir telle quelle après « Annuler »
appcmd setedit ANNULERTEST
chk "annulation : une traduction corrigée à la main est enregistrée (départ)" $(okst waitst editTr ANNULERTEST 25)
appcmd peek; uidump pk4; tapt pk4 "Supprimer cette traduction" 1
chk "annulation : la traduction corrigée peut elle aussi être supprimée" $(okst waitst hidden 1 25)
uidump pk5; tapt pk5 "Annuler" 1; sleep 1
chk "annulation : la correction faite à la main avant la suppression est rétablie telle quelle" $([ "$(okst waitst hidden 0 25)" = 1 ] && [ "$(stv editTr)" = ANNULERTEST ] && echo 1 || echo 0)
appcmd clearedits
chk "annulation : les corrections de test sont retirées" $(okst waitst edits 0 25)
# sans annulation : le bandeau se referme seul au bout de 3 s (durée réelle) et la suppression reste
appcmd window 3000; appcmd peek; uidump pk6; tapt pk6 "Supprimer cette traduction" 1; sleep 6; uidump pk7; shot ui 16
chk "suppression : le bandeau se referme seul au bout de 3 s" $(hasnot pk7 'Traduction supprim')
chk "suppression : sans annulation, la suppression est définitive" $([ "$(okst waitst hidden 1 25)" = 1 ] && [ "$(stv undo)" = False ] && echo 1 || echo 0)
say "suppression définitive : blocs masqués $(stv hidden), bandeau d'annulation $(stv undo) « $(stv banner) », corrections $(stv edits), retard du fil principal $(stv mainLag) ms"     # contrôle parfois en échec : valeurs relevées pour comprendre
appcmd clearedits; waitst hidden 0 25 >/dev/null
# ignorer un texte ou une image : l'appui long est rejoué par une commande, puis vrais appuis sur « Ignorer ce texte… », sur le choix de la fenêtre, sur « Annuler » et « Rétablir »
waitge() { local i; for i in $(seq 1 ${3:-15}); do appstate; [ "$(stv $1)" -ge "$2" ] 2>/dev/null && return 0; done; return 1; }
# gomme : un appui simple sur une traduction la supprime. L'appui est rejoué dans la page par une commande (événements tactiles), le reste (bouton « Terminer », bandeau, « Annuler ») est touché pour de vrai
appcmd window 20000
appcmd eraser on; uidump er1; shot ui 26
chk "gomme : activée, un bouton « Gomme active · Terminer » est affiché" $([ "$(has er1 'Gomme active')" = 1 ] && [ "$(okst waitst eraser True 8)" = 1 ] && echo 1 || echo 0)
appcmd erasetap
chk "gomme : un appui sur une traduction la supprime (bloc masqué, correction enregistrée)" $([ "$(okst waitge hidden 1 25)" = 1 ] && [ "$(stv edits)" = 1 ] && echo 1 || echo 0)
uidump er2; shot ui 27
chk "gomme : le bandeau « Traduction supprimée · Annuler » apparaît" $(has er2 'Traduction supprim')
chk "gomme : l'appui n'a pas masqué la barre d'adresse (il ne sert qu'à effacer)" $(has er2 'Plus d')
chk "gomme : elle reste active après un appui" $([ "$(stv eraser)" = True ] && [ "$(has er2 'Gomme active')" = 1 ] && echo 1 || echo 0)
appcmd erasetap
chk "gomme : un deuxième appui supprime une deuxième traduction (autre bloc)" $([ "$(okst waitge hidden 2 25)" = 1 ] && [ "$(stv edits)" = 2 ] && echo 1 || echo 0)
uidump er3; tapt er3 "Annuler" 1; sleep 1
chk "gomme : « Annuler » ne rétablit que la dernière suppression" $([ "$(okst waitst hidden 1 25)" = 1 ] && [ "$(stv edits)" = 1 ] && echo 1 || echo 0)
uidump er4; tapt er4 "Terminer" 1; sleep 1
chk "gomme : « Terminer » coupe la gomme" $([ "$(okst waitst eraser False 10)" = 1 ] && echo 1 || echo 0)
uidump er5; chk "gomme : le bouton « Gomme active » disparaît" $(hasnot er5 'Gomme active')
appcmd clearedits
chk "gomme : les corrections de test sont retirées" $(okst waitst edits 0 25)
# retraduction ciblée : un terme ajouté au glossaire ne retraduit que les textes qui le contiennent, avec un aperçu avant l'enregistrement ; une page reprise du cache se met à jour à l'affichage.
# La page de test contient « disciple », « master » et « choice » (ML Kit les traduit « disciple », « maître » et « choix ») : les termes « apprenti », « sensei » et « alternative » changent donc la traduction.
# L'état relevé liste les traductions de toutes les pages (triées, séparées par le caractère 31) : on compte celles qui ont changé.
trdiff() { python3 -c "import sys,collections as c;a=c.Counter(sys.argv[1].split(chr(31)));b=c.Counter(sys.argv[2].split(chr(31)));print(sum((b-a).values()))" "$1" "$2"; }
trhas() { case "$(stv trs | tr 'A-Z' 'a-z')" in *"$1"*) echo 1;; *) echo 0;; esac; }
waittr() { local i; for i in $(seq 1 ${2:-25}); do appstate; [ "$(trhas "$1")" = 1 ] && return 0; done; return 1; }
appcmd window 20000
appcmd testcache on
appstate; t0=$(stv terms); tr0=$(stv trs)
chk "retraduction ciblée : départ sain (aucun terme enregistré, des textes traduits)" $([ "$t0" = 0 ] && [ -n "$tr0" ] && echo 1 || echo 0)
# 1) Réglages › Glossaire : « disciple » → « apprenti » ; l'aperçu s'affiche, « Annuler » n'enregistre rien, « Enregistrer » ajoute le terme
appcmd "termadd disciple|apprenti"
if [ "$(okst waitst tpv ready 40)" = 1 ]; then
  uidump gl1; shot ui 28
  chk "retraduction ciblée : une fenêtre montre le terme et, pour chaque texte concerné, la traduction avant et après" $([ "$(has gl1 'Retraduire les textes concern')" = 1 ] && [ "$(has gl1 'apprenti')" = 1 ] && [ "$(has gl1 'Avant :')" = 1 ] && [ "$(has gl1 'Apr[^ ]* :')" = 1 ] && echo 1 || echo 0)
  chk "retraduction ciblée : seuls les textes qui contiennent le terme sont retraduits (pas toute la page)" $([ "$(stv tpvRows)" -ge 1 ] && [ "$(stv tpvRows)" -lt "$(stv blocks)" ] && echo 1 || echo 0)
  chk "retraduction ciblée : rien n'est enregistré avant la confirmation (aucun terme, traductions inchangées)" $([ "$(stv terms)" = "$t0" ] && [ "$(trdiff "$tr0" "$(stv trs)")" = 0 ] && echo 1 || echo 0)
  tapt gl1 "=Annuler" 1; sleep 1.5; appstate; uidump gl1b
  chk "retraduction ciblée : « Annuler » ferme la fenêtre sans rien enregistrer" $([ "$(stv tpv)" = none ] && [ "$(stv terms)" = "$t0" ] && [ "$(hasnot gl1b 'Retraduire les textes concern')" = 1 ] && echo 1 || echo 0)
  appcmd "termadd disciple|apprenti"; waitst tpv ready 40 >/dev/null; uidump gl2; tapt gl2 "=Enregistrer" 1
  chk "retraduction ciblée : « Enregistrer » ajoute le terme" $(okst waitst terms $((t0 + 1)) 25)
  d1=$(waittr apprenti 30 && trdiff "$tr0" "$(stv trs)" || echo -1)
  chk "retraduction ciblée : le texte concerné est retraduit avec le terme, les autres textes ne changent pas" $([ "$d1" -ge 1 ] && [ "$d1" -le 2 ] && [ "$(stv patched)" -ge 1 ] && echo 1 || echo 0)
  uidump gl3; chk "retraduction ciblée : la fenêtre se referme après l'enregistrement" $(hasnot gl3 'Retraduire les textes concern')
else
  uidump gl1; shot ui 28
  say "retraduction ciblée : aucune fenêtre d'aperçu (retraductions identiques aux actuelles, ou aucun texte concerné) ; état : $(cat $OUT/reports/state.json | cut -c1-400)"
  chk "retraduction ciblée : une fenêtre montre le terme et, pour chaque texte concerné, la traduction avant et après" 0
fi
# 2) « Enregistrer » de l'éditeur (même chemin que la fenêtre de correction) avec un terme : « master » → « sensei »
tr1=$(stv trs)
appcmd "termsave master|sensei"
if [ "$(okst waitst tpv ready 40)" = 1 ]; then
  uidump gl4; shot ui 29
  chk "retraduction ciblée : « Enregistrer » de l'éditeur avec un terme passe aussi par l'aperçu" $([ "$(has gl4 'Retraduire les textes concern')" = 1 ] && [ "$(has gl4 'sensei')" = 1 ] && echo 1 || echo 0)
  tapt gl4 "=Enregistrer" 1
  d2=$(waitst terms $((t0 + 2)) 25 && waittr sensei 30 && trdiff "$tr1" "$(stv trs)" || echo -1)
  chk "retraduction ciblée : depuis l'éditeur, le terme est ajouté et le texte concerné retraduit" $([ "$d2" -ge 1 ] && [ "$d2" -le 2 ] && echo 1 || echo 0)
else
  say "retraduction ciblée : aucune fenêtre d'aperçu pour l'éditeur ; état : $(cat $OUT/reports/state.json | cut -c1-400)"
  chk "retraduction ciblée : « Enregistrer » de l'éditeur avec un terme passe aussi par l'aperçu" 0
  chk "retraduction ciblée : depuis l'éditeur, le terme est ajouté et le texte concerné retraduit" 0
fi
# 3) terme modifié sans aperçu (comme « Garder tel quel ») : les pages ouvertes reprennent leur résultat en cache et seul le texte concerné est retraduit à l'affichage.
# On change la traduction de « disciple » (déjà vue à l'étape 1 : ML Kit garde le jeton qui protège ce mot). Un terme comme « choice » dans « no choice but to kill him » ne convient pas :
# ML Kit y perd le jeton, la traduction sans protection ne change alors pas (limite connue de ML Kit ; Gemma reçoit le glossaire dans sa consigne).
tr2=$(stv trs); rf0=$(stv refreshed)
appcmd "termadd disciple|eleve|direct"
d3=$(waittr eleve 40 && trdiff "$tr2" "$(stv trs)" || echo -1)
chk "mise à jour à l'affichage : un terme modifié sans aperçu ne retraduit que le texte concerné (page reprise du cache)" $([ "$d3" -ge 1 ] && [ "$d3" -le 2 ] && [ "$(stv refreshed)" -ge $((rf0 + 1)) ] && echo 1 || echo 0)
uidump gl5; shot ui 30
appcmd "termdel disciple"; appcmd "termdel master"; appcmd clearedits; appcmd "testcache off"
chk "retraduction ciblée : les termes et corrections de test sont retirés" $([ "$(okst waitst terms 0 25)" = 1 ] && [ "$(okst waitst edits 0 25)" = 1 ] && echo 1 || echo 0)
# textes écartés : le mode entoure ce que la lecture a laissé de côté (ici l'onomatopée « Boom! ») ; un appui simple en traduit un, « Annuler » le retire.
# L'appui est rejoué dans la page par une commande (événements tactiles), le reste (bouton « Terminer », bandeau, « Annuler ») est touché pour de vrai.
appcmd window 20000
appcmd discard on; uidump dc1; shot ui 31
chk "textes écartés : activés, un bouton « Textes écartés · Terminer » est affiché" $([ "$(has dc1 'Textes [^ ]*cart')" = 1 ] && [ "$(okst waitst discMode True 8)" = 1 ] && echo 1 || echo 0)
chk "textes écartés : au moins un texte laissé de côté est entouré (page reprise ou relue)" $(okst waitge disc 1 40)
waitge discKnown "$(stv works)" 40 >/dev/null      # toutes les pages en mémoire ont leur liste (une relecture à la fois) : le nombre de cadres ne bouge plus ensuite
d0=$(stv disc); say "textes écartés : $d0 cadre(s) proposé(s), listes connues pour $(stv discKnown) page(s) sur $(stv works)"
appcmd disctap
chk "textes écartés : un appui traduit le texte (correction enregistrée, cadre retiré)" $([ "$(okst waitst edits 1 25)" = 1 ] && [ "$(stv disc)" -lt "${d0:-0}" ] && echo 1 || echo 0)
uidump dc2; shot ui 32
chk "textes écartés : le bandeau « Texte traduit · Annuler » apparaît" $(has dc2 'Texte traduit')
chk "textes écartés : le mode reste actif après un appui" $([ "$(stv discMode)" = True ] && [ "$(has dc2 'Textes [^ ]*cart')" = 1 ] && echo 1 || echo 0)
tapt dc2 "Annuler" 1; sleep 1
chk "textes écartés : « Annuler » retire la traduction et le cadre revient" $([ "$(okst waitst edits 0 25)" = 1 ] && [ "$(okst waitge disc "${d0:-1}" 25)" = 1 ] && echo 1 || echo 0)
uidump dc3; tapt dc3 "Terminer" 1; sleep 1
chk "textes écartés : « Terminer » coupe le mode" $([ "$(okst waitst discMode False 10)" = 1 ] && echo 1 || echo 0)
uidump dc4; chk "textes écartés : le bouton disparaît" $(hasnot dc4 'Textes [^ ]*cart')
appcmd clearedits
chk "textes écartés : les corrections de test sont retirées" $(okst waitst edits 0 25)
appcmd window 20000
appcmd peek; uidump ig1; shot ui 17
chk "ignorer : un appui long propose aussi « Ignorer ce texte… » (avec Corriger)" $([ "$(has ig1 'Ignorer ce texte')" = 1 ] && [ "$(has ig1 'Corriger cette traduction')" = 1 ] && echo 1 || echo 0)
tapt ig1 "Ignorer ce texte" 1; sleep 1.5; uidump ig2; shot ui 18
chk "ignorer : la fenêtre propose cette œuvre, toutes les œuvres ou toute l'image" $([ "$(has ig2 'dans cette')" = 1 ] && [ "$(has ig2 'dans toutes')" = 1 ] && [ "$(has ig2 'Toute cette image')" = 1 ] && echo 1 || echo 0)
tapt ig2 "dans cette" 1; sleep 1.5; uidump ig3; shot ui 19
chk "ignorer : le bandeau « Texte ignoré · Annuler » apparaît" $(has ig3 'Texte ignor')
chk "ignorer : le texte reste tel quel (règle enregistrée, bloc masqué, aucune correction)" $([ "$(okst waitge hidden 1 25)" = 1 ] && [ "$(stv ign)" = 1 ] && [ "$(stv edits)" = 0 ] && echo 1 || echo 0)
tapt ig3 "Annuler" 1; sleep 1
chk "ignorer : « Annuler » retire la règle et rétablit la traduction" $([ "$(okst waitst hidden 0 25)" = 1 ] && [ "$(stv ign)" = 0 ] && echo 1 || echo 0)
appcmd peek; uidump ig4; tapt ig4 "Ignorer ce texte" 1; sleep 1.5; uidump ig5; tapt ig5 "dans toutes" 1; sleep 1.5
chk "ignorer partout : la règle est enregistrée et le texte reste tel quel" $([ "$(okst waitge hidden 1 25)" = 1 ] && [ "$(stv ign)" = 1 ] && echo 1 || echo 0)
appcmd peekign; uidump ig6; shot ui 20
chk "ignorer : un appui long sur un texte ignoré propose de le rétablir (pas de « Corriger »)" $([ "$(has ig6 'tablir')" = 1 ] && [ "$(hasnot ig6 'Corriger cette traduction')" = 1 ] && echo 1 || echo 0)
tapt ig6 "tablir" 1; sleep 1.5; uidump ig7; shot ui 24
chk "ignorer : « Rétablir » retire la règle et rend la traduction" $([ "$(okst waitst hidden 0 25)" = 1 ] && [ "$(stv ign)" = 0 ] && [ "$(has ig7 'Texte r[^ ]*tabli')" = 1 ] && echo 1 || echo 0)
# image entière (bandeau) : la règle (empreinte) est enregistrée, la page n'est plus traduite ; « Annuler » la rétablit
appcmd peek; uidump ig8; tapt ig8 "Ignorer ce texte" 1; sleep 1.5; uidump ig9; tapt ig9 "Toute cette image" 1; sleep 2; uidump ig10; shot ui 21
chk "image ignorée : le bandeau « Image ignorée · Annuler » apparaît" $(has ig10 'Image ignor')
chk "image ignorée : la règle est enregistrée et l'image n'est plus traduite" $([ "$(okst waitge ignImg 1 20)" = 1 ] && [ "$(okst waitge skipped 1 40)" = 1 ] && echo 1 || echo 0)
tapt ig10 "Annuler" 1; sleep 1
chk "image ignorée : « Annuler » rétablit l'image (règle retirée, page de nouveau traduite)" $([ "$(okst waitst ignImg 0 20)" = 1 ] && [ "$(okst waitst skipped 0 60)" = 1 ] && echo 1 || echo 0)
# même geste, puis rétablissement par un appui long sur l'image ignorée (« Image ignorée · Rétablir »)
appcmd peek; uidump ig8b; tapt ig8b "Ignorer ce texte" 1; sleep 1.5; uidump ig9b; tapt ig9b "Toute cette image" 1; sleep 2
chk "image ignorée : la règle est de nouveau enregistrée et l'image n'est plus traduite" $([ "$(okst waitge ignImg 1 20)" = 1 ] && [ "$(okst waitge skipped 1 40)" = 1 ] && echo 1 || echo 0)
# la proposition peut tarder (fil principal occupé) : jusqu'à trois essais, avec l'état relevé à chaque échec pour comprendre
for k in 1 2 3; do
  appcmd peekempty; uidump ig10b
  [ "$(has ig10b 'Image ignor[^ ]* · R[^ ]*tablir')" = 1 ] && break
  say "image ignorée : proposition « Rétablir » absente (essai $k) ; état : $(appstate; cut -c1-330 $OUT/reports/state.json)"
  sleep 3
done
shot ui 25
chk "image ignorée : un appui long sur l'image propose de la rétablir" $([ "$(has ig10b 'Image ignor[^ ]* · R[^ ]*tablir')" = 1 ] && [ "$(hasnot ig10b 'Ajouter une traduction')" = 1 ] && echo 1 || echo 0)
tapt ig10b "tablir" 1; sleep 1.5
chk "image ignorée : « Rétablir » retire la règle et la page est de nouveau traduite" $([ "$(okst waitst ignImg 0 20)" = 1 ] && [ "$(okst waitst skipped 0 60)" = 1 ] && echo 1 || echo 0)
# une règle de texte (toutes les œuvres) est laissée en place : la page des réglages doit la lister, puis la retirer
appcmd peek; uidump ig11; tapt ig11 "Ignorer ce texte" 1; sleep 1.5; uidump ig12; tapt ig12 "dans toutes" 1; sleep 1.5
waitge hidden 1 25 >/dev/null
# appuis longs réels sur la page (doigt posé sur l'écran, sans commande) : il en faut 0,75 s (les 0,45 s d'avant + 0,3 s) ; un défilement referme aussitôt la proposition
say "=== appuis longs réels"
appcmd probe; appstate
rtx=$(stv tx); rty=$(stv ty); rex=$(stv ex); rey=$(stv ey)
say "appuis longs : doigt posé en ($rtx,$rty) sur une traduction, en ($rex,$rey) sur une zone sans traduction"
if [ -n "$rtx" ] && [ -n "$rty" ]; then
  adb shell input swipe $rtx $rty $rtx $rty 450; sleep 1; appstate
  chk "appui long réel : 0,45 s (l'ancienne durée) sur une traduction ne propose plus rien (il en faut 0,75)" $([ "$(stv peekT)" = False ] && echo 1 || echo 0)
  adb shell input swipe $rtx $rty $rtx $rty 1400; sleep 1; uidump rp1; shot ui 66
  chk "appui long réel : 1,4 s sur une traduction propose de la corriger ou de la supprimer" $([ "$(has rp1 'Corriger cette traduction')" = 1 ] && [ "$(has rp1 'Supprimer cette traduction')" = 1 ] && echo 1 || echo 0)
  adb shell input swipe 540 1500 540 1000 300; sleep 1; uidump rp2; appstate
  chk "appui long réel : faire défiler l'écran referme aussitôt la proposition" $([ "$(hasnot rp2 'Corriger cette traduction')" = 1 ] && [ "$(stv peekT)" = False ] && echo 1 || echo 0)
else
  chk "appui long réel : 0,45 s (l'ancienne durée) sur une traduction ne propose plus rien (il en faut 0,75)" 0
  chk "appui long réel : 1,4 s sur une traduction propose de la corriger ou de la supprimer" 0
  chk "appui long réel : faire défiler l'écran referme aussitôt la proposition" 0
fi
if [ -n "$rex" ] && [ -n "$rey" ]; then
  adb shell input swipe $rex $rey $rex $rey 1400; sleep 1; uidump rp3; shot ui 67
  chk "appui long réel : 1,4 s sur une image sans traduction propose d'en ajouter une" $(has rp3 'Ajouter une traduction')
  adb shell input swipe 540 1500 540 1000 300; sleep 1
  # même geste quand la mémoire des pages traitées a été vidée (long chapitre) : la proposition doit venir quand même, et « Ajouter » ouvre l'éditeur après avoir préparé la page
  appcmd evict; appcmd probe; appstate; rex=$(stv ex); rey=$(stv ey)
  adb shell input swipe $rex $rey $rex $rey 1400; sleep 1; uidump rp4; shot ui 68
  chk "appui long réel : la proposition d'ajout vient aussi pour une page dont la mémoire a été vidée" $(has rp4 'Ajouter une traduction')
  tapt rp4 "Ajouter une traduction" 1
  chk "appui long réel : « Ajouter une traduction » ouvre l'éditeur même pour une page oubliée (préparée à la demande)" $(okst waitst edOpen True 45)
  adb shell input keyevent KEYCODE_BACK; sleep 2
else
  chk "appui long réel : 1,4 s sur une image sans traduction propose d'en ajouter une" 0
  chk "appui long réel : la proposition d'ajout vient aussi pour une page dont la mémoire a été vidée" 0
  chk "appui long réel : « Ajouter une traduction » ouvre l'éditeur même pour une page oubliée (préparée à la demande)" 0
fi
adb shell input swipe 540 1000 540 1700 300; sleep 2; uidump nav
# réglages rapides : un appui long (durée du système + 0,3 s) sur le bouton rond ouvre le panneau sans basculer la traduction (un choix de langue y est enregistré ; le retour referme le panneau) ; 0,45 s est un simple appui : il bascule, le panneau reste fermé
orb_on=$(has nav 'Traduction activ')
{ holdt nav "Traduction activ" 1 450 || holdt nav "Traduire" 1 450; }; sleep 2; uidump qs0
chk "réglages rapides : 0,45 s d'appui sur le bouton rond n'ouvre pas le panneau (il en faut un peu plus que l'appui long du système)" $(hasnot qs0 'glages rapides')
if [ "$(has qs0 'glages rapides')" = 1 ]; then adb shell input keyevent KEYCODE_BACK; sleep 1.5; uidump nav
else { tapt qs0 "Traduction activ" 1 || tapt qs0 "Traduire" 1; }; sleep 2; uidump nav; fi
orb_on=$(has nav 'Traduction activ')
{ holdt nav "Traduction activ" 1 1500 || holdt nav "Traduire" 1 1500; }; sleep 1.5; uidump qs; shot ui 12
chk "réglages rapides : un appui long sur le bouton rond ouvre le panneau" $(has qs 'glages rapides')
chk "réglages rapides : langue, taille du texte, onomatopées et retraduction y sont" $([ "$(has qs 'Langue du texte')" = 1 ] && [ "$(has qs 'Traduire vers')" = 1 ] && [ "$(has qs 'Taille du texte')" = 1 ] && [ "$(has qs 'onomatop')" = 1 ] && [ "$(has qs 'Retraduire la page')" = 1 ] && echo 1 || echo 0)
chk "réglages rapides : la gomme à traductions y est proposée" $(has qs 'Gomme')
if [ "$(has qs 'glages rapides')" = 1 ]; then
  tapt qs "=Coréen" 1; sleep 1
  adb shell input keyevent KEYCODE_BACK; sleep 1.5; uidump qs2
  # le bouton rond est caché sous le panneau tant qu'il est ouvert : son état se compare une fois le panneau refermé
  chk "réglages rapides : l'appui long ne bascule pas la traduction (même état du bouton avant et après)" $([ "$(has qs2 'Traduction activ')" = "$orb_on" ] && echo 1 || echo 0)
  chk "réglages rapides : le retour referme le panneau, la page reste affichée" $([ "$(hasnot qs2 'glages rapides')" = 1 ] && [ "$(has qs2 'Biblioth')" = 1 ] && echo 1 || echo 0)
else
  chk "réglages rapides : l'appui long ne bascule pas la traduction (même état du bouton avant et après)" 0
  chk "réglages rapides : le retour referme le panneau, la page reste affichée" 0
fi
# mascotte : on la saisit et on la promène du doigt (elle suit, s'éloigne de son nid), sans que ce geste compte jamais comme un appui ni bascule la traduction ;
# lâchée, elle revient d'elle-même dans son nid. Puis un lancer rapide, seulement relevé : « input swipe » attend que l'appli ait traité chaque mouvement,
# et l'émulateur (dessin sans carte graphique) les livre en un ou deux lots espacés, si bien que la vitesse au lâcher y est souvent lue comme nulle ; sur un
# vrai écran, les mouvements sont datés par l'écran lui-même (la physique du lancer est vérifiée par ailleurs, en simulation)
sleep 1; uidump mz0; mz_on=$(has mz0 'Traduction activ')
mz_xy=$(python3 ci/ui_tap.py "$OUT/reports/ui_mz0.xml" "Traduction activ" 1 || python3 ci/ui_tap.py "$OUT/reports/ui_mz0.xml" "Traduire" 1)
if [ -n "$mz_xy" ]; then
  set -- $mz_xy; mzx=$1; mzy=$2
  for k in $(seq 1 30); do appstate; mzp=$(stv prog); [ -n "$mzp" ] && [ "${mzp%/*}" = "${mzp#*/}" ] && [ "$(stv mainLag)" -lt 100 ] 2>/dev/null && break; sleep 1; done
  appstate; mz_drg0=$(stv mzDrags); mz_tap0=$(stv mzTaps)      # relevé de départ (remet aussi à zéro la plus grande distance au nid)
  dismiss_anr; adb shell input swipe $mzx $mzy $((mzx - 450)) $((mzy - 900)) 900; shot ui 80
  sleep 5; uidump mz1; shot ui 82
  appstate
  say "mascotte (glissement lent) : glissements $(stv mzDrags), appuis $(stv mzTaps), plus loin du nid $(stv mzAway) px"
  chk "mascotte : saisie et glissée du doigt, elle le suit loin de son nid (plus de 300 px)" $([ "$(stv mzDrags)" -gt "${mz_drg0:-0}" ] 2>/dev/null && [ "$(stv mzAway)" -gt 300 ] 2>/dev/null && echo 1 || echo 0)
  chk "mascotte : un glissement ne compte jamais comme un appui" $([ "$(stv mzTaps)" = "$mz_tap0" ] && echo 1 || echo 0)
  chk "mascotte : un glissement ne bascule pas la traduction" $([ "$(has mz1 'Traduction activ')" = "$mz_on" ] && echo 1 || echo 0)
  mz_back=$(python3 ci/ui_tap.py "$OUT/reports/ui_mz1.xml" "Traduction activ" 1 || python3 ci/ui_tap.py "$OUT/reports/ui_mz1.xml" "Traduire" 1)
  set -- $mz_back
  chk "mascotte : lâchée, elle revient d'elle-même dans son nid" $([ -n "$mz_back" ] && [ $(( ($1 - mzx) * ($1 - mzx) + ($2 - mzy) * ($2 - mzy) )) -lt 64 ] && echo 1 || echo 0)
  # lancer rapide (relevé seulement)
  dismiss_anr; adb shell input swipe $mzx $mzy $((mzx - 450)) $((mzy - 900)) 110; shot ui 81; sleep 5
  appstate
  say "mascotte (lancer rapide, relevé) : lancers $(stv mzThrows), vitesse au lâcher $(stv mzSpeed) px/s ($(stv mzSamples) points, dernier écart $(stv mzGap) ms), plus loin du nid $(stv mzAway) px, appuis $(stv mzTaps)"
  chk "mascotte : un lancer rapide ne compte pas non plus comme un appui" $([ "$(stv mzTaps)" = "$mz_tap0" ] && echo 1 || echo 0)
else
  chk "mascotte : saisie et glissée du doigt, elle le suit loin de son nid (plus de 300 px)" 0
  chk "mascotte : un glissement ne compte jamais comme un appui" 0
  chk "mascotte : un glissement ne bascule pas la traduction" 0
  chk "mascotte : lâchée, elle revient d'elle-même dans son nid" 0
  chk "mascotte : un lancer rapide ne compte pas non plus comme un appui" 0
fi
appcmd "synfr off"      # synopsis laissés dans la langue du site : les vérifications qui suivent comparent son texte (la traduction française a ses propres vérifications plus bas)
tapt nav "=Bibliothèque" 1; sleep 2; uidump lib; shot ui 2
chk "bibliothèque : l'œuvre est listée, sans carte « Continuer la lecture » (la reprise est sur l'accueil)" $([ "$(has lib 'Test Series')" = 1 ] && [ "$(hasnot lib 'Continuer la lecture')" = 1 ] && echo 1 || echo 0)
# illustrations : la page de l'œuvre du faux site (/comics/test-series-1a2b3c) annonce son image (og:image) ; l'application la lit dans un navigateur caché, la télécharge et l'affiche (quelques secondes, en tâche de fond)
for k in $(seq 1 20); do uidump libc; [ "$(has libc 'Illustration de Test Series')" = 1 ] && break; sleep 3; done
shot ui 69; appstate
say "illustrations : $(stv coverOk) trouvée(s), $(stv coverFail) sans résultat (« $(stv coverWhy) »)"
chk "bibliothèque : l'œuvre affiche l'illustration annoncée par la page de l'œuvre du site" $(has libc 'Illustration de Test Series')
uidump lib
tapt lib "=Test Series" 1; sleep 2; uidump series; shot ui 3
chk "fiche d'une œuvre : l'illustration est aussi en tête de la fiche" $(has series 'Illustration de Test Series')
chk "fiche d'une œuvre : liste des chapitres" $(has series 'Chapitres')
# synopsis : lu sous le titre « Synopsis » de la page de l'œuvre ; la balise de partage de cette page est une phrase du site (« Read … online for free »), elle ne doit pas être prise pour le résumé
for k in $(seq 1 8); do [ "$(has series 'An ordinary office clerk')" = 1 ] && break; sleep 2; uidump series; done
chk "synopsis : la fiche d'une œuvre affiche le résumé de la page de l'œuvre, pas la phrase générique du site" $([ "$(has series 'An ordinary office clerk')" = 1 ] && [ "$(hasnot series 'online for free')" = 1 ] && echo 1 || echo 0)
# la lecture proposée dépend de l'avancement relevé à 1,5 s (page courte = chapitre « Lu ») : « Continuer / Reprendre » ou, si le chapitre est marqué lu, « Lire le chapitre suivant / Relire »
chk "fiche d'une œuvre : page de l'œuvre et lecture proposées" $([ "$(has series 'Page de l')" = 1 ] && [ "$(has series 'Continuer')$(has series 'Reprendre')$(has series 'Lire le chapitre')$(has series 'Relire')" != "0000" ] && echo 1 || echo 0)
adb shell input keyevent KEYCODE_BACK; sleep 1.5; uidump lib2
chk "retour de la fiche vers la bibliothèque" $(has lib2 'Historique')
# étape 10 : bibliothèque — recherche, pastilles de statut, tris, statut « Terminée », titres simples. Trois œuvres de démonstration s'ajoutent à « Test Series ».
hasx() { if python3 ci/ui_tap.py "$OUT/reports/ui_$1.xml" "$2" >/dev/null 2>&1; then echo 1; else echo 0; fi; }      # un nœud dont le texte est exactement celui donné (« =texte »)
order() { if python3 ci/ui_order.py "$OUT/reports/ui_$1.xml" "${@:2}" >> $OUT/run.log 2>&1; then echo 1; else echo 0; fi; }   # textes rangés du haut vers le bas dans l'ordre donné
# choix dans le menu de tri : un appui sur l'entrée si le menu est dans l'export, sinon le réglage est posé par commande (puis un appui hors du menu le ferme) — seule la vérification du menu échoue alors
pick_sort() { if [ "$(hasx $1 "=$2")" = 1 ]; then tapt $1 "=$2" 1; else appcmd "libsort $3"; tap 540 300; fi; sleep 1.5; }
appcmd libseed
chk "bibliothèque : trois œuvres de démonstration s'ajoutent (4 œuvres avec Test Series)" $(okst waitst libSeries 4 25)
sleep 1.5; uidump lb0; shot ui 42
chk "bibliothèque : champ de recherche, pastilles de statut, tri et historique" $([ "$(has lb0 'widget.EditText')" = 1 ] && [ "$(hasx lb0 '=Toutes (4)')" = 1 ] && [ "$(hasx lb0 '=En cours (4)')" = 1 ] && [ "$(hasx lb0 '=Terminées (0)')" = 1 ] && [ "$(hasx lb0 '=Trier')" = 1 ] && [ "$(hasx lb0 '=Historique')" = 1 ] && echo 1 || echo 0)
chk "bibliothèque : par défaut, l'œuvre lue le plus récemment est en tête" $(order lb0 "Zulu Quest" "Mid Tale" "Alpha Saga")
chk "bibliothèque : une œuvre dont le site ne répond pas garde sa pastille (aucune illustration inventée)" $([ "$(hasnot lb0 'Illustration de Zulu Quest')" = 1 ] && [ "$(hasnot lb0 'Illustration de Mid Tale')" = 1 ] && echo 1 || echo 0)
tapt lb0 "=Trier" 1; sleep 1.5; uidump lb1; shot ui 43
chk "bibliothèque : le menu de tri propose trois façons de ranger" $([ "$(hasx lb1 '=Titre (A → Z)')" = 1 ] && [ "$(hasx lb1 '=Chapitres lus')" = 1 ] && [ "$(hasx lb1 '=Lues récemment')" = 1 ] && echo 1 || echo 0)
pick_sort lb1 "Titre (A → Z)" title; uidump lb2
chk "bibliothèque : tri par titre (A → Z)" $(order lb2 "Alpha Saga" "Mid Tale" "Zulu Quest")
chk "bibliothèque : le tri choisi est retenu dans les réglages" $(okst waitst libSort title 10)
tapt lb2 "=Trier" 1; sleep 1.5; uidump lb3
pick_sort lb3 "Chapitres lus" read; uidump lb4
chk "bibliothèque : tri par chapitres lus" $(order lb4 "Alpha Saga" "Zulu Quest" "Mid Tale")
tapt lb4 "=Trier" 1; sleep 1.5; uidump lb5
pick_sort lb5 "Lues récemment" recent; uidump lb6
chk "bibliothèque : retour au tri par date de lecture" $(order lb6 "Zulu Quest" "Mid Tale" "Alpha Saga")
# statut : « Terminée » depuis la fiche d'une œuvre
tapt lb6 "=Alpha Saga" 1; sleep 2; uidump lb7; shot ui 44
chk "fiche d'une œuvre : choix du statut En cours / Terminée" $([ "$(hasx lb7 '=En cours')" = 1 ] && [ "$(hasx lb7 '=Terminée')" = 1 ] && echo 1 || echo 0)
tapt lb7 "=Terminée" 1; sleep 1.5; uidump lb8
chk "fiche d'une œuvre : « Terminée » est retenu et expliqué" $([ "$(okst waitst libFinished 1 15)" = 1 ] && [ "$(has lb8 'Elle repasse en cours')" = 1 ] && echo 1 || echo 0)
# étape 11 : glossaire de l'œuvre depuis la fiche (cette œuvre n'est pas celle de la page ouverte dans le lecteur)
appstate; gt0=$(stv terms)
tapt lb8 "Glossaire de cette" 1; sleep 2; uidump gl1; shot ui 48
chk "glossaire de l'œuvre : la page s'ouvre sur l'œuvre de la bibliothèque, pas sur celle de la page lue" $([ "$(has gl1 'Cette [^ ]*uvre : Alpha Saga')" = 1 ] && [ "$(has gl1 'Ajouter [^ ]* cette [^ ]*uvre')" = 1 ] && echo 1 || echo 0)
tapt gl1 "@EditText" 1; sleep 1; adb shell input text zzsrc; sleep 1; uidump gl1b
tapt gl1b "@EditText" 2; sleep 1; adb shell input text zztgt; sleep 1; uidump gl2
# le clavier ouvert peut masquer le bouton « Ajouter » : on le referme d'abord (un seul retour : tant que le clavier est affiché, il ne quitte pas la page)
if [ "$(hasx gl2 '=Ajouter à cette œuvre')" = 0 ]; then adb shell input keyevent KEYCODE_BACK; sleep 1.5; uidump gl2; fi
tapt gl2 "=Ajouter à cette œuvre" 1; sleep 2
chk "glossaire de l'œuvre : un terme ajouté ici est enregistré (une page de cette œuvre n'est pas ouverte : pas d'aperçu)" $(okst waitst terms $((gt0 + 1)) 15)
uidump gl3
# le clavier reste ouvert après l'ajout et masque la liste des termes (sous le formulaire) : un retour le referme (sans quitter la page tant qu'il est affiché)
if [ "$(has gl3 'text="Retirer"')" = 0 ]; then adb shell input keyevent KEYCODE_BACK; sleep 1.5; uidump gl3; fi
shot ui 49
chk "glossaire de l'œuvre : le terme est listé comme propre à l'œuvre" $([ "$(has gl3 'zzsrc')" = 1 ] && [ "$(has gl3 'Cette [^ ]*uvre')" = 1 ] && echo 1 || echo 0)
tapt gl3 "=Retirer" 1; sleep 1.5
chk "glossaire de l'œuvre : le terme se retire" $(okst waitst terms $gt0 15)
for k in 1 2 3; do adb shell input keyevent KEYCODE_BACK; sleep 1.5; uidump glb; if [ "$(has glb 'Glossaire de cette')" = 1 ]; then break; fi; done
chk "glossaire de l'œuvre : le retour ramène à la fiche de l'œuvre" $(has glb 'Glossaire de cette')
# fiche de l'œuvre : la part déjà traduite de chaque chapitre (chapitre 5 en entier, chapitre 4 aux trois cinquièmes, les autres sans note : rien d'affiché)
# la longueur du défilement d'un glissement injecté varie d'une exécution à l'autre : si la ligne du chapitre 4 est coupée par le bas de l'écran, un petit
# glissement de plus ; les notes vues sur l'une ou l'autre vue comptent
adb shell input swipe 540 1800 540 900 300; sleep 1.2; uidump trp; shot ui 45b
cp "$OUT/reports/ui_trp.xml" "$OUT/reports/ui_trp2.xml"
if [ "$(has trp 'Traduit à 60 %')" = 0 ]; then adb shell input swipe 540 1700 540 1400 400; sleep 1.2; uidump trp2; fi
chk "fiche d'une œuvre : la part traduite de chaque chapitre (100 %, 60 %), rien pour un chapitre sans suivi" $([ "$(has trp 'Traduit à 100 %')$(has trp2 'Traduit à 100 %')" != 00 ] && [ "$(has trp 'Traduit à 60 %')$(has trp2 'Traduit à 60 %')" != 00 ] && [ "$(hasnot trp 'Traduit à 0 %')$(hasnot trp2 'Traduit à 0 %')" = 11 ] && echo 1 || echo 0)
adb shell input keyevent KEYCODE_BACK; sleep 1.5; uidump lb9; shot ui 45
chk "bibliothèque : l'œuvre terminée porte sa pastille, les pastilles se recomptent" $([ "$(hasx lb9 '=Terminée')" = 1 ] && [ "$(hasx lb9 '=Terminées (1)')" = 1 ] && [ "$(hasx lb9 '=En cours (3)')" = 1 ] && echo 1 || echo 0)
tapt lb9 "=Terminées (1)" 1; sleep 1.5; uidump lb10
chk "bibliothèque : le filtre « Terminées » ne montre que les œuvres terminées" $([ "$(has lb10 'Alpha Saga')" = 1 ] && [ "$(hasnot lb10 'Zulu Quest')" = 1 ] && [ "$(hasnot lb10 'Mid Tale')" = 1 ] && echo 1 || echo 0)
tapt lb10 "=En cours (3)" 1; sleep 1.5; uidump lb11
chk "bibliothèque : le filtre « En cours » écarte les œuvres terminées" $([ "$(has lb11 'Zulu Quest')" = 1 ] && [ "$(hasnot lb11 'Alpha Saga')" = 1 ] && echo 1 || echo 0)
tapt lb11 "=Toutes (4)" 1; sleep 1.5; uidump lb12
# titres simples dans l'historique : l'œuvre et le chapitre, ni l'adresse ni le titre brut de la page
tapt lb12 "=Historique" 1; sleep 2; uidump lb13; shot ui 46
chk "historique : titres simples (œuvre et chapitre), ni adresse ni titre brut" $([ "$(has lb13 'Mid Tale')" = 1 ] && [ "$(has lb13 'Alpha Saga')" = 1 ] && [ "$(hasnot lb13 'Super Scans')" = 1 ] && [ "$(hasnot lb13 'comics/')" = 1 ] && echo 1 || echo 0)
adb shell input keyevent KEYCODE_BACK; sleep 1.5; uidump lb14
# recherche : on tape dans le champ (le clavier reste ouvert : c'est le dernier geste de ce bloc)
tapt lb14 "@EditText" 1; sleep 1; adb shell input text zulu; sleep 2; uidump lb15; shot ui 47
chk "bibliothèque : la recherche ne garde que l'œuvre cherchée" $([ "$(has lb15 'Zulu Quest')" = 1 ] && [ "$(hasnot lb15 'Alpha Saga')" = 1 ] && [ "$(hasnot lb15 'Mid Tale')" = 1 ] && echo 1 || echo 0)
tapt lb15 "Effacer la recherche" 1; sleep 1.5; adb shell input text zzzz; sleep 2; uidump lb16
chk "bibliothèque : une recherche sans résultat le dit" $(has lb16 'Aucune [^ ]*uvre ne correspond')
tapt lb16 "Effacer la recherche" 1; sleep 1.5
adb shell input keyevent KEYCODE_BACK; sleep 1.5; uidump lib2
tapt lib2 "=Réglages" 1; sleep 2; uidump set; shot ui 4
# l'accueil des réglages est plus long qu'un écran : on le fait défiler pour voir les derniers groupes, puis on remonte et on relit l'écran du haut
# (deux glissés : la distance d'un seul varie d'un passage à l'autre — 805 px au build 238 contre 1040 px au build 236 — et la carte « Données » restait parfois sous la barre du bas ; le second s'arrête au bas de la liste)
adb shell input swipe 540 1900 540 500 400; sleep 1; adb shell input swipe 540 1900 540 500 400; sleep 1.5; uidump setb; shot ui 41
adb shell input swipe 540 500 540 1900 400; sleep 1; adb shell input swipe 540 500 540 1900 400; sleep 1; uidump set
hs() { if [ "$(has set "$1")" = 1 ] || [ "$(has setb "$1")" = 1 ]; then echo 1; else echo 0; fi; }
chk "réglages : la page « Textes et images ignorés » est proposée à l'accueil" $(hs 'Textes et images ignor')
chk "réglages : une carte par thème" $([ "$(hs 'Reconnaissance du texte')" = 1 ] && [ "$(hs 'Navigation')" = 1 ] && [ "$(hs 'Donn')" = 1 ] && [ "$(hs 'Glossaire')" = 1 ] && [ "$(hs 'Mod.*les de traduction')" = 1 ] && [ "$(hs 'Avanc')" = 1 ] && echo 1 || echo 0)
chk "réglages rapides : la langue choisie dans le panneau est enregistrée (résumé de Réglages)" $(has set 'Cor[^"]*Fran[^"]*ML Kit')
chk "réglages : champ de recherche, carte de mise à jour et numéro de version sur l'accueil" $([ "$(has set 'widget.EditText')" = 1 ] && [ "$(has set 'Mise .*jour de')" = 1 ] && [ "$(has set 'build [0-9]')" = 1 ] && echo 1 || echo 0)
tapt set "=Traduction" 1 top; sleep 2; uidump settr
chk "réglages : la carte Traduction ouvre ses options (langues)" $(has settr 'Langue du texte')
tapt settr "=Anglais" 1 top; sleep 1
adb shell input keyevent KEYCODE_BACK; sleep 1.5; uidump set2
chk "réglages : choisir une langue dans la carte Traduction l'enregistre (résumé de Réglages)" $(has set2 'Anglais[^"]*Fran[^"]*ML Kit')
tapt set2 "=Lecture" 1 top; sleep 2; uidump setrd; shot ui 6
chk "réglages : la carte Lecture ouvre ses options (bouton, barres)" $([ "$(has setrd 'Masquer les barres')" = 1 ] && echo 1 || echo 0)
adb shell input keyevent KEYCODE_BACK; sleep 1.5; uidump set3
tapt set3 "=Apparence" 1 top; sleep 2; uidump setap; shot ui 7
chk "réglages : la carte Apparence propose mascotte, accent et fond" $([ "$(has setap 'Mascotte')" = 1 ] && [ "$(has setap 'Couleur d')" = 1 ] && echo 1 || echo 0)
tapt setap "=Gelée" 1; sleep 1.5; uidump setap2; shot ui 8
chk "réglages : choisir une autre mascotte met à jour sa présentation" $(has setap2 'Gelée : translucide')
# recherche dans les réglages : un résultat ouvre la page Avancé ; un second mène à un groupe du bas de la page, vers lequel elle doit défiler
adb shell input keyevent KEYCODE_BACK; sleep 1.5; uidump set4
tapt set4 "@EditText" 1; sleep 1; adb shell input text gpu; sleep 2; uidump srch; shot ui 9
chk "réglages : la recherche « gpu » propose l'accélération GPU, rangée dans Avancé" $([ "$(has srch 'GPU')" = 1 ] && [ "$(has srch 'Avanc')" = 1 ] && echo 1 || echo 0)
tapt srch "=Accélération GPU (expérimental)" 1; sleep 3; uidump adv; shot ui 10
chk "réglages : un résultat de recherche ouvre la page Avancé" $([ "$(has adv 'Tester CPU')" = 1 ] && echo 1 || echo 0)
adb shell input keyevent KEYCODE_BACK; sleep 1.5; uidump set5
tapt set5 "Effacer la recherche" 1; sleep 1; uidump set6
tapt set6 "@EditText" 1; sleep 1; adb shell input text filtres; sleep 2; uidump srch2
tapt srch2 "=Listes de filtres" 1; sleep 3; uidump adv2; shot ui 11
chk "réglages : la recherche fait défiler la page jusqu'au groupe trouvé (bas de la page Avancé)" $([ "$(has adv2 'Voir le journal')" = 1 ] && echo 1 || echo 0)
# page « Textes et images ignorés » : atteinte par la recherche, elle liste la règle posée en lisant (texte, toutes les œuvres) et permet de la retirer
adb shell input keyevent KEYCODE_BACK; sleep 1.5; uidump set7
tapt set7 "Effacer la recherche" 1; sleep 1; uidump set8
tapt set8 "@EditText" 1; sleep 1; adb shell input text ignor; sleep 2; uidump srch3
tapt srch3 "=Textes et images ignorés" 1; sleep 2.5; uidump ign1; shot ui 22
chk "ignorés : la recherche « ignor » ouvre la page « Textes et images ignorés »" $([ "$(has ign1 'Aucune image ignor')" = 1 ] && echo 1 || echo 0)
chk "ignorés : la règle posée en lisant (toutes les œuvres) y est listée avec « Retirer »" $([ "$(has ign1 'Toutes les [^ ]*uvres')" = 1 ] && [ "$(has ign1 'Retirer')" = 1 ] && echo 1 || echo 0)
tapt ign1 "Retirer" 1; sleep 1.5; uidump ign2; shot ui 23
chk "ignorés : « Retirer » supprime la règle de la liste et de l'application" $([ "$(has ign2 'Aucun texte ignor')" = 1 ] && [ "$(okst waitst ign 0 8)" = 1 ] && echo 1 || echo 0)
# centre de corrections : une correction faite comme dans l'éditeur (traduction écrite, rangée sous la page ouverte), un terme du glossaire et une traduction retenue sans correction sont listés ;
# chacun se défait depuis la page. La recherche des réglages y mène. Les textes sont choisis sans accent : la lecture de l'écran (uiautomator) les code parfois en entités.
appcmd "savetr Texte du centre"; appcmd "termadd zzterme|yyterme|direct"; appcmd "fixadd TEXTE ORPHELIN|Traduction orpheline"
waittr "texte du centre" 25 >/dev/null; appstate
cc_corr=$(stv corr); cc_fix=$(stv fixes); cc_terms=$(stv terms)
chk "centre de corrections : départ (une correction rangée sous la page ouverte, un terme, deux traductions retenues)" $([ "$cc_corr" -ge 1 ] && [ "$(stv corrOrig)" -ge 1 ] && [ "$cc_fix" -ge 2 ] && [ "$cc_terms" -ge 1 ] && echo 1 || echo 0)
adb shell input keyevent KEYCODE_BACK; sleep 1.5; uidump cc0
tapt cc0 "Effacer la recherche" 1; sleep 1; uidump cc0b
tapt cc0b "@EditText" 1; sleep 1; adb shell input text corrections; sleep 2; uidump cc0c
tapt cc0c "=Centre de corrections" 1; sleep 2.5; uidump cc1; shot ui 33
hc() { if [ "$(has cc1 "$1")" = 1 ] || [ "$(has cc2 "$1")" = 1 ]; then echo 1; else echo 0; fi; }
chk "centre de corrections : la recherche « corrections » ouvre la page" $([ "$(has cc1 'Aucune image ignor')" = 1 ] && [ "$(has cc1 'Termes du glossaire')" = 1 ] && echo 1 || echo 0)
chk "centre de corrections : le terme du glossaire y est listé avec « Retirer »" $([ "$(has cc1 'zzterme')" = 1 ] && [ "$(has cc1 'yyterme')" = 1 ] && [ "$(has cc1 'text="Retirer"')" = 1 ] && echo 1 || echo 0)
tapt cc1 "=Retirer" 1; sleep 1.5; appstate
chk "centre de corrections : « Retirer » supprime le terme du glossaire" $([ "$(stv terms)" = "$((cc_terms - 1))" ] && echo 1 || echo 0)
adb shell input swipe 540 1900 540 500 400; sleep 1; uidump cc2; shot ui 34
chk "centre de corrections : les trois groupes sont là (ignorés, glossaire, corrections par chapitre)" $([ "$(hc 'Textes et images ignor')" = 1 ] && [ "$(hc 'Termes du glossaire')" = 1 ] && [ "$(hc 'Corrections par chapitre')" = 1 ] && echo 1 || echo 0)
chk "centre de corrections : la correction est rangée sous son chapitre (œuvre et numéro), avec ce qui a été fait" $([ "$(hc 'Test Series')" = 1 ] && [ "$(hc 'Chapitre 1')" = 1 ] && [ "$(hc 'Traduction [^ ]*crite')" = 1 ] && [ "$(hc 'Texte du centre')" = 1 ] && echo 1 || echo 0)
chk "centre de corrections : la traduction retenue sans correction est listée à part" $([ "$(hc 'Traductions retenues')" = 1 ] && [ "$(hc 'TEXTE ORPHELIN')" = 1 ] && echo 1 || echo 0)
tapt cc2 "=Défaire" 1; sleep 1.5; appstate
chk "centre de corrections : « Défaire » retire la correction et la traduction retenue qui lui est liée (pas l'autre)" $([ "$(stv corr)" = "$((cc_corr - 1))" ] && [ "$(stv fixes)" = "$((cc_fix - 1))" ] && echo 1 || echo 0)
cc_gone=0; for i in $(seq 1 25); do appstate; [ "$(trhas 'texte du centre')" = 0 ] && cc_gone=1 && break; done
chk "centre de corrections : la page retrouve sa traduction automatique après « Défaire »" $cc_gone
uidump cc3; shot ui 35
chk "centre de corrections : la liste des corrections se vide" $([ "$(has cc3 'Aucune correction')" = 1 ] && echo 1 || echo 0)
tapt cc3 "=Retirer" 1; sleep 1.5; appstate
chk "centre de corrections : « Retirer » oublie la traduction retenue sans correction" $([ "$(stv fixes)" = 0 ] && echo 1 || echo 0)
# étape 12 : accueil — dernière lecture avec « Reprendre », œuvres en cours avec leur avancement, tuiles des sites ; rien de la bibliothèque (ni recherche, ni tri, ni statuts).
# Dernier bloc d'interface : la commande « home » vide la page ouverte, les blocs qui s'appuient sur les pages en mémoire sont donc faits avant.
uidump hm0; tapt hm0 "=Lecture" 1; sleep 1.5; appcmd home; sleep 1.5; uidump hm1; shot ui 50
chk "accueil : l'écran d'accueil remplace la page (aucune page ouverte)" $(okst waitst home True 8)
chk "accueil : « Dernière lecture » propose de reprendre l'œuvre lue en dernier" $([ "$(has hm1 'Derni[^ ]*re lecture')" = 1 ] && [ "$(hasx hm1 '=Test Series')" = 1 ] && { [ "$(hasx hm1 '=Reprendre')" = 1 ] || [ "$(hasx hm1 '=Chapitre suivant')" = 1 ]; } && echo 1 || echo 0)
chk "accueil : les langues de la traduction sont rappelées" $(has hm1 'Anglais')
chk "accueil : les autres œuvres en cours, avec leur avancement, sans l'œuvre terminée" $([ "$(hasx hm1 '=EN COURS')" = 1 ] && [ "$(hasx hm1 '=Zulu Quest')" = 1 ] && [ "$(hasx hm1 '=Mid Tale')" = 1 ] && [ "$(has hm1 'Chapitre 3')" = 1 ] && [ "$(hasnot hm1 'Alpha Saga')" = 1 ] && echo 1 || echo 0)
chk "accueil : ce n'est pas la bibliothèque (ni recherche, ni tri, ni pastilles de statut)" $([ "$(hasnot hm1 'widget.EditText')" = 1 ] && [ "$(hasnot hm1 'Rechercher une')" = 1 ] && [ "$(hasx hm1 '=Trier')" = 0 ] && [ "$(hasnot hm1 'Termin[^ ]*es (')" = 1 ] && echo 1 || echo 0)
adb shell input swipe 540 1700 540 600 400; sleep 1; uidump hm2; shot ui 51
chk "accueil : tuiles des sites lus (nom, nombre d'œuvres) et tuile pour en ajouter" $([ "$(hasx hm2 '=VOS SITES')" = 1 ] && [ "$(hasx hm2 '=Seed')" = 1 ] && [ "$(has hm2 '3 [^ ]*uvres')" = 1 ] && [ "$(has hm2 '10[.]0[.]2[.]2')" = 1 ] && [ "$(hasx hm2 '=Ajouter')" = 1 ] && echo 1 || echo 0)
# « Ajouter » : la barre d'adresse s'ouvre en saisie ; le site saisi est épinglé à l'accueil (il n'a pas besoin d'exister : seule l'adresse compte)
tapt hm2 "=Ajouter" 1; sleep 1.5; uidump hm3; shot ui 52
chk "accueil : « Ajouter » ouvre la saisie d'une adresse" $([ "$(has hm3 'widget.EditText')" = 1 ] && [ "$(hasx hm3 '=Adresse ou recherche')" = 0 ] && echo 1 || echo 0)
adb shell input text pin.test; sleep 1; adb shell input keyevent KEYCODE_ENTER; sleep 3
chk "accueil : le site saisi depuis « Ajouter » est épinglé" $(okst waitst homePinned 1 10)
appcmd home; sleep 1.5; adb shell input swipe 540 1700 540 600 400; sleep 1; uidump hm4; shot ui 53
chk "accueil : la tuile du site épinglé est affichée (épinglée, sans œuvre lue)" $([ "$(hasx hm4 '=Pin')" = 1 ] && [ "$(has hm4 'pingl')" = 1 ] && echo 1 || echo 0)
holdt hm4 "=Pin" 1; sleep 1.5; uidump hm5; shot ui 54
chk "accueil : un appui long sur une tuile propose de la retirer de l'accueil" $(hasx hm5 "=Retirer de l'accueil")
tapt hm5 "=Retirer de l'accueil" 1; sleep 1.5; uidump hm6
chk "accueil : « Retirer de l'accueil » enlève la tuile et son épingle" $([ "$(okst waitst homeHidden 1 10)" = 1 ] && [ "$(stv homePinned)" = 0 ] && [ "$(hasx hm6 '=Pin')" = 0 ] && echo 1 || echo 0)
chk "accueil : « Rétablir les sites retirés » est proposé" $(has hm6 'tablir les sites retir')
tapt hm6 "tablir les sites retir" 1; sleep 1.5
chk "accueil : « Rétablir les sites retirés » remet la liste" $(okst waitst homeHidden 0 10)
adb shell input swipe 540 600 540 1900 400; sleep 1; uidump hm7
if [ "$(hasx hm7 '=Reprendre')" = 1 ]; then tapt hm7 "=Reprendre" 1; else tapt hm7 "=Chapitre suivant" 1; fi; sleep 5; uidump hm8; shot ui 55
chk "accueil : « Reprendre » ouvre la page et l'accueil se retire" $([ "$(okst waitst home False 15)" = 1 ] && [ "$(hasnot hm8 'Derni[^ ]*re lecture')" = 1 ] && echo 1 || echo 0)
# --- mouvement de l'interface : la même visite (onglets, fiche d'une œuvre, réglages, défilements) faite deux fois, animations du système coupées (échelle 0, comme
# dans le reste des tests) puis rétablies (échelle 1) ; Android compte les images dessinées et leur durée (gfxinfo). La seconde visite est filmée (tour-anim.mp4).
say "=== mouvement de l'interface"
tour() { # $1 étiquette
  local t=$1
  uidump tr1_$t; tapt tr1_$t "=Bibliothèque" 1; sleep 1.5
  uidump tr2_$t; tapt tr2_$t "=Test Series" 1; sleep 1.8
  adb shell input swipe 540 1600 540 900 300; sleep 0.8
  adb shell input keyevent KEYCODE_BACK; sleep 1.5
  adb shell input swipe 540 1500 540 900 300; sleep 0.6; adb shell input swipe 540 900 540 1500 300; sleep 0.8
  uidump tr3_$t; tapt tr3_$t "=Trier" 1; sleep 1.2; adb shell input keyevent KEYCODE_BACK; sleep 1
  uidump tr4_$t; tapt tr4_$t "=Réglages" 1; sleep 1.5
  uidump tr5_$t; tapt tr5_$t "=Apparence" 1 top; sleep 1.5
  adb shell input swipe 540 1600 540 900 300; sleep 0.8
  adb shell input keyevent KEYCODE_BACK; sleep 1.5
  uidump tr6_$t; tapt tr6_$t "=Traduction" 1 top; sleep 1.5
  adb shell input keyevent KEYCODE_BACK; sleep 1.5
  uidump tr7_$t; tapt tr7_$t "=Bibliothèque" 1; sleep 1.5
  uidump tr8_$t; tapt tr8_$t "=Lecture" 1; sleep 2
}
for scale in 0 1; do
  adb shell settings put global animator_duration_scale $scale; sleep 1.5
  adb shell dumpsys gfxinfo $PKG reset >/dev/null 2>&1
  REC=""
  if [ $scale = 1 ]; then adb shell screenrecord --time-limit 60 --bit-rate 1500000 --size 540x1200 /sdcard/tour.mp4 >/dev/null 2>&1 & REC=$!; sleep 1; fi
  t0=$(date +%s); tour s$scale; t1=$(date +%s)
  adb shell dumpsys gfxinfo $PKG > $OUT/reports/gfx_s$scale.txt 2>/dev/null
  if [ -n "$REC" ]; then adb shell pkill -INT screenrecord >/dev/null 2>&1; sleep 2; wait $REC 2>/dev/null; adb pull /sdcard/tour.mp4 $OUT/shots/tour-anim.mp4 >/dev/null 2>&1; adb shell rm -f /sdcard/tour.mp4; fi
  appstate; say "réactivité (échelle $scale) : appui → premier dessin de la bibliothèque $(stv libraryMs) ms, d'une fiche $(stv seriesMs) ms"
  say "mouvement (échelle $scale) : visite en $((t1 - t0)) s ; $(grep -E 'Total frames rendered|Janky frames|50th percentile|90th percentile|95th percentile|99th percentile|Number Slow UI thread|Number Slow issue draw commands' $OUT/reports/gfx_s$scale.txt | head -8 | tr -s ' ' | paste -sd ';')"
done
adb shell settings put global animator_duration_scale 0; sleep 1
chk "mouvement : la visite de l'interface passe par la bibliothèque, une fiche, le menu de tri et les réglages (animations coupées puis rétablies)" $([ "$(has tr2_s0 'Test Series')" = 1 ] && [ "$(has tr6_s1 'Traduction')" = 1 ] && [ "$(has tr3_s1 'Trier')" = 1 ] && grep -q "Total frames rendered" $OUT/reports/gfx_s1.txt && echo 1 || echo 0)
uidump tr9; shot ui 56
chk "mouvement : retour à la lecture après la visite (la page est toujours ouverte)" $(okst waitst home False 10)
# --- éditeur : zoom et déplacement à deux doigts, gomme du pinceau, défaire / refaire. Les gestes à un doigt sont de vrais appuis (adb) ; les gestes à deux doigts sont de vrais événements
# tactiles envoyés à l'application (adb ne sait pas poser deux doigts). L'état de l'éditeur (vue, traits, historique) est relevé dans files/state.json ---
say "=== éditeur"
for k in $(seq 1 30); do appstate; [ "$(stv blocks)" -ge 1 ] 2>/dev/null && break; sleep 2; done
appcmd edit
if [ "$(okst waitst edOpen True 20)" = 1 ]; then
  sleep 2; uidump ed1; shot ui 61
  chk "éditeur : s'ouvre sur l'image avec les flèches défaire / refaire, la zone de dessin et les onglets" $([ "$(has ed1 'Corriger la traduction')" = 1 ] && [ "$(hasx ed1 '=Défaire')" = 1 ] && [ "$(hasx ed1 '=Refaire')" = 1 ] && [ "$(has ed1 'Zone de dessin')" = 1 ] && [ "$(hasx ed1 '=Zone')" = 1 ] && echo 1 || echo 0)
  appstate
  chk "éditeur : au départ rien à défaire ni à refaire, vue non zoomée, pas de « Vue d'origine »" $([ "$(stv edUndo)" = 0 ] && [ "$(stv edRedo)" = 0 ] && [ "$(stv edZoomed)" = False ] && [ "$(hasx ed1 "=Vue d'origine")" = 0 ] && echo 1 || echo 0)
  crop0=$(stv edCrop); w0=$(stv edCropW)
  IFS=, read al at ar ab <<< "$(stv edArea)"; cx=$(( (al + ar) / 2 )); cy=$(( (at + ab) / 2 ))
  IFS=, read iw ih <<< "$(stv edWin)"
  # doigts qui s'écartent : la vue se resserre ; l'image est ensuite redécodée nette sur la nouvelle vue
  appcmd "pinch 2"; sleep 3.5; appstate; uidump ed2; shot ui 62
  w1=$(stv edCropW); l1=$(stv edCropL)
  chk "éditeur : deux doigts qui s'écartent zooment (vue resserrée, « Vue d'origine » proposé)" $([ "$w1" -lt $((w0 * 8 / 10)) ] && [ "$(stv edZoomed)" = True ] && [ "$(hasx ed2 "=Vue d'origine")" = 1 ] && echo 1 || echo 0)
  covers() { python3 -c "
import sys
b=[int(v) for v in sys.argv[1].split(',')]; c=[int(v) for v in sys.argv[2].split(',')]
print(1 if b[0]<=c[0] and b[1]<=c[1] and b[2]>=c[2] and b[3]>=c[3] and (b[2]-b[0])<=(c[2]-c[0])+3 and (b[3]-b[1])<=(c[3]-c[1])+3 else 0)" "$1" "$2" 2>/dev/null || echo 0; }
  chk "éditeur : après le zoom, l'image est redécodée sur la vue (région couverte = vue, à un pixel près)" $(covers "$(stv edBase)" "$(stv edCrop)")
  # un doigt dans un onglet sans outil (Texte) déplace la vue ; deux doigts aussi ; on va toujours vers l'intérieur de la fenêtre
  if [ $(( l1 * 2 + w1 )) -lt "$iw" ]; then vdir=1; else vdir=-1; fi
  adb shell input swipe $((cx + 100 * vdir)) $cy $((cx - 100 * vdir)) $cy 400; sleep 2; appstate
  l2=$(stv edCropL)
  chk "éditeur : un doigt qui glisse dans l'onglet Texte déplace la vue" $([ $(( (l2 - l1) * vdir )) -ge 5 ] && echo 1 || echo 0)
  appcmd "twopan $((-140 * vdir)) 0"; sleep 3; appstate
  l3=$(stv edCropL)
  chk "éditeur : deux doigts qui glissent déplacent la vue, sans changer le zoom" $([ $(( (l3 - l2) * vdir )) -ge 5 ] && [ "$(stv edCropW)" = "$w1" ] && echo 1 || echo 0)
  say "éditeur : bord gauche de la vue $l1 → $l2 (un doigt) → $l3 (deux doigts), largeur $w1 → $(stv edCropW), sens $vdir, fenêtre de $iw px"
  appcmd "pinch 0.4"; sleep 3.5; appstate
  chk "éditeur : deux doigts qui se rapprochent éloignent la vue" $([ "$(stv edCropW)" -gt "$w1" ] && echo 1 || echo 0)
  uidump ed3; tapt ed3 "=Vue d'origine" 1; sleep 2.5; appstate
  chk "éditeur : « Vue d'origine » rend la vue de départ" $([ "$(stv edCrop)" = "$crop0" ] && [ "$(stv edZoomed)" = False ] && echo 1 || echo 0)
  # pinceau libre : un trait, un coup de gomme qui le coupe, défaire / refaire
  tapt ed3 "=Zone" 1; sleep 1.5; uidump ed4; tapt ed4 "=Pinceau libre" 1; sleep 1.5; uidump ed5; shot ui 63
  chk "éditeur : onglet Zone en pinceau libre : « Peindre » et « Gommer » sont proposés" $([ "$(hasx ed5 '=Peindre')" = 1 ] && [ "$(hasx ed5 '=Gommer')" = 1 ] && [ "$(hasx ed5 '=Tout effacer')" = 1 ] && [ "$(hasnot ed5 'Annuler le trait')" = 1 ] && echo 1 || echo 0)
  appstate
  chk "éditeur : le pinceau libre est actif, le pinceau (pas la gomme) est choisi" $([ "$(stv edMode)" = BRUSH ] && [ "$(stv edErasing)" = False ] && echo 1 || echo 0)
  adb shell input swipe $((cx - 200)) $cy $((cx + 200)) $cy 500; sleep 1.5; appstate
  chk "éditeur : un trait de pinceau ajoute une zone peinte et un état à défaire" $([ "$(stv edStrokes)" = 1 ] && [ "$(stv edErase)" = 0 ] && [ "$(stv edUndo)" -ge 1 ] && echo 1 || echo 0)
  u1=$(stv edUndo)
  tapt ed5 "=Gommer" 1; sleep 1; appstate
  chk "éditeur : « Gommer » passe le pinceau en gomme" $([ "$(stv edErasing)" = True ] && echo 1 || echo 0)
  adb shell input swipe $cx $((cy - 150)) $cx $((cy + 150)) 500; sleep 1.5; appstate; shot ui 64
  chk "éditeur : un coup de gomme ajoute un trait de gomme (la zone peinte reste, creusée)" $([ "$(stv edStrokes)" = 1 ] && [ "$(stv edErase)" = 1 ] && [ "$(stv edUndo)" = $((u1 + 1)) ] && echo 1 || echo 0)
  uidump ed6; tapt ed6 "=Défaire" 1; sleep 1.5; appstate
  chk "éditeur : « Défaire » retire le coup de gomme (et laisse le « Refaire »)" $([ "$(stv edErase)" = 0 ] && [ "$(stv edStrokes)" = 1 ] && [ "$(stv edRedo)" = 1 ] && echo 1 || echo 0)
  tapt ed6 "=Refaire" 1; sleep 1.5; appstate
  chk "éditeur : « Refaire » le remet" $([ "$(stv edErase)" = 1 ] && [ "$(stv edStrokes)" = 1 ] && [ "$(stv edRedo)" = 0 ] && echo 1 || echo 0)
  tapt ed6 "=Défaire" 1; sleep 1; tapt ed6 "=Défaire" 1; sleep 1.5; appstate
  chk "éditeur : défaire deux fois efface tout le dessin" $([ "$(stv edStrokes)" = 0 ] && [ "$(stv edErase)" = 0 ] && [ "$(stv edUndo)" = $((u1 - 1)) ] && echo 1 || echo 0)
  # rectangle : un glissé déplace ou redimensionne la zone ; défaire la rend
  tapt ed6 "=Rectangle" 1; sleep 1; appstate; r0=$(stv edRect); u2=$(stv edUndo)
  adb shell input swipe $cx $cy $((cx + 120)) $((cy + 60)) 500; sleep 1.5; appstate
  chk "éditeur : en mode rectangle un glissé change la zone et s'ajoute à l'historique" $([ "$(stv edRect)" != "$r0" ] && [ "$(stv edUndo)" = $((u2 + 1)) ] && echo 1 || echo 0)
  tapt ed6 "=Défaire" 1; sleep 1.5; appstate
  chk "éditeur : défaire rend la zone d'avant" $([ "$(stv edRect)" = "$r0" ] && echo 1 || echo 0)
  # position du texte : un glissé le déplace ; défaire le remet
  tapt ed6 "=Position" 1; sleep 1.5; appstate; dx0=$(stv edDx); dy0=$(stv edDy)
  adb shell input swipe $cx $cy $((cx + 160)) $((cy + 80)) 500; sleep 1.5; appstate; shot ui 65
  chk "éditeur : onglet Position : un glissé déplace le texte" $([ "$(stv edDx)" != "$dx0" ] || [ "$(stv edDy)" != "$dy0" ] && echo 1 || echo 0)
  tapt ed6 "=Défaire" 1; sleep 1.5; appstate
  chk "éditeur : défaire remet le texte à sa place" $([ "$(stv edDx)" = "$dx0" ] && [ "$(stv edDy)" = "$dy0" ] && echo 1 || echo 0)
  # formes prédéfinies, zone d'effacement et disposition du texte : les nouveaux réglages de l'éditeur répondent, et l'aperçu (calculé par le vrai moteur de rendu) suit chaque changement
  tapt ed6 "=Zone" 1; sleep 1.5; uidump ed7; tapt ed7 "=Ovale" 1; sleep 1.5; uidump ed8; shot ui 66
  chk "éditeur : « Ovale » donne une zone ovale (forme prédéfinie, « Modeler au pinceau » proposé) et l'aperçu suit" $([ "$(okst waitst edMode ELLIPSE 6)" = 1 ] && [ "$(hasx ed8 '=Modeler au pinceau')" = 1 ] && [ "$(okst waitst edPrev True 10)" = 1 ] && echo 1 || echo 0)
  tapt ed8 "=Arrondi" 1; sleep 1.5
  chk "éditeur : « Arrondi » donne une zone en rectangle arrondi et l'aperçu suit" $([ "$(okst waitst edMode ROUNDED 6)" = 1 ] && [ "$(okst waitst edPrev True 10)" = 1 ] && echo 1 || echo 0)
  tapt ed8 "=Zone d'effacement" 1; sleep 2.5; shot ui 67
  chk "éditeur : « Zone d'effacement » efface toute la zone (forme gardée) et l'aperçu suit" $([ "$(okst waitst edWipe True 6)" = 1 ] && [ "$(stv edMode)" = ROUNDED ] && [ "$(okst waitst edPrev True 10)" = 1 ] && echo 1 || echo 0)
  tapt ed8 "=Zone de détection" 1; sleep 2
  chk "éditeur : « Zone de détection » rétablit le rôle d'origine" $([ "$(okst waitst edWipe False 6)" = 1 ] && [ "$(okst waitst edPrev True 10)" = 1 ] && echo 1 || echo 0)
  tapt ed8 "=Rectangle" 1; sleep 1; tapt ed8 "=Disposition" 1; sleep 1.5; uidump ed9; shot ui 68
  chk "éditeur : l'onglet Disposition propose l'alignement du texte (centré, à gauche, à droite)" $([ "$(hasx ed9 '=Centré')" = 1 ] && [ "$(hasx ed9 '=À gauche')" = 1 ] && [ "$(hasx ed9 '=À droite')" = 1 ] && echo 1 || echo 0)
  tapt ed9 "=À gauche" 1; sleep 2.5; appstate
  chk "éditeur : « À gauche » aligne le texte à gauche et l'aperçu suit" $(case "$(stv edFmt)" in a=1*) [ "$(okst waitst edPrev True 10)" = 1 ] && echo 1 || echo 0;; *) echo 0;; esac)
  uidump ed10; tapt ed10 "=Centré" 1; sleep 2; appstate
  chk "éditeur : « Centré » rétablit la disposition automatique" $([ "$(stv edFmt)" = "-" ] && echo 1 || echo 0)
  # un doigt sur l'image sert toujours au travail de l'onglet quand on est zoomé : la vue ne bouge pas
  tapt ed6 "=Annuler" 1; sleep 2; appstate
  chk "éditeur : « Annuler » referme l'éditeur sans rien enregistrer" $([ "$(stv edOpen)" = False ] && echo 1 || echo 0)
else
  say "éditeur : ne s'ouvre pas ; état : $(cat $OUT/reports/state.json | cut -c1-300)"
  for n in "s'ouvre sur l'image avec les flèches défaire / refaire, la zone de dessin et les onglets" "au départ rien à défaire ni à refaire, vue non zoomée, pas de « Vue d'origine »" \
    "deux doigts qui s'écartent zooment (vue resserrée, « Vue d'origine » proposé)" "après le zoom, l'image est redécodée sur la vue (région couverte = vue, à un pixel près)" \
    "un doigt qui glisse dans l'onglet Texte déplace la vue" "deux doigts qui glissent déplacent la vue, sans changer le zoom" "deux doigts qui se rapprochent éloignent la vue" \
    "« Vue d'origine » rend la vue de départ" "onglet Zone en pinceau libre : « Peindre » et « Gommer » sont proposés" "un trait de pinceau ajoute une zone peinte et un état à défaire" \
    "un coup de gomme ajoute un trait de gomme (la zone peinte reste, creusée)" "« Défaire » retire le coup de gomme (et laisse le « Refaire »)" "« Refaire » le remet" \
    "défaire deux fois efface tout le dessin" "en mode rectangle un glissé change la zone et s'ajoute à l'historique" "défaire rend la zone d'avant" \
    "onglet Position : un glissé déplace le texte" "défaire remet le texte à sa place" \
    "« Ovale » donne une zone ovale (forme prédéfinie, « Modeler au pinceau » proposé) et l'aperçu suit" "« Arrondi » donne une zone en rectangle arrondi et l'aperçu suit" \
    "« Zone d'effacement » efface toute la zone (forme gardée) et l'aperçu suit" "« Zone de détection » rétablit le rôle d'origine" \
    "l'onglet Disposition propose l'alignement du texte (centré, à gauche, à droite)" "« À gauche » aligne le texte à gauche et l'aperçu suit" "« Centré » rétablit la disposition automatique" \
    "« Annuler » referme l'éditeur sans rien enregistrer"; do chk "éditeur : $n" 0; done
fi
# chapitre trop court pour défiler (page d'attente, chapitre à venir) : rien n'y est lu, il ne doit pas être marqué « lu » (le script de la page signalait 100 % dès l'ouverture)
say "=== chapitre trop court pour défiler"
SHORT="http://10.0.2.2:8000/comics/short-series-9z9z9z/chapter/1.html"
appcmd "goto $SHORT"
sleep 7
appstate
chk "chapitre trop court pour défiler : n'est pas marqué comme lu" $([ "$(stv url)" = "$SHORT" ] && [ "$(stv curDone)" = False ] && echo 1 || echo 0)
# changement de chapitre pendant qu'une traduction occupe le moteur de langage : le verrou du modèle reste pris 14 s (comme une génération de Gemma) pendant que l'on ouvre le chapitre suivant.
# Le fil principal ne doit pas attendre la fin de la traduction : l'application se figeait, puis Android la fermait, quand on changeait de chapitre pendant une traduction.
say "=== changement de chapitre pendant une traduction"
CH2="http://10.0.2.2:8000/comics/test-series-1a2b3c/chapter/2.html"
appstate; ep0=$(stv epoch)
appcmd "holdgemma 14000"
appcmd "goto $CH2"
sleep 3
appstate
say "chapitre suivant pendant une traduction : retard du fil principal « $(stv mainLag) » ms, adresse « $(stv url) », page $(stv epoch) (avant : $ep0)"
chk "chapitre suivant pendant une traduction : l'application répond sans attendre la fin de la traduction (retard du fil principal < 2,5 s)" $([ -n "$(stv mainLag)" ] && [ "$(stv mainLag)" -lt 2500 ] 2>/dev/null && echo 1 || echo 0)
chk "chapitre suivant pendant une traduction : le nouveau chapitre s'ouvre" $(okst waitst url "$CH2" 20)
chk "chapitre suivant pendant une traduction : le nouveau chapitre est traduit" $(okst waitst prog 2/2 90)
dismiss_anr; uidump nv1; shot ui 70
chk "chapitre suivant pendant une traduction : aucune fenêtre « ne répond pas » du système" $(hasnot nv1 "isn't responding")
# le processus qui dessine la page disparaît (manque de mémoire, plantage) : sans réponse prévue, Android arrêtait toute l'application
say "=== processus d'affichage de la page perdu"
sleep 14      # (l'occupation simulée du moteur est finie)
appstate; ep1=$(stv epoch)
pid0=$(adb shell pidof $PKG | tr -d '\r' | awk '{print $1}')
appcmd crashrenderer
sleep 10
pid1=$(adb shell pidof $PKG | tr -d '\r' | awk '{print $1}')
appstate
say "page perdue : processus $pid0 → $pid1, incidents comptés « $(stv rendererLost) », page $(stv epoch) (avant : $ep1), adresse « $(stv url) », avancement « $(stv prog) »"
chk "page perdue : l'application reste ouverte (même processus)" $([ -n "$pid1" ] && [ "$pid1" = "$pid0" ] && echo 1 || echo 0)
chk "page perdue : l'incident est reconnu et la page est rouverte" $([ "$(stv rendererLost)" = 1 ] && [ "$(stv epoch)" -gt "$ep1" ] 2>/dev/null && echo 1 || echo 0)
chk "page perdue : la même adresse est rouverte et traduite de nouveau" $([ "$(stv url)" = "$CH2" ] && [ "$(okst waitst prog 2/2 90)" = 1 ] && echo 1 || echo 0)
uidump rg; shot ui 71
chk "page perdue : aucune fenêtre d'erreur du système (ni « ne répond pas », ni « s'arrête »)" $([ "$(hasnot rg "isn't responding")" = 1 ] && [ "$(hasnot rg 'keeps stopping')" = 1 ] && [ "$(hasnot rg 'has stopped')" = 1 ] && echo 1 || echo 0)
kill $LOGCAT_PID 2>/dev/null; LOGCAT_PID=
tail -3000 $OUT/reports/ui_logstream.txt > $OUT/reports/ui_logstream.tmp 2>/dev/null && mv $OUT/reports/ui_logstream.tmp $OUT/reports/ui_logstream.txt
# diagnostic : plantages ou blocages système pendant le scénario
adb logcat -d -v brief 2>/dev/null | grep -iE "ANR in|Application Not Responding|FATAL EXCEPTION|AndroidRuntime|Process .* has died|am_crash|am_anr" | tail -30 > $OUT/reports/ui_logcat.txt
echo "  [journal système] $(wc -l < $OUT/reports/ui_logcat.txt) ligne(s) d'ANR ou de plantage" | tee -a $OUT/run.log
# raccourci « Reprendre la lecture » de l'icône : publié d'après la dernière œuvre lue
adb shell dumpsys shortcut > $OUT/reports/shortcut.txt 2>/dev/null
chk "raccourci : « Reprendre la lecture » publié pour l'œuvre lue" $([ "$(grep -c 'id=resume' $OUT/reports/shortcut.txt)" -gt 0 ] && grep -q 'Test Series' $OUT/reports/shortcut.txt && echo 1 || echo 0)

# illustrations : trois œuvres de plus. (a) la page de l'œuvre annonce l'image du site (« og-image ») et construit l'illustration au titre de l'œuvre 1,8 s après son chargement ;
# (b) le site n'a aucune image pour l'œuvre mais l'annuaire (faux serveur) en a une ; (c) la page de l'œuvre n'annonce que l'image du site et l'annuaire ne la connaît pas : la pastille doit rester.
# Ordre des visites : la plus récente est cherchée en premier (a), puis (b) et (c) ; la page (a) passe donc avant les échecs de (b) et (c).
say "=== illustrations : page construite par son script, annuaire, image de site seule"
for p in generic-only-8c8c8c anilist-only-5e5e5e spa-series-7a7a7a; do appcmd "goto http://10.0.2.2:8000/comics/$p/chapter/1.html"; sleep 4; done
appcmd home; sleep 1.5; uidump cv0
tapt cv0 "=Bibliothèque" 1; sleep 2
for k in $(seq 1 40); do uidump cv1; [ "$(has cv1 'Illustration de Spa Series')" = 1 ] && [ "$(has cv1 'Illustration de Anilist Only')" = 1 ] && break; sleep 3; done
# la page de « Generic Only » est relue une dizaine de secondes avant de renoncer : on attend sa ligne au journal (une minute au plus)
for k in $(seq 1 20); do adb exec-out "run-as $PKG cat files/journal.jsonl" > $OUT/reports/journal_covers.jsonl 2>/dev/null; grep -q '"series":"Generic Only"' $OUT/reports/journal_covers.jsonl && break; sleep 3; done
sleep 3; uidump cv2; shot ui 72
adb exec-out "run-as $PKG cat files/journal.jsonl" > $OUT/reports/journal_covers.jsonl 2>/dev/null
grep '"type":"cover"' $OUT/reports/journal_covers.jsonl | cut -c1-400 >> $OUT/run.log
chk "illustrations : une page d'œuvre qui construit son illustration par script (image de partage générique) affiche l'image au titre de l'œuvre" $(has cv2 'Illustration de Spa Series')
chk "illustrations : l'illustration de cette œuvre vient du site (journal)" $(grep '"series":"Spa Series"' $OUT/reports/journal_covers.jsonl | grep -q '"source":"site"' && echo 1 || echo 0)
chk "illustrations : l'annuaire donne l'illustration d'une œuvre dont le site n'a aucune image" $(has cv2 'Illustration de Anilist Only')
chk "illustrations : celle-ci vient de l'annuaire (journal)" $(grep '"series":"Anilist Only"' $OUT/reports/journal_covers.jsonl | grep -q '"source":"annuaire"' && echo 1 || echo 0)
chk "illustrations : une page qui n'annonce que l'image du site ne donne aucune illustration (la pastille reste)" $([ "$(hasnot cv2 'Illustration de Generic Only')" = 1 ] && grep '"series":"Generic Only"' $OUT/reports/journal_covers.jsonl | grep -q '"ok":false' && echo 1 || echo 0)
# synopsis : le résumé de l'annuaire (faux serveur) s'affiche dans la fiche de l'œuvre, sans ses balises, ses spoilers ni sa mention de source ; une phrase générique du site n'est jamais prise pour un synopsis
adb exec-out "run-as $PKG cat files/journal.jsonl" > $OUT/reports/journal_covers.jsonl 2>/dev/null
grep '"type":"synopsis"' $OUT/reports/journal_covers.jsonl | cut -c1-400 >> $OUT/run.log
tapt cv2 "=Anilist Only" 1; sleep 2
for k in $(seq 1 10); do uidump syn1; [ "$(has syn1 'fake directory summary')" = 1 ] && break; sleep 2; done
shot ui 74
chk "synopsis : le résumé de l'annuaire s'affiche dans la fiche (sans balises, spoiler ni mention de source)" $([ "$(has syn1 'fake directory summary')" = 1 ] && [ "$(hasnot syn1 'hidden spoiler')" = 1 ] && [ "$(hasnot syn1 'Source: Fake')" = 1 ] && [ "$(hasnot syn1 '<i>')" = 1 ] && echo 1 || echo 0)
chk "synopsis : celui-ci vient de l'annuaire (journal)" $(grep '"type":"synopsis"' $OUT/reports/journal_covers.jsonl | grep '"series":"Anilist Only"' | grep -q '"source":"annuaire"' && echo 1 || echo 0)
chk "synopsis : une page qui n'annonce qu'une phrase générique du site ne donne aucun synopsis (journal)" $(grep '"type":"synopsis"' $OUT/reports/journal_covers.jsonl | grep '"series":"Generic Only"' | grep -q '"ok":false' && echo 1 || echo 0)
chk "synopsis : celui de Test Series vient de la page du site (journal)" $(grep '"type":"synopsis"' $OUT/reports/journal_covers.jsonl | grep '"series":"Test Series"' | grep -q '"source":"site"' && echo 1 || echo 0)
adb shell input keyevent KEYCODE_BACK; sleep 1.5; uidump syn2
# synopsis en français : avec une traduction de remplacement (texte fixe, comme si le modèle avait répondu), la fiche montre le français ; l'original est à un appui, et un appui le ramène
appcmd "synfr fake"
tapt syn2 "=Anilist Only" 1; sleep 2
for k in $(seq 1 10); do uidump syn3; [ "$(has syn3 'traduit en français pour le test')" = 1 ] && break; sleep 2; done
shot ui 74b
chk "synopsis en français : la fiche affiche la traduction, le texte de l'annuaire n'est plus affiché, « Voir l'original » est proposé" $([ "$(has syn3 'traduit en français pour le test')" = 1 ] && [ "$(hasnot syn3 'fake directory summary')" = 1 ] && [ "$(hasx syn3 "=Voir l'original")" = 1 ] && echo 1 || echo 0)
tapt syn3 "=Voir l'original" 1; sleep 1.5; uidump syn4
chk "synopsis en français : « Voir l'original » rend le texte d'origine, « Voir la traduction » le propose en retour" $([ "$(has syn4 'fake directory summary')" = 1 ] && [ "$(hasx syn4 '=Voir la traduction')" = 1 ] && echo 1 || echo 0)
appcmd "synfr off"
adb shell input keyevent KEYCODE_BACK; sleep 1.5
chk "illustrations : l'échec est expliqué au journal" $(grep '"series":"Generic Only"' $OUT/reports/journal_covers.jsonl | grep -q 'aucune image retenue' && echo 1 || echo 0)
chk "illustrations : l'image du site (partage générique) n'est jamais téléchargée" $([ "$(grep -c 'GET /site-og/og-image.png' /tmp/server.log 2>/dev/null; true)" = 0 ] && echo 1 || echo 0)
chk "illustrations : l'image au titre de l'œuvre, apparue après le chargement, est celle qui est téléchargée" $([ "$(grep -c 'GET /comics/spa-series-7a7a7a/cover.png' /tmp/server.log 2>/dev/null; true)" -ge 1 ] && echo 1 || echo 0)
# réglage « annuaire AniList » coupé : l'œuvre qui n'avait d'illustration que par l'annuaire n'en cherche plus (la demande de recherche n'interroge plus le faux annuaire)
appcmd "coversonline off"; sleep 4
before=$(grep -c "\[anilist\]" /tmp/server.log 2>/dev/null; true)
appcmd coverretry; sleep 25
after=$(grep -c "\[anilist\]" /tmp/server.log 2>/dev/null; true)
say "illustrations : demandes à l'annuaire avant / après la recherche avec le réglage coupé : $before / $after"
chk "illustrations : avec le réglage « annuaire » coupé, l'annuaire n'est plus interrogé" $([ "$after" = "$before" ] && echo 1 || echo 0)
appcmd "coversonline on"

fi # fin de la partie interface

if want trad; then
# --- effacement par IA : le module (LaMa manga, ≈ 200 Mo) est posé dans l'application comme après son téléchargement, puis deux pages sont retraduites avec lui.
# Le journal dit, page par page, combien de textes posés sur un dessin le modèle a reconstruits et en combien de temps : essai réel d'ONNX Runtime sur Android.
say "=== effacement par IA"
if [ -f /tmp/inpaint/lama-manga-dynamic.onnx ] && [ -f /tmp/inpaint/inpaint.txt ]; then
  aisha=$(grep -v '^#' /tmp/inpaint/inpaint.txt | awk '$1=="lama-manga-dynamic.onnx"{print $3}')
  adb push /tmp/inpaint/lama-manga-dynamic.onnx /data/local/tmp/lama.onnx >/dev/null
  adb shell "run-as $PKG mkdir -p files/models/inpaint"
  adb shell "cat /data/local/tmp/lama.onnx | run-as $PKG sh -c 'cat > files/models/inpaint/lama-manga-dynamic.onnx'"
  adb shell "echo -n $aisha | run-as $PKG sh -c 'cat > files/models/inpaint/lama-manga-dynamic.onnx.ok'"
  adb shell rm -f /data/local/tmp/lama.onnx
  adb shell "run-as $PKG ls -la files/models/inpaint" | tee -a $OUT/run.log
  j0=$(adb exec-out "run-as $PKG cat files/journal.jsonl" 2>/dev/null | wc -l)
  run pc_en_aierase_mlkit pc_en.html MLKIT EN FR "fr" 400
  run synth_layouts_aierase_combined synth_layouts.html MLKIT EN FR "fr" 500
  adb exec-out "run-as $PKG cat files/journal.jsonl" 2>/dev/null | tail -n +$((j0 + 1)) | grep '"type":"layout"' > $OUT/reports/aierase_layout.jsonl
  grep -o '"aiErase":"[^"]*"' $OUT/reports/aierase_layout.jsonl | sed 's/^/  [effacement par IA] /' | tee -a $OUT/run.log
  ai_used=$(grep -c '"aiErase":"[1-9]' $OUT/reports/aierase_layout.jsonl; true)
  ai_fail=$(grep -c '"aiErase":"[^"]*chec' $OUT/reports/aierase_layout.jsonl; true)
  say "effacement par IA : $ai_used page(s) avec des textes reconstruits par le modèle, $ai_fail avec un échec"
  chk "effacement par IA : le module posé dans l'application reconstruit les textes posés sur un dessin (ONNX Runtime Android, journal)" $([ "$ai_used" -ge 1 ] && [ "$ai_fail" = 0 ] && echo 1 || echo 0)
  adb shell "run-as $PKG rm -rf files/models/inpaint"
else
  say "effacement par IA : module absent du serveur de test"
  chk "effacement par IA : le module posé dans l'application reconstruit les textes posés sur un dessin (ONNX Runtime Android, journal)" 0
fi

fi
# --- traduction avec les animations du système rétablies : même page et mêmes réglages que pc_en_batch_mlkit (durée à comparer) ---
adb shell settings put global animator_duration_scale 1
EXTRA=(--es mt_batch true)
run pc_en_batch_anim_mlkit pc_en.html MLKIT EN FR "fr" 300
EXTRA=()
adb shell settings put global animator_duration_scale 0
fi # fin des scénarios web (absents de la suite lab)

# --- suite complète / lab : Gemma 4 E2B ---
if want trad && [ "$SUITE" != quick ] && [ -f /tmp/gemma/gemma-4-E2B-it.litertlm ]; then
  push_model /tmp/gemma/gemma-4-E2B-it.litertlm gemma-4-E2B-it.litertlm 181938105e0eefd105961417e8da75903eacda102c4fce9ce90f50b97139a63c
  lab e2b GEMMA_E2B v3,v4 2400
  if [ "$SUITE" = full ]; then
  run pc_en_gemma          pc_en.html          GEMMA_E2B EN FR "" 1500
  run synth_en_caps_gemma  synth_en_caps.html  GEMMA_E2B EN FR "" 900
  run synth_ko_gemma       synth_ko.html       GEMMA_E2B KO FR "" 900
  run pc_ja_gemma          pc_ja.html          GEMMA_E2B JA FR "" 1500
  fi
fi
if want trad && [ "$SUITE" != quick ] && [ -f /tmp/gemma/gemma-4-E4B-it.litertlm ]; then
  push_model /tmp/gemma/gemma-4-E4B-it.litertlm gemma-4-E4B-it.litertlm 0b2a8980ce155fd97673d8e820b4d29d9c7d99b8fa6806f425d969b145bd52e0
  lab e4b GEMMA_E4B v3,v4 3600
  if [ "$SUITE" = full ]; then
  run pc_en_gemma4b          pc_en.html          GEMMA_E4B EN FR "" 1800
  run synth_en_caps_gemma4b  synth_en_caps.html  GEMMA_E4B EN FR "" 1200
  fi
fi
say "toutes les scènes sont terminées"
