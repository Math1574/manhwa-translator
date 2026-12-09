package app.manhwa.core

import java.util.Random
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * Décomposition du lettrage ([Lettering]) : lueur, lettres révélées par leur lueur, dégradé, contour net — et surtout rien de tout cela sur un lettrage ordinaire ou sur le bruit
 * d'un décor texturé mal reconstruit. Lettres simplifiées : cinq barres de 14 × 60 px sur une ligne.
 */
fun letteringTests() {
    val w = 300; val h = 160; val top = 50; val bottom = 110
    val letters = BooleanArray(w * h)
    for (k in 0 until 5) { val x0 = 40 + k * 46; for (y in top until bottom) for (x in x0 until x0 + 14) letters[y * w + x] = true }
    val boxes = listOf(intArrayOf(30, top, 270, bottom))
    val letterPx = 60f
    fun rgb(r: Int, g: Int, b: Int) = (r.coerceIn(0, 255) shl 16) or (g.coerceIn(0, 255) shl 8) or b.coerceIn(0, 255)
    fun ch(c: Int, s: Int) = (c shr s) and 0xFF
    fun dist(a: Int, c: Int): Float { val dr = ch(a, 16) - ch(c, 16); val dg = ch(a, 8) - ch(c, 8); val db = ch(a, 0) - ch(c, 0); return sqrt((dr * dr + dg * dg + db * db).toFloat()) }
    fun opaque(c: Int) = (0xFF shl 24) or (c and 0xFFFFFF)
    // distance (pixels) de chaque pixel aux lettres
    val dLetters = Lettering.chamfer(letters, w, h, 3 * 200).let { cd -> FloatArray(w * h) { cd[it] / 3f } }
    fun near(r: Float) = BooleanArray(w * h) { dLetters[it] <= r }
    fun plan(mode: Erasure.Mode, layer: Int, mask: BooleanArray, ink: BooleanArray, core: BooleanArray?, text: Int) =
        Erasure.Plan(mode, 0, 0, w, h, mask, IntArray(w * h) { opaque(layer) }, opaque(layer), opaque(text), false, null, ink = ink, core = core)

    T.test("lettrage : texte noir ordinaire sur fond blanc → rien à ajouter") {
        val px = IntArray(w * h) { if (letters[it]) opaque(rgb(12, 12, 12)) else opaque(0xFFFFFF) }
        val r = Lettering.analyze(plan(Erasure.Mode.FLAT, 0xFFFFFF, near(2f), letters, letters, 0x0C0C0C), px, boxes, letterPx, 5)
        T.ok(r != null, "analysé")
        T.ok(r != null && !r.inverse && r.glow == 0 && r.gradient == null && r.outline == 0, "ni lueur, ni dégradé, ni contour, ni lettres inversées : ${r?.info}")
        T.ok(r != null && dist(r.fill, 0x0C0C0C) < 10f, "remplissage noir")
    }

    // lueur : lettres épaissies de 3 px puis floutées (écart type 9 px), de couleur pleine [glow], posée sur le fond [bg] ; lettres de couleur [fill] par-dessus
    val blur = run {
        val spread = near(3f)
        val sigma = 9f; val rad = (3 * sigma).toInt()
        val kern = FloatArray(2 * rad + 1) { exp(-((it - rad) * (it - rad)) / (2f * sigma * sigma)) }.let { k -> val s = k.sum(); FloatArray(k.size) { k[it] / s } }
        val tmp = FloatArray(w * h); val out = FloatArray(w * h)
        for (y in 0 until h) for (x in 0 until w) { var s = 0f; for (k in -rad..rad) { val xx = x + k; if (xx in 0 until w && spread[y * w + xx]) s += kern[k + rad] }; tmp[y * w + x] = s }
        for (y in 0 until h) for (x in 0 until w) { var s = 0f; for (k in -rad..rad) { val yy = y + k; if (yy in 0 until h) s += kern[k + rad] * tmp[yy * w + x] }; out[y * w + x] = s }
        out
    }
    fun glowing(bg: Int, fill: Int, glow: Int) = IntArray(w * h) {
        if (letters[it]) opaque(fill) else {
            val a = min(1f, 1.3f * blur[it])
            opaque(rgb((ch(bg, 16) + (ch(glow, 16) - ch(bg, 16)) * a).toInt(), (ch(bg, 8) + (ch(glow, 8) - ch(bg, 8)) * a).toInt(), (ch(bg, 0) + (ch(glow, 0) - ch(bg, 0)) * a).toInt()))
        }
    }

    T.test("lettrage : lettres blanches révélées par une lueur rose sur fond blanc → lettres blanches et lueur rose") {
        val pink = rgb(232, 96, 150)
        val px = glowing(0xFFFFFF, 0xFFFFFF, pink)
        // l'effacement voit la lueur comme de l'encre (plus sombre que le fond) ; les lettres blanches en sont les trous
        val ink = BooleanArray(w * h) { dist(px[it] and 0xFFFFFF, 0xFFFFFF) > 40f }
        val mask = BooleanArray(w * h) { letters[it] || dist(px[it] and 0xFFFFFF, 0xFFFFFF) > 2f }
        val p = plan(Erasure.Mode.FLAT, 0xFFFFFF, mask, ink, ink, 0xE86096)
        val r = Lettering.analyze(p, px, boxes, letterPx, 5)
        T.ok(r != null && r.inverse, "lettres inversées reconnues : ${r?.info}")
        T.ok(r != null && dist(r.fill, 0xFFFFFF) < 12f, "remplissage blanc")
        T.ok(r != null && r.glow != 0 && dist(r.glow, pink) < 60f, "lueur rose (${r?.glow?.let { "%06X".format(it) }})")
        T.ok(r != null && r.glowPx in 6f..30f, "portée de la lueur plausible (${r?.glowPx})")
        T.ok(r != null && r.gradient == null && r.outline == 0, "ni dégradé ni contour")
        var hit = 0; var miss = 0
        if (r != null) for (i in 0 until w * h) if (letters[i] && dLetters[i] == 0f) { if (r.core[i]) hit++ else miss++ }
        T.ok(hit > 0 && miss < 0.2f * (hit + miss), "les lettres trouvées sont les barres blanches ($hit trouvés, $miss manqués)")
        if (r != null) {
            val q = Lettering.apply(p, r)
            T.ok(q.ink === r.core && q.core === r.core && !q.outlined, "plan : encre et cœur = les lettres (la police et la taille s'y mesurent)")
            T.ok(dist(q.textColor and 0xFFFFFF, 0xFFFFFF) < 12f && q.glow != 0, "plan : texte blanc, lueur gardée")
            val s = TextPaint.decide(Erasure.Mode.FLAT, 0xFFFFFF, 0xFFFFFF, q.textColor, false, q.haloColor, q.haloPx, letterPx, emptyList(), r)
            T.ok(dist(s.fill, 0xFFFFFF) < 12f, "peinture : lettres blanches gardées malgré le fond blanc (la lueur porte la lecture) : ${s.info}")
            T.ok(s.glow != 0 && s.glowRel > 0.05f && s.measured, "peinture : lueur mesurée (${s.glowRel})")
            T.ok(abs(TextPaint.glowSigma(r.glowPx) / letterPx - s.glowRel) < 1e-4f, "flou de la lueur tiré de sa portée")
        }
        val plain = Lettering.analyze(plan(Erasure.Mode.FLAT, 0xFFFFFF, near(2f), letters, letters, 0), IntArray(w * h) { if (letters[it]) opaque(0x101010) else opaque(0xFFFFFF) }, boxes, letterPx, 5)
        T.ok(plain != null && Lettering.apply(p, plain) === p, "plan inchangé pour un lettrage ordinaire")
    }

    T.test("lettrage : bulle effacée en entier (aucun pixel non effacé autour des lignes) → lettres révélées par leur lueur reconnues quand même") {
        val pink = rgb(232, 96, 150)
        val px = glowing(0xFFFFFF, 0xFFFFFF, pink)
        val ink = BooleanArray(w * h) { dist(px[it] and 0xFFFFFF, 0xFFFFFF) > 40f }
        val r = Lettering.analyze(plan(Erasure.Mode.FLAT, 0xFFFFFF, BooleanArray(w * h) { true }, ink, ink, 0xE86096), px, boxes, letterPx, 5)
        T.ok(r != null && r.inverse && r.glow != 0 && dist(r.fill, 0xFFFFFF) < 12f, "lettres blanches et lueur : ${r?.info}")
    }

    T.test("lettrage : lettres blanches sur fond crème, révélées par une lueur brune → lettres blanches (plus claires que le fond) et lueur brune") {
        val cream = rgb(247, 238, 224); val brown = rgb(170, 94, 44)
        val px = glowing(cream, 0xFFFFFF, brown)
        val ink = BooleanArray(w * h) { dist(px[it] and 0xFFFFFF, cream) > 40f }
        val mask = BooleanArray(w * h) { letters[it] || dist(px[it] and 0xFFFFFF, cream) > 2f }
        val r = Lettering.analyze(plan(Erasure.Mode.FLAT, cream, mask, ink, ink, brown), px, boxes, letterPx, 5)
        T.ok(r != null && r.inverse, "lettres inversées reconnues malgré l'écart des lettres au fond : ${r?.info}")
        T.ok(r != null && dist(r.fill, 0xFFFFFF) < 12f, "remplissage blanc, pas crème")
        T.ok(r != null && r.glow != 0 && dist(r.glow, brown) < 60f, "lueur brune")
    }

    T.test("lettrage : dégradé vertical du remplissage → dégradé, dans le bon sens") {
        val light = rgb(90, 170, 230); val dark = rgb(20, 40, 90)
        val px = IntArray(w * h) {
            if (!letters[it]) opaque(0xFFFFFF) else {
                val t = ((it / w) - top).toFloat() / (bottom - 1 - top)
                opaque(rgb((ch(light, 16) + (ch(dark, 16) - ch(light, 16)) * t).toInt(), (ch(light, 8) + (ch(dark, 8) - ch(light, 8)) * t).toInt(), (ch(light, 0) + (ch(dark, 0) - ch(light, 0)) * t).toInt()))
            }
        }
        val r = Lettering.analyze(plan(Erasure.Mode.FLAT, 0xFFFFFF, near(2f), letters, letters, 0x37689E), px, boxes, letterPx, 5)
        val g = r?.gradient
        T.ok(g != null, "dégradé trouvé : ${r?.info}")
        if (g != null) {
            T.ok(abs(g.dy) > 0.95f, "direction verticale (${g.dx}, ${g.dy})")
            val topC = if (g.dy > 0f) g.from else g.to; val botC = if (g.dy > 0f) g.to else g.from
            T.ok(dist(topC, light) < 50f && dist(botC, dark) < 50f, "clair en haut, sombre en bas (%06X → %06X)".format(topC, botC))
            T.ok(g.fit > 0.9f, "bien ajusté (${g.fit})")
        }
        T.ok(r != null && !r.inverse && r.glow == 0, "ni lueur ni lettres inversées")
    }

    T.test("lettrage : remplissage uni coloré → pas de dégradé") {
        val px = IntArray(w * h) { if (letters[it]) opaque(rgb(200, 30, 60)) else opaque(0xFFFFFF) }
        val r = Lettering.analyze(plan(Erasure.Mode.FLAT, 0xFFFFFF, near(2f), letters, letters, 0xC81E3C), px, boxes, letterPx, 5)
        T.ok(r != null && r.gradient == null && r.glow == 0 && !r.inverse, "uni : ${r?.info}")
        T.ok(r != null && dist(r.fill, rgb(200, 30, 60)) < 8f, "couleur du remplissage")
    }

    T.test("lettrage : contour blanc net autour de lettres sombres sur fond gris → contour, pas de lueur") {
        val ring = BooleanArray(w * h) { !letters[it] && dLetters[it] <= 3f }
        val px = IntArray(w * h) { if (letters[it]) opaque(rgb(30, 30, 30)) else if (ring[it]) opaque(0xFFFFFF) else opaque(rgb(128, 128, 128)) }
        val ink = BooleanArray(w * h) { letters[it] || ring[it] }
        val r = Lettering.analyze(plan(Erasure.Mode.FLAT, rgb(128, 128, 128), near(5f), ink, letters, 0x1E1E1E), px, boxes, letterPx, 5)
        T.ok(r != null && !r.inverse && r.glow == 0, "ni lueur ni lettres inversées : ${r?.info}")
        T.ok(r != null && r.outline != 0 && dist(r.outline, 0xFFFFFF) < 30f, "contour blanc mesuré")
        T.ok(r != null && r.outlinePx in 2.5f..5f, "épaisseur du contour (${r?.outlinePx})")
    }

    T.test("lettrage : bruit d'un décor texturé mal reconstruit autour des lettres → pas de lueur") {
        // écart au fond reconstruit qui décroît en s'éloignant des lettres (comme une lueur), mais de signe quelconque d'un pixel à l'autre
        val base = rgb(120, 140, 160); val rnd = Random(7)
        val px = IntArray(w * h) {
            if (letters[it]) opaque(rgb(20, 20, 20)) else {
                val amp = 80f * max(0f, 1f - dLetters[it] / 16f)
                opaque(rgb(ch(base, 16) + ((rnd.nextFloat() * 2 - 1) * amp).toInt(), ch(base, 8) + ((rnd.nextFloat() * 2 - 1) * amp).toInt(), ch(base, 0) + ((rnd.nextFloat() * 2 - 1) * amp).toInt()))
            }
        }
        val r = Lettering.analyze(plan(Erasure.Mode.ART, base, near(20f), letters, letters, 0x141414), px, boxes, letterPx, 5)
        T.ok(r != null && r.glow == 0 && !r.inverse && r.gradient == null, "rien d'ajouté : ${r?.info}")
    }
}
