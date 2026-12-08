// Banc d'essai du script de garde (app/src/main/kotlin/app/manhwa/AdGuardScript.kt) dans un vrai Chrome sans fenêtre.
// Il extrait le script du source Kotlin (c'est donc bien celui qui est livré), le joue sur des pages de test avec un faux pont `AndroidMT`, et vérifie :
//   - les transitions animées (View Transitions) : le rappel du site est appelé, ses promesses tenues, et plus rien ne fige la page ;
//   - les écrans flous ou voilés sans rien dessus (mur vide, flou resté sur la page, fenêtre native vide) : retirés ou remis nets, après trois contrôles de suite ;
//   - les vraies fenêtres (menu, recherche, liste de chapitres, fenêtre native avec contenu), les pages sombres et les pages de chargement : laissées telles quelles.
// Il vérifie aussi le script qui juge si une page en erreur HTTP (503, 403…) a quelque chose à lire (`HTTP_PROBE_JS` de Controller.kt : la bannière d'erreur n'est montrée que si la page est vide).
// Usage : node ci/guardjs/run.mjs   (variable CHROME : chemin du navigateur, `google-chrome` par défaut ; Node 22 ou plus). Pas branché sur la CI : à lancer à la main après une
// modification du script de garde.
import { spawn } from 'node:child_process';
import fs from 'node:fs';
import os from 'node:os';
import path from 'node:path';
import http from 'node:http';

const sleep = ms => new Promise(r => setTimeout(r, ms));
const here = path.dirname(new URL(import.meta.url).pathname);
const src = fs.readFileSync(path.join(here, '../../app/src/main/kotlin/app/manhwa/AdGuardScript.kt'), 'utf8');
const real = /val JS: String = """([\s\S]*?)"""/.exec(src)[1];
const probeJs = /val HTTP_PROBE_JS = """([\s\S]*?)"""/.exec(fs.readFileSync(path.join(here, '../../app/src/main/kotlin/app/manhwa/Controller.kt'), 'utf8'))[1];
const fast = real.replace('[800, 2400, 4500]', '[80, 240, 450]');      // mêmes contrôles, délais divisés par dix, pour la plupart des scénarios
if (fast === real) throw new Error('les délais des contrôles ont changé : adapter ce banc d\'essai');

// ---------- pages de test ----------
const css = 'body{margin:0;font:16px sans-serif;background:#fff;color:#000}';
const head = '<!doctype html><meta name=viewport content="width=device-width,initial-scale=1">';
const long = '<p>' + 'Texte de la page. '.repeat(60) + '</p>';
const veil = '#veil{position:fixed;inset:0;background:rgba(0,0,0,.6);backdrop-filter:blur(8px);z-index:9999}';
const tall = "<body style='min-height:200vh'>";
const pages = {
  'shim.html': head + `<body>${long}<script>window.res={};
var t=document.startViewTransition(function(){res.cb=(res.cb||0)+1;});
t.updateCallbackDone.then(function(){res.done=1}); t.ready.then(function(){res.ready=1}); t.finished.then(function(){res.fin=1});
var t2=document.startViewTransition({update:function(){res.cb2=1;return new Promise(function(r){setTimeout(r,50)})},types:['x']});
t2.finished.then(function(){res.fin2=1});
var t3=document.startViewTransition(function(){throw new Error('boom')}); t3.finished.catch(function(e){res.err3=String(e)});
res.sync=res.cb||0; res.hasTypes=(t.types instanceof Set); res.skip=typeof t.skipTransition;</script>`,
  'wall.html': head + `<style>${css} ${veil}</style>${tall}${long}<div id=veil></div>`,
  'modal.html': head + `<style>${css} ${veil} #dlg{position:fixed;left:10%;right:10%;top:25%;height:50%;background:#fff;z-index:10000;padding:12px}</style><body>${long}<div id=veil></div><div id=dlg><input id=q placeholder='Rechercher'><p>Résultats</p></div>`,
  'modal-wrap.html': head + `<style>${css} ${veil} #dlg{margin:60px auto;width:80%;background:#fff;padding:12px}</style><body>${long}<div id=veil><div id=dlg><input id=q><p>Chapitres : 1 2 3</p></div></div>`,
  'bodyblur.html': head + `<style>${css} body{filter:blur(6px)}</style>${tall}${long}`,
  'bodyblur-short.html': head + '<style>body{margin:0;font:16px sans-serif;filter:blur(6px)}</style><body><p>Court</p>',
  'blur0.html': head + `<style>${css} body{filter:blur(0px)}</style>${tall}${long}`,
  'wrapblur-modal.html': head + `<style>${css} #page{filter:blur(6px)} #dlg{position:fixed;left:5%;right:5%;top:20%;height:60%;background:#fff;z-index:10}</style>${tall}<div id=page>${long}</div><div id=dlg><input><p>Recherche</p></div>`,
  'wrapblur-dead.html': head + `<style>${css} #page{filter:blur(6px)}</style>${tall}<div id=page>${long}</div>`,
  'dialog-dead.html': head + `<style>${css} dialog{border:0;padding:0;background:transparent;width:0;height:0} dialog::backdrop{background:rgba(0,0,0,.5);backdrop-filter:blur(8px)}</style><body>${long}<dialog id=d></dialog><script>document.getElementById('d').showModal()</script>`,
  'dialog-live.html': head + `<style>${css} dialog{width:80%;padding:12px} dialog::backdrop{background:rgba(0,0,0,.5);backdrop-filter:blur(8px)}</style><body>${long}<dialog id=d><input><p>Recherche</p></dialog><script>document.getElementById('d').showModal()</script>`,
  'dark.html': head + `<style>body{margin:0;font:16px sans-serif;background:#111;color:#eee} #app{position:absolute;top:0;left:0;width:100%;min-height:100vh;background:#111}</style><body style='min-height:200vh'><div id=app>${long}</div>`,
  'spinner.html': head + `<style>${css} #ld{position:fixed;inset:0;background:rgba(255,255,255,.8);z-index:99;display:flex;align-items:center;justify-content:center}</style><body>${long}<div id=ld><svg width=40 height=40><circle cx=20 cy=20 r=15 stroke=#000 fill=none /></svg></div>`,
  'wall-iframe-blocked.html': head + `<style>${css} #veil{position:fixed;inset:0;background:rgba(0,0,0,.6);z-index:9999} #veil iframe{width:90%;height:60%;margin:20px}</style><body>${long}<div id=veil><iframe src='/blocked-ad.html'></iframe></div>`,
  'wall-iframe-live.html': head + `<style>${css} #veil{position:fixed;inset:0;background:rgba(0,0,0,.6);z-index:9999} #veil iframe{width:90%;height:60%;margin:20px}</style><body>${long}<div id=veil><iframe src='/live-ad.html'></iframe></div>`,
  'blocked-ad.html': '<!doctype html><body></body>',
  'live-ad.html': '<!doctype html><body><p>Annonce</p></body>',
  'x.html': '<!doctype html><style>@view-transition{navigation:auto}</style><body><a id=go href="y.html">aller</a>',
  'y.html': '<!doctype html><style>@view-transition{navigation:auto}</style><body>page y<script>addEventListener("pagereveal",function(e){var v=e.viewTransition;if(!v){sessionStorage.r="none";return}sessionStorage.r="transition";v.ready.then(function(){sessionStorage.r="ready"},function(x){sessionStorage.r="rejected:"+x.name})})</script>',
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
await send('Emulation.setDeviceMetricsOverride', { width: 412, height: 860, deviceScaleFactor: 2, mobile: true });

// faux pont de l'application
const mock = `window.__calls=[];window.__blocked=[${JSON.stringify(origin + '/blocked-ad.html')}];window.__errs=[];addEventListener('error',function(e){window.__errs.push(String(e.message))});
window.AndroidMT={adsOn:function(){return true},cosmeticCss:function(){return ''},adBlocked:function(){},genuineLink:function(){},wall:function(s){window.__calls.push(JSON.parse(s))},wasBlocked:function(u){return window.__blocked.indexOf(u)>=0}};`;
let scriptId = null;
async function inject(source) {
  if (scriptId) await send('Page.removeScriptToEvaluateOnNewDocument', { identifier: scriptId });
  scriptId = source ? (await send('Page.addScriptToEvaluateOnNewDocument', { source })).result.identifier : null;
}
async function open(name, source) { await inject(source); await send('Page.navigate', { url: origin + '/' + name }); await sleep(700); }
const click = () => ev(`document.body.dispatchEvent(new MouseEvent('click',{bubbles:true}))`);
const results = []; let failed = 0;
function check(name, ok, detail) { results.push((ok ? 'OK     ' : 'ÉCHEC  ') + name + (ok ? '' : '  → ' + JSON.stringify(detail))); if (!ok) failed++; }

try {
  // 1. transitions animées
  await open('shim.html', mock + fast); await sleep(400);
  const j1 = JSON.parse(await ev('JSON.stringify({res:res,guard:window.__mtGuard,errs:window.__errs})'));
  check('transition : rappel appelé après le code courant, promesses tenues', j1.res.cb === 1 && j1.res.done === 1 && j1.res.ready === 1 && j1.res.fin === 1 && j1.res.sync === 0 && j1.res.hasTypes && j1.res.skip === 'function', j1);
  check('transition : objet {update, types}, rappel asynchrone', j1.res.cb2 === 1 && j1.res.fin2 === 1, j1);
  check('transition : l\'erreur du rappel arrive au site (finished rejetée)', /boom/.test(j1.res.err3 || ''), j1);
  check('transition : aucune erreur du script de garde', j1.errs.length === 0, j1);
  await open('shim.html', mock); await sleep(600);
  const w = JSON.parse(await ev('JSON.stringify({res:res})'));
  check('témoin sans garde : la vraie transition tourne (le banc d\'essai a un sens)', w.res.cb === 1, w);

  // 2. écrans flous ou voilés (délais réduits)
  async function scenario(name, handled, cas, effect) {
    await open(name, mock + fast); await click(); await sleep(1100);
    const st = JSON.parse(await ev(`JSON.stringify({calls:window.__calls,errs:window.__errs,veil:document.getElementById('veil')?getComputedStyle(document.getElementById('veil')).display:null,bodyFilter:getComputedStyle(document.body).filter,pageFilter:document.getElementById('page')?getComputedStyle(document.getElementById('page')).filter:null,dialogOpen:document.getElementById('d')?document.getElementById('d').open:null})`));
    check(name + ' : ' + (handled ? 'traité (' + cas + ')' : 'laissé tel quel'), (st.calls.length > 0) === handled && st.errs.length === 0 && (!handled || st.calls[0].cas === cas), st);
    if (effect) check(name + ' : effet sur la page', effect(st), st);
  }
  await scenario('wall.html', true, 'mur', st => st.veil === 'none' && st.calls[0].action === 'caché');
  await scenario('modal.html', false);
  await scenario('modal-wrap.html', false);
  await scenario('bodyblur.html', true, 'filtre', st => st.bodyFilter === 'none' && st.calls[0].action === 'remis net');
  await scenario('blur0.html', false);
  await scenario('bodyblur-short.html', false);
  await scenario('wrapblur-modal.html', false);
  await scenario('wrapblur-dead.html', true, 'filtre', st => st.pageFilter === 'none');
  await scenario('dialog-dead.html', true, 'dialogue', st => st.dialogOpen === false);
  await scenario('dialog-live.html', false);
  await scenario('dark.html', false);
  await scenario('spinner.html', false);
  await scenario('wall-iframe-blocked.html', true, 'mur', st => st.veil === 'none');
  await scenario('wall-iframe-live.html', false);

  // 3. délais réels : rien avant 4,5 s, puis traité ; un vrai menu reste intact
  await open('wall.html', mock + real); await click(); await sleep(3000);
  let c = JSON.parse(await ev('JSON.stringify(window.__calls)')); check('délais réels : rien à 3 s', c.length === 0, c);
  await sleep(2800);
  c = JSON.parse(await ev('JSON.stringify(window.__calls)')); check('délais réels : traité vers 5,5 s', c.length === 1 && c[0].cas === 'mur', c);
  await open('modal.html', mock + real); await click(); await sleep(1000); await click(); await sleep(5300);
  c = JSON.parse(await ev('JSON.stringify(window.__calls)')); check('vrai menu : intact après 6 s (deux appuis)', c.length === 0, c);

  // 4. transition entre deux pages (@view-transition)
  await open('x.html', mock + fast); await ev(`document.getElementById('go').click()`); await sleep(1200);
  const r = await ev('sessionStorage.r'); check('entre pages avec la garde : transition abandonnée', /^(rejected:|none)/.test(r || ''), r);
  await open('x.html', null); await ev(`document.getElementById('go').click()`); await sleep(1200);
  check('témoin sans garde : la transition entre pages tourne', (await ev('sessionStorage.r')) === 'ready', null);

  // 5. page en erreur HTTP : a-t-elle quelque chose à lire ? (1 : oui, pas de bannière ; 0 : vide, bannière)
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
  await inject(null);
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
