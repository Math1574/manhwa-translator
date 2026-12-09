package app.manhwa.core

import java.io.File
import kotlin.math.sqrt

/**
 * Polices choisies à la main pour un STYLE de lettrage d'une œuvre : l'utilisateur choisit dans l'éditeur la police d'un texte et demande qu'elle serve à tous les textes
 * de même style de l'œuvre (la narration à lettres évasées, les cris au pinceau…). Le style d'un texte est son point dans l'espace de style commun ([StyleMatcher.Block.zAll],
 * celui qui sert déjà à regrouper les blocs semblables) ; un texte de la même œuvre dont le style est à moins de [RADIUS] d'une règle reçoit la police de la règle la plus proche,
 * avant le choix automatique. Choisir « Automatique » de la même façon retire la règle.
 *
 * Les règles sont gardées dans un fichier (une par ligne : œuvre, police, date, modèle, point de style) ; une règle mesurée avec un autre modèle de style (projection différente,
 * voir [modelTag]) est ignorée : ses coordonnées ne veulent plus rien dire.
 */
class SeriesFonts(private val file: File?) {
    class Rule(val series: String, val font: String, val time: Long, val model: String, val z: FloatArray)

    private val rules = ArrayList<Rule>()

    init {
        try { file?.takeIf { it.exists() }?.readLines()?.forEach { l -> decode(l)?.let { rules.add(it) } } } catch (_: Throwable) {}
    }

    /** Règle la plus proche du style [z], à moins de [RADIUS] : celle de l'œuvre [series] d'abord, sinon celle de toutes les œuvres ([ALL]) ; null sinon. */
    @Synchronized fun find(series: String?, z: FloatArray?): Rule? = (if (series != null && series != ALL) findIn(series, z) else null) ?: findIn(ALL, z)

    private fun findIn(series: String, z: FloatArray?): Rule? {
        if (z == null) return null
        var best: Rule? = null; var bd = RADIUS
        for (r in rules) {
            if (r.series != series || r.model != modelTag || r.z.size != z.size) continue
            val d = dist(r.z, z)
            if (d <= bd) { bd = d; best = r }
        }
        return best
    }

    /**
     * Police [font] pour le style [z] de l'œuvre [series] ; null : retour au choix automatique pour ce style. Les règles de la même œuvre à moins de [RADIUS] de ce style
     * sont remplacées (le dernier choix l'emporte).
     */
    @Synchronized fun set(series: String, z: FloatArray, font: String?, now: Long = System.currentTimeMillis()) {
        rules.removeAll { it.series == series && it.model == modelTag && it.z.size == z.size && dist(it.z, z) <= RADIUS }
        if (font != null) rules.add(Rule(series, font, now, modelTag, z.copyOf()))
        // au plus PER_SERIES règles par œuvre et MAX_RULES en tout : les plus anciennes partent
        val mine = rules.filter { it.series == series }
        if (mine.size > PER_SERIES) rules.removeAll(mine.sortedBy { it.time }.take(mine.size - PER_SERIES).toSet())
        if (rules.size > MAX_RULES) { rules.sortBy { it.time }; while (rules.size > MAX_RULES) rules.removeAt(0) }
        save()
    }

    /** Résumé des règles de l'œuvre (clé du dessin mis de côté : une règle ajoutée ou retirée fait redessiner les pages de l'œuvre). */
    @Synchronized fun signature(series: String?): String =
        rules.filter { (it.series == series || it.series == ALL) && it.model == modelTag }.joinToString(";") { r -> (if (r.series == ALL) "*" else "") + r.font + "@" + r.time }

    @Synchronized fun count(series: String?): Int = rules.count { it.series == series && it.model == modelTag }

    private fun save() {
        val f = file ?: return
        try {
            val tmp = File(f.parentFile, f.name + ".tmp")
            tmp.writeText(rules.joinToString("") { encode(it) + "\n" })
            if (!tmp.renameTo(f)) { f.delete(); tmp.renameTo(f) }
        } catch (_: Throwable) {}
    }

    companion object {
        /** Rayon d'un style : celui de la mémoire de série ([StyleMatcher.MEMORY_RADIUS]), plus strict que le regroupement des blocs d'une page. */
        const val RADIUS = StyleMatcher.MEMORY_RADIUS
        /** Clé des règles valables pour toutes les œuvres (une règle de l'œuvre passe avant). */
        const val ALL = "\u0000toutes"
        const val PER_SERIES = 24
        const val MAX_RULES = 600

        /** Empreinte de la projection du modèle de style : des coordonnées ne se comparent que dans la même projection. */
        val modelTag: String by lazy {
            var h = 1125899906842597L
            for (a in listOf(StyleModel.all.mu, StyleModel.all.sd, StyleModel.all.w)) for (v in a) h = 31 * h + java.lang.Float.floatToIntBits(v)
            java.lang.Long.toHexString(h)
        }

        private fun dist(a: FloatArray, b: FloatArray): Float { var s = 0f; for (i in a.indices) { val d = a[i] - b[i]; s += d * d }; return sqrt(s) }

        private fun esc(s: String) = s.replace("\\", "\\\\").replace("\t", "\\t").replace("\n", "\\n")
        private fun unesc(s: String): String {
            val sb = StringBuilder(); var i = 0
            while (i < s.length) {
                val c = s[i]
                if (c == '\\' && i + 1 < s.length) { sb.append(when (s[i + 1]) { 't' -> '\t'; 'n' -> '\n'; else -> s[i + 1] }); i += 2 } else { sb.append(c); i++ }
            }
            return sb.toString()
        }

        fun encode(r: Rule): String = esc(r.series) + "\t" + esc(r.font) + "\t" + r.time + "\t" + r.model + "\t" + r.z.joinToString(",")

        fun decode(line: String): Rule? {
            val f = line.split('\t')
            if (f.size != 5) return null
            return try {
                Rule(unesc(f[0]), unesc(f[1]), f[2].toLong(), f[3], f[4].split(',').map { it.toFloat() }.toFloatArray())
            } catch (_: Throwable) { null }
        }
    }
}
