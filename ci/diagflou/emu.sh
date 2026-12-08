#!/usr/bin/env bash
# Le clavier s'ouvre-t-il dans l'application quand une page met le focus sur un champ ? (émulateur ; page de test ci/diagflou/kb.html)
PKG=app.manhwa.translator
OUT=/tmp/pub; mkdir -p $OUT
log() { echo "[$(date +%H:%M:%S)] $*" | tee -a $OUT/emu.log; }
adb wait-for-device
adb shell input keyevent KEYCODE_WAKEUP; adb shell wm dismiss-keyguard 2>/dev/null || true
adb shell settings put secure show_ime_with_hard_keyboard 1
adb install -r apk/*.apk 2>&1 | tail -1 | tee -a $OUT/emu.log
{ adb shell wm size; adb shell wm density; adb shell dumpsys webviewupdate | grep -E "Current WebView package|versionName" | head -3; adb shell ime list -s; } 2>&1 | tee -a $OUT/emu.log

ime() {
  adb shell dumpsys input_method | grep -E -i "mInputShown|mShowRequested|mServedView|mCurFocusedWindow|mIsInputViewShown|mImeWindowVis|inputShown=|mCurClient" | head -12 | sed 's/^ */    /' | tee -a $OUT/emu.log
  adb shell dumpsys window | grep -E "mCurrentFocus|imeInputTarget|imeControlTarget" | head -6 | sed 's/^ */    /' | tee -a $OUT/emu.log
  adb shell dumpsys window windows | grep -E -A3 "Window\{[0-9a-f]+ u0 InputMethod\}" | grep -E "isVisible|mViewVisibility|isOnScreen|mHasSurface" | head -4 | sed 's/^ */    /' | tee -a $OUT/emu.log
}
focus() { adb shell dumpsys activity top | grep -E "webkit.WebView|AndroidComposeView\{|ViewFactoryHolder" | head -6 | sed 's/^ */    /' | tee -a $OUT/emu.log; }
shot() { adb exec-out screencap -p > $OUT/$1.png; }
cdp() { node ci/diagflou/cdp.mjs "$1" 2>&1 | tee -a $OUT/emu.log; }
uidump() { adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1; adb pull /sdcard/ui.xml $OUT/ui_$1.xml >/dev/null 2>&1; }
# fenêtre « ne répond pas » du système (lanceur lent au démarrage de l'émulateur) : elle prendrait les appuis
dismiss_anr() { for k in 1 2 3 4; do if adb shell dumpsys window | grep -q "Application Not Responding"; then log "fenêtre « ne répond pas » fermée"; adb shell input keyevent KEYCODE_BACK; sleep 1.5; else break; fi; done; }
tapAt() { local xy; dismiss_anr; uidump "$1"; xy=$(python3 ci/ui_tap.py "$OUT/ui_$1.xml" "$2" 1 $3) && { adb shell input tap $xy; log "appui « $2 » en $xy"; } || log "« $2 » introuvable"; }
state() { cdp "JSON.stringify({actif: document.activeElement && (document.activeElement.id || document.activeElement.tagName), focusPage: document.hasFocus(), hauteur: innerHeight, vv: window.visualViewport && Math.round(visualViewport.height), ouvert: !!document.getElementById('ov'), ev: __kb.ev.slice(-14)})"; }
bars() { uidump "$1"; if grep -q "kb.html" "$OUT/ui_$1.xml"; then log "barre d'adresse : visible"; else log "barre d'adresse : rangée"; fi; }
imm() { adb logcat -d 2>/dev/null | grep -E -i "showSoftInput|not served|ImeTracker|InputMethodManager:|hideSoftInput" | tail -8 | cut -c1-220 | sed 's/^/    log: /' | tee -a $OUT/emu.log; }

# l'émulateur doit être tout à fait prêt (le lanceur ne répond parfois pas tout de suite) : on attend, on ferme ce qui gêne, puis on ouvre la page
sleep 20; dismiss_anr; adb shell am broadcast -a android.intent.action.CLOSE_SYSTEM_DIALOGS >/dev/null 2>&1
adb shell am start -n $PKG/app.manhwa.MainActivity -a android.intent.action.VIEW --es mt_resume_url "http://10.0.2.2:8000/kb.html" --ei mt_resume_pct 0 --es mt_bugjournal on >/dev/null
sleep 15; dismiss_anr
adb shell am start -n $PKG/app.manhwa.MainActivity -a android.intent.action.VIEW --es mt_resume_url "http://10.0.2.2:8000/kb.html" --ei mt_resume_pct 0 --es mt_bugjournal on >/dev/null
sleep 5
SOCK=$(adb shell cat /proc/net/unix | grep -o "webview_devtools_remote_[0-9]*" | head -1)
log "DevTools : $SOCK"; adb forward tcp:9222 localabstract:$SOCK
log "=== état initial"; focus; ime; state; bars init; shot 00-initial
# unités de hauteur d'écran (50vh, 50dvh, 50svh, 50lvh) : la moitié de la vue web attendue, 0 si la vue web calcule la page sur une hauteur nulle
log "=== unités de hauteur d'écran"; cdp "JSON.stringify(window.__units && window.__units())"
log "=== fenêtre comme celle de rimu (panneau limité à 85vh)"; adb logcat -c
tapAt panneau "Recherche D"; sleep 2.5; cdp "JSON.stringify(window.__units && window.__units())"; shot 05-panneau
if [ "$(node ci/diagflou/cdp.mjs "String((window.__units && window.__units().panel) || 0)")" -gt 40 ] 2>/dev/null; then log "VERDICT panneau : affiché"; else log "VERDICT panneau : ÉCRASÉ"; fi
adb shell input keyevent KEYCODE_BACK; sleep 1; cdp "location.reload(); 'rechargée'"; sleep 4

# témoin : la barre d'adresse de l'application (champ Compose) ouvre-t-elle le clavier ?
log "=== témoin : barre d'adresse de l'application"; adb logcat -c
tapAt temoin "kb.html"; sleep 2.5; focus; ime; imm; shot 01-temoin
adb shell input keyevent KEYCODE_BACK; sleep 1.5; adb shell input keyevent KEYCODE_ESCAPE; sleep 1

for T in "Recherche A" "Recherche B" "Recherche C" "@EditText"; do
  n=$(echo "$T" | tr -cd 'A-Za-z'); 
  cdp "location.reload(); 'rechargée'"; sleep 5
  log "=== appui sur « $T »"; adb logcat -c
  tapAt "$n" "$T"; sleep 1; bars "${n}1"; sleep 1.5
  focus; ime; imm; state; bars "${n}2"; shot "1-$n"
  if adb shell dumpsys input_method | grep -q "mInputShown=true"; then log "VERDICT « $T » : clavier ouvert"; else log "VERDICT « $T » : PAS de clavier"; fi
  # second appui, directement sur le champ de la fenêtre ouverte (s'il y en a une)
  if [ "$T" != "@EditText" ]; then
    log "--- second appui, sur le champ de la fenêtre de recherche"; adb logcat -c
    tapAt "${n}b" "@EditText" top; sleep 2.5; focus; ime; imm; state; shot "2-$n"
  fi
  adb shell input keyevent KEYCODE_BACK; sleep 1
done
# journal de bug (activé au lancement par mt_bugjournal, APK de branche) : rempli ? hauteurs d'écran relevées ? appuis et barres notés ?
log "=== journal de bug"; sleep 2
adb shell run-as $PKG cat files/bugs.jsonl > $OUT/bugs.jsonl 2>/dev/null || true
python3 - "$OUT/bugs.jsonl" <<'PY' 2>&1 | tee -a $OUT/emu.log
import json, sys, collections
rows = []
for l in open(sys.argv[1], encoding='utf-8', errors='replace'):
    try: rows.append(json.loads(l))
    except Exception: pass
c = collections.Counter(o.get('type') for o in rows)
print('entrées :', len(rows), dict(c))
skip = ('t', 'type', 'reglages', 'empreinte', 'agent', 'memoire', 'calques', 'fenetre', 'points', 'cadresListe')
for o in rows:
    t = o.get('type')
    if t == 'etat-page':
        p = o.get('page'); print('  etat-page :', o.get('raison'), '| vue', o.get('vue'), o.get('parametres'), '| page', {k: p.get(k) for k in ('vh50', 'dvh50', 'fenetre', 'actif')} if isinstance(p, dict) else p)
    elif t == 'fenetre-site':
        e = o.get('etat') or {}; print('  fenetre-site : 50vh', e.get('vh50'), 'fenêtre', e.get('fenetre'), '| calque', (o.get('fenetre') or {}).get('r'))
    elif t in ('session', 'vue-web', 'appui', 'barres', 'clavier', 'clavier-demande', 'taille-vue', 'focus', 'page-debut', 'page-fin', 'onglet', 'application', 'totaux-page'):
        print('  ' + t + ' :', json.dumps({k: v for k, v in o.items() if k not in skip}, ensure_ascii=False)[:300])
vh = [o['page']['vh50'] for o in rows if o.get('type') == 'etat-page' and isinstance(o.get('page'), dict) and o['page'].get('vh50')]
ok = c['session'] >= 1 and c['page-debut'] >= 1 and c['appui'] >= 1 and len(vh) >= 1 and min(vh) > 0
print('VERDICT journal de bug :', 'rempli (session, pages, appuis, 50vh = %s)' % sorted(set(vh)) if ok else 'INCOMPLET')
PY
log "fin"
