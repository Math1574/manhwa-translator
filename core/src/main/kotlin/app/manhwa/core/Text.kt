package app.manhwa.core

/** Préparation du texte OCR avant traduction : filtrage du bruit, casse, découpage en phrases. */
object TextNormalizer {
    private val tokenRe = Regex("ZQ\\d+X")
    private val maskRe = Regex("\uE000(\\d+)\uE001")
    private val vowels = "aeiouyAEIOUYàâäéèêëîïôöùûüÿœæÀÂÉÈÊÎÔÙÛ"
    private val abbrev = Regex("(?i)\\b(mr|mrs|ms|dr|st|sr|jr|vs|no)\\.$")
    private val splitRe = Regex("(?<=[.!?…])\\s+|(?<=[。！？])")

    /**
     * Vrai pour les textes inutilisables : onomatopées sans voyelle (« HMPH », « SHH »), débris d'OCR, ponctuation seule.
     * Le texte CJK n'est jamais considéré comme du bruit.
     */
    fun isNoise(text: String): Boolean {
        val t = text.trim()
        if (t.isEmpty()) return true
        if (ScriptDetector.detect(t) != "en") return false
        val letters = t.count { it.isLetter() }
        val nonSpace = t.count { !it.isWhitespace() }
        if (letters < 2) return true
        // un mot court entouré de ponctuation (« HUH...? », « B-BUT...! », « ...Ah! », « We... ») est une vraie réplique, pas un débris : seul un texte qui mêle chiffres et signes passe pour du bruit
        if (!isSpeechLike(t) && letters.toFloat() / nonSpace < 0.5f) return true
        return t.none { it in vowels }
    }

    /** Un jeton de réplique : mots (apostrophes, traits d'union internes, bégaiement « B-BUT ») entre ponctuation de dialogue (points de suspension, ! ? , ; : ~ guillemets). */
    private val speechTokenRe = Regex("^[\"\u201C\u00AB'\u2018\u00BF\u00A1.\u2026~]*(\\p{L}[\\p{L}'\u2019]*(?:-\\p{L}[\\p{L}'\u2019]*)*)-?[.\u2026!?,;:~\"\u201D\u00BB'\u2019)]*$")

    /** Texte fait uniquement de jetons de réplique, dont au moins un a deux lettres ou plus (pas de chiffres, pas de signes isolés : ce sont les débris d'OCR). */
    internal fun isSpeechLike(t: String): Boolean {
        val toks = t.split(Regex("\\s+")).filter { it.isNotEmpty() }
        if (toks.isEmpty()) return false
        var longest = 0
        for (tok in toks) {
            val m = speechTokenRe.matchEntire(tok) ?: return false
            longest = maxOf(longest, m.groupValues[1].count { it.isLetter() })
        }
        return longest >= 2
    }

    /** Texte en majuscules (cris, lettrage de bulle) : au moins 4 lettres dont plus de 80 % en capitales. */
    fun isAllCaps(text: String): Boolean {
        val letters = text.filter { it.isLetter() }
        return letters.length >= 4 && letters.count { it.isUpperCase() }.toFloat() / letters.length >= 0.8f
    }

    /**
     * Le lettrage d'origine est en majuscules : on garde cette apparence dans la traduction. [capsPage] : la page est écrite en capitales (voir [isCapsPage]) ; un cri court sans minuscule
     * (« OW!! », « I AM. », moins de quatre lettres) ou un lettrage stylisé lu en casse mêlée (« If ONLY YOu weRe ») y passe aussi en capitales. Ils restaient en minuscules au milieu
     * des bulles en capitales (« Aïe !! », « Oui. », « ... MAIS il semble que », journal du 05/12).
     */
    fun matchCase(source: String, translated: String, capsPage: Boolean = false): String =
        if (isAllCaps(source) || (capsPage && capsLike(source))) translated.uppercase() else translated

    /** Lettre capitale qui suit une minuscule dans un mot (« aNd », « faR », « weRe ») : la casse d'un lettrage en capitales mal lue, pas celle d'une phrase. */
    private val caseNoise = Regex("\\p{Ll}\\p{Lu}")

    /**
     * Texte à traiter comme du lettrage en capitales, sur une page en capitales : aucune minuscule ; ou au moins 8 lettres dont la moitié en capitales ; ou deux mots au moins dont une
     * capitale suit une minuscule (« ... BUT it seems THAT THis is as faR as you aNd I Will »). Une phrase en casse normale (« It's red. », « Hm~I think… ») n'en est pas un.
     */
    fun capsLike(text: String): Boolean {
        // lettres à casse seulement : un texte coréen, japonais ou chinois n'a ni capitales ni minuscules (sa traduction garde la casse du modèle)
        val letters = text.filter { it.isUpperCase() || it.isLowerCase() }
        if (letters.isEmpty()) return false
        if (letters.none { it.isLowerCase() }) return true
        if (letters.length >= 8 && letters.count { it.isUpperCase() } * 2 >= letters.length) return true
        return text.split(Regex("[^\\p{L}]+")).count { caseNoise.containsMatchIn(it) } >= 2
    }

    /**
     * Page écrite en capitales. Le lettrage des bulles décide quand la page en a au moins deux de 8 lettres ou plus ([kinds] : nature de chaque texte,
     * « IN_BUBBLE » pour une bulle) : 70 % d'entre elles en capitales ou presque (voir [capsLike] : « Oh... I APOLOGIZE, SIR... » lu en casse mêlée).
     * Narration et pensées hors bulle, souvent en casse normale sur une page de dialogues en capitales, ne comptent pas (journal du 08/12 : « OW!! »
     * traduit « Aïe ! » en minuscules sur une telle page). Sans bulles assez nombreuses : au moins trois textes de 8 lettres ou plus, dont 70 % sans minuscule.
     */
    fun isCapsPage(texts: List<String>, kinds: List<String>? = null): Boolean {
        fun big(t: String) = t.count { it.isUpperCase() || it.isLowerCase() } >= 8
        val bubbles = if (kinds == null) emptyList() else texts.indices.filter { kinds.getOrNull(it) == "IN_BUBBLE" && big(texts[it]) }.map { texts[it] }
        if (bubbles.size >= 2) return bubbles.count { capsLike(it) } >= 0.7 * bubbles.size
        val all = texts.filter { big(it) }
        if (all.size < 3) return false
        return all.count { t -> t.none { it.isLowerCase() } } >= 0.7 * all.size
    }

    /**
     * Le texte de bulle est souvent en majuscules, ce qui dégrade nettement la traduction automatique.
     * Si plus de 80 % des lettres sont en capitales, on passe en casse de phrase. Les jetons du glossaire sont conservés.
     * [capsPage] : sur une page en capitales, un texte lu en casse mêlée (voir [capsLike]) passe lui aussi en casse de phrase : le modèle recopiait sa casse (« MAIS il semble que »).
     */
    fun fixCase(text: String, capsPage: Boolean = false): String {
        val tokens = ArrayList<String>()
        val masked = tokenRe.replace(text) { tokens.add(it.value); "\uE000${tokens.size - 1}\uE001" }
        val letters = masked.filter { it.isLetter() }
        if (letters.length < 4) return text
        if (letters.count { it.isUpperCase() }.toFloat() / letters.length < 0.8f && !(capsPage && capsLike(masked))) return text
        val sb = StringBuilder()
        var cap = true
        for (ch in masked.lowercase()) {
            if (cap && ch.isLetter()) { sb.append(ch.uppercaseChar()); cap = false }
            else {
                sb.append(ch)
                if (ch == '.' || ch == '!' || ch == '?' || ch == '…') cap = true
                else if (ch.isLetterOrDigit()) cap = false
            }
        }
        val fixed = Regex("\\bi\\b").replace(sb.toString(), "I")
        return maskRe.replace(fixed) { tokens[it.groupValues[1].toInt()] }
    }

    /** Découpe en phrases (les phrases courtes se traduisent mieux et sans omission). Respecte « Mr. », « Dr. »… */
    fun splitSentences(text: String): List<String> {
        val raw = text.trim().split(splitRe).map { it.trim() }.filter { it.isNotEmpty() }
        val out = ArrayList<String>()
        var prefix = ""
        for (s in raw) {
            val onlyPunct = s.none { it.isLetterOrDigit() }
            when {
                onlyPunct && out.isNotEmpty() -> out[out.size - 1] = out.last() + " " + s
                onlyPunct -> prefix = if (prefix.isEmpty()) s else "$prefix $s"
                out.isNotEmpty() && abbrev.containsMatchIn(out.last()) -> out[out.size - 1] = out.last() + " " + s
                else -> { out.add(if (prefix.isEmpty()) s else "$prefix $s"); prefix = "" }
            }
        }
        if (out.isEmpty() && prefix.isNotEmpty()) out.add(prefix)
        return out
    }
}
