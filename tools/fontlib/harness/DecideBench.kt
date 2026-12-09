import app.manhwa.core.*
import java.io.File
import kotlin.random.Random

/** Police décidée (StyleMatcher.decide + rendu Java2D) sur des pages synthétiques de chaque police source : -Dsrc=id,id… -Dk=nb -Dseed -Dout=fichier */
fun main() {
    val ids = (System.getProperty("src") ?: FontLibrary.specs.joinToString(",") { it.id }).split(',')
    val k = (System.getProperty("k") ?: "6").toInt(); val seed = (System.getProperty("seed") ?: "11").toInt()
    val renderer = JavaGlyphRenderer(); val sb = StringBuilder()
    for ((si, id) in ids.withIndex()) {
        val rnd = Random(seed * 1000 + si); var got = 0; var tries = 0
        while (got < k && tries < 3 * k) {
            tries++
            val sm = makeSample(id, rnd) ?: continue
            val W = sm.img.width; val H = sm.img.height
            val plan = try { Erasure.plan(ImgSrcP(sm.img), 1f, sm.rects, sm.pitch, W.toFloat(), H.toFloat(), exclude = emptyList(), container = sm.container, free = sm.container == null, extra = emptyList()) } catch (e: Throwable) { null } ?: continue
            val inks = sm.rects.indices.mapNotNull { StyleMatcher.lineInk(plan, 1f, sm.rects[it], sm.texts[it]) }
            val blk = StyleMatcher.describe(inks, if (plan.mode == Erasure.Mode.ART) StyleMatcher.Regime.ART else StyleMatcher.Regime.FLAT) ?: continue
            val d = StyleMatcher.decide(listOf(blk), renderer, null, null)[0] ?: continue
            sb.append("$id,${FontLibrary.spec(id)?.cls},${plan.mode},${d.id},${d.family},${"%.3f".format((d.ranking.getOrNull(0)?.score ?: 0f) - (d.ranking.getOrNull(1)?.score ?: 0f))},${d.ranking.getOrNull(1)?.id}\n"); got++
        }
    }
    File(System.getProperty("out") ?: "/tmp/decide.csv").writeText(sb.toString())
}
