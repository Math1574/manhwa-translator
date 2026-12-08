// Évalue une expression dans la page de test ouverte dans la WebView de l'application (DevTools relayé par adb sur le port 9222) et affiche le résultat.
const expr = process.argv[2];
let list = [];
for (let i = 0; i < 10; i++) { try { list = await (await fetch('http://127.0.0.1:9222/json')).json(); if (list.length) break; } catch (e) { /* pas prêt */ } await new Promise(r => setTimeout(r, 500)); }
const page = list.find(t => t.type === 'page' && /kb\.html/.test(t.url)) || list.find(t => t.type === 'page');
if (!page) { console.log('(aucune page DevTools)', JSON.stringify(list.map(t => t.url))); process.exit(0); }
const ws = new WebSocket(page.webSocketDebuggerUrl);
await new Promise((r, j) => { ws.addEventListener('open', r); ws.addEventListener('error', j); });
ws.send(JSON.stringify({ id: 1, method: 'Runtime.evaluate', params: { expression: expr, returnByValue: true, awaitPromise: true } }));
const res = await new Promise(r => ws.addEventListener('message', e => { const m = JSON.parse(e.data); if (m.id === 1) r(m); }));
const v = res.result && res.result.result ? res.result.result.value : res;
console.log(typeof v === 'string' ? v : JSON.stringify(v));
ws.close(); process.exit(0);
