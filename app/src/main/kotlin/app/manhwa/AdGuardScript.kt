package app.manhwa

/**
 * Script de garde injecté dans toutes les pages (et leurs cadres) avant les scripts du site. Il fait ce que le filtrage réseau ne peut pas faire :
 *  - `window.open` ne crée jamais de fenêtre ; il renvoie un faux objet fenêtre pour que les scripts de pop-under n'aient pas de repli ;
 *    un lien du site lui-même ouvert par script après un geste de l'utilisateur est suivi normalement ;
 *  - les liens s'ouvrent dans la page (pas de nouvel onglet), et une superposition invisible plein écran qui cache un lien vers un autre site est retirée au premier appui ;
 *  - un vrai lien visible vers un autre site est signalé à l'application, qui l'autorise ;
 *  - les cadres publicitaires transparents plein écran ajoutés après coup sont retirés ;
 *  - masquage d'éléments propre au site (règles des listes), demandé à l'application de façon synchrone dès le début du document.
 * Le bloqueur peut être désactivé site par site : le script ne fait alors rien de tout cela. Deux protections valent toujours, bloqueur ou non, car elles ne touchent pas aux publicités :
 *  - les transitions animées entre deux états de la page (View Transitions) sont neutralisées : le site change d'état tout de suite, sans animation (voir la section 0) ;
 *  - une page qui reste floue ou voilée sans rien dessus (fenêtre vide, flou resté après une transition interrompue) est signalée au journal et remise nette (voir la section 5).
 */
object AdGuardScript {
    val JS: String = """
(function () {
  if (window.__mtGuard) return;
  try { Object.defineProperty(window, '__mtGuard', { value: 1 }); } catch (e) { window.__mtGuard = 1; }
  var B = null;
  function bridge() { if (!B) { try { B = window.AndroidMT || null; } catch (e) {} } return B; }
  function note(kind, url) { try { var b = bridge(); if (b && b.adBlocked) b.adBlocked(kind, String(url || '')); } catch (e) {} }

  // 0. transitions animées (View Transitions) : sans effet ici. Pendant leur capture, la page ne reçoit plus aucun appui ; un changement de taille de la vue (clavier qui s'ouvre, barre d'adresse
  //    qui se masque ou revient) les interrompt (« Transition was aborted… Viewport size changed ») et peut laisser la page figée sur son image de départ, floue. Le site change d'état tout de suite,
  //    sans animation ; les transitions entre deux pages (@view-transition) sont abandonnées à l'arrivée et au départ de la page.
  var vt = { n: 0, t: 0 };
  function quiet(p) { try { if (p && p.catch) p.catch(function () {}); } catch (e) {} }
  function fakeTransition(cb) {
    vt.n++; vt.t = Date.now();
    var f = typeof cb === 'function' ? cb : (cb && typeof cb.update === 'function' ? cb.update : null), self = this;
    var done = Promise.resolve().then(function () { return f ? f.call(self) : undefined; });
    var ready = done.then(function () {}), fin = done.then(function () {});
    quiet(done); quiet(ready); quiet(fin);
    return { updateCallbackDone: done, ready: ready, finished: fin, skipTransition: function () {}, types: new Set() };
  }
  try { [Document.prototype, Element.prototype].forEach(function (pr) { if (typeof pr.startViewTransition === 'function') pr.startViewTransition = fakeTransition; }); } catch (e) {}
  ['pageswap', 'pagereveal'].forEach(function (n) {
    try {
      window.addEventListener(n, function (ev) {
        var t = ev && ev.viewTransition; if (!t) return;
        try { quiet(t.ready); quiet(t.finished); quiet(t.updateCallbackDone); t.skipTransition(); } catch (e) {}
      });
    } catch (e) {}
  });

  // 5. page floue ou voilée que rien ne dépasse : un site dont la fenêtre n'a pas pu s'afficher (script retiré, transition interrompue) laisse un mur plein écran vide, ou un flou sur la page,
  //    et plus rien ne répond. Après un appui, on regarde ce qui est au-dessus à cinq endroits de l'écran ; si c'est le même mur (ou le même flou) et qu'il n'y a ni texte, ni image, ni champ, ni
  //    bouton dessus, trois fois de suite (près de 5 s), il est signalé au journal puis retiré ou remis net. Une vraie fenêtre (même floutée derrière) a toujours quelque chose au-dessus.
  if (window.top === window) (function () {
    function num(v) { v = parseFloat(v); return isNaN(v) ? 0 : v; }
    function alpha(c) {
      c = String(c || ''); if (!c || c === 'transparent') return 0;
      var m = /\/\s*([\d.]+)(%?)\s*\)/.exec(c); if (m) return num(m[1]) / (m[2] ? 100 : 1);
      m = /^rgba?\(([^)]*)\)/.exec(c); if (m) { var p = m[1].split(','); return p.length > 3 ? num(p[3]) : 1; }
      return 0.5;
    }
    function blurPx(v) { var m = /blur\(\s*([\d.]+)/.exec(v || ''); return m ? num(m[1]) : 0; }     // « blur(0px) » est l'état sans flou de nombreuses animations
    function kindOf(cs) {
      if (blurPx(cs.backdropFilter || cs.webkitBackdropFilter) >= 1) return 'flou-fond';
      if (blurPx(cs.filter) >= 1) return 'flou';
      return '';
    }
    function nm(n) {
      if (!n || !n.tagName) return ''; var s = n.tagName.toLowerCase(); if (n.id) s += '#' + n.id;
      if (typeof n.className === 'string' && n.className.trim()) s += '.' + n.className.trim().split(/\s+/).slice(0, 3).join('.');
      return s.slice(0, 90);
    }
    function hasContent(w) {
      if ((w.innerText || '').replace(/\s+/g, '').length) return true;
      var q = w.querySelectorAll('img,video,canvas,svg,picture,input,textarea,select,button,a[href],[role=button],[contenteditable],iframe,object,embed');
      for (var i = 0; i < q.length && i < 60; i++) {
        var e = q[i], r = e.getBoundingClientRect();
        if (r.width < 24 || r.height < 24) continue;
        if (e.tagName === 'IFRAME') { try { var b = bridge(); if (b && b.wasBlocked && b.wasBlocked(String(e.src || ''))) continue; } catch (x) {} }
        return true;
      }
      return false;
    }
    function popover(n) { try { return n.matches(':popover-open'); } catch (e) { return false; } }
    // ce qui est au-dessus à un endroit : { el, kind, how, dead } si c'est un mur, un flou ou une fenêtre de ce genre, sinon null
    function wallOf(t, vw, vh) {
      for (var i = 0, n = t; n && n.nodeType === 1 && i < 10; i++, n = n.parentElement) {
        var cs = getComputedStyle(n);
        if (n.tagName === 'DIALOG' || popover(n)) {
          var bs = getComputedStyle(n, '::backdrop'), bk = kindOf(bs) || (alpha(bs.backgroundColor) >= 0.15 ? 'voile' : '');
          if (bk) return { el: n, kind: bk, how: 'dialogue', dead: !hasContent(n), bs: bs };
          continue;
        }
        var top = n === document.body || n === document.documentElement, k = kindOf(cs), pos = cs.position;
        if (k === 'flou') { if (top || n.parentElement === document.body) return { el: n, kind: k, how: 'filtre', dead: true }; continue; }
        var r = n.getBoundingClientRect(); if (r.width < vw * 0.9 || r.height < vh * 0.9) continue;
        if (!top && (pos === 'fixed' || pos === 'absolute' || pos === 'sticky')) {
          if (!k && alpha(cs.backgroundColor) >= 0.15) k = 'voile';
          if (k) return { el: n, kind: k, how: 'mur', dead: !hasContent(n) };
        }
      }
      return null;
    }
    function probe() {
      if (document.hidden || !document.body) return null;
      var vw = innerWidth, vh = innerHeight; if (!vw || !vh) return null;
      var pts = [[0.5, 0.5], [0.5, 0.2], [0.5, 0.8], [0.2, 0.5], [0.8, 0.5]], found = null, n = 0;
      for (var i = 0; i < pts.length; i++) {
        var t = document.elementFromPoint(vw * pts[i][0], vh * pts[i][1]); if (!t) return null;
        if (t === document.documentElement || (t === document.body && !kindOf(getComputedStyle(t)))) continue;       // fond de la page, sous un contenu qui s'arrête avant : rien à juger ici
        var w = wallOf(t, vw, vh); if (!w || (found && w.el !== found.el)) return null;
        found = w; n++;
      }
      return n >= 1 && found && found.dead ? found : null;
    }
    function describe(f) {
      var cs = f.bs || getComputedStyle(f.el), bs = null, a = document.activeElement, v = window.visualViewport;
      try { bs = getComputedStyle(document.body); } catch (e) {}
      return {
        cas: f.how, genre: f.kind, element: nm(f.el), parent: nm(f.el.parentElement), enfants: f.el.children.length, texte: (f.el.innerText || '').trim().length, role: f.el.getAttribute('role') || '',
        style: { position: getComputedStyle(f.el).position, z: getComputedStyle(f.el).zIndex, fondFlou: cs.backdropFilter || '', filtre: cs.filter, fond: cs.backgroundColor, evenements: getComputedStyle(f.el).pointerEvents },
        corps: bs ? { debordement: bs.overflowY, position: bs.position, evenements: bs.pointerEvents } : null,
        actif: nm(a), dialogues: document.querySelectorAll('dialog[open]').length, fenetre: innerWidth + 'x' + innerHeight,
        visuel: v ? Math.round(v.width) + 'x' + Math.round(v.height) + '@' + (Math.round(v.scale * 100) / 100) : '', transitions: vt.n, depuisTransition: vt.t ? Date.now() - vt.t : -1
      };
    }
    function rescue(f) {
      var info = {}; try { info = describe(f); } catch (e) {}
      var how = 'rien';
      try {
        if (f.how === 'filtre') { f.el.style.setProperty('filter', 'none', 'important'); f.el.style.setProperty('backdrop-filter', 'none', 'important'); how = 'remis net'; }
        else if (f.how === 'dialogue') { try { if (f.el.close) f.el.close(); } catch (e) {} try { f.el.hidePopover && f.el.hidePopover(); } catch (e) {} how = 'fermé'; }
        else { f.el.style.setProperty('display', 'none', 'important'); f.el.style.setProperty('pointer-events', 'none', 'important'); how = 'caché'; }
      } catch (e) {}
      info.action = how;
      try { var b = bridge(); if (b && b.wall) b.wall(JSON.stringify(info)); } catch (e) {}
    }
    var timers = [], hits = 0, last = null, seen = 0, busy = 0;
    function schedule(ev) {
      if (seen >= 3 || (ev === 'load' && Date.now() < busy)) return;       // l'arrivée de la page ne reprend pas à zéro un contrôle déjà lancé par un appui
      busy = Date.now() + 4600;
      for (var i = 0; i < timers.length; i++) clearTimeout(timers[i]);
      timers = []; hits = 0; last = null;
      [800, 2400, 4500].forEach(function (ms, idx) {
        timers.push(setTimeout(function () {
          var f = null; try { f = probe(); } catch (e) {}
          if (!f) { hits = 0; last = null; return; }
          if (last && last !== f.el) hits = 0;
          last = f.el; hits++;
          if (idx === 2 && hits === 3) { seen++; rescue(f); }
        }, ms));
      });
    }
    ['touchend', 'click'].forEach(function (n) { try { document.addEventListener(n, function () { schedule(n); }, { passive: true, capture: true }); } catch (e) {} });
    try { window.addEventListener('load', function () { setTimeout(function () { schedule('load'); }, 2000); }); } catch (e) {}
  })();

  try { var b0 = bridge(); if (b0 && b0.adsOn && !b0.adsOn(String(location.hostname))) return; } catch (e) {}

  function siteOf(h) {
    h = String(h || '').toLowerCase(); var p = h.split('.'); if (p.length <= 2) return h;
    var n = (p[p.length - 1].length === 2 && p[p.length - 2].length <= 3) ? 3 : 2; return p.slice(-n).join('.');
  }
  var mySite = siteOf(location.hostname);
  function absUrl(u) { try { return new URL(String(u || ''), location.href); } catch (e) { return null; } }

  // 1. window.open : jamais de fenêtre
  var fakeWin = function () {
    return { closed: false, close: function () {}, focus: function () {}, blur: function () {}, postMessage: function () {},
      document: { write: function () {}, writeln: function () {}, open: function () {}, close: function () {} },
      location: { href: '', assign: function () {}, replace: function () {} } };
  };
  var open2 = function open(u) {
    var a = absUrl(u);
    if (a && siteOf(a.hostname) === mySite && navigator.userActivation && navigator.userActivation.isActive) { try { location.href = a.href; } catch (e) {} }
    else note('pop-up', a ? a.href : u);
    return fakeWin();
  };
  try { Object.defineProperty(window, 'open', { value: open2, writable: false, configurable: false }); } catch (e) { try { window.open = open2; } catch (e2) {} }

  // 2. liens et superpositions
  function linkOf(n) { for (var i = 0; n && n !== document && i < 8; i++, n = n.parentNode) { if (n.tagName === 'A' && n.href) return n; } return null; }
  function bigAndInvisible(el) {
    var cs = getComputedStyle(el), r = el.getBoundingClientRect();
    if (r.width * r.height < innerWidth * innerHeight * 0.45) return false;
    var pos = cs.position; if (pos !== 'fixed' && pos !== 'absolute' && pos !== 'sticky') return false;
    var invisible = parseFloat(cs.opacity) < 0.1 || cs.visibility === 'hidden';
    var empty = !(el.textContent || '').trim() && !el.querySelector('img,video,canvas,svg,picture,button,input,iframe');
    return invisible || empty;
  }
  function overlayish(el) { for (var i = 0, n = el; n && n.nodeType === 1 && i < 4; i++, n = n.parentElement) { if (bigAndInvisible(n)) return n; } return null; }
  function onDown(ev) {
    try {
      var t = ev.target; if (!t || t.nodeType !== 1) return;
      var a = linkOf(t); if (!a) return;
      if (a.target && a.target !== '_self') a.removeAttribute('target');
      if (siteOf(a.hostname) === mySite) return;
      var ov = overlayish(a);
      if (ov) { ev.preventDefault(); ev.stopImmediatePropagation(); note('superposition', a.href); try { ov.remove(); } catch (e) {} return; }
      var b = bridge(); if (b && b.genuineLink) b.genuineLink(a.href);
    } catch (e) {}
  }
  ['pointerdown', 'touchstart', 'mousedown', 'click'].forEach(function (n) { try { document.addEventListener(n, onDown, true); } catch (e) {} });

  // 3. cadres publicitaires transparents plein écran ajoutés après coup
  function sweep(root) {
    var fr = root.tagName === 'IFRAME' ? [root] : (root.querySelectorAll ? root.querySelectorAll('iframe') : []);
    for (var i = 0; i < fr.length; i++) {
      var f = fr[i];
      try {
        var u = absUrl(f.src); if (!u || siteOf(u.hostname) === mySite) continue;
        var cs = getComputedStyle(f), r = f.getBoundingClientRect();
        if ((cs.position === 'fixed' || cs.position === 'absolute') && r.width * r.height >= innerWidth * innerHeight * 0.45 && parseFloat(cs.opacity) < 0.1) { note('superposition', u.href); f.remove(); }
      } catch (e) {}
    }
  }
  try {
    new MutationObserver(function (ms) {
      for (var i = 0; i < ms.length; i++) { var an = ms[i].addedNodes; for (var j = 0; j < an.length; j++) if (an[j].nodeType === 1) sweep(an[j]); }
    }).observe(document, { childList: true, subtree: true });
  } catch (e) {}

  // 4. masquage d'éléments propre au site
  var cssDone = false;
  function injectCss() {
    if (cssDone) return;
    var css = ''; try { var b = bridge(); if (b && b.cosmeticCss) css = b.cosmeticCss(String(location.hostname)) || ''; else return; } catch (e) { return; }
    cssDone = true; if (!css) return;
    var s = document.createElement('style'); s.setAttribute('data-mt', '1'); s.textContent = css;
    var add = function () { var p = document.head || document.documentElement; if (p) { p.appendChild(s); return true; } return false; };
    if (!add()) { try { var mo = new MutationObserver(function () { if (add()) mo.disconnect(); }); mo.observe(document, { childList: true }); } catch (e) {} }
  }
  injectCss();
  try { document.addEventListener('DOMContentLoaded', injectCss); } catch (e) {}
})();
"""
}
