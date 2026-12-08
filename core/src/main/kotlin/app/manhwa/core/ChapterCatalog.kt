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
        return byLabel.entries.sortedBy { (l, _) -> l.removePrefix("Chapitre ").toDoubleOrNull() ?: Double.MAX_VALUE }.map { it.value }
    }
}
