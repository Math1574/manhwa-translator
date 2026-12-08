// Banc d'essai des scripts injectés dans les pages, dans un vrai Chrome sans fenêtre (écran de téléphone, toucher). Les scripts sont extraits des sources Kotlin : ce sont
// bien ceux qui sont livrés. Avec un faux pont `AndroidMT`, il vérifie :
//   - script de garde (AdGuardScript.kt) : les transitions animées (View Transitions) rappellent le site, tiennent leurs promesses et ne figent plus la page ;
//   - script de page (Overlay.kt, PageScript) : un appui simple sur la page montre ou masque les barres de l'application, mais pas un appui auquel le site répond
//     (sa recherche ou sa liste des chapitres qui s'ouvre, sa fenêtre qui se ferme, ses commandes fixes, ses icônes, un champ qui a le focus) ; le clavier est
//     demandé quand le site met le curseur dans un champ juste après un appui (comme Chrome), jamais sans appui ;
//   - journal de bug (même script) : rien n'est envoyé tant qu'il est coupé ; activé, chaque appui est noté avec sa décision et sa raison, la fenêtre du site est
//     relevée, et le relevé de la page donne les hauteurs d'écran du site (50vh = moitié de la fenêtre : nulles, elles écrasaient ses fenêtres) ;
//   - la sonde qui juge si une page en erreur HTTP (503, 403…) a quelque chose à lire (`HTTP_PROBE_JS` de Controller.kt : la bannière d'erreur n'est montrée que si
//     la page est vide).
// Usage : node ci/guardjs/run.mjs   (variable CHROME : chemin du navigateur, `google-chrome` par défaut ; Node 22 ou plus). Pas branché sur la CI : à lancer à la main après une
// modification de ces scripts.
import { spawn } from 'node:child_process';
import fs from 'node:fs';
import os from 'node:os';
import path from 'node:path';
import http from 'node:http';

const sleep = ms => new Promise(r => setTimeout(r, ms));
const here = path.dirname(new URL(import.meta.url).pathname);
const src = f => fs.readFileSync(path.join(here, '../../app/src/main/kotlin/app/manhwa/', f), 'utf8');
const guardJs = /val JS: String = """([\s\S]*?)"""/.exec(src('AdGuardScript.kt'))[1];
const pageJs = /val INJECT = """([\s\S]*?)"""/.exec(src('Overlay.kt'))[1];
const probeJs = /val HTTP_PROBE_JS = """([\s\S]*?)"""/.exec(src('Controller.kt'))[1];

// ---------- pages de test ----------
const css = 'body{margin:0;font:16px sans-serif;background:#fff;color:#000}';
const head = '<!doctype html><meta charset="utf-8"><meta name=viewport content="width=device-width,initial-scale=1">';
const long = '<p>' + 'Texte de la page. '.repeat(60) + '</p>';
// fenêtre de recherche d'un site « application » : voile flou plein écran, panneau avec un champ, défilement bloqué ; ouverte par un élément sans balise de bouton
const searchJs = `<script>
function openSearch(delay){ var w = document.createElement('div'); w.id = 'ov'; w.style.cssText = 'position:fixed;inset:0;z-index:100';
  var b = document.createElement('div'); b.id = 'bk'; b.style.cssText = 'position:absolute;inset:0;background:rgba(0,0,0,.8);backdrop-filter:blur(8px)';
  b.addEventListener('click', function(){ w.remove(); document.body.style.overflow = ''; });
  var p = document.createElement('div'); p.style.cssText = 'position:relative;margin:64px 16px 0;background:#222;padding:10px';
  var i = document.createElement('input'); i.id = 'q'; i.placeholder = 'Rechercher'; p.appendChild(i); w.appendChild(b); w.appendChild(p); document.body.appendChild(w);
  document.body.style.overflow = 'hidden'; if (delay) setTimeout(function(){ i.focus(); }, delay); else i.focus(); }
document.getElementById('trig').addEventListener('click', function(){ openSearch(0); });
document.getElementById('trig2').addEventListener('click', function(){ openSearch(60); });
</script>`;
const pages = {
  'shim.html': head + `<body>${long}<script>window.res={};
var t=document.startViewTransition(function(){res.cb=(res.cb||0)+1;});
t.updateCallbackDone.then(function(){res.done=1}); t.ready.then(function(){res.ready=1}); t.finished.then(function(){res.fin=1});
var t2=document.startViewTransition({update:function(){res.cb2=1;return new Promise(function(r){setTimeout(r,50)})},types:['x']});
t2.finished.then(function(){res.fin2=1});
var t3=document.startViewTransition(function(){throw new Error('boom')}); t3.finished.catch(function(e){res.err3=String(e)});
res.sync=res.cb||0; res.hasTypes=(t.types instanceof Set); res.skip=typeof t.skipTransition;</script>`,
  'x.html': '<!doctype html><style>@view-transition{navigation:auto}</style><body><a id="go" href="y.html">aller</a>',
  'y.html': '<!doctype html><style>@view-transition{navigation:auto}</style><body>page y<script>addEventListener("pagereveal",function(e){var v=e.viewTransition;if(!v){sessionStorage.r="none";return}sessionStorage.r="transition";v.ready.then(function(){sessionStorage.r="ready"},function(x){sessionStorage.r="rejected:"+x.name})})</script>',
  // page de site : en-tête collé avec une icône, une commande « Rechercher » en div, une seconde qui met le curseur un peu après, du texte, un champ ordinaire
  'site.html': head + `<style>${css} header{position:sticky;top:0;height:56px;background:#333;display:flex;justify-content:flex-end;align-items:center;padding:0 12px}
    #trig,#trig2{margin:16px;padding:14px;background:#ddd} #txt{margin:16px} #field{display:block;margin:16px;width:80%;font-size:16px}</style><body style="min-height:2400px">
    <header><svg id="ico" width="32" height="32" viewBox="0 0 32 32"><circle cx="14" cy="14" r="9" stroke="#fff" stroke-width="3" fill="none"/></svg></header>
    <div id="trig">Rechercher une œuvre</div><div id="trig2">Liste des chapitres</div><div id="txt">${long}</div><input id="field" placeholder="Champ">${searchJs}`,
  // liseuse qui fait défiler ses pages dans un cadre fixe plein écran
  'reader.html': head + `<style>${css} #rd{position:fixed;inset:0;overflow-y:auto} #rd p{margin:16px}</style><body><div id="rd">${long}${long}</div>`,
  // page qui déclare sa propre fonction globale « open » (le script de garde ne doit pas faire échouer son script)
  'open.html': head + `<body><script>window.ok1 = 1; function open(){ return 'site'; } window.ok2 = 2;</script>`,
  // champ mis en avant par la page au chargement, sans appui
  'autofocus.html': head + `<style>${css}</style><body>${long}<input id="af" placeholder="Recherche"><script>setTimeout(function(){ document.getElementById('af').focus(); }, 300);</script>`,
};
const server = http.createServer((req, res) => {
  const body = pages[decodeURIComponent(req.url.split('?')[0]).slice(1)];
  if (body === undefined) { res.writeHead(404); res.end(); return; }
  res.writeHead(200, { 'content-type': 'text/html; charset=utf-8' }); res.end(body);
});
await new Promise(r => server.listen(0, '127.0.0.1', r));
const origin = 'http://127.0.0.1:' + server.address().port;

// ---------- Chrome ----------
const profile = fs.mkdtempSync(path.join(os.tmpdir(), 'guardjs-'));
const debugPort = 9300 + Math.floor(Math.random() * 500);
const chrome = spawn(process.env.CHROME || 'google-chrome', ['--headless=new', '--no-sandbox', '--disable-gpu', '--disable-dev-shm-usage', `--remote-debugging-port=${debugPort}`, `--user-data-dir=${profile}`, '--window-size=412,860', 'about:blank'], { stdio: 'ignore' });
let targets = [];
for (let i = 0; i < 60; i++) { try { targets = await (await fetch(`http://127.0.0.1:${debugPort}/json`)).json(); if (targets.some(t => t.type === 'page')) break; } catch (e) { /* pas encore prêt */ } await sleep(250); }
const page = targets.find(t => t.type === 'page');
if (!page) { console.error('Chrome n\'a pas démarré'); chrome.kill(); process.exit(2); }
const ws = new WebSocket(page.webSocketDebuggerUrl);
await new Promise(r => ws.addEventListener('open', r));
let id = 0; const pending = new Map();
ws.addEventListener('message', e => { const m = JSON.parse(e.data); if (m.id && pending.has(m.id)) { pending.get(m.id)(m); pending.delete(m.id); } });
const send = (method, params = {}) => new Promise(r => { const i = ++id; pending.set(i, r); ws.send(JSON.stringify({ id: i, method, params })); });
const ev = async expr => { const r = await send('Runtime.evaluate', { expression: expr, awaitPromise: true, returnByValue: true }); if (r.result.exceptionDetails) throw new Error(JSON.stringify(r.result.exceptionDetails).slice(0, 300)); return r.result.result.value; };
await send('Page.enable'); await send('Runtime.enable');
await send('Emulation.setDeviceMetricsOverride', { width: 360, height: 640, deviceScaleFactor: 2, mobile: true });
await send('Emulation.setTouchEmulationEnabled', { enabled: true, maxTouchPoints: 1 });

// faux pont de l'application : ce que les scripts lui demandent est noté
const mock = `window.__calls=[];window.__errs=[];addEventListener('error',function(e){window.__errs.push(String(e.message))});
window.AndroidMT={adsOn:function(){return true},cosmeticCss:function(){return ''},adBlocked:function(){},genuineLink:function(){},
  onTap:function(){window.__calls.push('tap')},wantKeyboard:function(){window.__calls.push('clavier')},leftField:function(){},siteWindow:function(s){(window.__sw=window.__sw||[]).push(JSON.parse(s))},
  bug:function(s){(window.__bug=window.__bug||[]).push(JSON.parse(s))},
  onScrollDir:function(){},onProgress:function(){},onBottom:function(){},
  onViewport:function(){},onPeek:function(){},onPeekEmpty:function(){},onPeekGone:function(){},onErase:function(){},onDiscard:function(){},onImagesChanged:function(){},onB64:function(){}};`;
let scriptIds = [];
async function inject(sources) {
  for (const s of scriptIds) await send('Page.removeScriptToEvaluateOnNewDocument', { identifier: s });
  scriptIds = [];
  for (const s of sources) scriptIds.push((await send('Page.addScriptToEvaluateOnNewDocument', { source: s })).result.identifier);
}
async function open(name, sources) { await inject(sources); await send('Page.navigate', { url: origin + '/' + name }); await sleep(700); }
async function tapAt(x, y) {
  await send('Input.dispatchTouchEvent', { type: 'touchStart', touchPoints: [{ x, y, radiusX: 2, radiusY: 2, force: 1, id: 1 }] });
  await sleep(60);
  await send('Input.dispatchTouchEvent', { type: 'touchEnd', touchPoints: [] });
}
async function tapEl(sel) {
  const r = JSON.parse(await ev(`JSON.stringify((function(){ var el = document.querySelector(${JSON.stringify(sel)}), r = el.getBoundingClientRect();
    if (r.top < 60 || r.top > innerHeight - 80) { el.scrollIntoView({block: 'center'}); r = el.getBoundingClientRect(); } return [r.left + r.width / 2, r.top + Math.min(r.height / 2, 30)]; })())`));
  await sleep(150); await tapAt(r[0], r[1]);
}
const calls = async () => JSON.parse(await ev('JSON.stringify(window.__calls.splice(0))'));
const results = []; let failed = 0;
function check(name, ok, detail) { results.push((ok ? 'OK     ' : 'ÉCHEC  ') + name + (ok ? '' : '  → ' + JSON.stringify(detail))); if (!ok) failed++; }

try {
  // 1. transitions animées
  await open('shim.html', [mock, guardJs]); await sleep(400);
  const j1 = JSON.parse(await ev('JSON.stringify({res:res,errs:window.__errs})'));
  check('transition : rappel appelé après le code courant, promesses tenues', j1.res.cb === 1 && j1.res.done === 1 && j1.res.ready === 1 && j1.res.fin === 1 && j1.res.sync === 0 && j1.res.hasTypes && j1.res.skip === 'function', j1);
  check('transition : objet {update, types}, rappel asynchrone', j1.res.cb2 === 1 && j1.res.fin2 === 1, j1);
  check('transition : l\'erreur du rappel arrive au site (finished rejetée)', /boom/.test(j1.res.err3 || ''), j1);
  check('transition : aucune erreur du script de garde', j1.errs.length === 0, j1);
  await open('open.html', [mock, guardJs]); await sleep(300);
  const jo = JSON.parse(await ev('JSON.stringify({ok1: window.ok1, ok2: window.ok2, open: String(window.open())})'));
  check('page qui déclare sa fonction « open » : son script s\'exécute', jo.ok1 === 1 && jo.ok2 === 2 && jo.open === 'site', jo);
  await open('shim.html', [mock]); await sleep(600);
  const w = JSON.parse(await ev('JSON.stringify({res:res})'));
  check('témoin sans garde : la vraie transition tourne (le banc d\'essai a un sens)', w.res.cb === 1, w);

  // 2. appui simple et clavier (script de page injecté comme l'application le fait, une fois la page chargée)
  async function site(name) { await open(name, [mock, guardJs]); await ev(pageJs + ';1'); await sleep(200); await calls(); }
  await site('site.html');
  await tapEl('#txt'); await sleep(600);
  check('appui sur le texte de la page : les barres bougent', JSON.stringify(await calls()) === '["tap"]', null);
  check('journal de bug coupé : le script de page n\'envoie rien', JSON.parse(await ev('JSON.stringify([(window.__bug || []).length, (window.__sw || []).length])')).join() === '0,0', null);
  await ev('window.__mt.debug(true)');
  const st = JSON.parse(await ev('window.__mt.state(true)'));
  check('journal de bug : relevé de la page (50vh = moitié de la hauteur, calques, points)', st.vh50 === Math.round(640 / 2) && st.dvh50 === st.vh50 && st.fenetre === '360x640' && Array.isArray(st.calques) && st.points.length === 5 && /^body|^div|^p|^main|^html/.test(st.actif), st);
  await tapEl('#txt'); await sleep(600); await calls();
  let bugs = JSON.parse(await ev('JSON.stringify(window.__bug.splice(0))'));
  check('journal de bug : appui sur le texte noté avec sa décision (barres)', bugs.length === 1 && bugs[0].type === 'appui' && bugs[0].decision === 'barres' && /« /.test(bugs[0].cible), bugs);
  await tapEl('#trig'); await sleep(600);
  let c = await calls();
  check('appui sur « Rechercher » (div) qui ouvre la fenêtre du site : les barres ne bougent pas, le clavier est demandé', !c.includes('tap') && c.includes('clavier'), c);
  bugs = JSON.parse(await ev('JSON.stringify(window.__bug.splice(0))'));
  check('journal de bug : l\'appui qui ouvre la fenêtre du site est noté « pour le site » avec sa raison', bugs.length === 1 && /^(pour le site|le site a répondu) \(.+\)$/.test(bugs[0].decision), bugs);
  await sleep(900);
  const sw = JSON.parse(await ev('JSON.stringify(window.__sw || [])'));
  check('fenêtre du site relevée pour le journal (voile, champ actif, défilement bloqué, état de la page)', sw.length === 1 && sw[0].fenetre && sw[0].fenetre.p === 'fixed' && sw[0].actif && sw[0].actif.t === 'input' && sw[0].corps === 'hidden' && sw[0].etat && sw[0].etat.vh50 === 320, sw);
  await tapAt(180, 500); await sleep(600);
  c = await calls(); const closed = !(await ev('!!document.getElementById("ov")'));
  check('appui sur le voile (la fenêtre du site se ferme) : les barres ne bougent pas', closed && !c.includes('tap'), { c, closed });
  await tapEl('#trig2'); await sleep(700);
  c = await calls();
  check('commande qui met le curseur un peu après (60 ms) : clavier demandé, barres immobiles', !c.includes('tap') && c.includes('clavier'), c);
  await tapAt(180, 500); await sleep(600); await calls();
  await tapEl('#ico'); await sleep(600);
  c = await calls();
  check('appui sur une icône de l\'en-tête collé du site : les barres ne bougent pas', !c.includes('tap'), c);
  await tapEl('#field'); await sleep(600); await calls();
  const fa = await ev('document.activeElement && document.activeElement.id');
  await tapEl('#txt'); await sleep(600);
  c = await calls();
  check('un champ a le focus : l\'appui sur la page ne bouge pas les barres', fa === 'field' && !c.includes('tap'), { c, fa });
  await site('reader.html');
  await tapAt(180, 300); await sleep(600);
  check('liseuse dans un cadre fixe plein écran : l\'appui sur les pages montre ou masque les barres', JSON.stringify(await calls()) === '["tap"]', null);
  await open('autofocus.html', [mock, guardJs]); await ev(pageJs + ';1'); await sleep(900);
  c = await calls(); const af = await ev('document.activeElement && document.activeElement.id');
  check('champ mis en avant par la page sans appui : pas de clavier', af === 'af' && !c.includes('clavier'), { c, af });
  await site('site.html');
  await tapEl('#txt'); await sleep(4500); await calls();
  await ev('document.getElementById("field").focus()'); await sleep(200);
  c = await calls();
  check('curseur mis par la page longtemps (4,5 s) après un appui : pas de clavier', !c.includes('clavier'), c);
  check('script de page : aucune erreur', JSON.parse(await ev('JSON.stringify(window.__errs)')).length === 0, await ev('JSON.stringify(window.__errs)'));

  // 3. transition entre deux pages (@view-transition)
  await open('x.html', [mock, guardJs]); await ev(`document.getElementById('go').click()`); await sleep(1200);
  const r = await ev('sessionStorage.r'); check('entre pages avec la garde : transition abandonnée', /^(rejected:|none)/.test(r || ''), r);
  await open('x.html', []); await ev(`document.getElementById('go').click()`); await sleep(1200);
  check('témoin sans garde : la transition entre pages tourne', (await ev('sessionStorage.r')) === 'ready', null);

  // 4. page en erreur HTTP : a-t-elle quelque chose à lire ? (1 : oui, pas de bannière ; 0 : vide, bannière)
  const imgs = n => '<img width=10 height=10 src="data:image/gif;base64,R0lGODlhAQABAAAAACw=">'.repeat(n);
  const links = Array.from({ length: 20 }, (_, i) => `<a href="/c${i}">Chapitre ${i}</a>`).join(' ');
  const judged = [
    ['page pleine de texte', `<body><p>${'Un long texte de page. '.repeat(30)}</p>`, 1],
    ['page avec 20 liens', `<body>${links}`, 1],
    ['page vide', '<body></body>', 0],
    ['503 nginx', '<title>503 Service Temporarily Unavailable</title><body><center><h1>503 Service Temporarily Unavailable</h1></center><hr><center>nginx</center>', 0],
    ['contrôle Cloudflare « Just a moment »', '<title>Just a moment...</title><body><h2>Vérification en cours</h2>', 1],
    ['contrôle Cloudflare « Un instant… »', '<title>Un instant…</title><body><p>Vérification</p>', 1],
    ['page d\'erreur Cloudflare (cf-wrapper)', '<title>Error 1020</title><body><div id="cf-wrapper"><h1>Access denied</h1></div>', 1],
    ['trois images et un peu de texte', `<body>${imgs(3)}<p>${'mot '.repeat(25)}</p>`, 1],
    ['trois images sans texte', `<body>${imgs(3)}`, 0],
  ];
  await inject([]);
  for (const [name, html, want] of judged) {
    await send('Page.navigate', { url: 'data:text/html;charset=utf-8,' + encodeURIComponent(html) }); await sleep(500);
    const got = (await send('Runtime.evaluate', { expression: probeJs, returnByValue: true })).result.result.value;
    check('erreur HTTP, ' + name + ' : ' + (want ? 'pas de bannière' : 'bannière'), got === want, got);
  }
} finally {
  console.log(results.join('\n')); console.log(failed ? `\n${failed} ÉCHEC(S)` : '\ntout est bon');
  try { ws.close(); } catch (e) { /* déjà fermé */ }
  chrome.kill(); server.close(); await sleep(400);
  try { fs.rmSync(profile, { recursive: true, force: true }); } catch (e) { /* Chrome finit d'écrire : sans importance */ }
}
process.exit(failed ? 1 : 0);
