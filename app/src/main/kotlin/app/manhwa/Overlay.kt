package app.manhwa

import app.manhwa.core.DebugInfo
import org.json.JSONArray
import org.json.JSONObject

/** Description JSON du mode diagnostic (cadres des lignes détectées par l'OCR). */
object OverlayBuilder {

    /** Page sans traduction affichable : on montre quand même ce que l'OCR a détecté. */
    fun debugOnly(debug: DebugInfo): JSONObject =
        JSONObject().put("w", debug.imageWidth).put("h", debug.imageHeight).put("blocks", JSONArray()).put("dbg", debugJson(debug))

    fun debugJson(d: DebugInfo): JSONArray {
        val arr = JSONArray()
        for (l in d.lines) arr.put(
            JSONObject().put("x", l.box.left.toDouble()).put("y", l.box.top.toDouble())
                .put("w", l.box.width.toDouble()).put("h", l.box.height.toDouble())
                .put("t", l.text.take(40) + " · " + String.format(java.util.Locale.ROOT, "%.2f", l.confidence) + " · " + l.status)
                .put("ok", l.status == "gardée"),
        )
        return arr
    }
}

/** Script injecté dans les pages : repère les images, dessine l'overlay dans le document (suit défilement et zoom). */
object PageScript {
    val INJECT = """
(function(){
  if (window.__mt) return;
  var S = {entries:{}, seen:{}, first:{}, seq:0, visible:true, timer:null, gen:{}};
  // journal de bug (réglage de l'application) : les décisions du script et l'état de la page sont envoyés à l'application ; rien sinon
  var DBG = {on: false};
  function bug(o){ if (!DBG.on) return; try { AndroidMT.bug(JSON.stringify(o)); } catch(e) {} }
  function dsc(el){ if (!el || !el.tagName) return String(el); var s = el.tagName.toLowerCase(); if (el.id) s += '#' + String(el.id).slice(0, 30);
    var c = typeof el.className === 'string' ? el.className : (el.className && el.className.baseVal) || ''; if (c.trim()) s += '.' + c.trim().split(/\s+/).slice(0, 4).join('.');
    var t = txt(el); if (t) s += ' « ' + t.slice(0, 30) + ' »'; return s.slice(0, 160); }
  // début du texte d'un élément, sans calculer la mise en page ni parcourir tout son contenu (il peut s'agir de la page entière)
  function txt(el){ var t = ''; try { var w = document.createTreeWalker(el, NodeFilter.SHOW_TEXT), n, k = 0;
    while ((n = w.nextNode()) && t.length < 40 && k++ < 400) { var pn = n.parentNode && n.parentNode.nodeName; if (pn !== 'SCRIPT' && pn !== 'STYLE' && pn !== 'NOSCRIPT') t += ' ' + n.nodeValue; } } catch(e) {}
    return t.replace(/\s+/g, ' ').trim(); }
  var ER = {on:false, t:0, x:0, y:0};      // gomme : active, instant et position du dernier toucher qui a supprimé une traduction
  function mark(el, on){ el.style.outline = on ? '2px dashed rgba(255,70,70,0.95)' : ''; el.style.outlineOffset = '-2px'; }
  var MIN = 150;
  function idOf(im){ if(!im.__mtid){ im.__mtid = 'i' + (++S.seq); } return im.__mtid; }
  function findImg(id){ var l = document.images; for (var i=0;i<l.length;i++){ if (l[i].__mtid === id) return l[i]; } return null; }
  function srcOf(im){ var s = im.currentSrc || im.src || ''; if (s.indexOf('data:')===0 || s.indexOf('blob:')===0) return 'js:'; return s; }
  // images que l'application n'a pas pu traiter (travail interrompu) : la page les oublie, elles seront redonnées à la prochaine collecte
  function forget(ids){ for (var i=0;i<ids.length;i++){ delete S.seen[ids[i]]; delete S.first[ids[i]]; } }
  // adresse d'une image sans son nom de fichier ni sa requête : les pages d'un chapitre sont rangées dans un même dossier
  function dirOf(s){ var q = s.indexOf('?'); if (q >= 0) s = s.slice(0, q); q = s.indexOf('#'); if (q >= 0) s = s.slice(0, q); var i = s.lastIndexOf('/'); return i > 8 ? s.slice(0, i) : s; }
  // position et taille affichées de chaque image assez grande (images des calques de l'application exclues)
  function geoList(){
    var geo = [], l = document.images;
    for (var g0=0; g0<l.length; g0++){
      var g = l[g0]; if (g.getAttribute('data-mt-img')) continue;
      var gr = g.getBoundingClientRect(); if (gr.width < MIN*0.8 || gr.height < MIN*0.8) continue;
      geo.push({im:g, top:gr.top + window.scrollY, bottom:gr.bottom + window.scrollY, left:gr.left + window.scrollX, width:gr.width});
    }
    return geo;
  }
  // Colonne du chapitre : ses pages se suivent, empilées à (peu près) la même largeur, et ce sont elles qui occupent le plus de place dans la page. Ce qui est nettement plus étroit et
  // n'est pas dans cette colonne (avatars et images des commentaires, vignettes d'autres œuvres, boutons du site sous le dernier chapitre) n'est pas l'œuvre : on ne le donne pas à
  // la traduction. Une image aussi large que les pages, mais sous la colonne, n'est une page que si elle a la même largeur d'origine et vient du même dossier qu'elles (une page
  // d'un chapitre coupé en deux par un grand vide l'est donc toujours ; une image de commentaire, une bannière ou une publicité ne l'est pas). Rend null s'il n'y a pas de colonne nette.
  function column(geo){
    var n = geo.length, i; if (n < 2) return null;
    var byW = geo.slice().sort(function(a, b){ return a.width - b.width; }), tot = 0;
    for (i = 0; i < n; i++) tot += byW[i].width * (byW[i].bottom - byW[i].top);
    var acc = 0, ref = byW[n - 1].width;
    for (i = 0; i < n; i++) { acc += byW[i].width * (byW[i].bottom - byW[i].top); if (acc * 2 >= tot) { ref = byW[i].width; break; } }   // largeur « médiane » pondérée par la surface
    var lim = ref * 0.55, gap = Math.max(300, window.innerHeight * 0.6);
    var pages = geo.filter(function(g){ return g.width >= lim; }).sort(function(a, b){ return a.top - b.top; });
    if (!pages.length) return null;
    // chaînes de pages (au plus « gap » entre deux voisines) : la plus étendue est le chapitre
    var best = null, cur = null;
    for (i = 0; i < pages.length; i++) {
      var p = pages[i], pa = p.width * (p.bottom - p.top);
      if (cur && p.top - cur.bottom <= gap) { cur.bottom = Math.max(cur.bottom, p.bottom); cur.left = Math.min(cur.left, p.left); cur.right = Math.max(cur.right, p.left + p.width); cur.area += pa; }
      else { cur = {top:p.top, bottom:p.bottom, left:p.left, right:p.left + p.width, area:pa}; }
      if (!best || cur.area > best.area || cur === best) best = cur;
    }
    best.lim = lim; best.fullBottom = best.bottom;
    // portrait des pages de la colonne : les largeurs d'origine qui reviennent et les dossiers d'où elles viennent (au moins une page sur cinq chacun)
    var mem = [], cw = {}, cd = {}, tot2 = 0, k;
    for (i = 0; i < n; i++) {
      var g2 = geo[i], w2 = g2.im.naturalWidth;
      if (g2.width < lim || g2.top < best.top - 4 || g2.bottom > best.bottom + 4 || w2 < MIN) continue;
      mem.push(g2); tot2++;
      cw[w2] = (cw[w2] || 0) + 1;
      var d2 = dirOf(srcOf(g2.im)); cd[d2] = (cd[d2] || 0) + 1;
    }
    best.nw = []; best.dirs = {}; best.nd = 0;
    for (k in cw) { if (cw[k] >= 2 && cw[k] * 5 >= tot2) best.nw.push(+k); }
    for (k in cd) { if (cd[k] >= 2 && cd[k] * 5 >= tot2) { best.dirs[k] = 1; best.nd++; } }
    // bas de la colonne : une image qui la prolonge sans être de la même sorte que les pages (bannière ou image de commentaire collée à la dernière page) n'en fait pas partie
    mem.sort(function(a, b){ return b.top - a.top; });
    for (i = 0; i < mem.length; i++) { if (sameKind(mem[i].im, srcOf(mem[i].im), best)) { best.bottom = mem[i].bottom; break; } }
    return best;
  }
  // l'image est de la même sorte que les pages de la colonne : même largeur d'origine (à 2 % près) et même dossier (au moins deux pages, et une sur cinq, en partagent un ;
  // quand les pages ne partagent ni largeur ni dossier, rien ne permet de dire que l'image n'en est pas une : oui)
  function sameKind(im, s, col){
    var w = im.naturalWidth, ok = !col.nw.length;
    for (var i = 0; i < col.nw.length; i++) { if (Math.abs(w - col.nw[i]) <= col.nw[i] * 0.02) { ok = true; break; } }
    return ok && (!col.nd || !!col.dirs[dirOf(s)]);
  }
  // « strict » : on ne donne que les images de la colonne du chapitre (pages de lecture) ; sinon (page où l'on a demandé la traduction à la main) toutes les images assez grandes ;
  // « all » : tout ce qui est assez grand, colonne ou non (l'utilisateur demande les images de dessous le chapitre)
  // « only » : ne donner que ces images (ensemble d'identifiants, voir tail)
  function collect(force, strict, all, only){
    if (force) { S.seen = {}; }
    var out = [], l = document.images, now = Date.now();
    // images empilées : l'image collée juste au-dessus (son bord bas touche le bord haut de celle-ci, même colonne, même largeur) apporte le contexte
    // d'un texte que le découpage du chapitre a coupé en deux ; l'image collée dessous prendra en charge les textes coupés au bas de celle-ci
    var geo = geoList();
    function near(a, b){ return Math.abs(a - b) <= 3; }
    var col = strict ? column(geo) : null;
    for (var i=0;i<l.length;i++){
      var im = l[i], r = im.getBoundingClientRect();
      if (im.getAttribute('data-mt-img')) continue;
      if (!im.complete || im.naturalWidth < MIN || im.naturalHeight < MIN) continue;
      if (r.width < MIN*0.8 || r.height < MIN*0.8) continue;
      var s = srcOf(im); if (!s) continue;
      var id = idOf(im); if (S.seen[id] === s) continue;
      if (only && !only[id]) continue;
      var top = r.top + window.scrollY, left = r.left + window.scrollX, prev = null, next = null;
      // hors du chapitre : ailleurs que dans la colonne des pages (une image plus étroite au milieu des pages, elle, reste), et soit nettement plus étroite qu'elles,
      // soit sous la colonne sans être de la même sorte (largeur d'origine et dossier) : commentaire, bannière, vignette
      if (col && !all) {
        var inCol = top >= col.top - 4 && top + r.height <= col.bottom + 4 && left >= col.left - 4 && left + r.width <= col.right + 4;
        if (!inCol) {
          if (r.width < col.lim) continue;
          if (top >= col.bottom - 4 && !sameKind(im, s, col)) continue;
        }
      }
      for (var k=0;k<geo.length;k++){
        var q = geo[k]; if (q.im === im || q.im.naturalWidth !== im.naturalWidth) continue;
        if (near(q.bottom, top) && near(q.left, left) && near(q.width, r.width)) prev = q.im;
        if (near(q.top, top + r.height) && near(q.left, left) && near(q.width, r.width)) next = q.im;
      }
      // l'image du dessus n'est pas encore chargée : on l'attend (6 s au plus) pour la joindre à celle-ci ; un minuteur relance la collecte si rien d'autre ne le fait
      if (prev && !(prev.complete && prev.naturalHeight > 0)) {
        if (!S.first[id]) { S.first[id] = now; setTimeout(notify, 6200); }
        if (now - S.first[id] < 6000) continue;
        prev = null;
      }
      S.seen[id] = s;
      out.push({id:id, src:s, w:im.naturalWidth, h:im.naturalHeight, top:top, sy:window.scrollY, dh:r.height, vh:window.innerHeight, n:i,
                prev: prev ? {id:idOf(prev), src:srcOf(prev), h:prev.naturalHeight} : null, next: next ? {h:next.naturalHeight} : null});
    }
    return out;
  }
  // images qui attendent : chargées, assez grandes, pas encore données à la traduction, et pas une vignette (nettement plus étroite que les pages) — ce que la collecte laisse de côté
  // sous le chapitre (commentaires, bannières) ou ce qui est apparu depuis ; l'application le propose d'un bouton discret
  function waiting(strict){
    var col = strict ? column(geoList()) : null, n = 0, l = document.images;
    for (var i=0;i<l.length;i++){
      var im = l[i]; if (im.getAttribute('data-mt-img')) continue;
      if (!im.complete || im.naturalWidth < MIN || im.naturalHeight < MIN) continue;
      var r = im.getBoundingClientRect(); if (r.width < MIN*0.8 || r.height < MIN*0.8) continue;
      if (col && r.width < col.lim) continue;
      var s = srcOf(im); if (!s) continue;
      if (im.__mtid && S.seen[im.__mtid] === s) continue;
      n++;
    }
    return n;
  }
  // Fin de chapitre déjà déclarée : une page arrivée depuis qui prolonge le chapitre — empilée juste sous une page déjà donnée (48 px au plus, même bord gauche, même largeur
  // affichée) et de la même sorte que les pages — est une page du chapitre chargée en retard (chargement différé : vide et sans hauteur au moment de l'arrêt), pas un commentaire :
  // elle est donnée tout de suite. Les pages prises s'enchaînent (la suivante peut s'empiler sous une page prise au même passage). Le reste attend le bouton « Traduire ».
  function tail(strict){
    var geo = geoList(), col = strict ? column(geo) : null, ends = [], cand = [], took = {}, i, k;
    for (i=0;i<geo.length;i++){ var g = geo[i]; if (g.im.__mtid && S.seen[g.im.__mtid]) ends.push(g); else cand.push(g); }
    if (!ends.length) return took;
    cand.sort(function(a, b){ return a.top - b.top; });
    var more = true;
    while (more) {
      more = false;
      for (i=0;i<cand.length;i++){
        var c = cand[i], im = c.im; if (took[idOf(im)]) continue;
        if (!im.complete || im.naturalWidth < MIN || im.naturalHeight < MIN) continue;
        var s = srcOf(im); if (!s) continue;
        if (col && !sameKind(im, s, col)) continue;
        for (k=0;k<ends.length;k++){
          var e = ends[k];
          if (c.top >= e.bottom - 4 && c.top - e.bottom <= 48 && Math.abs(c.left - e.left) <= 8 && Math.abs(c.width - e.width) <= Math.max(8, e.width * 0.03)) { took[idOf(im)] = 1; ends.push(c); more = true; break; }
        }
      }
    }
    return took;
  }
  function collectTail(strict){ var t = tail(strict); for (var x in t) return collect(false, strict, true, t); return []; }
  // images du chapitre pas encore chargées (affichées en grand mais encore vides : chargement différé) : tant qu'il en reste, le chapitre n'est pas complet
  function chainPending(strict){
    var geo = geoList(), col = strict ? column(geo) : null, n = 0;
    for (var i=0;i<geo.length;i++){
      var g = geo[i], im = g.im;
      if (im.complete && im.naturalWidth >= MIN && im.naturalHeight >= MIN) continue;
      if (!col || (g.top >= col.top - 4 && g.bottom <= col.fullBottom + 4)) n++;
    }
    return n;
  }
  function place(e){
    var r = e.img.getBoundingClientRect(), d = e.div;
    if (!document.contains(e.img) || r.width <= 0) { d.style.display = 'none'; e.key = ''; return; }
    var key = (r.left+window.scrollX)+'|'+(r.top+window.scrollY)+'|'+r.width+'|'+r.height+'|'+S.visible;
    if (e.key === key) return; e.key = key;
    d.style.display = S.visible ? 'block' : 'none';
    d.style.left = (r.left + window.scrollX) + 'px'; d.style.top = (r.top + window.scrollY) + 'px';
    d.style.width = r.width + 'px'; d.style.height = r.height + 'px';
    var s = r.width / e.w, k = d.children;
    for (var i=0;i<k.length;i++){ var f = k[i].getAttribute('data-fs'); if (f) k[i].style.fontSize = (parseFloat(f) * s) + 'px'; }
  }
  function apply(id, data){
    var im = findImg(data.target || id); if (!im) return false;     // « target » : superposition rattachée à l'image du dessus (partie d'un texte coupé par la jonction)
    // numéro d'envoi : un morceau d'un envoi plus ancien, arrivé après un envoi plus récent, ne se pose pas par-dessus (il remettrait l'ancien texte)
    if (data.gen !== undefined) { var g0 = S.gen[id] || 0; if (data.append ? data.gen !== g0 : data.gen < g0) return false; S.gen[id] = data.gen; }
    var old = S.entries[id];
    if (data.append && old && old.div) {
      var d = old.div;
    } else {
      if (old && old.div) old.div.remove();
      var d = document.createElement('div');
      d.setAttribute('data-mt-overlay', '1');
      d.style.cssText = 'position:absolute;pointer-events:none;z-index:2147483000;overflow:hidden;margin:0;padding:0;';
      if (data.target) d.style.zIndex = 2147483001;     // la partie posée sur l'image du dessus recouvre toujours une éventuelle traduction partielle de cette image
      document.documentElement.appendChild(d);
    }
    var ps = data.patches || [];
    for (var i=0;i<ps.length;i++){
      var q0 = ps[i], im2 = document.createElement('img');
      im2.src = q0.png; im2.setAttribute('data-mt-img', '1'); im2.draggable = false;
      if (q0.bid !== undefined) { im2.setAttribute('data-bid', q0.bid); im2.setAttribute('data-src', q0.src || ''); im2.setAttribute('data-tr', q0.tr || ''); }
      if (q0.inert) im2.setAttribute('data-inert', '1');       // emplacement d'une traduction supprimée ou ignorée : on peut la retrouver d'un appui long, mais il n'y a rien à effacer
      im2.style.cssText = 'position:absolute;margin:0;padding:0;border:0;max-width:none;pointer-events:none;';
      if (ER.on && q0.bid !== undefined && !q0.inert) mark(im2, true);
      im2.style.left = (q0.x / data.w * 100) + '%'; im2.style.top = (q0.y / data.h * 100) + '%';
      im2.style.width = (q0.w / data.w * 100) + '%'; im2.style.height = (q0.h / data.h * 100) + '%';
      d.appendChild(im2);
    }
    if (data.dbg) {
      for (var j=0;j<data.dbg.length;j++){
        var q = data.dbg[j], bx = document.createElement('div'), lb = document.createElement('div');
        var col = q.ok ? '#19e36b' : '#ff3b3b';
        bx.style.cssText = 'position:absolute;box-sizing:border-box;border:2px dashed ' + col + ';';
        bx.style.left = (q.x / data.w * 100) + '%'; bx.style.top = (q.y / data.h * 100) + '%';
        bx.style.width = (q.w / data.w * 100) + '%'; bx.style.height = (q.h / data.h * 100) + '%';
        lb.style.cssText = 'position:absolute;white-space:nowrap;font-family:monospace;background:rgba(0,0,0,0.75);color:' + col + ';padding:0 2px;';
        lb.style.left = (q.x / data.w * 100) + '%'; lb.style.top = (q.y / data.h * 100) + '%';
        lb.setAttribute('data-fs', Math.max(12, data.w / 45)); lb.textContent = q.t;
        d.appendChild(bx); d.appendChild(lb);
      }
    }
    var e = (data.append && old) ? old : {img:im, div:d, w:data.w, h:data.h, key:''}; e.key = ''; S.entries[id] = e; place(e);
    if (!old && FADE.on && S.visible && d.style.display === 'block' && onScreen(im)) fadeIn(d);
    return true;
  }
  // Original | Traduit en fondu enchaîné : seules les images à l'écran passent en fondu (la transparence est gérée par la carte graphique) ; les autres basculent d'un coup.
  // Une traduction qui arrive sur une image à l'écran apparaît aussi en fondu ; une traduction refaite (correction, retraduction) remplace l'ancienne sans fondu, pour ne pas laisser voir l'original.
  var FADE = {on:true, t:null};
  function motion(on){ FADE.on = !!on; }
  function onScreen(im){ var r = im.getBoundingClientRect(); return r.width > 0 && r.bottom > -80 && r.top < window.innerHeight + 80; }
  function fadeIn(d){
    d.style.transition = 'none'; d.style.opacity = '0';
    requestAnimationFrame(function(){ requestAnimationFrame(function(){ d.style.transition = 'opacity 240ms ease-out'; d.style.opacity = '1'; }); });
  }
  function setVisible(v){
    S.visible = v;
    if (FADE.t) { clearTimeout(FADE.t); FADE.t = null; }
    var out = [];
    for (var id in S.entries){
      var e = S.entries[id]; e.key = '';
      if (!e.div) continue;
      var was = e.div.style.display !== 'none';
      if (!v && was && FADE.on && onScreen(e.img)) { out.push(e); continue; }
      place(e);
      if (v && !was && FADE.on && e.div.style.display === 'block' && onScreen(e.img)) fadeIn(e.div);
      else { e.div.style.transition = ''; e.div.style.opacity = ''; }
    }
    if (out.length) {
      for (var i=0;i<out.length;i++){ out[i].div.style.transition = 'opacity 190ms ease-in'; out[i].div.style.opacity = '0'; }
      FADE.t = setTimeout(function(){
        FADE.t = null;
        for (var j=0;j<out.length;j++){ var e2 = out[j]; if (!S.visible) { e2.key = ''; place(e2); } e2.div.style.transition = ''; e2.div.style.opacity = ''; }
      }, 210);
    }
  }
  function clear(){ for (var id in S.entries){ if (S.entries[id].div) S.entries[id].div.remove(); } S.entries = {}; S.seen = {}; }
  function getB64(id){
    var im = findImg(id);
    if (!im) { AndroidMT.onB64(id, ''); return; }
    fetch(im.currentSrc || im.src).then(function(r){ return r.blob(); }).then(function(b){
      var fr = new FileReader();
      fr.onload = function(){ AndroidMT.onB64(id, String(fr.result).split(',')[1] || ''); };
      fr.onerror = function(){ AndroidMT.onB64(id, ''); };
      fr.readAsDataURL(b);
    }).catch(function(){ AndroidMT.onB64(id, ''); });
  }
  function notify(){
    if (S.timer) return;
    S.timer = setTimeout(function(){ S.timer = null; try { AndroidMT.onImagesChanged(); } catch(e) {} }, 500);
  }
  document.addEventListener('load', function(e){ if (e.target && e.target.tagName === 'IMG') notify(); }, true);
  try { new MutationObserver(notify).observe(document.documentElement, {childList:true, subtree:true, attributes:true, attributeFilter:['src','srcset','data-src']}); } catch(e) {}
  setInterval(function(){ for (var id in S.entries){ place(S.entries[id]); } }, 300);
  window.addEventListener('resize', function(){ for (var id in S.entries){ S.entries[id].key = ''; place(S.entries[id]); } });
  // fin de chapitre : prévient l'application quand on approche du bas de la page
  var nbState = false, nbTick = false;
  function nbCheck(){ nbTick = false; if (S.sweeping) return; var nb = (window.innerHeight + window.scrollY) >= (document.documentElement.scrollHeight - 900); if (nb !== nbState) { nbState = nb; try { AndroidMT.onBottom(nb); } catch(e) {} } }
  window.addEventListener('scroll', function(){ if (!nbTick) { nbTick = true; setTimeout(nbCheck, 300); } }, {passive:true});
  // position de lecture : l'application traduit d'abord ce que l'on regarde à cet instant
  var vpTick = false;
  function vpReport(){ vpTick = false; if (S.sweeping) return; try { AndroidMT.onViewport(window.scrollY, window.innerHeight); } catch(e) {} }
  window.addEventListener('scroll', function(){ if (!vpTick) { vpTick = true; setTimeout(vpReport, 250); } }, {passive:true});
  setTimeout(nbCheck, 800);

  // appui long (0,75 s : les 0,45 s d'avant + 0,3 s) sur une traduction : tant que le doigt reste posé, la traduction s'efface et l'original réapparaît dessous (aperçu) ; l'application propose alors de la corriger
  var LP_MS = 750, LP_SLOP = 14;
  var LP = {x:0, y:0, timer:null};
  var PK = {el:null, open:false, sy:0};
  // les propositions ouvertes par l'appui long disparaissent dès que l'on fait défiler la page
  function peekGone(){ if (!PK.open) return; PK.open = false; try { AndroidMT.onPeekGone(); } catch(e) {} }
  function peek(x, y){
    var best = null, bestArea = 1e18, bestId = null;
    for (var id in S.entries){
      var kids = S.entries[id].div.children;
      for (var i=0;i<kids.length;i++){
        var k = kids[i]; if (!k.getAttribute || !k.getAttribute('data-bid')) continue;
        var r = k.getBoundingClientRect();
        if (x >= r.left && x <= r.right && y >= r.top && y <= r.bottom && r.width * r.height < bestArea) { best = k; bestArea = r.width * r.height; bestId = id; }
      }
    }
    if (best) {
      best.style.visibility = 'hidden'; PK.el = best; PK.open = true; PK.sy = window.scrollY;
      try { AndroidMT.onPeek(bestId, best.getAttribute('data-bid'), best.getAttribute('data-src'), best.getAttribute('data-tr')); } catch(e) {}
      return;
    }
    // aucune traduction sous le doigt : si c'est une image de la page déjà traitée, l'application propose d'y ajouter un texte (texte non détecté, zone ignorée)
    if (!S.visible) return;
    var imgs = document.images;
    for (var j=0;j<imgs.length;j++){
      var im = imgs[j]; if (im.getAttribute('data-mt-img') || !im.__mtid) continue;
      var ir = im.getBoundingClientRect();
      if (ir.width > 0 && ir.height > 0 && x >= ir.left && x <= ir.right && y >= ir.top && y <= ir.bottom) {
        PK.open = true; PK.sy = window.scrollY;
        try { AndroidMT.onPeekEmpty(im.__mtid, (x - ir.left) / ir.width * im.naturalWidth, (y - ir.top) / ir.height * im.naturalHeight); } catch(e) {}
        return;
      }
    }
  }
  function unpeek(){ if (PK.el) { PK.el.style.visibility = ''; PK.el = null; } }
  // suppression demandée par l'application : le patch disparaît tout de suite (la page est ensuite redessinée sans lui)
  function dropPatch(id, bid){
    var e = S.entries[id]; if (!e) return;
    var kids = e.div.children;
    for (var i=0;i<kids.length;i++){ var k = kids[i]; if (k.getAttribute && k.getAttribute('data-bid') === String(bid)) k.style.display = 'none'; }
  }
  document.addEventListener('touchstart', function(e){
    if (e.touches.length !== 1) { clearTimeout(LP.timer); unpeek(); peekGone(); return; }
    LP.x = e.touches[0].clientX; LP.y = e.touches[0].clientY; clearTimeout(LP.timer);
    LP.timer = setTimeout(function(){ peek(LP.x, LP.y); }, LP_MS);
  }, {passive:true, capture:true});
  document.addEventListener('touchmove', function(e){
    if (!e.touches.length) return;
    if (Math.abs(e.touches[0].clientX - LP.x) > LP_SLOP || Math.abs(e.touches[0].clientY - LP.y) > LP_SLOP) { clearTimeout(LP.timer); unpeek(); peekGone(); }
  }, {passive:true, capture:true});
  ['touchend','touchcancel'].forEach(function(n){ document.addEventListener(n, function(){ clearTimeout(LP.timer); unpeek(); }, {passive:true, capture:true}); });
  window.addEventListener('scroll', function(){ if (PK.open && Math.abs(window.scrollY - PK.sy) > 8) { unpeek(); peekGone(); } }, {passive:true});
  // ce long appui est géré ici : le moteur de la page ne doit pas y mêler le sien (menu contextuel, glisser-déposer de l'image), qui interrompait parfois le geste
  try { var stl = document.createElement('style'); stl.textContent = 'img{-webkit-user-drag:none!important;-webkit-touch-callout:none!important}'; (document.head || document.documentElement).appendChild(stl); } catch(e) {}
  document.addEventListener('contextmenu', function(e){ if (e.target && e.target.tagName === 'IMG') e.preventDefault(); }, true);

  // sens du défilement (barre d'adresse qui se masque) et avancement de lecture
  var sc = {y: window.scrollY, acc: 0, dir: 0, t: null, sent: -1, touch: 0};
  ['touchstart','touchmove','touchend'].forEach(function(n){ document.addEventListener(n, function(){ sc.touch = Date.now(); }, {passive:true, capture:true}); });
  // défilement que la page a fait elle-même et non le doigt : saut d'un coup (ancre, retour en haut), défilement verrouillé par un menu ou une recherche qui s'ouvre, clavier qui pousse le champ
  // en vue. Il ne doit pas montrer ni masquer la barre d'adresse : cela redimensionne la page au moment même où le site ouvre sa fenêtre
  function pageMoved(dy){
    if (Math.abs(dy) > 300 && Date.now() - sc.touch > 250) return true;
    var a = document.activeElement;
    if (a && (a.tagName === 'INPUT' || a.tagName === 'TEXTAREA' || a.isContentEditable)) return true;
    try {
      var b = document.body, h = document.documentElement;
      if (getComputedStyle(h).overflowY === 'hidden' || (b && (getComputedStyle(b).overflowY === 'hidden' || getComputedStyle(b).position === 'fixed'))) return true;
    } catch(e) {}
    return false;
  }
  function onMove(){
    var y = window.scrollY, dy = y - sc.y; sc.y = y;
    if (S.sweeping) return;      // balayage automatique de la page (voir wake) : ni sens de défilement ni avancement de lecture
    if (dy !== 0) {
      if ((dy > 0) !== (sc.acc > 0)) sc.acc = 0;
      sc.acc += dy;
      if (Math.abs(sc.acc) >= 28) { var d = sc.acc > 0 ? 1 : -1; if (d !== sc.dir && !pageMoved(dy)) { sc.dir = d; try { AndroidMT.onScrollDir(d > 0); } catch(e) {} } sc.acc = 0; }
    }
    if (!sc.t) sc.t = setTimeout(function(){
      sc.t = null;
      var h = document.documentElement.scrollHeight - window.innerHeight;
      // page pas encore (ou plus) défilable : images pas encore chargées, page en cours de remplacement… rien n'a été lu, on ne signale rien (« 100 % » marquait le chapitre comme lu dès l'ouverture)
      if (h <= 0) return;
      var p = Math.max(0, Math.min(100, Math.round(100 * window.scrollY / h)));
      if (p !== sc.sent) { sc.sent = p; try { AndroidMT.onProgress(p); } catch(e) {} }
    }, 1000);
  }
  window.addEventListener('scroll', onMove, {passive:true});
  setTimeout(onMove, 1500);

  // le zoom par double appui du navigateur est coupé (le pincement reste) : le double appui sert au plein écran, détecté côté application (voir obtainWebView)
  try { var zs = document.createElement('style'); zs.textContent = 'html,body{touch-action:manipulation}'; (document.head || document.documentElement).appendChild(zs); } catch(e) {}
  // appui simple sur la page (ni défilement, ni lien, ni double appui) : ouvre le menu de lecture en plein écran, montre ou masque la barre d'adresse sinon.
  // Un appui auquel la page a répondu était pour le site : sa recherche, sa liste des chapitres ou son menu s'ouvre (fenêtre posée par-dessus la page, défilement
  // bloqué), un champ de saisie prend le focus, l'appui ferme une de ses fenêtres. Les barres ne bougent pas alors : elles changeaient la taille de la page au moment
  // même où le site posait sa fenêtre (voile flou affiché, contenu de la fenêtre perdu). Les commandes fixes du site (en-tête, barre du bas) et ses icônes aussi.
  var tp = {x:0, y:0, t:0, moved:false, timer:null, last:0, before:null, prevented:false};
  function editable(a){ return !!a && (a.isContentEditable || a.tagName === 'TEXTAREA' || a.tagName === 'SELECT' || (a.tagName === 'INPUT' && !/^(button|submit|reset|checkbox|radio|range|color|file|image|hidden)$/i.test(a.type || ''))); }
  // calque fixe (ou collé) le plus englobant sous un point : en-tête du site, fenêtre posée par-dessus la page ; null au milieu du contenu
  function layerAt(x, y){ var el = document.elementFromPoint(x, y), top = null; for (var i = 0; el && el.nodeType === 1 && i < 30; i++, el = el.parentElement) { try { var ps = getComputedStyle(el).position; if (ps === 'fixed' || ps === 'sticky') top = el; } catch(err) {} } return top; }
  function pageState(x, y){ var o = ''; try { o = getComputedStyle(document.documentElement).overflowY + ' ' + getComputedStyle(document.body).overflowY + ' ' + getComputedStyle(document.body).position; } catch(err) {}
    return {a: document.activeElement, c: layerAt(innerWidth / 2, innerHeight / 2), f: layerAt(x, y), o: o, d: document.querySelectorAll('dialog[open]').length, u: location.href}; }
  // ce qui montre que la page a répondu à l'appui (texte pour le journal de bug), '' sinon
  function pageReacted(s, x, y){ if (!s) return ''; var n = pageState(x, y);
    return tp.prevented ? 'action empêchée par le site' : editable(n.a) ? 'champ avec le curseur' : (n.a !== s.a && editable(s.a)) ? 'champ quitté' : n.c !== s.c ? 'fenêtre au centre' :
      n.f !== s.f ? 'calque sous le doigt' : n.o !== s.o ? 'défilement bloqué ou rendu' : n.d !== s.d ? 'dialogue' : n.u !== s.u ? 'adresse' : ''; }
  // l'élément touché (ou un de ses parents) est une commande du site : sa raison (texte), '' sinon
  function siteControl(el){
    while (el && el !== document.body && el !== document.documentElement) {
      var tn = el.tagName;
      if (tn === 'A' || tn === 'BUTTON' || tn === 'INPUT' || tn === 'TEXTAREA' || tn === 'SELECT' || tn === 'VIDEO' || tn === 'LABEL') return 'balise ' + tn.toLowerCase();
      if (el.onclick) return 'onclick';
      // icône (loupe, menu, liste) : toujours une commande du site
      if (el.ownerSVGElement || tn === 'svg' || tn === 'SVG') return 'icône';
      // en-tête, barre du bas, bouton flottant du site : fixes ou collés à l'écran, et loin de couvrir la page, ce sont ses commandes (une liseuse qui fait
      // défiler les pages dans un cadre fixe plein écran n'en est pas une : un appui sur ses pages montre ou masque les barres comme ailleurs)
      try { var ps = getComputedStyle(el).position; if (ps === 'fixed' || ps === 'sticky') { var rr = el.getBoundingClientRect(); if (rr.width * rr.height < innerWidth * innerHeight * 0.6) return 'commande ' + ps; } } catch(err) {}
      // contrôles des sites « application » (React, Vue…) sans balise de bouton : rôle, focus clavier, menu déroulant, zone modifiable, curseur de lien.
      // Un appui dessus est pour le site (ouvrir sa recherche, son menu) : les barres de l'application ne bougent pas en même temps
      var role = el.getAttribute ? el.getAttribute('role') : null;
      if (role && /^(button|link|menuitem|tab|option|switch|checkbox|radio|combobox|searchbox|textbox|search|dialog)$/.test(role)) return 'role=' + role;
      if (el.isContentEditable) return 'zone modifiable';
      if (el.hasAttribute && (el.hasAttribute('tabindex') || el.hasAttribute('aria-haspopup') || el.hasAttribute('aria-expanded') || el.hasAttribute('aria-controls'))) return 'attribut de commande';
      try { if (getComputedStyle(el).cursor === 'pointer') return 'curseur'; } catch(err) {}
      el = el.parentElement;
    }
    return '';
  }
  // le site a traité l'appui lui-même (action empêchée) : il était pour lui
  window.addEventListener('click', function(e){ if (Date.now() - tp.t < 1500 && e.defaultPrevented) tp.prevented = true; }, false);
  document.addEventListener('touchstart', function(e){
    if (e.touches.length !== 1) { tp.moved = true; return; }
    tp.x = e.touches[0].clientX; tp.y = e.touches[0].clientY; tp.t = Date.now(); tp.moved = false;
    tp.prevented = false; tp.before = null;
    try { tp.before = pageState(tp.x, tp.y); } catch(err) {}
  }, {passive:true, capture:true});
  document.addEventListener('touchmove', function(e){
    if (!e.touches.length) return;
    if (Math.abs(e.touches[0].clientX - tp.x) > 10 || Math.abs(e.touches[0].clientY - tp.y) > 10) tp.moved = true;
  }, {passive:true, capture:true});
  document.addEventListener('touchend', function(e){
    if (tp.moved || Date.now() - tp.t > 300 || e.changedTouches.length !== 1) return;
    var target = e.target, x = tp.x, y = tp.y;
    function note(d){ bug({type: 'appui', cible: dsc(target), x: Math.round(x), y: Math.round(y), decision: d}); }
    // un champ de saisie a le focus : l'appui est pour lui (ou pour fermer le clavier) ; une commande du site : pour le site
    var why = editable(document.activeElement) ? 'champ avec le curseur' : siteControl(target);
    if (why) { note('pour le site (' + why + ')'); return; }
    var now = Date.now();
    clearTimeout(tp.timer);
    if (now - tp.last < 320) { tp.last = 0; note('double appui'); return; }
    tp.last = now;
    var before = tp.before;
    tp.timer = setTimeout(function(){
      tp.last = 0; var r = ''; try { r = pageReacted(before, x, y); } catch(err) {}
      if (r) { note('le site a répondu (' + r + ')'); return; }
      note('barres'); try { AndroidMT.onTap(); } catch(e) {}
    }, 330);
  }, {passive:true, capture:true});

  // Le site met le curseur dans un de ses champs juste après un appui : sa recherche ou sa liste des chapitres s'ouvre (voile flou par-dessus la page) et son champ
  // prend le focus. Chrome ouvre alors le clavier ; la vue web d'une application ne l'ouvre que pour un appui posé sur le champ lui-même (vérifié sur émulateur :
  // aucune demande de clavier). Sans clavier, on ne voyait que le voile flou, et l'appui suivant, à côté du champ, refermait la fenêtre du site : l'application
  // ouvre le clavier comme Chrome. Seulement juste après un appui (jamais pour un champ que la page remplit ou sélectionne d'elle-même au chargement).
  var kb = {t: 0};
  document.addEventListener('touchend', function(){ kb.t = Date.now(); }, {passive:true, capture:true});
  document.addEventListener('focusin', function(e){
    var el = (e.composedPath && e.composedPath()[0]) || e.target;
    if (!editable(el) || el.readOnly || el.disabled || Date.now() - kb.t > 4000) return;
    try { if ((el.getAttribute('inputmode') || '').toLowerCase() === 'none') return; } catch(err) {}
    try { AndroidMT.wantKeyboard(); } catch(err) {}
  }, true);
  document.addEventListener('focusout', function(e){
    var el = (e.composedPath && e.composedPath()[0]) || e.target;
    if (editable(el)) { try { AndroidMT.leftField(); } catch(err) {} }
  }, true);

  // Journal de bug activé : la fenêtre du site ouverte par un appui (recherche, liste des chapitres, menu) est relevée un instant après (« fenetre-site » : sa structure,
  // ses tailles, l'état de la page), pour voir ce qui s'affiche si elle ne se comporte pas comme dans Chrome. Rien n'est changé dans la page ; six relevés par page au plus.
  function swd(el){ if (!el || !el.tagName) return null; var cs = getComputedStyle(el), r = el.getBoundingClientRect(), c = typeof el.className === 'string' ? el.className : (el.className && el.className.baseVal) || '';
    var o = {t: el.tagName.toLowerCase(), r: [Math.round(r.left), Math.round(r.top), Math.round(r.width), Math.round(r.height)]};
    if (el.id) o.id = String(el.id).slice(0, 40); if (c.trim()) o.c = c.trim().slice(0, 90);
    if (cs.position !== 'static') o.p = cs.position; if (cs.display === 'none') o.d = 'none'; if (cs.visibility !== 'visible') o.v = cs.visibility;
    if (cs.opacity !== '1') o.o = cs.opacity; if (cs.transform !== 'none') o.tr = cs.transform.slice(0, 60);
    var bf = cs.backdropFilter || cs.webkitBackdropFilter; if (bf && bf !== 'none') o.bf = bf; if (cs.filter !== 'none') o.fi = cs.filter.slice(0, 40);
    if (!/rgba\(0, 0, 0, 0\)|transparent/.test(cs.backgroundColor)) o.bg = cs.backgroundColor;
    var tx = ''; for (var i = 0; i < el.childNodes.length; i++) if (el.childNodes[i].nodeType === 3) tx += el.childNodes[i].textContent;
    tx = tx.replace(/\s+/g, ' ').trim(); if (tx) o.x = tx.slice(0, 30);
    var ph = el.getAttribute && el.getAttribute('placeholder'); if (ph) o.ph = ph.slice(0, 30);
    if (el.children.length) o.n = el.children.length;
    return o; }
  function swTree(el, depth, budget){ var o = swd(el); if (budget.n-- <= 0) return o; if (depth < 4 && el.children.length) { o.k = []; for (var i = 0; i < el.children.length && i < 12; i++) o.k.push(swTree(el.children[i], depth + 1, budget)); } return o; }
  var sw = {n: 0, timer: null, last: null};
  document.addEventListener('touchend', function(){
    if (!DBG.on || sw.n >= 6 || tp.moved || Date.now() - tp.t > 300 || !tp.before) return;
    var before = tp.before;
    clearTimeout(sw.timer);                         // un relevé par appui : le dernier appui compte
    sw.timer = setTimeout(function(){
      try {
        var c = layerAt(innerWidth / 2, innerHeight / 2);
        if (!c || c === before.c || c === sw.last || sw.n >= 6) return;
        sw.last = c;
        var r = c.getBoundingClientRect(); if (r.width * r.height < innerWidth * innerHeight * 0.5) return;
        sw.n++;
        var a = document.activeElement, v = window.visualViewport;
        AndroidMT.siteWindow(JSON.stringify({fenetre: swTree(c, 0, {n: 70}), actif: swd(a), corps: getComputedStyle(document.body).overflowY, vue: innerWidth + 'x' + innerHeight,
          visuel: v ? Math.round(v.width) + 'x' + Math.round(v.height) : '', points: [[0.5,0.2],[0.5,0.5],[0.5,0.8]].map(function(q){ var d = swd(document.elementFromPoint(innerWidth*q[0], innerHeight*q[1]));
            return d ? d.t + (d.id ? '#' + d.id : '') + (d.c ? '.' + d.c.split(/\s+/).slice(0, 3).join('.') : '') : null; }), etat: JSON.parse(state(false))}));
      } catch(err) {}
    }, 1200);
  }, {passive:true, capture:true});

  // gomme : tant qu'elle est active, un appui simple sur une traduction la supprime (l'original réapparaît dessous) ; ni les barres ni un lien éventuel ne réagissent à cet appui
  function patchAt(x, y){
    var best = null, bestArea = 1e18, bestId = null;
    for (var id in S.entries){
      var e = S.entries[id]; if (!e.div || e.div.style.display === 'none') continue;
      var kids = e.div.children;
      for (var i=0;i<kids.length;i++){
        var k = kids[i]; if (!k.getAttribute || !k.getAttribute('data-bid') || k.getAttribute('data-inert') || k.style.display === 'none') continue;
        var r = k.getBoundingClientRect();
        if (r.width > 0 && x >= r.left && x <= r.right && y >= r.top && y <= r.bottom && r.width * r.height < bestArea) { best = k; bestArea = r.width * r.height; bestId = id; }
      }
    }
    return best ? {el:best, id:bestId} : null;
  }
  function setErase(on){
    ER.on = !!on;
    for (var id in S.entries){
      var e = S.entries[id]; if (!e.div) continue;
      var kids = e.div.children;
      for (var i=0;i<kids.length;i++){ var k = kids[i]; if (k.getAttribute && k.getAttribute('data-bid') && !k.getAttribute('data-inert')) mark(k, ER.on); }
    }
  }
  var EP = {x:0, y:0, t:0, moved:false};
  document.addEventListener('touchstart', function(e){
    if (e.touches.length !== 1) { EP.moved = true; return; }
    EP.x = e.touches[0].clientX; EP.y = e.touches[0].clientY; EP.t = Date.now(); EP.moved = false;
  }, {passive:true, capture:true});
  document.addEventListener('touchmove', function(e){
    if (!e.touches.length) return;
    if (Math.abs(e.touches[0].clientX - EP.x) > 10 || Math.abs(e.touches[0].clientY - EP.y) > 10) EP.moved = true;
  }, {passive:true, capture:true});
  document.addEventListener('touchend', function(e){
    if (!ER.on || EP.moved || Date.now() - EP.t > 300 || e.changedTouches.length !== 1) return;
    var h = patchAt(EP.x, EP.y); if (!h) return;
    ER.t = Date.now(); ER.x = EP.x; ER.y = EP.y;
    clearTimeout(tp.timer); tp.last = 0;                         // ce toucher ne sert qu'à effacer : il n'ouvre ni ne ferme les barres
    var el = h.el;
    el.style.display = 'none';                                   // la traduction disparaît tout de suite ; l'application enregistre la suppression et redessine la page
    try { AndroidMT.onErase(h.id, el.getAttribute('data-bid'), el.getAttribute('data-src'), el.getAttribute('data-tr')); } catch(err) {}
  }, {passive:true, capture:true});
  document.addEventListener('click', function(e){
    if (!ER.on) return;
    if ((Date.now() - ER.t < 700 && Math.abs(e.clientX - ER.x) < 30 && Math.abs(e.clientY - ER.y) < 30) || patchAt(e.clientX, e.clientY)) { e.preventDefault(); e.stopImmediatePropagation(); }
  }, true);
  // tests automatiques : rejoue un appui simple au centre de la première traduction visible (faux s'il n'y en a pas)
  function testErase(){
    var pick = null;
    for (var id in S.entries){
      var e = S.entries[id]; if (!e.div) continue;
      var kids = e.div.children;
      for (var i=0;i<kids.length && !pick;i++){
        var k = kids[i]; if (!k.getAttribute || !k.getAttribute('data-bid') || k.getAttribute('data-inert') || k.style.display === 'none') continue;
        var r = k.getBoundingClientRect(), cx = r.left + r.width / 2, cy = r.top + r.height / 2;
        if (r.width > 0 && cx >= 0 && cx <= window.innerWidth && cy >= 0 && cy <= window.innerHeight) pick = {x:cx, y:cy};
      }
      if (pick) break;
    }
    if (!pick) return false;
    var tgt = document.elementFromPoint(pick.x, pick.y) || document.body;
    function fire(type){
      var t = new Touch({identifier: 7, target: tgt, clientX: pick.x, clientY: pick.y});
      var list = (type === 'touchend') ? [] : [t];
      tgt.dispatchEvent(new TouchEvent(type, {bubbles:true, cancelable:true, touches:list, targetTouches:list, changedTouches:[t]}));
    }
    fire('touchstart'); setTimeout(function(){ fire('touchend'); }, 80);
    return true;
  }

  // textes écartés : chaque texte lu mais laissé de côté est entouré (cadres posés dans le calque de l'image, sans effet sur les appuis) ; tant que le mode est actif, un appui simple sur un cadre
  // demande sa traduction (le cadre s'assombrit en attendant) ; ni les barres ni un lien éventuel ne réagissent à cet appui
  var DS = {on:false, t:0, x:0, y:0};
  function setDiscs(id, list, w, h){
    var e = S.entries[id];
    if (!e) { if (!list.length) return true; if (!apply(id, {w:w, h:h, patches:[]})) return false; e = S.entries[id]; }      // page sans traduction : un calque vide porte les cadres (aucun s'il n'y a rien à entourer)
    if (!e || !e.div) return false;
    var kids = e.div.children;
    for (var i=kids.length-1;i>=0;i--){ var k0 = kids[i]; if (k0.getAttribute && k0.getAttribute('data-did') !== null) k0.remove(); }
    for (var j=0;j<list.length;j++){
      var q = list[j], b = document.createElement('div');
      b.setAttribute('data-did', q.id);
      b.style.cssText = 'position:absolute;box-sizing:border-box;pointer-events:none;border:2px dashed rgba(255,150,0,0.95);background:rgba(255,150,0,0.10);';
      b.style.left = (q.x / e.w * 100) + '%'; b.style.top = (q.y / e.h * 100) + '%';
      b.style.width = (q.w / e.w * 100) + '%'; b.style.height = (q.h / e.h * 100) + '%';
      b.style.display = DS.on ? 'block' : 'none';
      e.div.appendChild(b);
    }
    return true;
  }
  function setDisc(on){
    DS.on = !!on;
    for (var id in S.entries){
      var e = S.entries[id]; if (!e.div) continue;
      var kids = e.div.children;
      for (var i=0;i<kids.length;i++){ var k = kids[i]; if (k.getAttribute && k.getAttribute('data-did') !== null) k.style.display = DS.on ? 'block' : 'none'; }
    }
  }
  function discAt(x, y){
    var best = null, bestArea = 1e18, bestId = null;
    for (var id in S.entries){
      var e = S.entries[id]; if (!e.div || e.div.style.display === 'none') continue;
      var kids = e.div.children;
      for (var i=0;i<kids.length;i++){
        var k = kids[i]; if (!k.getAttribute || k.getAttribute('data-did') === null || k.style.display === 'none' || k.getAttribute('data-busy')) continue;
        var r = k.getBoundingClientRect();
        if (r.width > 0 && x >= r.left && x <= r.right && y >= r.top && y <= r.bottom && r.width * r.height < bestArea) { best = k; bestArea = r.width * r.height; bestId = id; }
      }
    }
    return best ? {el:best, id:bestId} : null;
  }
  document.addEventListener('touchend', function(e){
    if (!DS.on || EP.moved || Date.now() - EP.t > 300 || e.changedTouches.length !== 1) return;
    var h = discAt(EP.x, EP.y); if (!h) return;
    DS.t = Date.now(); DS.x = EP.x; DS.y = EP.y;
    clearTimeout(tp.timer); tp.last = 0;                         // ce toucher ne sert qu'à traduire : il n'ouvre ni ne ferme les barres
    h.el.setAttribute('data-busy', '1'); h.el.style.background = 'rgba(255,150,0,0.45)';
    try { AndroidMT.onDiscard(h.id, h.el.getAttribute('data-did')); } catch(err) {}
  }, {passive:true, capture:true});
  document.addEventListener('click', function(e){
    if (!DS.on) return;
    if ((Date.now() - DS.t < 700 && Math.abs(e.clientX - DS.x) < 30 && Math.abs(e.clientY - DS.y) < 30) || discAt(e.clientX, e.clientY)) { e.preventDefault(); e.stopImmediatePropagation(); }
  }, true);
  // tests automatiques : rejoue un appui simple au centre du premier cadre visible (faux s'il n'y en a pas)
  function testDisc(){
    var pick = null;
    for (var id in S.entries){
      var e = S.entries[id]; if (!e.div || e.div.style.display === 'none') continue;
      var kids = e.div.children;
      for (var i=0;i<kids.length && !pick;i++){
        var k = kids[i]; if (!k.getAttribute || k.getAttribute('data-did') === null || k.style.display === 'none' || k.getAttribute('data-busy')) continue;
        var r = k.getBoundingClientRect(), cx = r.left + r.width / 2, cy = r.top + r.height / 2;
        if (r.width > 0 && cx >= 0 && cx <= window.innerWidth && cy >= 0 && cy <= window.innerHeight) pick = {x:cx, y:cy};
      }
      if (pick) break;
    }
    if (!pick) return false;
    var tgt = document.elementFromPoint(pick.x, pick.y) || document.body;
    function fire(type){
      var t = new Touch({identifier: 8, target: tgt, clientX: pick.x, clientY: pick.y});
      var list = (type === 'touchend') ? [] : [t];
      tgt.dispatchEvent(new TouchEvent(type, {bubbles:true, cancelable:true, touches:list, targetTouches:list, changedTouches:[t]}));
    }
    fire('touchstart'); setTimeout(function(){ fire('touchend'); }, 80);
    return true;
  }

  // tests automatiques : où poser un vrai doigt (pixels de la vue) — au centre de la première traduction affichée, et sur une zone d'image sans traduction
  // bad : textes que l'application tient pour supprimés ou ignorés ({image: [numéros]}) ; la page peut les montrer encore un instant, le temps d'être redessinée
  function probe(bad){
    var dpr = window.devicePixelRatio || 1, out = {}, patches = [], first = null;
    for (var id in S.entries){
      var kids = S.entries[id].div.children, skip = bad ? (bad[id] || bad[String(id).replace('~up', '')] || []) : [];
      for (var i=0;i<kids.length;i++){
        var k = kids[i]; if (!k.getAttribute || !k.getAttribute('data-bid')) continue;
        patches.push(k.getBoundingClientRect());
        if (!first && !k.getAttribute('data-inert') && k.style.display !== 'none' && skip.indexOf(+k.getAttribute('data-bid')) < 0) first = k;
      }
    }
    if (first) {
      var r = first.getBoundingClientRect();
      if (r.top < 0 || r.bottom > window.innerHeight) { window.scrollBy(0, r.top + r.height / 2 - window.innerHeight / 2); r = first.getBoundingClientRect(); patches = []; for (var id3 in S.entries){ var kk = S.entries[id3].div.children; for (var i3=0;i3<kk.length;i3++){ if (kk[i3].getAttribute && kk[i3].getAttribute('data-bid')) patches.push(kk[i3].getBoundingClientRect()); } } }
      out.tx = Math.round((r.left + r.width / 2) * dpr); out.ty = Math.round((r.top + r.height / 2) * dpr);
    }
    var imgs = document.images;
    for (var a=0; a<imgs.length && out.ex === undefined; a++){
      var im = imgs[a]; if (im.getAttribute('data-mt-img') || !im.__mtid) continue;
      var ir = im.getBoundingClientRect(); if (ir.width <= 0) continue;
      for (var gy=0.05; gy<0.96 && out.ex === undefined; gy+=0.05){
        for (var gx=0.05; gx<0.96; gx+=0.05){
          var px = ir.left + ir.width * gx, py = ir.top + ir.height * gy;
          if (px < 10 || px > window.innerWidth - 10 || py < 60 || py > window.innerHeight - 60) continue;
          var free = true;
          for (var q=0; q<patches.length; q++){ var pr = patches[q]; if (px > pr.left - 30 && px < pr.right + 30 && py > pr.top - 30 && py < pr.bottom + 30) { free = false; break; } }
          if (free) { out.ex = Math.round(px * dpr); out.ey = Math.round(py * dpr); break; }
        }
      }
    }
    return JSON.stringify(out);
  }

  // chargement différé : beaucoup de sites ne chargent une image que lorsqu'on s'en approche, et seules les images chargées sont traduites.
  // 1) tout de suite, sans rien changer à l'écran : les images à chargement différé du navigateur (loading="lazy") sont chargées, et l'adresse que le site garde en réserve (data-src…)
  //    est donnée aux images encore vides ; 2) si des images de la colonne du chapitre restent vides après quelques secondes et que l'on n'a pas touché l'écran, la page est parcourue
  //    d'un trait puis la position de lecture est rétablie (ni sens de défilement ni avancement de lecture ne sont signalés pendant ce parcours)
  var WK = {epoch:0, touched:false};
  document.addEventListener('touchstart', function(){ WK.touched = true; }, {passive:true, capture:true});
  function sweep(){
    if (S.sweeping) return;
    S.sweeping = true;
    var y0 = window.scrollY, n = 0, t0 = WK.epoch;
    function jump(y){ try { window.scrollTo({top:y, left:0, behavior:'instant'}); } catch(e) { window.scrollTo(0, y); } }
    function finish(restore){
      if (restore) jump(y0);
      S.sweeping = false; sc.y = window.scrollY; nbTick = false; vpTick = false;
      setTimeout(nbCheck, 300); setTimeout(vpReport, 300);
    }
    (function tick(){
      if (WK.touched || t0 !== WK.epoch) { finish(false); return; }
      var h = document.documentElement.scrollHeight, y = window.scrollY, step = Math.max(300, Math.round(window.innerHeight * 0.8));
      if (n++ > 120 || y + window.innerHeight >= h - 4) { finish(true); return; }
      jump(Math.min(h, y + step));
      setTimeout(tick, 160);
    })();
  }
  function wake(strict){
    WK.epoch++; WK.touched = false;
    var l = document.images, promoted = 0, ATTRS = ['data-src','data-lazy-src','data-original','data-lazy','data-url'], IMG = /\.(jpe?g|png|webp|avif|gif)(\?|#|$)/i;
    for (var i=0;i<l.length;i++){
      var im = l[i];
      if (im.complete && im.naturalWidth > 0) continue;
      try { if (im.loading === 'lazy') { im.loading = 'eager'; promoted++; } } catch(e) {}
      var cur = im.getAttribute('src') || '';
      if (cur && cur.indexOf('data:') !== 0) continue;
      for (var k=0;k<ATTRS.length;k++){
        var v = im.getAttribute(ATTRS[k]);
        if (v && (IMG.test(v) || /^https?:\/\//.test(v))) { im.setAttribute('src', v); var ss = im.getAttribute('data-srcset'); if (ss && !im.getAttribute('srcset')) im.setAttribute('srcset', ss); promoted++; break; }
      }
    }
    if (strict) {
      var ep = WK.epoch;
      [2500, 7000].forEach(function(ms){ setTimeout(function(){ if (ep === WK.epoch && !WK.touched && !S.sweeping && chainPending(true) > 0) sweep(); }, ms); });
    }
    return promoted;
  }

  // reprise de lecture : on attend que la hauteur de la page se stabilise (images qui se chargent), puis on se place ; un toucher de l'utilisateur annule
  function resumeTo(pct){
    var tries = 0, lastH = -1, stable = 0, stopped = false;
    document.addEventListener('touchstart', function(){ stopped = true; }, {once:true, passive:true, capture:true});
    (function tick(){
      if (stopped) return;
      var h = document.documentElement.scrollHeight;
      if (h === lastH) stable++; else { stable = 0; lastH = h; }
      tries++;
      if (stable >= 3 || tries > 25) { window.scrollTo(0, Math.round((h - window.innerHeight) * pct / 100)); return; }
      setTimeout(tick, 400);
    })();
  }
  // relevé de l'état de la page pour le journal de bug ; « full » : avec la structure des calques fixes et des cadres
  function state(full){
    var o = {}, b = document.body, h = document.documentElement, v = window.visualViewport;
    try {
      var p = document.createElement('div'); p.style.cssText = 'position:absolute;left:-9999px;top:0;width:1px;height:50vh;visibility:hidden;pointer-events:none';
      (b || h).appendChild(p); o.vh50 = Math.round(p.getBoundingClientRect().height); p.style.height = '50dvh'; o.dvh50 = Math.round(p.getBoundingClientRect().height); p.remove();
    } catch(e) {}
    o.fenetre = innerWidth + 'x' + innerHeight; o.client = h.clientWidth + 'x' + h.clientHeight; o.visuel = v ? Math.round(v.width) + 'x' + Math.round(v.height) + '@' + v.scale + ' +' + Math.round(v.offsetTop) : '';
    o.dpr = window.devicePixelRatio; o.defile = Math.round(scrollY) + '/' + Math.round(h.scrollHeight); o.etat = document.readyState; o.visible = document.visibilityState; o.focusPage = document.hasFocus();
    try { o.corps = getComputedStyle(b).overflowY + ' ' + getComputedStyle(b).position + ' / html ' + getComputedStyle(h).overflowY; o.classes = ((b.className || '') + ' | ' + (h.className || '')).slice(0, 200); } catch(e) {}
    o.actif = dsc(document.activeElement); o.dialogues = document.querySelectorAll('dialog[open]').length;
    o.scripts = document.scripts.length; o.cadres = document.querySelectorAll('iframe').length; o.images = document.images.length;
    var g = document.querySelector('meta[name=generator]'); if (g) o.generateur = (g.content || '').slice(0, 60);
    o.next = !!window.__NEXT_DATA__ || !!document.querySelector('script[src*="/_next/"]');
    if (full) {
      var layers = [], all = document.querySelectorAll('body *');
      for (var i = 0; i < all.length && i < 5000 && layers.length < 6; i++) {
        var el = all[i], cs = getComputedStyle(el); if ((cs.position !== 'fixed' && cs.position !== 'sticky') || cs.display === 'none') continue;
        var r = el.getBoundingClientRect(); if (r.width * r.height < innerWidth * innerHeight * 0.05) continue;
        var inside = false; for (var k = 0; k < layers.length; k++) if (layers[k].el.contains(el)) { inside = true; break; } if (inside) continue;
        layers.push({el: el, t: swTree(el, 0, {n: 60})});
      }
      o.calques = layers.map(function(l){ return l.t; });
      o.cadresListe = Array.prototype.slice.call(document.querySelectorAll('iframe'), 0, 8).map(function(f){ var r = f.getBoundingClientRect(); return String(f.src || '').slice(0, 100) + ' ' + Math.round(r.width) + 'x' + Math.round(r.height); });
      o.points = [[0.5,0.2],[0.5,0.5],[0.5,0.8],[0.2,0.5],[0.8,0.5]].map(function(q){ return dsc(document.elementFromPoint(innerWidth*q[0], innerHeight*q[1])); });
    }
    return JSON.stringify(o);
  }
  function debug(on){ DBG.on = !!on; }
  window.__mt = {state:state, debug:debug, wake:wake, probe:probe, collect:collect, collectTail:collectTail, waiting:waiting, chainPending:chainPending, apply:apply, setVisible:setVisible, motion:motion, clear:clear, getB64:getB64, resumeTo:resumeTo, forget:forget, dropPatch:dropPatch, setErase:setErase, testErase:testErase, setDisc:setDisc, setDiscs:setDiscs, testDisc:testDisc};
})();
"""

    /** Fondus d'Original | Traduit et d'arrivée des traductions (coupés si les animations sont réduites). */
    fun motion(on: Boolean): String = ";window.__mt&&window.__mt.motion($on)"
    /** Journal de bug : le script de page envoie ses décisions (appuis, fenêtres des sites) à l'application. */
    fun debug(on: Boolean): String = ";window.__mt&&window.__mt.debug($on)"
}
