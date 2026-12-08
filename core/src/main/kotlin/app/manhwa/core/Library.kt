package app.manhwa.core

/**
 * Page visitée (historique de lecture). [french] : la page est en français (site de scans VF, voir [PageLanguage]) ; faux : elle ne l'est pas ; nul : on ne l'a pas regardé
 * (page ouverte avant ce suivi).
 */
data class VisitedPage(val url: String, val title: String, val visitedAt: Long, val visits: Int = 1, val french: Boolean? = null)

/** Page ou série mise en favori. */
data class Favorite(val url: String, val title: String, val addedAt: Long)

/** Une œuvre reconnue dans l'historique, avec la dernière page lue : sert au bouton « Reprendre la lecture ». */
data class SeriesEntry(
    val key: String, val title: String, val lastUrl: String, val lastTitle: String, val lastVisited: Long, val pages: Int, val chapter: String?,
    val favorite: Boolean = false,
    /** Chapitres distincts ouverts, et parmi eux ceux lus jusqu'au bout (un même chapitre lu en VF et traduit ne compte qu'une fois). */
    val chapters: Int = 0, val doneChapters: Int = 0,
    /** Avancement (0..100) de la dernière page ouverte. */
    val percent: Int = 0,
    val host: String = "",
    /** Œuvre marquée « terminée » par l'utilisateur (et aucun nouveau chapitre ouvert depuis). */
    val finished: Boolean = false,
    /** Œuvres réunies sous cette fiche (la même œuvre lue sur plusieurs sites) : [key] d'abord. */
    val members: List<String> = listOf(key),
    /** Sites de l'œuvre, celui de [key] d'abord. */
    val hosts: List<String> = listOf(host),
    /** Chapitres lus en français sur un site VF, et chapitres traduits par l'application. */
    val frenchChapters: Int = 0, val translatedChapters: Int = 0,
    /** Tous les chapitres ouverts sont en VF (la liste ne marque « VF » que dans ce cas). */
    val onlyFrench: Boolean = false,
)

/** Avancement de lecture d'une page (un chapitre) : part de la page parcourue, et lue jusqu'au bout ou non. */
data class ReadProgress(val url: String, val percent: Int, val done: Boolean, val updatedAt: Long)

/**
 * Avancement de la traduction d'une page (un chapitre) : part (1..100) des pages du chapitre déjà traitées par le traducteur. C'est le meilleur résultat obtenu :
 * quitter un chapitre après quelques pages ne fait pas oublier qu'il a été traduit en entier (les traductions restent en cache). Vider le cache l'efface (voir
 * [BrowsingLibrary.clearTranslations]) ; [TranslationAudit] le ramène à ce qui est encore en cache.
 */
data class TranslationProgress(val url: String, val percent: Int, val updatedAt: Long)

/** Œuvre mise en favori (clé d'œuvre : site + titre). */
data class SeriesFavorite(val key: String, val title: String, val addedAt: Long)

/**
 * Œuvre que l'utilisateur a marquée « terminée » : sa clé, le moment du marquage et le nombre de chapitres numérotés ouverts à ce moment-là.
 * Ouvrir ensuite un chapitre qu'on n'avait pas encore ouvert la remet « en cours » (un nouveau chapitre est sorti) ; relire un ancien chapitre ne change rien.
 */
data class SeriesFinished(val key: String, val markedAt: Long, val chaptersAtMark: Int)

/**
 * Regroupement choisi par l'utilisateur : l'œuvre [key] est rangée avec l'œuvre [into] (la même œuvre sur un autre site, sous un autre titre). [into] vide : [key] est
 * « séparée », elle n'est plus réunie d'elle-même aux œuvres de même titre (voir [BrowsingLibrary.separate]).
 */
data class SeriesLink(val key: String, val into: String, val at: Long)

/**
 * Chapitre connu par la liste des chapitres d'un site (ajoutée d'un coup depuis la page de l'œuvre), pas encore ouvert : il apparaît dans la fiche comme « Non lu ».
 * [title] : le texte du lien sur le site.
 */
data class KnownChapter(val url: String, val title: String, val addedAt: Long)

/**
 * Page d'une œuvre sur un site (la liste de tous ses chapitres), repérée dans une page de chapitre (lien « Murim Psychopath », « Tous les chapitres ») quand on ne l'a
 * jamais ouverte : la fiche en fait un raccourci, comme pour une page de l'œuvre déjà visitée.
 */
data class WorkPage(val url: String, val title: String, val at: Long)

/**
 * Titre d'œuvre corrigé : l'adresse du site met un numéro devant le titre (« …/oeuvre/831-the-beginning-after-the-end/ ») que ses pages n'affichent pas. [key] : la clé d'œuvre
 * déduite de l'adresse (elle ne change pas) ; [title] : le titre sans le numéro. Retenu quand le titre d'une page du site montre le titre sans le numéro (voir
 * [BrowsingLibrary.idFix]) : un titre qui commence vraiment par un nombre (« 86 Eighty-Six », « 100 Girlfriends… ») n'est jamais touché.
 */
data class TitleFix(val key: String, val title: String)

/** Ce que « Effacer l'historique de lecture » peut retirer (voir [BrowsingLibrary.clearParts]). */
enum class ReadingPart { HISTORY, PROGRESS, TRANSLATIONS, CATALOG, SERIES_FAVORITES, FINISHED, LINKS, SAVED_PAGES }

/**
 * Un chapitre d'une œuvre, tel que l'historique le connaît. [translated] : part du chapitre déjà traduite (1..100) ; 0 quand rien n'a été noté (chapitre lu avant que ce suivi existe,
 * ou sans traduction) : l'écran n'affiche alors rien plutôt qu'un « 0 % » qui pourrait être faux. [urls] : toutes les pages de l'historique rangées sous ce chapitre (le retirer
 * les retire toutes) ; [key] et [host] : l'œuvre et le site d'où il vient ; [french] : lu en français sur un site VF (pas traduit par l'application).
 */
data class ChapterEntry(
    val url: String, val label: String, val number: Double?, val lastVisited: Long, val visits: Int, val percent: Int, val done: Boolean, val translated: Int = 0,
    val urls: List<String> = listOf(url), val key: String = "", val host: String = "", val french: Boolean = false,
    /** Ouvert au moins une fois ; faux : connu seulement par la liste des chapitres du site ([KnownChapter]) ou repéré par un lien ([WorkPage]). */
    val opened: Boolean = true,
    /** Raccourci vers la page de l'œuvre sur ce site (tous ses chapitres), pas un chapitre : rangé en bas de la liste de son site, jamais compté. */
    val shortcut: Boolean = false,
)

/**
 * Bibliothèque de navigation : historique (récent en tête, dédoublonné par adresse) et favoris. Données immuables : chaque opération renvoie
 * une nouvelle bibliothèque. Stockée sur le téléphone seulement.
 *
 * Une même œuvre lue sur plusieurs sites (en VF sur un site de scans français, traduite par l'application sur un site anglais) n'a qu'une fiche : les œuvres de même titre
 * sont réunies d'elles-mêmes (le site et les mentions « VF », « scan »… ne comptent pas), les autres à la main ([link]). La fiche porte la clé de l'une d'elles (voir [groupKeyOf]).
 */
data class BrowsingLibrary(
    val history: List<VisitedPage> = emptyList(), val favorites: List<Favorite> = emptyList(),
    val progress: List<ReadProgress> = emptyList(), val seriesFavorites: List<SeriesFavorite> = emptyList(),
    val finishedSeries: List<SeriesFinished> = emptyList(), val translations: List<TranslationProgress> = emptyList(),
    val links: List<SeriesLink> = emptyList(),
    /** Chapitres connus par la liste d'un site, pas encore ouverts (gardés dans un fichier à part : voir [serializeCatalog]). */
    val catalog: List<KnownChapter> = emptyList(),
    /** Pages d'œuvres repérées par un lien, une par œuvre (voir [WorkPage]). */
    val workPages: List<WorkPage> = emptyList(),
    /** Titres d'œuvres sans le numéro d'identifiant de leur adresse (voir [TitleFix]). */
    val titleFixes: List<TitleFix> = emptyList(),
) {
    /** Traduction notée par adresse de page (construite une fois par bibliothèque : la liste des chapitres d'une œuvre la consulte pour chaque page de l'historique). */
    private val translationByUrl: Map<String, Int> by lazy { translations.associate { it.url to it.percent } }
    private val progressByUrl: Map<String, ReadProgress> by lazy { progress.associateBy { it.url } }

    /** Pages de l'historique par œuvre (clé site + titre), dans l'ordre de l'historique ; calculé une fois par bibliothèque (deviner l'œuvre d'une adresse coûte). */
    private val pagesByKey: Map<String, List<VisitedPage>> by lazy {
        val m = LinkedHashMap<String, MutableList<VisitedPage>>()
        for (h in history) seriesKey(h.url)?.let { k -> m.getOrPut(k) { ArrayList() }.add(h) }
        m
    }

    /** Chapitres des listes de sites, par œuvre. */
    private val catalogByKey: Map<String, List<KnownChapter>> by lazy {
        val m = LinkedHashMap<String, MutableList<KnownChapter>>()
        for (c in catalog) seriesKey(c.url)?.let { k -> m.getOrPut(k) { ArrayList() }.add(c) }
        m
    }

    /** Page d'œuvre repérée par un lien, par œuvre (la plus récente). */
    private val workPageByKey: Map<String, WorkPage> by lazy {
        val m = HashMap<String, WorkPage>()
        for (w in workPages) seriesKey(w.url)?.let { k -> if ((m[k]?.at ?: Long.MIN_VALUE) <= w.at) m[k] = w }
        m
    }

    /** Titres corrigés par œuvre (voir [TitleFix]). */
    private val fixByKey: Map<String, String> by lazy { titleFixes.associate { it.key to it.title } }

    /** Fiches : œuvre → clé de sa fiche, et clé de fiche → œuvres réunies (la clé de la fiche d'abord). */
    private val groups: Pair<Map<String, String>, Map<String, List<String>>> by lazy { buildGroups() }

    /** Listes déjà calculées pour cette bibliothèque (elle ne change jamais : chaque opération en renvoie une autre) ; l'écran les demande à chaque affichage. */
    private val seriesList: List<SeriesEntry> by lazy { computeSeries() }
    private val chapterLists = java.util.concurrent.ConcurrentHashMap<String, List<ChapterEntry>>()

    fun visit(url: String, title: String, now: Long, maxHistory: Int = MAX_HISTORY): BrowsingLibrary {
        val u = normalize(url) ?: return this
        val existing = history.firstOrNull { it.url == u }
        val entry = VisitedPage(u, title.trim().ifEmpty { existing?.title ?: "" }, now, (existing?.visits ?: 0) + 1, existing?.french)
        val rest = history.filter { it.url != u }
        return copy(history = (listOf(entry) + rest).take(maxHistory)).learnTitle(u, entry.title)
    }

    /** Retient le titre sans numéro d'identifiant quand le titre de cette page le montre (voir [idFix]). */
    private fun learnTitle(url: String, pageTitle: String): BrowsingLibrary {
        val fix = idFix(url, pageTitle) ?: return this
        if (fixByKey.containsKey(fix.key)) return this
        return copy(titleFixes = titleFixes + fix)
    }

    /** Applique [idFix] à toute l'historique (pages notées avant ce suivi) ; la même bibliothèque quand il n'y a rien à retenir. */
    fun withLearnedTitles(): BrowsingLibrary {
        var fixes = titleFixes
        val known = fixes.mapTo(HashSet()) { it.key }
        for (h in history) {
            val f = idFix(h.url, h.title) ?: continue
            if (known.add(f.key)) fixes = fixes + f
        }
        for (w in workPages) {
            val f = idFix(w.url, w.title) ?: continue
            if (known.add(f.key)) fixes = fixes + f
        }
        return if (fixes === titleFixes) this else copy(titleFixes = fixes)
    }

    /** Titre de l'œuvre de [url] pour l'affichage : celui de l'adresse, sans le numéro d'identifiant retenu par [TitleFix] ; null si l'adresse ne désigne pas d'œuvre. */
    fun titleOf(url: String): String? {
        val t = SeriesHint.fromUrl(url) ?: return null
        if (titleFixes.isEmpty()) return t
        return seriesKey(url)?.let { fixByKey[it] } ?: t
    }

    /** Clé d'œuvre avec le titre corrigé : c'est son titre qui réunit d'elles-mêmes les œuvres de deux sites. */
    private fun fixedKey(k: String): String = fixByKey[k]?.let { k.substringBefore('|') + "|" + it.lowercase() } ?: k
    private fun groupTitle(k: String): String = autoTitle(fixedKey(k))

    /** Donne son titre à une page de l'historique (site qui change de page sans la recharger : le titre arrive après l'adresse). Le nombre de visites ne bouge pas. */
    fun retitle(url: String, title: String): BrowsingLibrary {
        val u = normalize(url) ?: return this
        val t = title.trim()
        if (t.isEmpty()) return this
        val i = history.indexOfFirst { it.url == u }
        if (i < 0 || history[i].title == t) return this
        return copy(history = history.toMutableList().also { it[i] = it[i].copy(title = t) }).learnTitle(u, t)
    }

    /** Retient la page de l'œuvre [w] (repérée par un lien) ; une seule par œuvre, la dernière remplace la précédente. */
    fun setWorkPage(w: WorkPage): BrowsingLibrary {
        val u = normalize(w.url) ?: return this
        val k = seriesKey(u) ?: return this
        val old = workPageByKey[k]
        if (old != null && old.url == u && old.title == w.title) return this
        return copy(workPages = workPages.filter { seriesKey(it.url) != k } + w.copy(url = u)).learnTitle(u, w.title)
    }

    /** La page de l'œuvre [key] sur son site est-elle connue (ouverte, ou repérée par un lien) ? */
    fun hasWorkPage(key: String): Boolean = workPageByKey.containsKey(key) || pagesByKey[key].orEmpty().any { chapterLabel(it.url, it.title) == null }

    /** Réunit plusieurs œuvres sous une seule fiche (la même œuvre lue en VF sur un site et traduite sur un autre) : voir [link]. */
    fun merge(keys: List<String>, now: Long): BrowsingLibrary {
        val ks = keys.distinct()
        if (ks.size < 2) return this
        return ks.drop(1).fold(this) { acc, k -> acc.link(k, ks[0], now) }
    }

    /** Note si la page (déjà dans l'historique) est en français (voir [PageLanguage]). */
    fun setFrench(url: String, french: Boolean): BrowsingLibrary {
        val u = normalize(url) ?: return this
        val i = history.indexOfFirst { it.url == u }
        if (i < 0 || history[i].french == french) return this
        return copy(history = history.toMutableList().also { it[i] = it[i].copy(french = french) })
    }

    fun isFavorite(url: String): Boolean = normalize(url)?.let { u -> favorites.any { it.url == u } } ?: false

    fun toggleFavorite(url: String, title: String, now: Long): BrowsingLibrary {
        val u = normalize(url) ?: return this
        return if (favorites.any { it.url == u }) copy(favorites = favorites.filter { it.url != u })
        else copy(favorites = listOf(Favorite(u, title.trim().ifEmpty { history.firstOrNull { it.url == u }?.title ?: u }, now)) + favorites)
    }

    fun removeHistory(url: String) = copy(history = history.filter { it.url != url })
    fun removeFavorite(url: String) = copy(favorites = favorites.filter { it.url != url })
    fun clearHistory() = copy(history = emptyList())

    /**
     * Remet la lecture à zéro : historique, œuvres et chapitres, avancement de lecture et de traduction, favoris d'œuvres et marques « terminée ». Les pages enregistrées
     * restent (ce n'est pas de l'historique), et les regroupements choisis à la main aussi (ils resservent si l'on relit ces œuvres).
     */
    fun clearReading() = BrowsingLibrary(favorites = favorites, links = links, titleFixes = titleFixes)

    /**
     * Efface ce qui a été noté depuis [since] (millisecondes ; [Long.MIN_VALUE] : depuis toujours) dans les parties choisies : pages de l'historique ouvertes depuis,
     * avancements mis à jour depuis, chapitres ajoutés depuis, etc. Les autres parties ne bougent pas.
     */
    fun clearParts(parts: Set<ReadingPart>, since: Long): BrowsingLibrary {
        if (parts.isEmpty()) return this
        fun on(p: ReadingPart) = p in parts
        return copy(
            history = if (on(ReadingPart.HISTORY)) history.filter { it.visitedAt < since } else history,
            progress = if (on(ReadingPart.PROGRESS)) progress.filter { it.updatedAt < since } else progress,
            translations = if (on(ReadingPart.TRANSLATIONS)) translations.filter { it.updatedAt < since } else translations,
            catalog = if (on(ReadingPart.CATALOG)) catalog.filter { it.addedAt < since } else catalog,
            workPages = if (on(ReadingPart.CATALOG)) workPages.filter { it.at < since } else workPages,
            seriesFavorites = if (on(ReadingPart.SERIES_FAVORITES)) seriesFavorites.filter { it.addedAt < since } else seriesFavorites,
            finishedSeries = if (on(ReadingPart.FINISHED)) finishedSeries.filter { it.markedAt < since } else finishedSeries,
            links = if (on(ReadingPart.LINKS)) links.filter { it.at < since } else links,
            favorites = if (on(ReadingPart.SAVED_PAGES)) favorites.filter { it.addedAt < since } else favorites,
        )
    }

    /** Combien [clearParts] retirerait dans chaque partie, depuis [since]. */
    fun countParts(since: Long): Map<ReadingPart, Int> = mapOf(
        ReadingPart.HISTORY to history.count { it.visitedAt >= since }, ReadingPart.PROGRESS to progress.count { it.updatedAt >= since },
        ReadingPart.TRANSLATIONS to translations.count { it.updatedAt >= since }, ReadingPart.CATALOG to catalog.count { it.addedAt >= since },
        ReadingPart.SERIES_FAVORITES to seriesFavorites.count { it.addedAt >= since }, ReadingPart.FINISHED to finishedSeries.count { it.markedAt >= since },
        ReadingPart.LINKS to links.count { it.at >= since }, ReadingPart.SAVED_PAGES to favorites.count { it.addedAt >= since },
    )

    /** Note la langue de toutes les pages de l'historique choisies par [where] (un site marqué « VF » ou « pas VF » à la main). */
    fun setFrenchWhere(where: (String) -> Boolean, french: Boolean): BrowsingLibrary {
        var changed = false
        val h = history.map { if (it.french != french && where(it.url)) { changed = true; it.copy(french = french) } else it }
        return if (changed) copy(history = h) else this
    }

    // ---------- chapitres connus par la liste d'un site ----------

    /**
     * Chapitres de [found] (relevés sur la page d'une œuvre, voir [ChapterCatalog]) qui manquent encore : ni ouverts, ni déjà dans la liste, ni présents sous une autre
     * adresse du même chapitre (même œuvre, même numéro).
     */
    fun catalogAdditions(found: List<KnownChapter>): List<KnownChapter> {
        val urls = HashSet<String>(); history.mapTo(urls) { it.url }; catalog.mapTo(urls) { it.url }
        val labels = HashSet<String>()
        val keys = found.mapNotNull { seriesKey(it.url) }.toSet()
        for (k in keys) {
            pagesByKey[k].orEmpty().forEach { h -> chapterLabel(h.url, h.title)?.let { labels.add("$k|$it") } }
            catalogByKey[k].orEmpty().forEach { c -> chapterLabel(c.url, "")?.let { labels.add("$k|$it") } }
        }
        val out = ArrayList<KnownChapter>()
        for (c in found) {
            val u = normalize(c.url) ?: continue
            val k = seriesKey(u) ?: continue
            val l = chapterLabel(u, "") ?: continue
            if (u in urls || !labels.add("$k|$l")) continue
            urls.add(u); out.add(c.copy(url = u))
        }
        return out
    }

    /** Ajoute à la bibliothèque les chapitres d'une liste de site qui y manquent (voir [catalogAdditions]). */
    fun addCatalog(found: List<KnownChapter>): BrowsingLibrary {
        val add = catalogAdditions(found)
        return if (add.isEmpty()) this else copy(catalog = (catalog + add).takeLast(MAX_CATALOG))
    }

    /**
     * Pages où relever la liste des chapitres de l'œuvre [key] sur son site : la page de l'œuvre déjà ouverte, celle qu'on devine depuis l'adresse d'un chapitre, puis le
     * dernier chapitre ouvert (son menu des chapitres les liste souvent tous).
     */
    fun catalogSources(key: String): List<String> {
        val pages = pagesByKey[key].orEmpty()
        val out = LinkedHashSet<String>()
        pages.firstOrNull { !looksLikeChapter(it.url) }?.let { out.add(it.url) }
        workPageByKey[key]?.let { out.add(it.url) }
        pages.firstNotNullOfOrNull { seriesUrlOf(it.url) }?.let { out.add(it) }
        pages.firstOrNull { looksLikeChapter(it.url) }?.let { out.add(it.url) }
        if (out.isEmpty()) catalogByKey[key]?.lastOrNull()?.let { c -> out.add(seriesUrlOf(c.url) ?: c.url) }
        return out.toList()
    }

    /** Chapitre qui suit [url] dans sa fiche (le plus petit numéro au-dessus), de préférence sur le même site ; null si la fiche n'en connaît pas. */
    fun nextChapter(url: String): String? {
        val u = normalize(url) ?: return null
        val key = seriesKey(u) ?: return null
        val n = chapterLabel(u, "")?.let { numberRe.find(it)?.value?.toDoubleOrNull() } ?: return null
        val after = chapters(key).filter { (it.number ?: return@filter false) > n }
        if (after.isEmpty()) return null
        val host = hostOf(u)
        val best = after.minOf { it.number!! }
        return (after.filter { it.number == best }.let { same -> same.firstOrNull { it.host == host } ?: same.first() }).url
    }

    // ---------- avancement de lecture ----------

    fun progressOf(url: String): ReadProgress? = normalize(url)?.let { progressByUrl[it] }

    /** Avancement d'une page. Une page parcourue à 94 % ou plus est « lue » ; une page lue le reste jusqu'à ce qu'on la marque « non lue ». */
    fun setProgress(url: String, percent: Int, now: Long): BrowsingLibrary {
        val u = normalize(url) ?: return this
        val old = progressByUrl[u]
        val p = percent.coerceIn(0, 100)
        if (old != null && old.percent == p && (old.done || p < DONE_AT)) return this
        val done = (old?.done ?: false) || p >= DONE_AT
        return copy(progress = (listOf(ReadProgress(u, p, done, now)) + progress.filter { it.url != u }).take(MAX_PROGRESS))
    }

    /** Marque une page comme lue (100 %) ou non lue (0 %). */
    fun markDone(url: String, done: Boolean, now: Long): BrowsingLibrary = markDone(listOf(url), done, now)

    /** Marque des pages comme lues (100 %) ou non lues (0 %), en une fois. */
    fun markDone(urls: Collection<String>, done: Boolean, now: Long): BrowsingLibrary {
        val us = urls.mapNotNull { normalize(it) }.distinct()
        if (us.isEmpty()) return this
        val set = us.toSet()
        return copy(progress = (us.map { ReadProgress(it, if (done) 100 else 0, done, now) } + progress.filter { it.url !in set }).take(MAX_PROGRESS))
    }

    // ---------- avancement de la traduction ----------

    /** Part (0..100) de la page déjà traduite, 0 si rien n'a été noté. */
    fun translationOf(url: String): Int = normalize(url)?.let { translationByUrl[it] } ?: 0

    /**
     * Note où en est la traduction d'une page : [done] pages traitées (traduites, ou sans texte à traduire) sur [total] pages du chapitre. Seul un meilleur résultat est retenu ;
     * une page entièrement traitée vaut 100, sinon l'arrondi est vers le bas (jamais 100 tant qu'il reste une page).
     */
    fun setTranslation(url: String, done: Int, total: Int, now: Long): BrowsingLibrary {
        val u = normalize(url) ?: return this
        if (total <= 0 || done <= 0) return this
        val p = if (done >= total) 100 else (done.toLong() * 100 / total).toInt().coerceIn(1, 99)
        val old = translationByUrl[u]
        if (old != null && old >= p) return this
        return copy(translations = (listOf(TranslationProgress(u, p, now)) + translations.filter { it.url != u }).take(MAX_TRANSLATIONS))
    }

    /** Oublie toute la traduction notée (le cache des traductions vient d'être vidé : plus aucun chapitre n'est traduit). */
    fun clearTranslations(): BrowsingLibrary = if (translations.isEmpty()) this else copy(translations = emptyList())

    /**
     * Ramène la traduction notée à ce qui existe encore : [check] donne, pour une page, la part encore disponible (0 : plus rien, la note disparaît) ou nul quand on ne peut
     * pas le savoir (la note reste). Une note ne fait que baisser.
     */
    fun retainTranslations(check: (TranslationProgress) -> Int?): BrowsingLibrary {
        var changed = false
        val kept = translations.mapNotNull { t ->
            val p = check(t) ?: return@mapNotNull t
            when {
                p <= 0 -> { changed = true; null }
                p < t.percent -> { changed = true; t.copy(percent = p) }
                else -> t
            }
        }
        return if (changed) copy(translations = kept) else this
    }

    /**
     * Ménage : l'avancement (lecture, traduction) des pages qui ne sont plus dans l'historique, les favoris et marques d'œuvres dont plus aucune page n'est dans l'historique,
     * les regroupements qui ne relient plus rien. Rien de ce qui s'affiche ne change.
     */
    fun prune(): BrowsingLibrary {
        val urls = history.mapTo(HashSet()) { it.url }
        catalog.mapTo(urls) { it.url }
        val keys = pagesByKey.keys
        // chapitres d'une liste de site dont la fiche n'a plus aucune page ouverte
        val lonely = catalogByKey.keys.filter { k -> membersOf(k).none { it in keys } }.toSet()
        val next = copy(
            catalog = if (lonely.isEmpty()) catalog else catalog.filter { seriesKey(it.url) !in lonely },
            workPages = workPages.filter { w -> seriesKey(w.url)?.let { k -> membersOf(k).any { it in keys } } ?: false },
            progress = progress.filter { it.url in urls }, translations = translations.filter { it.url in urls },
            seriesFavorites = seriesFavorites.filter { it.key in keys }, finishedSeries = finishedSeries.filter { it.key in keys },
            links = links.filter { it.key in keys && (it.into.isEmpty() || it.into in keys) }, titleFixes = titleFixes.filter { it.key in keys },
        )
        return if (next == this) this else next
    }

    // ---------- œuvres ----------

    /** Clé de la fiche où l'œuvre [key] est rangée (elle-même quand elle est seule). */
    fun groupKeyOf(key: String): String = groups.first[key] ?: key

    /** Œuvres réunies avec [key] sous une même fiche (la clé de la fiche d'abord) ; [key] seule si elle n'est réunie à rien. */
    fun membersOf(key: String): List<String> = groups.second[groupKeyOf(key)] ?: listOf(key)

    fun isSeriesFavorite(key: String): Boolean { val ms = membersOf(key); return seriesFavorites.any { it.key in ms } }

    fun toggleSeriesFavorite(key: String, title: String, now: Long): BrowsingLibrary {
        val ms = membersOf(key)
        return if (seriesFavorites.any { it.key in ms }) copy(seriesFavorites = seriesFavorites.filter { it.key !in ms })
        else copy(seriesFavorites = listOf(SeriesFavorite(groupKeyOf(key), title, now)) + seriesFavorites)
    }

    /** Oublie une œuvre (et celles réunies avec elle sous sa fiche) : ses pages d'historique, leur avancement, son favori, sa marque « terminée » et ses regroupements. */
    fun removeSeries(key: String): BrowsingLibrary = removeSeries(listOf(key))

    /** Oublie plusieurs œuvres d'un coup (voir [removeSeries]). */
    fun removeSeries(keys: Collection<String>): BrowsingLibrary {
        val ms = keys.flatMap { membersOf(it) + it }.toSet()
        val urls = ms.flatMap { k -> pagesByKey[k].orEmpty().map { it.url } + catalogByKey[k].orEmpty().map { it.url } }.toSet()
        return copy(
            history = history.filter { it.url !in urls }, progress = progress.filter { it.url !in urls }, translations = translations.filter { it.url !in urls },
            seriesFavorites = seriesFavorites.filter { it.key !in ms }, finishedSeries = finishedSeries.filter { it.key !in ms },
            links = links.filter { it.key !in ms && it.into !in ms }, catalog = catalog.filter { it.url !in urls },
            workPages = workPages.filter { seriesKey(it.url) !in ms }, titleFixes = titleFixes.filter { it.key !in ms },
        )
    }

    /** Retire des chapitres (toutes leurs pages : voir [ChapterEntry.urls]) de l'historique, avec leur avancement de lecture et de traduction. */
    fun removeChapters(urls: Collection<String>): BrowsingLibrary {
        val set = urls.mapNotNull { normalize(it) }.toSet()
        if (set.isEmpty()) return this
        return copy(
            history = history.filter { it.url !in set }, progress = progress.filter { it.url !in set }, translations = translations.filter { it.url !in set },
            catalog = catalog.filter { it.url !in set },
        )
    }

    /**
     * Range l'œuvre [key] avec l'œuvre [into] sous une même fiche (la même œuvre sur deux sites, sous deux titres). Sans effet si elles sont déjà ensemble. Une œuvre
     * séparée auparavant peut être réunie de nouveau ainsi.
     */
    fun link(key: String, into: String, now: Long): BrowsingLibrary {
        if (key == into || groupKeyOf(key) == groupKeyOf(into)) return this
        return copy(links = links.filter { !(it.key == key && it.into == into) } + SeriesLink(key, into, now))
    }

    /**
     * Sort l'œuvre [key] de sa fiche : ses regroupements choisis à la main sont défaits, et elle n'est plus réunie d'elle-même aux œuvres de même titre. Les autres œuvres
     * de la fiche restent ensemble.
     */
    fun separate(key: String, now: Long): BrowsingLibrary {
        val rest = links.filter { it.key != key && it.into != key }
        val sameTitle = (pagesByKey.keys + catalogByKey.keys).any { it != key && groupTitle(it) == groupTitle(key) }
        return copy(links = if (sameTitle) rest + SeriesLink(key, "", now) else rest)
    }

    private fun separated(key: String) = links.any { it.key == key && it.into.isEmpty() }

    /** Réunit les œuvres de même titre (sauf celles qu'on a séparées) et celles qu'on a regroupées à la main ; chaque fiche prend la clé d'une de ses œuvres (voir [pickPrimary]). */
    private fun buildGroups(): Pair<Map<String, String>, Map<String, List<String>>> {
        val keys = (pagesByKey.keys + catalogByKey.keys).toList()
        if (keys.isEmpty()) return emptyMap<String, String>() to emptyMap()
        val parent = HashMap<String, String>()
        for (k in keys) parent[k] = k
        fun find(x: String): String { var r = x; while (parent[r] != r) r = parent[r]!!; var y = x; while (parent[y] != r) { val n = parent[y]!!; parent[y] = r; y = n }; return r }
        fun union(a: String, b: String) { val ra = find(a); val rb = find(b); if (ra != rb) parent[if (ra < rb) rb else ra] = if (ra < rb) ra else rb }
        val byTitle = HashMap<String, String>()
        for (k in keys) {
            if (separated(k)) continue
            val t = groupTitle(k)
            if (t.isEmpty()) continue
            val first = byTitle.putIfAbsent(t, k)
            if (first != null) union(first, k)
        }
        for (l in links) if (l.into.isNotEmpty() && l.key in parent && l.into in parent) union(l.key, l.into)
        val sets = keys.groupBy { find(it) }
        val keyToGroup = HashMap<String, String>()
        val members = HashMap<String, List<String>>()
        for ((_, ms) in sets) {
            val primary = pickPrimary(ms)
            val ordered = listOf(primary) + ms.filter { it != primary }.sortedByDescending { k -> pagesByKey[k].orEmpty().maxOfOrNull { it.visitedAt } ?: 0L }
            for (m in ms) keyToGroup[m] = primary
            members[primary] = ordered
        }
        return keyToGroup to members
    }

    /** L'œuvre en VF (au moins une page lue en français sur son site). */
    private fun memberFrench(key: String) = pagesByKey[key].orEmpty().any { it.french == true }

    /**
     * Clé de la fiche : de préférence une œuvre traduite par l'application (son glossaire et sa mémoire sont ceux de la traduction), puis celle qui a le plus de pages, puis
     * la plus récente. Le choix ne change pas d'une lecture à l'autre tant qu'une autre ne la dépasse pas.
     */
    private fun pickPrimary(ms: List<String>): String =
        if (ms.size == 1) ms[0]
        else ms.sortedWith(
            compareBy<String> { pagesByKey[it].isNullOrEmpty() }.thenBy { memberFrench(it) }.thenByDescending { pagesByKey[it].orEmpty().size }
                .thenByDescending { k -> pagesByKey[k].orEmpty().maxOfOrNull { it.visitedAt } ?: 0L }.thenBy { it },
        ).first()

    /** Nombre de chapitres numérotés distincts ouverts d'une fiche (la page de l'œuvre elle-même ne compte pas ; un chapitre lu sur deux sites compte une fois). */
    private fun numberedChapters(key: String): Int = chapters(key).filter { it.opened }.mapNotNull { it.number }.distinct().size

    private fun finishMark(key: String): SeriesFinished? { val ms = membersOf(key); return finishedSeries.filter { it.key in ms }.maxByOrNull { it.markedAt } }

    /** Vrai si l'œuvre est « terminée » : marquée comme telle, sans nouveau chapitre ouvert depuis. */
    fun isFinished(key: String): Boolean {
        val mark = finishMark(key) ?: return false
        return numberedChapters(key) <= mark.chaptersAtMark
    }

    /** Marque une œuvre comme terminée, ou la remet en cours. */
    fun setFinished(key: String, finished: Boolean, now: Long): BrowsingLibrary {
        val ms = membersOf(key)
        val rest = finishedSeries.filter { it.key !in ms }
        return if (finished) copy(finishedSeries = (listOf(SeriesFinished(groupKeyOf(key), now, numberedChapters(key))) + rest).take(MAX_FINISHED))
        else copy(finishedSeries = rest)
    }

    /**
     * Chapitres d'une fiche vus dans l'historique (de toutes ses œuvres : VF et traduites ensemble) : le plus récent d'abord par numéro ; un même numéro lu sur deux sites
     * donne deux lignes (la plus récente d'abord) ; une page sans numéro de chapitre vient après.
     */
    fun chapters(key: String): List<ChapterEntry> = chapterLists.getOrPut(groupKeyOf(key)) { computeChapters(key) }

    private fun computeChapters(key: String): List<ChapterEntry> {
        val out = ArrayList<ChapterEntry>()
        for (m in membersOf(key)) {
            val pages = pagesByKey[m].orEmpty()
            val known = catalogByKey[m].orEmpty()
            val host = hostOf((pages.firstOrNull()?.url ?: known.firstOrNull()?.url) ?: continue)
            val mFrench = memberFrench(m)
            val byChapter = LinkedHashMap<String, MutableList<VisitedPage>>()
            val others = ArrayList<VisitedPage>()
            for (h in pages) { val l = chapterLabel(h.url, h.title); if (l == null) others.add(h) else byChapter.getOrPut(l) { ArrayList() }.add(h) }
            // pages sans numéro de chapitre : la page de l'œuvre (et ses voisines : commentaires…) ; une seule reste, comme raccourci vers tous les chapitres du site
            val page = others.minWithOrNull(compareBy<VisitedPage> { it.url.length }.thenByDescending { it.visitedAt })
            if (page != null) {
                out.add(ChapterEntry(page.url, page.title.ifEmpty { "Page de l'œuvre" }, null, page.visitedAt, page.visits, 0, false, 0, listOf(page.url), m, host, page.french ?: mFrench, shortcut = true))
            } else workPageByKey[m]?.let { w ->
                out.add(ChapterEntry(w.url, w.title.ifEmpty { "Page de l'œuvre" }, null, 0L, 0, 0, false, 0, listOf(w.url), m, hostOf(w.url), mFrench, opened = false, shortcut = true))
            }
            // chapitres de la liste du site pas encore ouverts (un chapitre ouvert sous une autre adresse l'emporte)
            val seenLabels = HashSet(byChapter.keys)
            for (c in known) {
                val label = chapterLabel(c.url, "") ?: continue
                if (!seenLabels.add(label)) continue
                val prog = progressByUrl[c.url]
                out.add(
                    ChapterEntry(
                        c.url, label, numberRe.find(label)?.value?.toDoubleOrNull(), 0L, 0, prog?.percent ?: 0, prog?.done ?: false, 0, listOf(c.url), m, hostOf(c.url), mFrench,
                        opened = false,
                    ),
                )
            }
            for ((label, hs) in byChapter) {
                val last = hs.maxByOrNull { it.visitedAt }!!
                val prog = hs.mapNotNull { progressByUrl[it.url] }.maxByOrNull { it.updatedAt }
                val translated = hs.maxOf { translationByUrl[it.url] ?: 0 }
                val number = numberRe.find(label)?.value?.toDoubleOrNull()
                // une page notée vaut pour le chapitre ; une page jamais regardée suit son site (les chapitres ouverts avant ce suivi)
                val french = hs.any { it.french == true } || (hs.all { it.french == null } && mFrench)
                out.add(ChapterEntry(last.url, label, number, last.visitedAt, hs.sumOf { it.visits }, prog?.percent ?: 0, prog?.done ?: false, translated, hs.map { it.url }, m, host, french))
            }
        }
        return out.sortedWith(compareByDescending<ChapterEntry> { it.number != null }.thenByDescending { it.number ?: 0.0 }.thenByDescending { it.lastVisited })
    }

    /** Œuvres lues (une fiche par œuvre, même lue sur plusieurs sites), la plus récente d'abord. Seules les pages dont l'adresse permet de deviner le titre de l'œuvre comptent. */
    fun series(): List<SeriesEntry> = seriesList

    private fun computeSeries(): List<SeriesEntry> =
        groups.second.filter { (_, ms) -> ms.any { pagesByKey.containsKey(it) } }.map { (key, ms) ->
            val pages = ms.flatMap { pagesByKey[it].orEmpty() }
            val last = pages.maxByOrNull { it.visitedAt }!!
            val own = pagesByKey[key].orEmpty().maxByOrNull { it.visitedAt } ?: last
            val chs = chapters(key)
            // les raccourcis vers la page de l'œuvre ne sont pas des chapitres : ils ne comptent pas
            val numbered = chs.filter { it.number != null && !it.shortcut }
            val distinct = numbered.map { it.number }.distinct().size
            val done = numbered.filter { it.done }.map { it.number }.distinct().size
            val openedNumbered = numbered.filter { it.opened }
            val mark = finishMark(key)
            SeriesEntry(
                key, titleOf(own.url) ?: key, last.url, last.title, last.visitedAt, pages.size, chapterLabel(last.url, last.title),
                favorite = seriesFavorites.any { it.key in ms }, chapters = distinct, doneChapters = done, percent = progressByUrl[last.url]?.percent ?: 0,
                host = hostOf(own.url), finished = mark != null && numbered.filter { it.opened }.map { it.number }.distinct().size <= mark.chaptersAtMark,
                members = ms, hosts = ms.map { k -> hostOf(pagesByKey[k]?.first()?.url ?: catalogByKey[k]!!.first().url) }.distinct(),
                frenchChapters = openedNumbered.count { it.french }, translatedChapters = numbered.count { !it.french && it.translated > 0 },
                onlyFrench = openedNumbered.isNotEmpty() && openedNumbered.all { it.french },
            )
        }.sortedByDescending { it.lastVisited }

    fun serialize(): String = buildString {
        for (h in history) append("H\t${esc(h.url)}\t${esc(h.title)}\t${h.visitedAt}\t${h.visits}").append(when (h.french) { true -> "\tfr"; false -> "\tautre"; null -> "" }).append('\n')
        for (f in favorites) append("F\t${esc(f.url)}\t${esc(f.title)}\t${f.addedAt}\n")
        for (p in progress) append("P\t${esc(p.url)}\t${p.percent}\t${if (p.done) 1 else 0}\t${p.updatedAt}\n")
        for (f in seriesFavorites) append("S\t${esc(f.key)}\t${esc(f.title)}\t${f.addedAt}\n")
        for (f in finishedSeries) append("D\t${esc(f.key)}\t${f.markedAt}\t${f.chaptersAtMark}\n")
        for (t in translations) append("T\t${esc(t.url)}\t${t.percent}\t${t.updatedAt}\n")
        for (g in links) append("G\t${esc(g.key)}\t${esc(g.into)}\t${g.at}\n")
        for (w in workPages) append("W\t${esc(w.url)}\t${esc(w.title)}\t${w.at}\n")
        for (f in titleFixes) append("N\t${esc(f.key)}\t${esc(f.title)}\n")
    }

    /** Chapitres connus par les listes de sites, dans leur propre fichier (ils peuvent être des milliers ; la bibliothèque, elle, s'écrit à chaque défilement). */
    fun serializeCatalog(): String = buildString { for (c in catalog) append("C\t${esc(c.url)}\t${esc(c.title)}\t${c.addedAt}\n") }

    fun withCatalog(list: List<KnownChapter>): BrowsingLibrary = copy(catalog = list)

    companion object {
        /** Lit le fichier des chapitres connus (voir [serializeCatalog]) ; une ligne illisible est ignorée. */
        fun parseCatalog(data: String?): List<KnownChapter> {
            if (data.isNullOrBlank()) return emptyList()
            val out = ArrayList<KnownChapter>()
            for (line in data.lines()) {
                val p = line.split('\t')
                try { if (p.size >= 4 && p[0] == "C") out.add(KnownChapter(unesc(p[1]), unesc(p[2]), p[3].toLong())) } catch (_: Exception) {}
            }
            return out
        }

        const val MAX_CATALOG = 20000
        const val MAX_HISTORY = 3000
        const val MAX_PROGRESS = 3000
        const val MAX_FINISHED = 1000
        const val MAX_TRANSLATIONS = 3000
        /** Part de la page parcourue à partir de laquelle un chapitre est considéré comme lu. */
        const val DONE_AT = 94

        private val numberRe = Regex("([0-9]+(?:[.][0-9]+)?)")
        private val chapterCut = Regex("(?i)^(.*?)/(?:chapter|chapitre|chap|ch|episode|épisode|ep)[-_/.]*0*[0-9]+.*$")

        /** Adresse de la page de l'œuvre déduite de celle d'un chapitre (on coupe avant « /chapter/8 », « /chapter-12 »…) ; null si on ne peut pas la deviner. */
        fun seriesUrlOf(url: String): String? {
            val u = url.substringBefore('#').substringBefore('?')
            val m = chapterCut.find(u)
            if (m == null) return if (trailingChapter(u) != null) u.trimEnd('/').substringBeforeLast('/') else null
            val base = m.groupValues[1]
            return base.takeIf { it.substringAfter("://", "").contains('/') }
        }

        /** Adresse normalisée : seules les pages http(s) comptent ; le fragment (#…) est ignoré. */
        fun normalize(url: String): String? {
            val u = url.trim().substringBefore('#')
            return if (u.startsWith("http://") || u.startsWith("https://")) u else null
        }

        /** Site d'une adresse pour l'affichage et la clé d'œuvre (« asurascans.com »). */
        fun hostOf(url: String): String = url.substringAfter("://", url).substringBefore('/').lowercase().removePrefix("www.")

        fun seriesKey(url: String): String? {
            val title = SeriesHint.fromUrl(url) ?: return null
            return "${hostOf(url)}|${title.lowercase()}"
        }

        private val idSlug = Regex("/[0-9]{1,7}[-_][^/]*[A-Za-z]")
        private val leadingId = Regex("^[0-9]+ (.+)$")

        /**
         * Le titre de l'œuvre de [url] sans le numéro d'identifiant que son adresse met devant (« 831-the-beginning-after-the-end »), quand le titre de la page [pageTitle] montre le
         * titre sans ce numéro ; null sinon : pas de numéro, ou le titre de la page le porte (« 86 Eighty-Six » reste tel quel), ou une page sans titre (cela ne prouve rien).
         */
        fun idFix(url: String, pageTitle: String): TitleFix? {
            if (pageTitle.isBlank() || !idSlug.containsMatchIn(url)) return null
            val key = seriesKey(url) ?: return null
            val base = SeriesHint.fromUrl(url) ?: return null
            val rest = leadingId.matchEntire(base)?.groupValues?.get(1) ?: return null
            if (rest.count { it.isLetter() } < 4) return null
            val ft = " " + LibraryView.fold(pageTitle) + " "
            if (!ft.contains(" " + LibraryView.fold(rest) + " ") || ft.contains(" " + LibraryView.fold(base) + " ")) return null
            return TitleFix(key, rest)
        }

        /** Mentions qui suivent ou précèdent parfois le titre dans l'adresse d'un site (« solo-leveling-vf », « scan-one-piece ») : elles ne distinguent pas deux œuvres. */
        private val titleNoise = setOf("vf", "vostfr", "fr", "french", "francais", "scan", "scans", "raw", "raws", "manga", "manhwa", "manhua", "webtoon", "en", "eng", "english", "lecture")

        /** Titre qui sert à réunir d'elles-mêmes les œuvres de deux sites : celui de la clé, plié (voir [LibraryView.fold]), sans les mentions de [titleNoise] en tête ou en fin. */
        fun autoTitle(key: String): String {
            val words = LibraryView.fold(key.substringAfter('|')).split(' ').filter { it.isNotEmpty() }.toMutableList()
            val all = words.toList()
            while (words.size > 1 && words.last() in titleNoise) words.removeAt(words.size - 1)
            while (words.size > 1 && words.first() in titleNoise) words.removeAt(0)
            return (if (words.isEmpty()) all else words).joinToString(" ")
        }

        private val chapterPath = Regex("(?i)(?<![a-z])(?:chapter|chapitre|chap|ch|episode|épisode|ep)[-_ /.]*0*[0-9]+")

        /** L'adresse est celle d'une page de chapitre (…/chapter/8, …/chapitre-12, …/ep3) : sert à ne traduire que les pages où l'on lit, pas les accueils ni les listes d'œuvres. */
        fun looksLikeChapter(url: String): Boolean {
            val path = url.substringBefore('#').substringBefore('?').substringAfter("://", url).substringAfter('/', "")
            return chapterPath.containsMatchIn(path) || trailingChapter(url) != null
        }

        private val trailingNumber = Regex("^[0-9]{1,4}(?:[.][0-9]+)?$")

        /**
         * Adresse d'un site qui numérote ses chapitres sans le mot « chapitre » (« …/read/murim-psychopath/12 ») : le numéro, quand il vient juste après le segment du titre
         * de l'œuvre ; null sinon (« /page/2 », un numéro d'œuvre…).
         */
        fun trailingChapter(url: String): String? {
            val path = url.substringBefore('#').substringBefore('?').substringAfter("://", url).substringAfter('/', "").trimEnd('/')
            val segs = path.split('/')
            if (segs.size < 2) return null
            val last = segs.last()
            if (!trailingNumber.matches(last)) return null
            val title = SeriesHint.fromUrl(url) ?: return null
            val prev = LibraryView.fold(segs[segs.size - 2].replace('-', ' ').replace('_', ' '))
            return if (prev.startsWith(LibraryView.fold(title))) last.trimStart('0').ifEmpty { "0" } else null
        }

        private val chapterRe = Regex("(?i)(?:chapter|chapitre|chap|ch|episode|ep|épisode)[-_ /.]*0*([0-9]+(?:[.][0-9]+)?)")
        fun chapterLabel(url: String, title: String): String? {
            val m = chapterRe.find(url.substringAfter("://", url).substringAfter('/', ""))
            if (m == null) trailingChapter(url)?.let { return "Chapitre $it" }
            val t = m ?: chapterRe.find(title) ?: return null
            return "Chapitre " + t.groupValues[1]
        }

        private fun esc(s: String) = s.replace("\\", "\\\\").replace("\t", "\\t").replace("\n", "\\n").replace("\r", "")
        private fun unesc(s: String): String {
            val sb = StringBuilder(); var i = 0
            while (i < s.length) {
                val c = s[i]
                if (c == '\\' && i + 1 < s.length) { sb.append(when (s[i + 1]) { 't' -> '\t'; 'n' -> '\n'; else -> s[i + 1] }); i += 2 } else { sb.append(c); i++ }
            }
            return sb.toString()
        }

        /** Tolérant : une ligne illisible est ignorée. */
        fun parse(data: String?): BrowsingLibrary {
            if (data.isNullOrBlank()) return BrowsingLibrary()
            val hist = ArrayList<VisitedPage>(); val favs = ArrayList<Favorite>(); val prog = ArrayList<ReadProgress>(); val sfavs = ArrayList<SeriesFavorite>(); val fin = ArrayList<SeriesFinished>(); val tr = ArrayList<TranslationProgress>()
            val links = ArrayList<SeriesLink>()
            val works = ArrayList<WorkPage>()
            val fixes = ArrayList<TitleFix>()
            for (line in data.lines()) {
                val p = line.split('\t')
                try {
                    when {
                        p.size >= 5 && p[0] == "H" -> hist.add(VisitedPage(unesc(p[1]), unesc(p[2]), p[3].toLong(), p[4].toInt(), when (p.getOrNull(5)) { "fr" -> true; "autre" -> false; else -> null }))
                        p.size >= 4 && p[0] == "F" -> favs.add(Favorite(unesc(p[1]), unesc(p[2]), p[3].toLong()))
                        p.size >= 5 && p[0] == "P" -> prog.add(ReadProgress(unesc(p[1]), p[2].toInt().coerceIn(0, 100), p[3] == "1", p[4].toLong()))
                        p.size >= 4 && p[0] == "S" -> sfavs.add(SeriesFavorite(unesc(p[1]), unesc(p[2]), p[3].toLong()))
                        p.size >= 4 && p[0] == "D" -> fin.add(SeriesFinished(unesc(p[1]), p[2].toLong(), p[3].toInt()))
                        p.size >= 4 && p[0] == "T" -> tr.add(TranslationProgress(unesc(p[1]), p[2].toInt().coerceIn(0, 100), p[3].toLong()))
                        p.size >= 4 && p[0] == "G" -> links.add(SeriesLink(unesc(p[1]), unesc(p[2]), p[3].toLong()))
                        p.size >= 4 && p[0] == "W" -> works.add(WorkPage(unesc(p[1]), unesc(p[2]), p[3].toLong()))
                        p.size >= 3 && p[0] == "N" -> fixes.add(TitleFix(unesc(p[1]), unesc(p[2])))
                    }
                } catch (_: Exception) {}
            }
            return BrowsingLibrary(hist, favs, prog, sfavs, fin, tr.filter { it.percent > 0 }, links, workPages = works, titleFixes = fixes)
        }
    }
}

/**
 * Vérifie la traduction notée dans la bibliothèque contre le cache des traductions : un chapitre dont les pages ont quitté le cache (cache vidé, place libérée) ne passe plus
 * pour traduit. Les pages traduites d'un chapitre sont connues par [TranslationSeen] (page → clé du cache) ; un chapitre traduit avant ce suivi garde sa note (on ne peut rien
 * en savoir sans rouvrir ses images).
 */
object TranslationAudit {
    /** Identifiant de chapitre commun aux adresses de la bibliothèque et aux pages de [TranslationSeen]. */
    fun chapterId(url: String): String = TranslationSeen.pageKey(url, "").removeSuffix("#")

    /**
     * La bibliothèque ramenée à ce qui est encore en cache : [seen] donne, par chapitre ([chapterId]), les clés de cache de ses pages traduites ; [inCache] dit si une clé y
     * est encore. Toutes là : la note reste ; aucune : elle disparaît ; une partie : elle baisse d'autant.
     */
    fun apply(lib: BrowsingLibrary, seen: Map<String, List<String>>, inCache: (String) -> Boolean): BrowsingLibrary =
        lib.retainTranslations { t ->
            val keys = seen[chapterId(t.url)]?.distinct()
            if (keys.isNullOrEmpty()) null
            else {
                val kept = keys.count(inCache)
                if (kept == keys.size) t.percent else (t.percent.toLong() * kept / keys.size).toInt()
            }
        }
}

object RelativeTime {
    /** « à l'instant », « il y a 5 min », « il y a 3 h », « il y a 2 j », sinon « il y a 3 sem. ». */
    fun fr(now: Long, then: Long): String {
        val s = ((now - then) / 1000).coerceAtLeast(0)
        return when {
            s < 60 -> "à l'instant"
            s < 3600 -> "il y a ${s / 60} min"
            s < 86400 -> "il y a ${s / 3600} h"
            s < 14 * 86400 -> "il y a ${s / 86400} j"
            else -> "il y a ${s / (7 * 86400)} sem."
        }
    }
}
