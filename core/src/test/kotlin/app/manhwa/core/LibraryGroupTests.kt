package app.manhwa.core

private const val EN = "https://asuracomic.net/series/solo-leveling-ab12cd34/chapter/"
private const val VF = "https://sushiscan.net/manga/solo-leveling-vf/chapitre-"
private const val HUA_EN = "https://asuracomic.net/series/return-of-the-mount-hua-sect-9f8e7d6c/chapter/"
private const val HUA_FR = "https://scan-fr.example/manga/le-retour-de-la-secte-du-mont-hua/chapitre-"
private const val K_EN = "asuracomic.net|solo leveling"
private const val K_VF = "sushiscan.net|solo leveling vf"

/** Solo Leveling lu en VF (chapitres 1 à 3 sur un site français) puis traduit (chapitres 3 à 5 sur un site anglais). */
private fun mixed(): BrowsingLibrary {
    var l = BrowsingLibrary()
    for (i in 1..3) l = l.visit("$VF$i", "Solo Leveling Chapitre $i - Scan VF", 100L * i).setFrench("$VF$i", true)
    for (i in 3..5) l = l.visit("$EN$i", "Solo Leveling Chapter $i", 1000L + i).setFrench("$EN$i", false)
    l = l.markDone("${VF}1", true, 1).markDone("${VF}2", true, 1).markDone("${EN}3", true, 1)
    return l.setTranslation("${EN}3", 10, 10, 2).setTranslation("${EN}4", 3, 6, 2)
}

/** Bibliothèque : une œuvre lue en VF et traduite sous une seule fiche, regroupements à la main, suppressions groupées, traduction vérifiée contre le cache, langue des pages. */
fun libraryGroupTests() {
    T.test("VF et traduit : même titre sur deux sites → une fiche, à la clé du site traduit, chapitres des deux sites dans l'ordre") {
        val l = mixed()
        val s = l.series()
        T.eq(1, s.size)
        val e = s.single()
        T.eq(K_EN, e.key); T.eq("Solo Leveling", e.title); T.eq(listOf(K_EN, K_VF), e.members); T.eq(listOf("asuracomic.net", "sushiscan.net"), e.hosts)
        T.eq(5, e.chapters); T.eq(3, e.doneChapters)          // le chapitre 3, lu des deux côtés, compte une fois
        T.eq(3, e.frenchChapters); T.eq(2, e.translatedChapters)
        val chs = l.chapters(K_VF)
        T.eq(listOf(5.0, 4.0, 3.0, 3.0, 2.0, 1.0), chs.map { it.number })
        T.eq(listOf(false, false, false, true, true, true), chs.map { it.french })
        T.eq(listOf(0, 50, 100, 0, 0, 0), chs.map { it.translated })
        T.eq("sushiscan.net", chs.last().host); T.eq(K_VF, chs.last().key)
        T.eq(K_EN, l.groupKeyOf(K_VF)); T.eq(listOf(K_EN, K_VF), l.membersOf(K_VF))
    }
    T.test("VF : un chapitre ouvert avant le suivi de la langue suit son site ; un site non regardé n'est pas VF") {
        var l = mixed().visit("${VF}0", "", 50)
        T.ok(l.chapters(K_EN).first { it.number == 0.0 }.french, "chapitre 0 (langue inconnue) sur le site VF : VF")
        l = BrowsingLibrary().visit("${EN}1", "", 1)
        T.ok(!l.chapters(K_EN).single().french, "langue inconnue, site jamais vu en français : pas VF")
        T.eq(true, mixed().visit("${VF}2", "x", 9999).history.first().french)   // revisiter garde la langue notée
    }
    T.test("favori et « terminée » valent pour toute la fiche, posés depuis n'importe quel site") {
        var l = mixed().toggleSeriesFavorite(K_VF, "Solo Leveling", 5)
        T.ok(l.isSeriesFavorite(K_EN) && l.series().single().favorite, "favori vu de la fiche")
        l = l.toggleSeriesFavorite(K_EN, "Solo Leveling", 6)
        T.ok(!l.isSeriesFavorite(K_VF) && l.seriesFavorites.isEmpty(), "retiré partout")
        l = l.setFinished(K_VF, true, 7)
        T.ok(l.isFinished(K_EN) && l.series().single().finished, "terminée")
        l = l.visit("${VF}6", "", 9000)
        T.ok(!l.isFinished(K_EN), "un nouveau chapitre, sur l'autre site, la remet en cours")
    }
    T.test("regrouper à la main deux titres différents, puis séparer ; une œuvre séparée ne revient pas d'elle-même") {
        var l = BrowsingLibrary().visit(HUA_EN + 1, "", 10).visit(HUA_FR + 2, "", 20).setFrench(HUA_FR + 2, true)
        val kEn = BrowsingLibrary.seriesKey(HUA_EN + 1)!!; val kFr = BrowsingLibrary.seriesKey(HUA_FR + 2)!!
        T.eq(2, l.series().size)
        l = l.link(kFr, kEn, 30)
        T.eq(1, l.series().size); T.eq(kEn, l.series().single().key); T.eq(2, l.chapters(kFr).size)
        T.ok(l.link(kFr, kEn, 31) === l, "déjà ensemble : rien ne change")
        l = l.separate(kFr, 40)
        T.eq(2, l.series().size); T.ok(l.links.isEmpty(), "rien à retenir : les titres diffèrent")
        var m = mixed().separate(K_VF, 50)
        T.eq(2, m.series().size); T.eq(listOf(SeriesLink(K_VF, "", 50)), m.links)
        m = m.visit("${VF}7", "", 9999)
        T.eq(2, m.series().size)
        m = m.link(K_VF, K_EN, 60)
        T.eq(1, m.series().size)
        T.eq(m, BrowsingLibrary.parse(m.serialize()))
    }
    T.test("suppression groupée : œuvres (toute la fiche) et chapitres (toutes leurs pages, avancement compris)") {
        val other = "https://s.test/comics/alpha-saga-d4e5f6/chapter/"
        var l = mixed().visit(other + 1, "", 5).markDone(other + 1, true, 6).toggleSeriesFavorite(K_VF, "Solo Leveling", 7)
        val r = l.removeSeries(listOf(K_EN))
        T.eq(listOf("s.test|alpha saga"), r.series().map { it.key })
        T.ok(r.progress.single().url == other + 1 && r.translations.isEmpty() && r.seriesFavorites.isEmpty(), "avancement, traduction et favori de la fiche partis")
        l = l.visit("$EN" + "4?page=2", "", 1500)
        val ch4 = l.chapters(K_EN).first { it.number == 4.0 && !it.french }
        T.eq(2, ch4.urls.size)
        l = l.removeChapters(ch4.urls + l.chapters(K_EN).filter { it.french && it.number == 1.0 }.flatMap { it.urls })
        T.eq(listOf(5.0, 3.0, 3.0, 2.0), l.chapters(K_EN).map { it.number })
        T.ok(l.translationOf("${EN}4") == 0 && l.progressOf("${VF}1") == null, "avancement des chapitres retirés parti")
        l = l.markDone(l.chapters(K_EN).flatMap { it.urls }, true, 8)
        T.ok(l.chapters(K_EN).all { it.done }, "tout marqué lu d'un coup")
    }
    T.test("traduction notée : vidée avec le cache, ramenée à ce qui reste en cache, inconnue gardée") {
        val l = mixed()
        T.ok(l.clearTranslations().translations.isEmpty() && l.clearTranslations().history == l.history, "vider le cache : plus aucun chapitre traduit, rien d'autre ne bouge")
        val seen = mapOf(
            TranslationAudit.chapterId("${EN}3") to listOf("k1", "k2", "k3", "k4"),
            TranslationAudit.chapterId("${EN}4") to listOf("k5", "k6"),
        )
        val a = TranslationAudit.apply(l, seen) { it in setOf("k1", "k2") }
        T.eq(50, a.translationOf("${EN}3")); T.eq(0, a.translationOf("${EN}4")); T.eq(1, a.translations.size)
        T.ok(TranslationAudit.apply(l, seen) { true } === l, "tout est encore en cache : rien ne change")
        T.ok(TranslationAudit.apply(l, emptyMap()) { false } === l, "pages jamais suivies : les notes restent")
        T.eq(
            TranslationSeen.pageKey("https://asuracomic.net/series/solo-leveling-ab12cd34/chapter/3?x=1", "img7").substringBeforeLast('#'),
            TranslationAudit.chapterId("https://asuracomic.net/series/solo-leveling-ab12cd34/chapter/3?x=1"),
        )
    }
    T.test("ménage et remise à zéro de la lecture") {
        val l = mixed().toggleFavorite("https://s.test/saved", "Page", 3).removeHistory("${EN}4").link(K_VF, "gone|x", 4)
        val p = l.prune()
        T.ok(p.translations.none { it.url == "${EN}4" } && p.links.isEmpty() && p.history == l.history, "notes orphelines et regroupement mort retirés")
        T.ok(p.prune() === p, "rien de plus à retirer")
        val z = l.toggleSeriesFavorite(K_EN, "Solo Leveling", 5).clearReading()
        T.ok(z.history.isEmpty() && z.progress.isEmpty() && z.translations.isEmpty() && z.seriesFavorites.isEmpty() && z.series().isEmpty(), "lecture remise à zéro")
        T.eq(1, z.favorites.size); T.eq(l.links, z.links)
    }
    T.test("sauvegarde : langue des pages et regroupements relus ; ancienne ligne d'historique sans langue") {
        val l = mixed().link(K_VF, K_EN, 9)
        T.eq(l, BrowsingLibrary.parse(l.serialize()))
        val old = BrowsingLibrary.parse("H\thttps://a.test/x\tT\t5\t2\n")
        T.eq(null, old.history.single().french)
    }
    T.test("titre commun : mentions VF, scan, raw ignorées ; titres vraiment différents gardés à part") {
        T.eq("solo leveling", BrowsingLibrary.autoTitle("sushiscan.net|solo leveling vf"))
        T.eq("one piece", BrowsingLibrary.autoTitle("x.fr|scan one piece vostfr"))
        T.eq("vf", BrowsingLibrary.autoTitle("x.fr|vf"))
        val l = BrowsingLibrary().visit("https://a.test/manga/tower-of-god/chapter-1", "", 1).visit("https://b.test/manga/tower-of-god-2/chapter-1", "", 2)
        T.eq(2, l.series().size)
    }
    T.test("langue de la page : déclarée, contredite par un texte net, devinée par le texte, page de test sans texte") {
        fun fr(vararg w: String) = w.joinToString(" ")
        val frText = fr("Accueil", "Liste des mangas", "Chapitre suivant", "Chapitre précédent", "Vous devez être connecté pour publier un commentaire", "Tous droits réservés", "Signaler", "Retour en haut", "Ajouter aux favoris", "dans la liste", "pour les nouveaux chapitres")
        val enText = fr("Home", "Comics", "Bookmarks", "Next chapter", "Previous chapter", "You must be logged in to post a comment", "All rights reserved", "Report", "Back to top", "Add to bookmark", "the latest updates for this series", "Privacy Policy")
        T.ok(PageLanguage.isFrench(PageLanguage.Signals(lang = "fr-FR", text = enText.take(40))), "déclaré fr")
        T.ok(!PageLanguage.isFrench(PageLanguage.Signals(lang = "en-US", text = enText)), "déclaré en")
        T.ok(PageLanguage.isFrench(PageLanguage.Signals(lang = "en-US", text = "$frText $frText $frText")), "thème en-US sur un site français : le texte l'emporte")
        T.ok(!PageLanguage.isFrench(PageLanguage.Signals(lang = "en-US", text = frText.take(60))), "un peu de français ne suffit pas contre la déclaration")
        T.ok(PageLanguage.isFrench(PageLanguage.Signals(text = "$frText $frText")), "sans déclaration : le texte")
        T.ok(PageLanguage.isFrench(PageLanguage.Signals(title = "Solo Leveling Chapitre 3 - Scan VF", text = "Chapitre suivant - Accueil - Commentaires")), "indice dans le titre")
        T.ok(!PageLanguage.isFrench(PageLanguage.Signals(title = "Pepper&Carrot ép.1 (fr)", url = "http://10.0.2.2:8000/pc_fr.html", text = "Pepper&Carrot ép.1 (fr)")), "page de test : rien de sûr")
        T.ok(!PageLanguage.isFrench(PageLanguage.Signals(ogLocale = "fr_FR", text = "$enText $enText $enText $enText $enText")), "og:locale fr mais texte franchement anglais")
        T.ok(PageLanguage.isFrench(PageLanguage.Signals(ogLocale = "fr_FR")), "og:locale fr, pas de texte")
        T.ok(PageLanguage.PROBE_JS.startsWith("(function(){") && PageLanguage.PROBE_JS.contains(".slice(0,4000)"), "script de la page")
    }
}
