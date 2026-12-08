package app.manhwa.core

/**
 * Liste des chapitres d'une œuvre relevée sur son site (page de l'œuvre, ou menu « chapitres » d'une page de chapitre) : on garde les liens du même site qui mènent à un
 * chapitre de la même œuvre (même titre dans l'adresse), un par numéro. Sert à « Ajouter tous les chapitres » : ils entrent dans la fiche comme « Non lus ».
 */
object ChapterCatalog {
    /** Liens relevés au plus (une page d'œuvre très longue, avec commentaires et suggestions, n'en a jamais autant de vraiment utiles). */
    const val MAX_LINKS = 6000

    /**
     * Script lancé dans la page : renvoie, en JSON, son adresse et ses liens (adresse, texte), ceux des menus déroulants de chapitres compris (« option » dont la valeur
     * est une adresse). Rien n'est envoyé ailleurs.
     */
    val COLLECT_JS = "(function(){try{var out=[],seen={},b=location.href;function add(h,t){if(!h||out.length>=$MAX_LINKS)return;try{var u=new URL(h,b);" +
        "if(u.protocol!=='http:'&&u.protocol!=='https:')return;u.hash='';var s=u.href;if(seen[s])return;seen[s]=1;out.push([s,String(t||'').replace(/\\s+/g,' ').trim().slice(0,120)])}catch(e){}}" +
        "var a=document.querySelectorAll('a[href]');for(var i=0;i<a.length;i++)add(a[i].getAttribute('href'),a[i].innerText||a[i].getAttribute('title'));" +
        "var o=document.querySelectorAll('option[value],option[data-redirect]');for(var j=0;j<o.length;j++){var v=o[j].getAttribute('data-redirect')||o[j].getAttribute('value')||'';" +
        "if(/^(https?:)?\\/\\//.test(v)||v.charAt(0)==='/')add(v,o[j].text)}" +
        "return JSON.stringify({url:b,links:out})}catch(e){return ''}})()"

    /**
     * Chapitres de l'œuvre de [pageUrl] parmi [links] (adresse, texte du lien) : même site, adresse de chapitre numérotée, même œuvre (même clé, ou même titre une fois
     * les mentions « VF », « scan »… retirées). Un seul lien par numéro (le plus court : « …/chapitre-3/ » plutôt que « …/chapitre-3/?style=list »), dans l'ordre des numéros.
     */
    fun pick(pageUrl: String, links: List<Pair<String, String>>, now: Long): List<KnownChapter> {
        val key = BrowsingLibrary.seriesKey(pageUrl) ?: return emptyList()
        val title = BrowsingLibrary.autoTitle(key)
        val host = Sites.hostOf(pageUrl)
        val byLabel = LinkedHashMap<String, KnownChapter>()
        for ((href, text) in links) {
            val u = BrowsingLibrary.normalize(href) ?: continue
            if (!Sites.sameSite(Sites.hostOf(u), host) || !BrowsingLibrary.looksLikeChapter(u)) continue
            val k = BrowsingLibrary.seriesKey(u) ?: continue
            if (k != key && BrowsingLibrary.autoTitle(k) != title) continue
            // le numéro vient de l'adresse : le texte du lien dit parfois « Chapitre suivant » ou « Dernier chapitre »
            val label = BrowsingLibrary.chapterLabel(u, "") ?: continue
            val prev = byLabel[label]
            if (prev == null || u.length < prev.url.length) byLabel[label] = KnownChapter(u, text.trim().take(120), now)
        }
        return complete(byLabel.values.toList(), now)
    }

    /** Numéro d'un chapitre de la liste (celui de son adresse). */
    private fun numberOf(c: KnownChapter): Double? = BrowsingLibrary.chapterLabel(c.url, "")?.removePrefix("Chapitre ")?.toDoubleOrNull()

    /** Plus grand numéro de chapitre que la liste complète ([complete]) accepte de bâtir. */
    const val MAX_FILLED = 3000

    /** Modèle d'adresse des chapitres d'un site : ce qui précède et suit le numéro, et sa largeur quand il est complété de zéros (« chapter-007 »). */
    data class Template(val prefix: String, val suffix: String, val width: Int, val trailing: Boolean) {
        fun url(n: Int): String = prefix + (if (width > 0) n.toString().padStart(width, '0') else n.toString()) + suffix
    }

    private val wordNumber = Regex("(?i)((?:chapter|chapitre|chap|ch|episode|épisode|ep)[-_ /.]*)(0*)([0-9]+)(?![0-9.])")
    private val firstNumber = Regex("[0-9]+(?:[.][0-9]+)?")

    /** Modèle d'adresse et numéro (entier) d'un chapitre ; null pour un chapitre décimal (« 12.5 ») ou une adresse sans numéro reconnu. */
    fun templateOf(url: String): Pair<Template, Int>? {
        val q = url.indexOf('?')
        val path = if (q >= 0) url.substring(0, q) else url
        val query = if (q >= 0) url.substring(q) else ""
        val scheme = path.indexOf("://"); if (scheme < 0) return null
        val hostEnd = path.indexOf('/', scheme + 3); if (hostEnd < 0) return null
        val m = wordNumber.findAll(path.substring(hostEnd)).lastOrNull()
        if (m != null) {
            val zeros = m.groupValues[2]; val digits = m.groupValues[3]
            val n = digits.toIntOrNull() ?: return null
            val start = hostEnd + m.groups[3]!!.range.first - zeros.length
            val end = hostEnd + m.groups[3]!!.range.last + 1
            return Template(path.substring(0, start), path.substring(end) + query, if (zeros.isNotEmpty()) zeros.length + digits.length else 0, false) to n
        }
        val n = BrowsingLibrary.trailingChapter(url)?.toIntOrNull() ?: return null
        val trimmed = path.trimEnd('/')
        val last = trimmed.substringAfterLast('/')
        if (last.contains('.')) return null
        return Template(trimmed.substring(0, trimmed.length - last.length), path.substring(trimmed.length) + query, if (last.length > 1 && last.startsWith("0")) last.length else 0, true) to n
    }

    /**
     * Complète une liste partielle : un site ne montre souvent qu'une partie de ses chapitres (les plus récents, une page de la liste, ou « précédent / suivant » sur une page
     * de chapitre). Quand leurs adresses suivent toutes le même modèle (seul le numéro change), les chapitres entiers manquants entre 1 et le plus grand numéro trouvé sont
     * ajoutés selon ce modèle. Pour une adresse qui ne dit pas « chapitre » (« …/titre/12 »), il faut que le texte des liens confirme que ce nombre est bien le numéro du
     * chapitre (et pas un identifiant). Les chapitres décimaux (« 12.5 ») ne viennent que de la liste du site.
     */
    fun complete(found: List<KnownChapter>, now: Long): List<KnownChapter> {
        val sorted = found.sortedBy { numberOf(it) ?: Double.MAX_VALUE }
        val ints = found.mapNotNull { c -> templateOf(c.url)?.let { (t, n) -> Triple(c, t, n) } }
        if (ints.isEmpty()) return sorted
        val best = ints.groupBy { it.second }.maxByOrNull { it.value.size }!!
        // un modèle net : quatre chapitres sur cinq au moins le suivent
        if (best.value.size * 5 < ints.size * 4) return sorted
        val tpl = best.key
        if (tpl.trailing) {
            var agree = 0; var disagree = 0
            for ((c, _, n) in best.value) {
                val tn = firstNumber.find(c.title)?.value?.toDoubleOrNull() ?: continue
                if (tn == n.toDouble()) agree++ else disagree++
            }
            if (agree == 0 || disagree * 4 > agree) return sorted
        }
        val nums = best.value.map { it.third }
        val max = nums.max()
        if (max > MAX_FILLED) return sorted
        val have = found.mapNotNull { numberOf(it) }.toHashSet()
        val out = ArrayList(found)
        for (n in (if (nums.min() == 0) 0 else 1)..max) if (n.toDouble() !in have) out.add(KnownChapter(tpl.url(n), "", now))
        return out.sortedBy { numberOf(it) ?: Double.MAX_VALUE }
    }

    /**
     * Page de l'œuvre parmi les liens d'une page de chapitre (fil d'Ariane, « Tous les chapitres », titre de l'œuvre) : même site, pas une page de chapitre, même œuvre, et
     * dont le dernier segment d'adresse porte le titre (pas « …/titre/commentaires »). La plus courte gagne.
     */
    fun workPage(pageUrl: String, links: List<Pair<String, String>>, now: Long): WorkPage? {
        val key = BrowsingLibrary.seriesKey(pageUrl) ?: return null
        val title = BrowsingLibrary.autoTitle(key)
        val host = Sites.hostOf(pageUrl)
        var best: Pair<String, String>? = null
        for ((href, text) in links) {
            val u = BrowsingLibrary.normalize(href) ?: continue
            if (u.contains('?') || !Sites.sameSite(Sites.hostOf(u), host) || BrowsingLibrary.looksLikeChapter(u)) continue
            val k = BrowsingLibrary.seriesKey(u) ?: continue
            if (k != key && BrowsingLibrary.autoTitle(k) != title) continue
            val last = LibraryView.fold(u.trimEnd('/').substringAfterLast('/').replace('-', ' ').replace('_', ' '))
            if (!last.startsWith(title)) continue
            if (best == null || u.length < best.first.length) best = u to text
        }
        return best?.let { WorkPage(it.first, it.second.trim().take(120), now) }
    }
}
