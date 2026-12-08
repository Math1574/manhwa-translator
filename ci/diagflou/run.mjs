// Diagnostic de l'« écran flou » : un vrai Chrome mobile ouvre des sites de lecture, touche leur recherche et leur liste de chapitres, et relève ce qui s'affiche.
// Trois façons de faire, sur chaque commande touchée :
//   chrome  : Chrome mobile seul (rien d'injecté, rien de bloqué, la page ne change jamais de taille) : ce que voit l'utilisateur dans Chrome ;
//   barres  : comme l'application : script de garde et script de page injectés, publicités bloquées, et la page change de taille quand l'application range ou
//             ressort ses barres (appui simple jugé « sur la page » par le script de page, sens du défilement) ;
//   clavier : comme « barres », et en plus le clavier qui s'ouvre redimensionne la page (adjustResize) quand un champ prend le focus après l'appui.
// Pour chacune : captures d'écran à 0,2 / 0,7 / 1,6 / 3 s après l'appui, et relevé des calques plein écran (structure, styles, ce qui est au-dessus de cinq points),
// de l'élément actif, des redimensionnements et des changements de focus. Usage : node ci/diagflou/run.mjs <dossier de sortie> [liste d'adresses]
import { spawn } from 'node:child_process';
import fs from 'node:fs';
import os from 'node:os';
import path from 'node:path';

const OUT = process.argv[2] || 'diag-out';
const here = path.dirname(new URL(import.meta.url).pathname);
const root = path.join(here, '../..');
const sleep = ms => new Promise(r => setTimeout(r, ms));
fs.mkdirSync(OUT, { recursive: true });
const logLines = [];
function log(...a) { const s = a.map(x => typeof x === 'string' ? x : JSON.stringify(x)).join(' '); console.log(s); logLines.push(s); }

const SITES = (process.argv[3] ? process.argv[3].split(',') : [
  'https://rimu-scans.com/',
  'https://rimu-scans.com/manga/overgeared',
  'https://rimu-scans.com/read/murim-psychopath/1',
  'https://mangas-origines.fr/',
  'https://mangas-origines.fr/oeuvre/831-the-beginning-after-the-end/',
  'https://mangas-origines.fr/oeuvre/831-the-beginning-after-the-end/chapitre-1/',
]);
const VARIANTS = (process.env.VARIANTS || 'chrome,barres,clavier').split(',');
const MAX_CANDS = +(process.env.MAX_CANDS || 4);

// ---------- scripts de l'application (extraits des sources : ce sont bien ceux qui sont livrés) ----------
const guardJs = /val JS: String = """([\s\S]*?)"""/.exec(fs.readFileSync(path.join(root, 'app/src/main/kotlin/app/manhwa/AdGuardScript.kt'), 'utf8'))[1];
const pageJs = /val INJECT = """([\s\S]*?)"""/.exec(fs.readFileSync(path.join(root, 'app/src/main/kotlin/app/manhwa/Overlay.kt'), 'utf8'))[1];
// faux pont « AndroidMT » : ce que l'application ferait est renvoyé au banc d'essai
const bridgeJs = `(function(){ if (window.AndroidMT) return; function b(o){ try { __diag(JSON.stringify(o)); } catch(e){} }
window.AndroidMT = { adsOn: function(){ return true; }, cosmeticCss: function(){ return ''; }, adBlocked: function(k,u){ b({t:'bloque', k:k, u:String(u).slice(0,120)}); },
  genuineLink: function(){}, wall: function(s){ b({t:'mur', v:s}); }, wasBlocked: function(){ return false; },
  onTap: function(){ b({t:'tap'}); }, onScrollDir: function(d){ b({t:'sens', bas:!!d}); }, onProgress: function(){}, onBottom: function(){}, onViewport: function(){},
  onPeek: function(){}, onPeekEmpty: function(){}, onPeekGone: function(){}, onErase: function(){}, onDiscard: function(){}, onImagesChanged: function(){}, onB64: function(){} };
})();`;
// suivi dans la page : redimensionnements, focus, appuis (horodatés depuis l'appui du banc d'essai)
const traceJs = `(function(){ if (window.__dt) return; var T = window.__dt = {t0: performance.now(), ev: []};
function d(el){ if (!el || !el.tagName) return String(el); var s = el.tagName.toLowerCase(); if (el.id) s += '#' + el.id; var c = typeof el.className === 'string' ? el.className : (el.className && el.className.baseVal) || ''; if (c.trim()) s += '.' + c.trim().split(/\\s+/).slice(0,4).join('.'); return s.slice(0,100); }
function add(k, x){ T.ev.push({ms: Math.round(performance.now() - T.t0), k: k, x: x}); if (T.ev.length > 300) T.ev.shift(); }
window.addEventListener('resize', function(){ add('resize', innerWidth + 'x' + innerHeight); });
if (window.visualViewport) visualViewport.addEventListener('resize', function(){ add('vv', Math.round(visualViewport.width) + 'x' + Math.round(visualViewport.height)); });
document.addEventListener('focusin', function(e){ add('focusin', d(e.target)); }, true);
document.addEventListener('focusout', function(e){ add('focusout', d(e.target)); }, true);
['touchstart','touchend','click'].forEach(function(n){ document.addEventListener(n, function(e){ add(n, d(e.target) + (e.defaultPrevented ? ' (empêché)' : '')); }, true); });
window.addEventListener('blur', function(){ add('window-blur', ''); });
window.addEventListener('error', function(e){ add('erreur', String(e.message).slice(0,200)); });
window.addEventListener('unhandledrejection', function(e){ add('promesse', String(e.reason && (e.reason.message || e.reason)).slice(0,200)); });
try { new MutationObserver(function(ms){ for (var i = 0; i < ms.length; i++) { var m = ms[i]; for (var j = 0; j < m.addedNodes.length; j++) { var n = m.addedNodes[j]; if (n.nodeType === 1) { try { var cs = getComputedStyle(n); if (cs.position === 'fixed' || /blur/.test(cs.backdropFilter + cs.filter)) add('ajout', d(n) + ' ' + cs.position); } catch(e){} } } if (m.type === 'attributes' && (m.target === document.body || m.target === document.documentElement)) add('attr', d(m.target) + ' ' + m.attributeName + '=' + String(m.target.getAttribute(m.attributeName)).slice(0,80)); } }).observe(document.documentElement, {childList:true, subtree:true, attributes:true, attributeFilter:['class','style','data-state','aria-hidden']}); } catch(e){}
})();`;
// relevé des calques plein écran et de ce qui est au-dessus de cinq points
const dumpJs = `(function(){
function own(el){ var s = ''; for (var i = 0; i < el.childNodes.length; i++) if (el.childNodes[i].nodeType === 3) s += el.childNodes[i].textContent; return s.replace(/\\s+/g,' ').trim().slice(0,50); }
function d(el){ if (!el || !el.tagName) return null; var cs = getComputedStyle(el), r = el.getBoundingClientRect(); var c = typeof el.className === 'string' ? el.className : (el.className && el.className.baseVal) || '';
  return {tag: el.tagName.toLowerCase(), id: el.id || undefined, cls: c.trim().slice(0,160) || undefined, r: [Math.round(r.left), Math.round(r.top), Math.round(r.width), Math.round(r.height)],
    pos: cs.position, disp: cs.display, vis: cs.visibility === 'visible' ? undefined : cs.visibility, op: cs.opacity === '1' ? undefined : cs.opacity, tr: cs.transform === 'none' ? undefined : cs.transform,
    pe: cs.pointerEvents === 'auto' ? undefined : cs.pointerEvents, z: cs.zIndex === 'auto' ? undefined : cs.zIndex, bf: cs.backdropFilter === 'none' ? undefined : cs.backdropFilter,
    fi: cs.filter === 'none' ? undefined : cs.filter, bg: /rgba?\\(0, 0, 0, 0\\)|transparent/.test(cs.backgroundColor) ? undefined : cs.backgroundColor, clip: cs.clipPath === 'none' ? undefined : cs.clipPath,
    anim: cs.animationName === 'none' ? undefined : cs.animationName + ' ' + cs.animationDuration + ' ' + cs.animationPlayState, trans: cs.transitionDuration === '0s' ? undefined : cs.transitionProperty.slice(0,60) + ' ' + cs.transitionDuration,
    txt: own(el) || undefined, ph: el.getAttribute && el.getAttribute('placeholder') || undefined, role: el.getAttribute && el.getAttribute('role') || undefined, st: el.getAttribute && el.getAttribute('data-state') || undefined, n: el.children.length}; }
var budget = 400;
function tree(el, depth){ var o = d(el); if (--budget < 0) return o; if (depth < 7 && el.children.length) { o.k = []; for (var i = 0; i < el.children.length && i < 30; i++) o.k.push(tree(el.children[i], depth + 1)); } return o; }
var vw = innerWidth, vh = innerHeight, layers = [], seen = new Set();
var all = document.querySelectorAll('body *');
for (var i = 0; i < all.length; i++) { var el = all[i]; var cs = getComputedStyle(el); var blur = /blur\\(\\s*[1-9]/.test(cs.backdropFilter + ' ' + cs.filter);
  if (cs.position !== 'fixed' && !blur) continue; if (cs.display === 'none') continue; var r = el.getBoundingClientRect();
  if (!blur && r.width * r.height < vw * vh * 0.3) continue;
  var p = el.parentElement, inside = false; while (p) { if (seen.has(p)) { inside = true; break; } p = p.parentElement; } if (inside) continue;
  seen.add(el); layers.push(tree(el, 0)); if (layers.length >= 6) break; }
var pts = {}; [[0.5,0.5],[0.5,0.15],[0.5,0.3],[0.5,0.8],[0.2,0.5],[0.8,0.5]].forEach(function(q){ var l = document.elementsFromPoint(vw*q[0], vh*q[1]).slice(0,5).map(function(e){ var x = d(e); return x.tag + (x.id ? '#' + x.id : '') + (x.cls ? '.' + x.cls.split(/\\s+/).slice(0,5).join('.') : ''); }); pts[q.join(',')] = l; });
var a = document.activeElement, v = window.visualViewport, b = document.body, h = document.documentElement;
return JSON.stringify({vw: vw, vh: vh, sy: Math.round(scrollY), vv: v ? [Math.round(v.width), Math.round(v.height), Math.round(v.offsetTop), Math.round(v.pageTop), v.scale] : null,
  actif: a ? d(a) : null, corps: {ov: getComputedStyle(b).overflow, pos: getComputedStyle(b).position, top: b.style.top || undefined, cls: (b.className || '').slice(0,120), style: (b.getAttribute('style') || '').slice(0,160)},
  html: {ov: getComputedStyle(h).overflow, cls: (h.className || '').slice(0,120), style: (h.getAttribute('style') || '').slice(0,160)}, calques: layers, points: pts,
  dialogs: document.querySelectorAll('dialog[open]').length, evenements: window.__dt ? window.__dt.ev : null});
})()`;
// commandes de recherche et de liste des chapitres : candidates à toucher
const findJs = `(function(){
var re = /search|recherch|cherch|loupe|chapitr|chapter|liste|episode|épisode|sommaire/i, out = [];
function path(el){ var p = []; while (el && el.nodeType === 1 && el !== document.documentElement) { var i = 1, s = el; while ((s = s.previousElementSibling)) if (s.tagName === el.tagName) i++; p.unshift(el.tagName.toLowerCase() + ':nth-of-type(' + i + ')'); el = el.parentElement; } return 'html > ' + p.join(' > '); }
function own(el){ var s = ''; for (var i = 0; i < el.childNodes.length; i++) if (el.childNodes[i].nodeType === 3) s += el.childNodes[i].textContent; return s.replace(/\\s+/g,' ').trim(); }
function interactiveForApp(el){ while (el && el !== document.body && el !== document.documentElement) { var tn = el.tagName; if (tn === 'A' || tn === 'BUTTON' || tn === 'INPUT' || tn === 'TEXTAREA' || tn === 'SELECT' || tn === 'VIDEO' || tn === 'LABEL' || el.onclick) return tn.toLowerCase();
  var role = el.getAttribute && el.getAttribute('role'); if (role && /^(button|link|menuitem|tab|option|switch|checkbox|radio|combobox|searchbox|textbox|search|dialog)$/.test(role)) return 'role=' + role;
  if (el.isContentEditable || (el.hasAttribute && (el.hasAttribute('tabindex') || el.hasAttribute('aria-haspopup') || el.hasAttribute('aria-expanded') || el.hasAttribute('aria-controls')))) return 'attribut';
  try { if (getComputedStyle(el).cursor === 'pointer') return 'curseur'; } catch(e){} el = el.parentElement; } return null; }
var els = document.querySelectorAll('a, button, input, select, textarea, [role], [onclick], [tabindex], label, svg, i, span, div, li');
for (var i = 0; i < els.length; i++) { var el = els[i]; var r = el.getBoundingClientRect(); if (r.width < 8 || r.height < 8 || r.width > innerWidth * 0.98 && r.height > 120) continue;
  var cs = getComputedStyle(el); if (cs.display === 'none' || cs.visibility === 'hidden' || +cs.opacity < 0.05) continue;
  var c = typeof el.className === 'string' ? el.className : (el.className && el.className.baseVal) || '';
  var at = [el.getAttribute('aria-label'), el.getAttribute('title'), el.getAttribute('placeholder'), el.getAttribute('name'), el.id, c, el.getAttribute('data-target'), el.getAttribute('data-bs-target'), el.getAttribute('type')].filter(Boolean).join(' ');
  var t = own(el).slice(0, 60), href = el.getAttribute('href') || '';
  if (!re.test(t + ' ' + at + ' ' + (/[?&]s=|search|recherch/i.test(href) ? href : ''))) continue;
  if (el.tagName === 'A' && /chapitre-\\d|chapter-\\d|\\/\\d+\\/?$/.test(href)) continue;
  var kind = /search|recherch|cherch|loupe/i.test(t + ' ' + at + ' ' + href) ? 'recherche' : 'chapitres';
  out.push({path: path(el), tag: el.tagName.toLowerCase(), kind: kind, txt: t, attrs: at.slice(0,140), href: href.slice(0,100), r: [Math.round(r.left), Math.round(r.top + scrollY), Math.round(r.width), Math.round(r.height)], app: interactiveForApp(el)}); }
// une commande par endroit : on garde la plus englobante qui contient le même point
var kept = [];
out.sort(function(a, b){ return (a.kind === 'recherche' ? 0 : 1) - (b.kind === 'recherche' ? 0 : 1) || a.r[1] - b.r[1]; });
for (var j = 0; j < out.length; j++) { var o = out[j], cx = o.r[0] + o.r[2] / 2, cy = o.r[1] + o.r[3] / 2, dup = false;
  for (var k = 0; k < kept.length; k++) { var q = kept[k]; if (Math.abs(q.r[0] + q.r[2] / 2 - cx) < 30 && Math.abs(q.r[1] + q.r[3] / 2 - cy) < 30) { dup = true; break; } } if (!dup) kept.push(o); }
return JSON.stringify({candidats: kept.slice(0, 12), titre: document.title, scripts: Array.prototype.map.call(document.scripts, function(s){ return s.src; }).filter(Boolean).slice(0, 40),
  vt: Array.prototype.some.call(document.styleSheets, function(ss){ try { return Array.prototype.some.call(ss.cssRules, function(r){ return /view-transition/.test(r.cssText); }); } catch(e) { return false; } }),
  generateur: (document.querySelector('meta[name=generator]') || {}).content || '', next: !!window.__NEXT_DATA__ || !!document.querySelector('script[src*="/_next/"]')});
})()`;

// ---------- Chrome ----------
const profile = fs.mkdtempSync(path.join(os.tmpdir(), 'diagflou-'));
const port = 9400 + Math.floor(Math.random() * 400);
const chrome = spawn(process.env.CHROME || 'google-chrome', ['--headless=new', '--no-sandbox', '--disable-gpu', '--disable-dev-shm-usage', `--remote-debugging-port=${port}`,
  `--user-data-dir=${profile}`, '--window-size=360,792', '--lang=fr-FR', '--disable-blink-features=AutomationControlled', 'about:blank'], { stdio: 'ignore' });
let targets = [];
for (let i = 0; i < 80; i++) { try { targets = await (await fetch(`http://127.0.0.1:${port}/json`)).json(); if (targets.some(t => t.type === 'page')) break; } catch (e) { /* pas prêt */ } await sleep(250); }
const version = await (await fetch(`http://127.0.0.1:${port}/json/version`)).json();
const major = (/Chrome\/(\d+)/.exec(version.Browser || '') || [])[1] || '140';
log('navigateur', version.Browser);
const ws = new WebSocket(targets.find(t => t.type === 'page').webSocketDebuggerUrl);
await new Promise(r => ws.addEventListener('open', r));
let id = 0; const pending = new Map(); const handlers = new Map();
ws.addEventListener('message', e => { const m = JSON.parse(e.data); if (m.id && pending.has(m.id)) { pending.get(m.id)(m); pending.delete(m.id); } else if (m.method && handlers.has(m.method)) handlers.get(m.method)(m.params); });
const send = (method, params = {}) => new Promise(r => { const i = ++id; pending.set(i, r); ws.send(JSON.stringify({ id: i, method, params })); });
const ev = async (expr, timeout = 8000) => {
  const r = await Promise.race([send('Runtime.evaluate', { expression: expr, returnByValue: true, awaitPromise: true }), sleep(timeout).then(() => ({ result: { exceptionDetails: { text: 'délai' } } }))]);
  if (!r.result || r.result.exceptionDetails) return null; return r.result.result && r.result.result.value; };
await send('Page.enable'); await send('Runtime.enable'); await send('Network.enable'); await send('Log.enable');
await send('Runtime.addBinding', { name: '__diag' });
const UA_WV = `Mozilla/5.0 (Linux; Android 16; V2505A Build/BP2A.250605.031; wv) AppleWebKit/537.36 (KHTML, like Gecko) Version/4.0 Chrome/${major}.0.0.0 Mobile Safari/537.36`;
const UA_CHROME = `Mozilla/5.0 (Linux; Android 16; K) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/${major}.0.0.0 Mobile Safari/537.36`;

// hauteurs de la page dans l'application (téléphone de 360 × 792 dp) : barres sorties, barres rangées, avec le clavier
const H = { barres: 615, rangees: 754, clavier: 280, nav: 83 };
const state = { variant: 'chrome', barsHidden: false, kbd: false, lastBars: 0, tapAt: 0, events: [] };
async function applySize() {
  let h = state.barsHidden ? H.rangees : H.barres;
  if (state.kbd) h = (state.barsHidden ? H.rangees : H.barres + H.nav) - H.clavier;
  await send('Emulation.setDeviceMetricsOverride', { width: 360, height: h, deviceScaleFactor: 2, mobile: true });
  state.events.push({ ms: Date.now() - state.tapAt, k: 'taille', h });
}
handlers.set('Runtime.bindingCalled', async p => {
  if (p.name !== '__diag') return;
  let o; try { o = JSON.parse(p.payload); } catch (e) { return; }
  if (state.variant === 'chrome') return;
  state.events.push({ ms: Date.now() - state.tapAt, k: 'app', o });
  // l'application : un appui simple sur la page range ou ressort les barres ; le sens du défilement aussi (pas dans la demi-seconde qui suit un changement)
  if (o.t === 'tap') { state.barsHidden = !state.barsHidden; state.lastBars = Date.now(); await applySize(); }
  if (o.t === 'sens' && Date.now() - state.lastBars > 500 && state.barsHidden !== o.bas) { state.barsHidden = o.bas; state.lastBars = Date.now(); await applySize(); }
});
const consoleErr = [];
handlers.set('Runtime.exceptionThrown', p => consoleErr.push({ ms: Date.now() - state.tapAt, e: ((p.exceptionDetails.exception && p.exceptionDetails.exception.description) || p.exceptionDetails.text || '').slice(0, 300) }));
handlers.set('Log.entryAdded', p => { if (p.entry.level === 'error') consoleErr.push({ ms: Date.now() - state.tapAt, e: (p.entry.text || '').slice(0, 300), u: (p.entry.url || '').slice(0, 120) }); });
handlers.set('Runtime.consoleAPICalled', p => { if (p.type === 'error') consoleErr.push({ ms: Date.now() - state.tapAt, e: p.args.map(a => a.value || a.description || '').join(' ').slice(0, 300) }); });
// publicités bloquées dans les variantes « application » (les adresses vues dans les journaux de l'utilisateur)
const BLOCK = ['pemsrv.com', 'relieved-understanding.com', 'googletagmanager.com', 'google-analytics.com', 'analytics.google.com', 'doubleclick.net', 'googlesyndication.com', 'adtrafficquality.google', 'popads', 'propellerads', 'exoclick', 'a-ads.com', 'histats.com', 'disqusads'];
handlers.set('Fetch.requestPaused', async p => {
  const t = p.resourceType === 'Script' ? 'application/javascript' : p.resourceType === 'Stylesheet' ? 'text/css' : 'text/plain';
  await send('Fetch.fulfillRequest', { requestId: p.requestId, responseCode: 200, responseHeaders: [{ name: 'content-type', value: t }, { name: 'access-control-allow-origin', value: '*' }], body: '' });
});
// le clavier : un champ qui prend le focus après l'appui ouvre le clavier, qui redimensionne la page ; il se ferme quand le champ perd le focus
let kbdTimer = null;
async function watchKeyboard() {
  if (state.variant !== 'clavier') return;
  const r = await ev(`(function(){ var a = document.activeElement; return !!(a && (a.tagName === 'INPUT' && !/^(button|submit|checkbox|radio|range|color|file|image|reset)$/i.test(a.type) || a.tagName === 'TEXTAREA' || a.isContentEditable)); })()`, 2000);
  if (r && !state.kbd && Date.now() - state.tapAt < 5000) { state.kbd = true; await applySize(); }
  else if (!r && state.kbd) { state.kbd = false; await applySize(); }
}

let scriptIds = [];
async function setVariant(v) {
  state.variant = v;
  for (const s of scriptIds) await send('Page.removeScriptToEvaluateOnNewDocument', { identifier: s });
  scriptIds = [];
  await send('Emulation.setUserAgentOverride', { userAgent: v === 'chrome' ? UA_CHROME : UA_WV, acceptLanguage: 'fr-FR,fr;q=0.9',
    userAgentMetadata: { brands: [{ brand: v === 'chrome' ? 'Google Chrome' : 'Android WebView', version: major }, { brand: 'Chromium', version: major }, { brand: 'Not.A/Brand', version: '99' }],
      fullVersion: `${major}.0.0.0`, platform: 'Android', platformVersion: '16.0.0', architecture: '', model: 'V2505A', mobile: true } });
  await send('Emulation.setTouchEmulationEnabled', { enabled: true, maxTouchPoints: 5 });
  if (v === 'chrome') { await send('Fetch.disable'); }
  else {
    for (const s of [bridgeJs, guardJs]) scriptIds.push((await send('Page.addScriptToEvaluateOnNewDocument', { source: s })).result.identifier);
    await send('Fetch.enable', { patterns: BLOCK.map(h => ({ urlPattern: `*${h}*` })) });
  }
  scriptIds.push((await send('Page.addScriptToEvaluateOnNewDocument', { source: traceJs })).result.identifier);
}
async function open(url) {
  state.barsHidden = false; state.kbd = false; await applySize();
  const loaded = new Promise(r => { handlers.set('Page.loadEventFired', () => r(true)); });
  await send('Page.navigate', { url });
  await Promise.race([loaded, sleep(25000)]);
  // contrôle de Cloudflare : on attend qu'il laisse passer
  for (let i = 0; i < 20; i++) { const t = await ev('document.title', 3000); if (!/just a moment|un instant|attention required|checking/i.test(t || '')) break; await sleep(1500); }
  await sleep(2500);
  if (state.variant !== 'chrome') await ev(pageJs + ';window.__mt&&window.__mt.motion(true)');
}
let shotN = 0;
async function shot(dir, name) {
  const r = await send('Page.captureScreenshot', { format: 'jpeg', quality: 55 });
  if (r.result && r.result.data) fs.writeFileSync(path.join(dir, `${String(++shotN).padStart(3, '0')}-${name}.jpg`), Buffer.from(r.result.data, 'base64'));
}
async function tap(x, y) {
  await send('Input.dispatchTouchEvent', { type: 'touchStart', touchPoints: [{ x, y, radiusX: 3, radiusY: 3, force: 1, id: 1 }] });
  await sleep(70);
  await send('Input.dispatchTouchEvent', { type: 'touchEnd', touchPoints: [] });
}

const summary = [];
try {
  for (const url of SITES) {
    const site = url.replace(/^https?:\/\//, '').replace(/[^a-z0-9]+/gi, '_').replace(/_+$/, '');
    const sdir = path.join(OUT, site); fs.mkdirSync(sdir, { recursive: true });
    await setVariant('chrome');
    await open(url);
    const info = JSON.parse(await ev(findJs, 10000) || '{}');
    fs.writeFileSync(path.join(sdir, 'candidats.json'), JSON.stringify(info, null, 1));
    await shot(sdir, 'chargee');
    log(`\n=== ${url} : « ${info.titre} » ; ${(info.candidats || []).length} commande(s) ; Next.js ${info.next} ; @view-transition ${info.vt} ; ${info.generateur}`);
    for (const c of (info.candidats || []).slice(0, 12)) log(`   - ${c.kind} ${c.tag} « ${c.txt} » [${c.attrs}] ${c.r} ; vue comme commande par l'appli : ${c.app || 'NON (un appui range/ressort les barres)'}`);
    const cands = (info.candidats || []).slice(0, MAX_CANDS);
    for (let ci = 0; ci < cands.length; ci++) {
      const c = cands[ci];
      for (const v of VARIANTS) {
        const dir = path.join(sdir, `c${ci}-${c.kind}-${v}`); fs.mkdirSync(dir, { recursive: true });
        try {
          await setVariant(v); consoleErr.length = 0; state.events = [];
          await open(url);
          // la commande, remise en vue si besoin, et touchée en son centre
          const pos = JSON.parse(await ev(`(function(){ var el = document.querySelector(${JSON.stringify(c.path)}); if (!el) return 'null';
            var r = el.getBoundingClientRect(); if (r.top < 60 || r.bottom > innerHeight - 60) { el.scrollIntoView({block:'center'}); r = el.getBoundingClientRect(); }
            if (window.__dt) { window.__dt.t0 = performance.now(); window.__dt.ev = []; } return JSON.stringify([r.left + r.width / 2, r.top + r.height / 2, r.width, r.height]); })()`) || 'null');
          if (!pos) { log(`   [${v}] commande ${ci} introuvable après rechargement`); continue; }
          await sleep(900);
          await shot(dir, 'avant');
          state.events = []; state.tapAt = Date.now();
          await tap(pos[0], pos[1]);
          const dumps = {};
          for (const ms of [200, 700, 1600, 3000]) {
            const wait = ms - (Date.now() - state.tapAt); if (wait > 0) await sleep(wait);
            await watchKeyboard();
            dumps[ms] = JSON.parse(await ev(dumpJs, 6000) || 'null');
            await shot(dir, `${ms}ms`);
          }
          // ce qu'un appui « ailleurs » donne ensuite (fermeture ?)
          const html = await ev(`(function(){ var best = null; document.querySelectorAll('body *').forEach(function(el){ var cs = getComputedStyle(el); if ((cs.position === 'fixed' || /blur/.test(cs.backdropFilter)) && cs.display !== 'none') { var r = el.getBoundingClientRect(); if (r.width * r.height > innerWidth * innerHeight * 0.5 && (!best || best.contains(el) === false && el.contains(best))) best = el; if (!best) best = el; } }); return best ? best.outerHTML.slice(0, 40000) : ''; })()`, 6000);
          if (html) fs.writeFileSync(path.join(dir, 'calque.html'), html);
          fs.writeFileSync(path.join(dir, 'releve.json'), JSON.stringify({ url, commande: c, variante: v, tap: pos, app: state.events, erreurs: consoleErr.slice(0, 40), releves: dumps }, null, 1));
          const d3 = dumps[3000] || {};
          const line = `   [${v}] ${c.kind} « ${c.txt || c.attrs.slice(0, 30)} » → 3 s : actif=${d3.actif ? d3.actif.tag + (d3.actif.cls ? '.' + d3.actif.cls.split(/\s+/).slice(0, 3).join('.') : '') + ' ' + d3.actif.r : '-'} ; corps ${d3.corps && d3.corps.ov} ; calques ${(d3.calques || []).map(l => l.tag + (l.cls ? '.' + l.cls.split(/\s+/).slice(0, 4).join('.') : '') + ' ' + l.r + (l.bf ? ' flou ' + l.bf : '')).join(' | ') || 'aucun'} ; centre=${d3.points ? (d3.points['0.5,0.5'] || [])[0] : '-'} ; taille ${d3.vw}x${d3.vh} ; appli ${state.events.map(e => e.k === 'taille' ? `${e.ms}ms:${e.h}` : e.o ? `${e.ms}ms:${e.o.t}` : '').filter(Boolean).join(',')} ; erreurs ${consoleErr.length}`;
          log(line); summary.push(line);
        } catch (e) { log(`   [${v}] échec : ${e && e.stack || e}`); }
      }
    }
  }
} finally {
  fs.writeFileSync(path.join(OUT, 'resume.txt'), logLines.join('\n'));
  try { ws.close(); } catch (e) { /* fermé */ }
  chrome.kill(); await sleep(500);
  try { fs.rmSync(profile, { recursive: true, force: true }); } catch (e) { /* sans importance */ }
}
process.exit(0);
