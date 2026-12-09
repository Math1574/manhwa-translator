package app.manhwa.core

import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * Lettrage d'origine décomposé en couches, pour que la traduction en reprenne l'apparence : remplissage des lettres (uni ou en dégradé), contour net, lueur douce.
 *
 * Tout part de ce que l'effacement a retiré : pour chaque pixel effacé, l'écart entre l'original et le fond reconstruit (couche du plan) dit ce qui appartenait au lettrage.
 * Autour des lettres, cet écart, rangé par distance aux lettres, donne le profil du décor :
 *  - il tombe à rien en un ou deux pixels : lettrage simple (bord adouci) ;
 *  - il reste haut puis tombe d'un coup : contour (sa largeur, sa couleur) ;
 *  - il décroît peu à peu sur une bonne distance : lueur (sa portée, sa couleur).
 *
 * Lettrage « inversé » : des lettres de la couleur du fond (blanches sur fond blanc) ne se voient que grâce à leur lueur (rose, orange…). L'effacement ne voit alors que la lueur,
 * logée entre les lettres et dans leurs creux, et la traduction était dessinée de la couleur de la lueur, en lettres grasses. Les lettres sont ici les « trous » de la lueur :
 * les pixels couleur du fond que la lueur entoure entièrement. Elles ne sont retenues que si la lueur qui les entoure s'éteint peu à peu (une vraie lueur) ; les contreformes d'un
 * texte ordinaire (l'intérieur d'un O) sont aussi des trous, mais le trait qui les entoure s'arrête net.
 *
 * Dégradé : la couleur du cœur des lettres varie régulièrement d'un bout à l'autre du bloc (de haut en bas, de gauche à droite ou en diagonale). Il n'est retenu que s'il est net
 * (couleurs des deux bouts bien distinctes), régulier (la position explique l'essentiel des variations, sans aller-retour) et porté par assez de pixels.
 */
object Lettering {
    /** Journal de mise au point (banc d'essai). */
    @JvmField var trace: ((String) -> Unit)? = null
    /** Banc d'essai : analyse coupée (rendu d'avant), pour comparer. */
    @JvmField var enabled: Boolean = true

    /**
     * Dégradé du remplissage : couleur [from] au début et [to] à la fin, le long de la direction ([dx], [dy]) (vecteur unitaire, y vers le bas). [fit] : part des variations de
     * couleur expliquée par la position (0..1).
     */
    class Gradient(val from: Int, val to: Int, val dx: Float, val dy: Float, val fit: Float)

    /**
     * Décomposition retenue. [core] : remplissage des lettres (pixels du plan) ; [fill] : sa couleur (RVB) ; [gradient] : dégradé du remplissage, null s'il est uni.
     * [outline] / [outlinePx] : contour net (RVB, 0 = aucun) et sa largeur en pixels du plan ; [glow] / [glowPx] : lueur (RVB, 0 = aucune) et sa portée en pixels du plan
     * (distance aux lettres où elle n'est plus qu'un cinquième de son éclat). [inverse] : lettres de la couleur du fond, révélées par leur lueur.
     */
    class Result(
        val core: BooleanArray, val fill: Int, val gradient: Gradient?, val outline: Int, val outlinePx: Float, val glow: Int, val glowPx: Float, val inverse: Boolean, val info: String,
    )

    private fun r(c: Int) = (c shr 16) and 0xFF
    private fun g(c: Int) = (c shr 8) and 0xFF
    private fun b(c: Int) = c and 0xFF
    private fun rgb(r: Int, g: Int, b: Int) = (r.coerceIn(0, 255) shl 16) or (g.coerceIn(0, 255) shl 8) or b.coerceIn(0, 255)
    private fun dist(a: Int, c: Int): Float { val dr = r(a) - r(c); val dg = g(a) - g(c); val db = b(a) - b(c); return sqrt((dr * dr + dg * dg + db * db).toFloat()) }
    private fun hex(c: Int) = "%06X".format(c and 0xFFFFFF)

    /** Distance de chanfrein (3-4, en tiers de pixel) de chaque pixel à l'ensemble [set], bornée à [cap] (tiers de pixel). */
    internal fun chamfer(set: BooleanArray, w: Int, h: Int, cap: Int): IntArray {
        val d = IntArray(w * h) { if (set[it]) 0 else cap }
        for (y in 0 until h) for (x in 0 until w) {
            val i = y * w + x; var v = d[i]; if (v == 0) continue
            if (x > 0) v = min(v, d[i - 1] + 3)
            if (y > 0) { v = min(v, d[i - w] + 3); if (x > 0) v = min(v, d[i - w - 1] + 4); if (x < w - 1) v = min(v, d[i - w + 1] + 4) }
            d[i] = v
        }
        for (y in h - 1 downTo 0) for (x in w - 1 downTo 0) {
            val i = y * w + x; var v = d[i]; if (v == 0) continue
            if (x < w - 1) v = min(v, d[i + 1] + 3)
            if (y < h - 1) { v = min(v, d[i + w] + 3); if (x < w - 1) v = min(v, d[i + w + 1] + 4); if (x > 0) v = min(v, d[i + w - 1] + 4) }
            d[i] = v
        }
        return d
    }

    /** Profil du décor autour de [core] : pour chaque distance (pixels entiers 1..[rmax]), écart moyen au fond, couleur moyenne et nombre de pixels. */
    /**
     * Profil du décor : écart au fond par distance aux lettres, diminué du plancher de bruit ([floor] : l'écart qui reste loin des lettres, celui d'un fond texturé mal
     * reconstruit ou d'une compression ; il ne fait pas une lueur). Le pic est cherché du deuxième au quatrième pixel (une lueur est la plus forte un peu à l'écart des lettres ;
     * le tout premier pixel mêle lettre et décor).
     */
    private class Profile(raw: FloatArray, val color: IntArray, val count: IntArray, val bg: IntArray, val signed: Array<DoubleArray>, val absSum: DoubleArray) {
        val floor: Float
        val meanD: FloatArray
        val peakAt: Int
        val peak: Float
        init {
            // le tout premier pixel mêle la lettre et son décor (bord adouci) : le pic est cherché du deuxième au quatrième
            val top0 = min(4, raw.size - 1)
            var pa = min(2, top0); for (d in pa..top0) if (count[d] >= 8 && raw[d] > raw[pa]) pa = d
            val tail = (pa + 1 until raw.size).filter { count[it] >= 8 }.map { raw[it] }.sorted()
            floor = if (tail.size >= 3) tail[(tail.size * 0.2f).toInt()] else 0f
            meanD = FloatArray(raw.size) { max(0f, raw[it] - floor) }
            peakAt = pa; peak = meanD[pa]
        }
        /** Première distance (interpolée), au-delà du pic, où l'écart passe sous [frac] du pic ; la portée maximale s'il n'y passe jamais. */
        fun fall(frac: Float): Float {
            val p = peak; if (p <= 0f) return 0f
            val lim = frac * p
            for (d in peakAt + 1 until meanD.size) {
                if (count[d] < 8) return (d - 1).toFloat()
                if (meanD[d] < lim) { val a = meanD[d - 1]; val b = meanD[d]; return (d - 1) + if (a > b) ((a - lim) / (a - b)).coerceIn(0f, 1f) else 1f }
            }
            return (meanD.size - 1).toFloat()
        }
        /**
         * Cohérence de l'écart au fond sur les distances [from]..[to] : longueur de l'écart moyen (en couleur, avec son signe) rapportée à l'écart moyen en valeur absolue.
         * Une lueur ou un contour teintent le fond dans un même sens (proche de 1) ; le bruit d'un fond texturé mal reconstruit va dans tous les sens (proche de 0).
         */
        fun coherence(from: Int, to: Int): Float {
            var sr = 0.0; var sg = 0.0; var sb = 0.0; var a = 0.0
            for (d in max(1, from)..min(meanD.size - 1, to)) { sr += signed[0][d]; sg += signed[1][d]; sb += signed[2][d]; a += absSum[d] }
            return if (a <= 0.0) 0f else (sqrt(sr * sr + sg * sg + sb * sb) / a).toFloat()
        }
        /** Plus forte chute d'un pixel au suivant au-delà du pic, rapportée au pic : un contour finit d'un coup, une lueur s'éteint peu à peu. */
        fun cliff(): Float {
            if (peak <= 0f) return 0f
            var m = 0f
            for (d in peakAt until meanD.size - 1) { if (count[d + 1] < 8) break; m = max(m, (meanD[d] - meanD[d + 1]) / peak) }
            return m
        }
    }

    private fun profile(core: BooleanArray, w: Int, h: Int, near: BooleanArray, dmap: FloatArray, px: IntArray, bgOf: IntArray, rmax: Int): Profile {
        val cd = chamfer(core, w, h, 3 * (rmax + 2))
        val sum = DoubleArray(rmax + 1); val n = IntArray(rmax + 1); val sr = LongArray(rmax + 1); val sg = LongArray(rmax + 1); val sb = LongArray(rmax + 1)
        val br = LongArray(rmax + 1); val bgg = LongArray(rmax + 1); val bbb = LongArray(rmax + 1)
        val signed = Array(3) { DoubleArray(rmax + 1) }
        for (i in 0 until w * h) {
            if (!near[i]) continue
            val d = (cd[i] + 1) / 3; if (d < 1 || d > rmax) continue
            sum[d] += dmap[i].toDouble(); n[d]++; val c = px[i]; sr[d] += r(c); sg[d] += g(c); sb[d] += b(c)
            val q = bgOf[i]; br[d] += r(q); bgg[d] += g(q); bbb[d] += b(q)
            if (dmap[i] > 0f) { signed[0][d] += (r(c) - r(q)).toDouble(); signed[1][d] += (g(c) - g(q)).toDouble(); signed[2][d] += (b(c) - b(q)).toDouble() }
        }
        val meanD = FloatArray(rmax + 1) { if (n[it] > 0) (sum[it] / n[it]).toFloat() else 0f }
        val col = IntArray(rmax + 1) { if (n[it] > 0) rgb((sr[it] / n[it]).toInt(), (sg[it] / n[it]).toInt(), (sb[it] / n[it]).toInt()) else 0 }
        val bgc = IntArray(rmax + 1) { if (n[it] > 0) rgb((br[it] / n[it]).toInt(), (bgg[it] / n[it]).toInt(), (bbb[it] / n[it]).toInt()) else 0 }
        return Profile(meanD, col, n, bgc, signed, sum)
    }

    /** Nature du décor d'après son profil : 0 aucun (bord adouci), 1 contour net, 2 lueur douce. */
    /**
     * Nature du décor d'après son profil : 0 aucun (bord adouci, bruit), 1 contour net, 2 lueur douce. [noisy] : fond reconstruit sur un dessin ou un fond texturé (le décor doit
     * y ressortir plus nettement du bruit).
     */
    private fun kind(p: Profile, letterPx: Float, noisy: Boolean): Int {
        if (p.peak < (if (noisy) 40f else 28f) || p.peak < 2f * p.floor) return 0
        val d80 = p.fall(0.8f); val d20 = p.fall(0.2f)
        if (d20 <= 2.6f) return 0
        // une lueur teinte le fond d'une même couleur (cohérence ≥ 0,8) : l'écart d'un fond texturé mal reconstruit, aussi fort soit-il, va dans tous les sens
        val soft = d20 - d80 >= max(3f, 0.06f * letterPx) && d80 <= 0.55f * d20 && p.cliff() <= 0.35f && p.coherence(p.peakAt, ceil(d20).toInt()) >= 0.8f
        if (soft) return 2
        if (d80 >= 2.2f && d20 - d80 <= max(2.5f, 0.45f * d80)) return 1
        return 0
    }

    /**
     * Décompose le lettrage d'un bloc. [px] : pixels d'origine de la région du plan ; [boxes] : lignes d'origine en pixels du plan (x0, y0, x1, y1, bornes hautes exclues) ;
     * [letterPx] : hauteur des lettres en pixels du plan ; [glyphs] : nombre de lettres du texte lu. null quand rien n'est mesurable.
     */
    fun analyze(plan: Erasure.Plan, px: IntArray, boxes: List<IntArray>, letterPx: Float, glyphs: Int): Result? {
        val w = plan.w; val h = plan.h
        if (w < 8 || h < 8 || boxes.isEmpty() || letterPx < 6f) return null
        val inBox = BooleanArray(w * h)
        for (bx in boxes) for (y in max(0, bx[1]) until min(h, bx[3])) for (x in max(0, bx[0]) until min(w, bx[2])) inBox[y * w + x] = true
        // écart de chaque pixel au fond reconstruit (0 hors de la zone effacée : l'effacement l'a jugé fond)
        val dmap = FloatArray(w * h)
        val bgOf = IntArray(w * h) { if (plan.mask[it]) plan.layer[it] and 0xFFFFFF else px[it] and 0xFFFFFF }
        for (i in 0 until w * h) if (plan.mask[i]) dmap[i] = dist(px[i] and 0xFFFFFF, bgOf[i])
        val rmax = max(4, min(80, (0.8f * letterPx).toInt()))
        val noisy = plan.mode != Erasure.Mode.FLAT
        // voisinage des lignes : là où se mesure le décor (pas le dessin plus loin)
        val boxSet = inBox
        val nearD = chamfer(boxSet, w, h, 3 * (rmax + 2))
        val near = BooleanArray(w * h) { nearD[it] <= 3 * rmax }
        var boxN = 0; for (v in inBox) if (v) boxN++
        if (boxN < 60) return null

        // couleur du fond autour du bloc (pixels non effacés de la lisière du voisinage) : des lettres « couleur du fond » s'y comparent, pas au fond reconstruit sous elles
        // (sur un dessin, l'effacement y peint une teinte voisine qui les rendait plus sombres que le fond). Sans objet quand ce fond est trop varié (dessin chargé).
        // Une bulle effacée en entier (aplat de tout son intérieur) n'a pas de pixel non effacé près des lignes : on y prend les pixels que l'effacement n'a pas changés
        // (l'original y est déjà le fond reconstruit), jamais la lueur ni les lettres.
        val rim = ArrayList<Int>()
        for (i in 0 until w * h) if ((!plan.mask[i] || dmap[i] <= 12f) && nearD[i] >= 3 * rmax / 2 && nearD[i] <= 3 * rmax) rim.add(px[i] and 0xFFFFFF)
        val rimC = if (rim.size >= 50) medianColor(rim.toIntArray(), rim.indices.toList()) else 0
        val rimSpread = if (rim.size >= 50) rim.map { dist(it, rimC) }.sorted().let { it[it.size / 2] } else Float.MAX_VALUE
        val dOut: FloatArray? = if (rimSpread <= 30f) FloatArray(w * h) { dist(px[it] and 0xFFFFFF, rimC) } else null

        // 1) cœur ordinaire : celui du plan (lettres sans halo), sinon l'encre
        val ink = plan.letterInk ?: plan.ink
        var coreA = plan.letterCore ?: plan.core ?: ink ?: return null
        var aInfo = "cœur du plan"
        if (ink != null && coreA !== ink) {
            val inkDepth = chamfer(BooleanArray(w * h) { !ink[it] }, w, h, 60)
            val cd = ArrayList<Int>(); var haloN = 0; var haloDeep = 0
            for (i in 0 until w * h) if (ink[i] && inBox[i]) { if (coreA[i]) cd.add(inkDepth[i]) else haloN++ }
            if (cd.size >= 40 && haloN >= 40) {
                cd.sort(); val med = cd[cd.size / 2]
                for (i in 0 until w * h) if (ink[i] && inBox[i] && !coreA[i] && inkDepth[i] >= med) haloDeep++
                if (haloDeep >= 0.25f * haloN) { coreA = ink; aInfo = "encre entière (le « halo » occupe des lettres : %d %% au cœur des traits)".format(100 * haloDeep / haloN) }
            }
        }
        var aN = 0; for (v in coreA) if (v) aN++
        val profA = if (aN >= 40) profile(coreA, w, h, near, dmap, px, bgOf, rmax) else null
        val kindA = profA?.let { kind(it, letterPx, noisy) } ?: 0

        // 2) cœur inversé : trous de la lueur (pixels couleur du fond entourés de lueur), dans les lignes
        var inv: BooleanArray? = null; var profB: Profile? = null; var invInfo = ""
        run {
            if (dOut == null) { invInfo = "trous : fond trop varié autour du bloc (écart médian %.0f)".format(rimSpread); return@run }
            val inside = ArrayList<Float>(); for (i in 0 until w * h) if (inBox[i]) inside.add(dOut[i])
            inside.sort()
            val p95 = inside[min(inside.size - 1, (inside.size * 0.95f).toInt())]
            if (p95 < 40f) { invInfo = "trous : décor trop pâle (p95 %.0f)".format(p95); return@run }
            val tLow = max(14f, max(rimSpread * 1.5f, 0.12f * p95))
            val tMid = max(20f, 0.3f * p95)
            // pixel pâle : sans lueur, c'est-à-dire guère décalé du fond vers la couleur de la lueur ni de côté ; il peut l'être à l'opposé (des lettres blanches sur un fond
            // crème sont plus claires que le fond, pas plus proches de la lueur)
            val glowAt = BooleanArray(w * h) { dOut[it] > tMid }
            val glowRef0 = run { val gi = (0 until w * h).filter { glowAt[it] && near[it] }; if (gi.size >= 20) medianColor(px, gi) else rimC }
            val axL = dist(glowRef0, rimC)
            val ux = if (axL >= 1f) (r(glowRef0) - r(rimC)) / axL else 0f; val uy = if (axL >= 1f) (g(glowRef0) - g(rimC)) / axL else 0f; val uz = if (axL >= 1f) (b(glowRef0) - b(rimC)) / axL else 0f
            val pale = BooleanArray(w * h) {
                val d = dOut[it]
                if (d <= tLow) true else if (axL < 1f) false else {
                    val c = px[it]; val along = (r(c) - r(rimC)) * ux + (g(c) - g(rimC)) * uy + (b(c) - b(rimC)) * uz
                    along <= tLow && d * d - along * along <= tLow * tLow
                }
            }
            // fond relié au bord de la région par des pixels pâles (4-voisinage)
            val outside = BooleanArray(w * h); val stack = IntArray(w * h); var sp = 0
            fun seed(i: Int) { if (!outside[i] && pale[i]) { outside[i] = true; stack[sp++] = i } }
            for (x in 0 until w) { seed(x); seed((h - 1) * w + x) }
            for (y in 0 until h) { seed(y * w); seed(y * w + w - 1) }
            while (sp > 0) {
                val i = stack[--sp]; val x = i % w; val y = i / w
                if (x > 0) seed(i - 1); if (x < w - 1) seed(i + 1); if (y > 0) seed(i - w); if (y < h - 1) seed(i + w)
            }
            // pixels pâles pris entre deux pixels de lueur franche à moins d'un quart de lettre, horizontalement ou verticalement (une lettre est un trait bordé de lueur des
            // deux côtés ; la lueur peut s'éteindre au-dessus ou au-dessous d'une lettre sans que celle-ci cesse d'en être une)
            val reach = max(4, (0.22f * letterPx).toInt())
            val enclosed = BooleanArray(w * h)
            run {
                val left = IntArray(w); val up = IntArray(w * h)
                for (y in 0 until h) {
                    var last = -100000
                    for (x in 0 until w) { if (glowAt[y * w + x]) last = x; left[x] = x - last }
                    last = 100000
                    for (x in w - 1 downTo 0) { if (glowAt[y * w + x]) last = x; if (left[x] <= reach && last - x <= reach) enclosed[y * w + x] = true }
                }
                for (x in 0 until w) {
                    var last = -100000
                    for (y in 0 until h) { if (glowAt[y * w + x]) last = y; up[y * w + x] = y - last }
                    last = 100000
                    for (y in h - 1 downTo 0) { if (glowAt[y * w + x]) last = y; if (up[y * w + x] <= reach && last - y <= reach) enclosed[y * w + x] = true }
                }
            }
            val holes = BooleanArray(w * h) { inBox[it] && pale[it] && (!outside[it] || enclosed[it]) }
            // composantes assez grandes pour être des lettres
            val minA = max(10, (0.004f * letterPx * letterPx).toInt())
            val holeDepth = chamfer(BooleanArray(w * h) { !holes[it] }, w, h, 300)
            val depths = ArrayList<Int>()
            val seen = BooleanArray(w * h); val keep = BooleanArray(w * h); var comps = 0; var area = 0
            for (s0 in 0 until w * h) {
                if (!holes[s0] || seen[s0]) continue
                val members = ArrayList<Int>(); sp = 0; stack[sp++] = s0; seen[s0] = true
                while (sp > 0) {
                    val i = stack[--sp]; members.add(i); val x = i % w; val y = i / w
                    for (dy in -1..1) for (dx in -1..1) {
                        val nx = x + dx; val ny = y + dy
                        if (nx < 0 || ny < 0 || nx >= w || ny >= h) continue
                        val j = ny * w + nx; if (holes[j] && !seen[j]) { seen[j] = true; stack[sp++] = j }
                    }
                }
                if (members.size >= minA) { comps++; area += members.size; for (i in members) keep[i] = true; depths.add(members.maxOf { holeDepth[it] }) }
            }
            // bord extérieur de la lueur : une vraie lueur s'éteint peu à peu vers le fond (juste au-delà de son seuil, l'écart reste sensible) ; des lettres colorées à bord
            // net (cernées d'un contour clair) tombent d'un coup au fond. Mesuré hors des trous.
            val gd = chamfer(glowAt, w, h, 3 * 8)
            val os = DoubleArray(6); val on = IntArray(6)
            for (i in 0 until w * h) { if (!near[i] || keep[i] || glowAt[i]) continue; val d = (gd[i] + 1) / 3; if (d in 1..5) { os[d] += dOut[i].toDouble(); on[d]++ } }
            val soft = if (on[2] >= 20) (os[2] / on[2]).toFloat() / tMid else 0f
            depths.sort()
            val thick = if (depths.isEmpty()) 0f else depths[depths.size / 2] / 3f / letterPx
            // une lueur déborde des lignes (au-dessus, au-dessous, sur les côtés) ; des traits de lettres sombres pris pour une lueur restent dans leurs lignes
            var gIn = 0; var gOut = 0
            for (i in 0 until w * h) if (glowAt[i] && near[i]) { if (inBox[i]) gIn++ else gOut++ }
            val spill = if (gIn + gOut == 0) 0f else gOut.toFloat() / (gIn + gOut)
            // des lettres pleines sont d'une couleur unie ; le décor texturé vu à travers le creux des lettres ne l'est pas
            val keptIdx = (0 until w * h).filter { keep[it] }
            val holeC = if (keptIdx.size >= 20) medianColor(px, keptIdx) else 0
            val holeSpread = if (keptIdx.size >= 20) keptIdx.map { dist(px[it] and 0xFFFFFF, holeC) }.sorted().let { it[it.size / 2] } else Float.MAX_VALUE
            invInfo = "fond %s (écart %.0f) · trous : %d composantes, %d px (%.0f %% des lignes), seuils %.0f/%.0f, bord extérieur %.2f, épaisseur %.3f, débord %.2f, couleur %s (écart %.1f), lettres %.0f px".format(hex(rimC), rimSpread, comps, area, 100f * area / boxN, tLow, tMid, soft, thick, spill, hex(holeC), holeSpread, letterPx)
            // des lettres ont un trait épais (au moins 5 % de leur hauteur en demi-épaisseur médiane) : un liseré clair autour de lettres colorées n'en a pas
            if (comps < max(2, (0.35f * glyphs).toInt()) || area < 0.08f * boxN || soft < 0.35f || thick < 0.05f || holeSpread > 14f) return@run
            val pb = profile(keep, w, h, near, dmap, px, bgOf, rmax)
            invInfo += ", profil " + describe(pb, letterPx, noisy)
            // la lueur s'éteint peu à peu en s'éloignant des lettres (au plus un cinquième de son éclat perdu d'un pixel au suivant) : autour du creux d'une lettre ordinaire
            // (l'intérieur d'un « o », l'espace entre deux traits), le trait qui l'entoure finit d'un coup. Des lettres qui ne se voient que par leur lueur en occupent
            // une bonne part des lignes (15 % au moins).
            if (kind(pb, letterPx, noisy) != 2 || pb.fall(0.2f) < max(4f, 0.08f * letterPx) || pb.cliff() > 0.2f || area < 0.15f * boxN) return@run
            // lettres complétées jusqu'à leur bord : les pixels voisins teintés mais plus proches de la couleur des lettres que de celle de la lueur (le bord mêlé à la lueur) ;
            // trois passes au plus. La police et la taille se mesurent sur des lettres entières.
            val inner = medianColor(px, (0 until w * h).filter { keep[it] })
            val glowRef = medianColor(px, (0 until w * h).filter { glowAt[it] && near[it] })
            repeat(3) {
                val grow = ArrayList<Int>()
                for (i in 0 until w * h) {
                    if (keep[i] || !near[i]) continue
                    val x = i % w; val y = i / w
                    val touch = (x > 0 && keep[i - 1]) || (x < w - 1 && keep[i + 1]) || (y > 0 && keep[i - w]) || (y < h - 1 && keep[i + w])
                    // seulement les pixels teintés (le fond pâle qui touche une lettre n'en fait pas partie)
                    if (touch && !pale[i] && dist(px[i] and 0xFFFFFF, inner) < dist(px[i] and 0xFFFFFF, glowRef)) grow.add(i)
                }
                for (i in grow) keep[i] = true
            }
            inv = keep; profB = profile(keep, w, h, near, dmap, px, bgOf, rmax)
        }

        val inverse = inv != null
        val core = inv ?: coreA
        val prof = if (inverse) profB!! else profA
        val k = if (inverse) 2 else kindA
        // couleur du remplissage : médiane des pixels profonds du cœur (les bords adoucis se mêlent au décor)
        val depth = chamfer(BooleanArray(w * h) { !core[it] }, w, h, 30)
        val deep = ArrayList<Int>(); for (i in 0 until w * h) if (core[i] && inBox[i] && depth[i] >= 6) deep.add(i)
        val sample = if (deep.size >= 30) deep else (0 until w * h).filter { core[it] && inBox[it] }
        if (sample.size < 20) return null
        val fill = medianColor(px, sample)
        // un dégradé se mesure au cœur des traits : sur des traits trop fins, chaque pixel mêle la lettre et le décor, dont les variations passeraient pour un dégradé
        val grad = if (deep.size >= 30) gradient(px, deep, w) else null
        var outline = 0; var outlinePx = 0f; var glow = 0; var glowPx = 0f
        if (prof != null && k == 1) {
            val d80 = prof.fall(0.8f); val d20 = prof.fall(0.2f)
            val oc = averageColor(prof, 2, max(2, (d80 - 0.5f).toInt()))
            // un vrai contour a sa couleur à lui : un mélange du remplissage et du fond (bord adouci large d'une image agrandie) n'en est pas un, ni un liseré de deux pixels
            val bgRing = averageBg(prof, 2, max(2, (d80 - 0.5f).toInt()))
            if (d80 >= 3f && d80 >= 0.03f * letterPx && offSegment(oc, fill, bgRing) >= 40f) { outlinePx = (d80 + d20) / 2f; outline = oc }
        } else if (prof != null && k == 2) {
            glowPx = prof.fall(0.2f)
            glow = glowColor(prof)
        }
        val info = buildString {
            append(if (inverse) "lettres révélées par leur lueur" else aInfo)
            append(" · remplissage ").append(hex(fill))
            grad?.let { append(" · dégradé ").append(hex(it.from)).append("→").append(hex(it.to)).append(" (%.2f, %.2f) ajusté %.2f".format(it.dx, it.dy, it.fit)) }
            if (outline != 0) append(" · contour ").append(hex(outline)).append(" %.1f px".format(outlinePx))
            if (glow != 0) append(" · lueur ").append(hex(glow)).append(" %.1f px".format(glowPx))
        }
        trace?.invoke("Lettering : $info | A=${profA?.let { describe(it, letterPx, noisy) } ?: "-"} | $invInfo")
        return Result(core, fill, grad, outline, outlinePx, glow, glowPx, inverse, info)
    }

    /**
     * Plan dont l'encre et le cœur sont les lettres trouvées par [r] (lettres révélées par leur lueur) : la taille, l'inclinaison, la police et la couleur se mesurent alors sur les
     * lettres et non sur la lueur. L'effacement (masque, couche) ne change pas. Sans effet pour un lettrage ordinaire.
     */
    fun apply(plan: Erasure.Plan, r: Result): Erasure.Plan {
        if (!r.inverse) return plan
        val fill = (0xFF shl 24) or (r.fill and 0xFFFFFF)
        return Erasure.Plan(plan.mode, plan.x0, plan.y0, plan.w, plan.h, plan.mask, plan.layer, plan.bg, fill, false, plan.bubbleArea, plan.shape, plan.strokePx, r.core,
            plan.fillMean, if (r.glow != 0) (0xFF shl 24) or r.glow else 0, r.core, r.fill and 0xFFFFFF, r.glow and 0xFFFFFF, r.glowPx)
    }

    private fun describe(p: Profile, letterPx: Float, noisy: Boolean): String =
        "pic %.0f (à %d, plancher %.0f) d80 %.1f d20 %.1f chute %.2f cohérence %.2f (%s) %s".format(p.peak, p.peakAt, p.floor, p.fall(0.8f), p.fall(0.2f), p.cliff(),
            p.coherence(p.peakAt, ceil(p.fall(0.2f)).toInt()), when (kind(p, letterPx, noisy)) { 1 -> "contour"; 2 -> "lueur"; else -> "rien" },
            (1..min(8, p.meanD.size - 1)).joinToString(" ") { "%.0f".format(p.meanD[it]) })

    /**
     * Couleur pleine de la lueur : celle de l'anneau où elle est la plus forte (près des lettres), écartée du fond comme si elle n'y était qu'aux trois quarts (une lueur
     * dessinée par flou ne couvre jamais tout le fond, même au bord des lettres). La traduction est dessinée avec la même lueur floue : cette couleur pleine y redonne le même éclat.
     */
    private fun glowColor(p: Profile): Int {
        var best = 1
        val top = max(2, min(p.meanD.size - 1, p.fall(0.8f).toInt() + 1))
        for (d in 1..top) if (p.count[d] >= 8 && p.meanD[d] > p.meanD[best]) best = d
        val lo = max(1, best - 1); val hi = min(p.meanD.size - 1, best + 1)
        val c = averageColor(p, lo, hi)
        var br = 0L; var bg2 = 0L; var bb2 = 0L; var n = 0L
        for (d in lo..hi) { val q = p.bg[d]; val k = p.count[d].toLong(); br += r(q) * k; bg2 += g(q) * k; bb2 += b(q) * k; n += k }
        if (n == 0L) return c
        val bq = rgb((br / n).toInt(), (bg2 / n).toInt(), (bb2 / n).toInt())
        fun push(cv: Int, bv: Int) = (bv + (cv - bv) / 0.75f).toInt()
        return rgb(push(r(c), r(bq)), push(g(c), g(bq)), push(b(c), b(bq)))
    }

    private fun averageBg(p: Profile, from: Int, to: Int): Int {
        var sr = 0L; var sg = 0L; var sb = 0L; var n = 0L
        for (d in from..min(to, p.bg.size - 1)) { val c = p.bg[d]; val k = p.count[d].toLong(); sr += r(c) * k; sg += g(c) * k; sb += b(c) * k; n += k }
        return if (n == 0L) 0 else rgb((sr / n).toInt(), (sg / n).toInt(), (sb / n).toInt())
    }

    /** Distance de la couleur [c] au segment qui va de [a] à [b] (couleurs RVB) : 0 pour un mélange des deux. */
    internal fun offSegment(c: Int, a: Int, b: Int): Float {
        val ar = r(a).toFloat(); val ag = g(a).toFloat(); val ab = b(a).toFloat()
        val ur = r(b) - ar; val ug = g(b) - ag; val ub = b(b) - ab
        val vr = r(c) - ar; val vg = g(c) - ag; val vb = b(c) - ab
        val uu = ur * ur + ug * ug + ub * ub
        val t = if (uu <= 0f) 0f else ((vr * ur + vg * ug + vb * ub) / uu).coerceIn(0f, 1f)
        val dr = vr - t * ur; val dg = vg - t * ug; val db = vb - t * ub
        return sqrt(dr * dr + dg * dg + db * db)
    }

    private fun averageColor(p: Profile, from: Int, to: Int): Int {
        var sr = 0L; var sg = 0L; var sb = 0L; var n = 0L
        for (d in from..min(to, p.color.size - 1)) { val c = p.color[d]; val k = p.count[d].toLong(); sr += r(c) * k; sg += g(c) * k; sb += b(c) * k; n += k }
        return if (n == 0L) 0 else rgb((sr / n).toInt(), (sg / n).toInt(), (sb / n).toInt())
    }

    private fun medianColor(px: IntArray, idx: List<Int>): Int {
        val rs = IntArray(idx.size); val gs = IntArray(idx.size); val bs = IntArray(idx.size)
        for ((k, i) in idx.withIndex()) { rs[k] = r(px[i]); gs[k] = g(px[i]); bs[k] = b(px[i]) }
        rs.sort(); gs.sort(); bs.sort()
        val m = idx.size / 2
        return rgb(rs[m], gs[m], bs[m])
    }

    /**
     * Dégradé du remplissage : régression linéaire de chaque canal sur la position (x, y), direction de plus forte variation, couleurs médianes des deux bouts (premier et dernier
     * cinquième le long de la direction). null si le remplissage est uni ou irrégulier.
     */
    internal fun gradient(px: IntArray, idx: List<Int>, w: Int): Gradient? {
        if (idx.size < 200) return null
        val step = max(1, idx.size / 20000)
        val xs = ArrayList<Float>(); val ys = ArrayList<Float>(); val cs = ArrayList<Int>()
        var k = 0; while (k < idx.size) { val i = idx[k]; xs.add((i % w).toFloat()); ys.add((i / w).toFloat()); cs.add(px[i] and 0xFFFFFF); k += step }
        val n = xs.size
        val mx = xs.average().toFloat(); val my = ys.average().toFloat()
        var sxx = 0.0; var syy = 0.0; var sxy = 0.0
        for (j in 0 until n) { val dx = xs[j] - mx; val dy = ys[j] - my; sxx += dx * dx; syy += dy * dy; sxy += dx * dy }
        val det = sxx * syy - sxy * sxy
        if (det <= 1e-6) return null
        // pente de chaque canal (moindres carrés sur x et y centrés)
        val gx = DoubleArray(3); val gy = DoubleArray(3); val mean = DoubleArray(3); var tot = 0.0
        for (ch in 0 until 3) {
            val sh = 16 - 8 * ch
            var m = 0.0; for (j in 0 until n) m += (cs[j] shr sh) and 0xFF; m /= n; mean[ch] = m
            var sxc = 0.0; var syc = 0.0; var v = 0.0
            for (j in 0 until n) { val c = ((cs[j] shr sh) and 0xFF) - m; sxc += (xs[j] - mx) * c; syc += (ys[j] - my) * c; v += c * c }
            gx[ch] = (syy * sxc - sxy * syc) / det; gy[ch] = (sxx * syc - sxy * sxc) / det; tot += v
        }
        if (tot <= 1e-6) return null
        // direction : vecteur propre principal de GᵀG (G : 3 × 2)
        var a = 0.0; var bb = 0.0; var c = 0.0
        for (ch in 0 until 3) { a += gx[ch] * gx[ch]; bb += gx[ch] * gy[ch]; c += gy[ch] * gy[ch] }
        val tr = a + c; val dt = a * c - bb * bb
        val l1 = tr / 2 + sqrt(max(0.0, tr * tr / 4 - dt))
        var ux = if (abs(bb) > 1e-12) l1 - c else if (a >= c) 1.0 else 0.0
        var uy = if (abs(bb) > 1e-12) bb else if (a >= c) 0.0 else 1.0
        val norm = sqrt(ux * ux + uy * uy); if (norm < 1e-12) return null
        ux /= norm; uy /= norm
        // part des variations expliquée par la position le long de cette direction (ajustement à une variable)
        val ts = FloatArray(n) { ((xs[it] - mx) * ux + (ys[it] - my) * uy).toFloat() }
        var stt = 0.0; for (t in ts) stt += t.toDouble() * t
        if (stt <= 1e-6) return null
        var res = 0.0
        for (ch in 0 until 3) {
            val sh = 16 - 8 * ch
            var stc = 0.0; for (j in 0 until n) stc += ts[j] * (((cs[j] shr sh) and 0xFF) - mean[ch])
            val slope = stc / stt
            for (j in 0 until n) { val e = ((cs[j] shr sh) and 0xFF) - mean[ch] - slope * ts[j]; res += e * e }
        }
        val fit = (1.0 - res / tot).toFloat()
        // couleurs des bouts : médianes du premier et du dernier cinquième ; régularité : médianes de luminance de 6 tranches qui vont dans le même sens
        val order = (0 until n).sortedBy { ts[it] }
        fun med(from: Int, to: Int): Int {
            val sub = order.subList(from, max(from + 1, to))
            val rs = sub.map { (cs[it] shr 16) and 0xFF }.sorted(); val gs = sub.map { (cs[it] shr 8) and 0xFF }.sorted(); val bs = sub.map { cs[it] and 0xFF }.sorted()
            return rgb(rs[rs.size / 2], gs[gs.size / 2], bs[bs.size / 2])
        }
        val c0 = med(0, n / 5); val c1 = med(n - n / 5, n)
        val span = dist(c0, c1)
        val slices = (0 until 6).map { med(it * n / 6, (it + 1) * n / 6) }
        // régularité : chaque tranche se rapproche de la couleur de fin (projection sur l'axe c0 → c1), à une petite marge près
        val axR = (r(c1) - r(c0)).toFloat(); val axG = (g(c1) - g(c0)).toFloat(); val axB = (b(c1) - b(c0)).toFloat()
        val ax2 = axR * axR + axG * axG + axB * axB
        val prog = slices.map { s -> if (ax2 <= 0f) 0f else ((r(s) - r(c0)) * axR + (g(s) - g(c0)) * axG + (b(s) - b(c0)) * axB) / ax2 }
        var mono = true; for (j in 1 until prog.size) if (prog[j] < prog[j - 1] - 0.12f) mono = false
        // ajustement exigé : les deux tiers des variations au moins (des lettres unies sur un décor texturé, dont le bord mêle les deux, s'en tiennent loin)
        val ok = span >= 45f && fit >= 0.65f && mono
        trace?.invoke("Lettering : dégradé ${hex(c0)}→${hex(c1)} écart %.0f ajusté %.2f direction (%.2f, %.2f) régulier $mono tranches %s -> %s".format(span, fit, ux, uy,
            prog.joinToString(" ") { "%.2f".format(it) }, if (ok) "retenu" else "écarté"))
        return if (ok) Gradient(c0, c1, ux.toFloat(), uy.toFloat(), fit) else null
    }
}
