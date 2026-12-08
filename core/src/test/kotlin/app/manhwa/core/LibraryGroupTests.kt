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
    T.test("titre d'œuvre : adresse « titre-chapitre-N » (sites de scans VF et anglais) ; titres inchangés ailleurs") {
        T.eq("Solo Leveling", SeriesHint.fromUrl("https://sushiscan.net/solo-leveling-chapitre-12/"))
        T.eq("One Piece", SeriesHint.fromUrl("https://scan.example/one-piece-chapitre-1100-vf/"))
        T.eq("Solo Leveling", SeriesHint.fromUrl("https://flame.example/solo-leveling-chapter-150/"))
        T.eq("Solo Leveling Vf", SeriesHint.fromUrl("https://sushiscan.net/manga/solo-leveling-vf/"))
        T.eq("Solo Leveling", SeriesHint.fromUrl("https://site.fr/manga/solo-leveling/chapitre-3/"))
        T.eq("Tower Of God", SeriesHint.fromUrl("https://www.webtoons.com/en/fantasy/tower-of-god/season-1-ep-1/viewer?title_no=95"))
        T.eq(null, SeriesHint.fromUrl("https://exemple.com/chapitre-7"))
        T.eq(BrowsingLibrary.seriesKey("https://sushiscan.net/solo-leveling-chapitre-12/"), BrowsingLibrary.seriesKey("https://sushiscan.net/solo-leveling-chapitre-13/"))
    }
    T.test("langue : verdict incertain quand la page n'a presque rien à lire, sûr sinon") {
        T.eq(PageLanguage.Verdict.UNSURE, PageLanguage.verdict(PageLanguage.Signals(lang = "en", text = "Menu")))
        T.eq(PageLanguage.Verdict.UNSURE, PageLanguage.verdict(PageLanguage.Signals(text = "Pepper&Carrot ép.1 (fr)")))
        T.eq(PageLanguage.Verdict.OTHER, PageLanguage.verdict(PageLanguage.Signals(lang = "en-US", text = "Home Next chapter Previous chapter All rights reserved for the series")))
        T.eq(PageLanguage.Verdict.OTHER, PageLanguage.verdict(PageLanguage.Signals(text = "Home Next chapter Previous chapter All rights reserved for the series and the comments")))
        T.eq(PageLanguage.Verdict.FRENCH, PageLanguage.verdict(PageLanguage.Signals(lang = "en", url = "https://x.example/solo-leveling-chapitre-3/", text = "Accueil Chapitre suivant Chapitre précédent Commentaires")))
        T.eq(PageLanguage.Verdict.FRENCH, PageLanguage.verdict(PageLanguage.Signals(lang = "fr")))
    }
    T.test("liste des chapitres d'un site : même œuvre, même site, un lien par numéro, dans l'ordre") {
        val page = "https://sushiscan.net/manga/solo-leveling-vf/"
        val links = listOf(
            "https://sushiscan.net/solo-leveling-vf-chapitre-2/" to "Chapitre 2",
            "https://sushiscan.net/solo-leveling-vf-chapitre-10/" to "Chapitre 10",
            "https://sushiscan.net/solo-leveling-vf-chapitre-2/?style=list" to "Chapitre 2",
            "/solo-leveling-vf-chapitre-1/" to "Premier chapitre",          // relatif : le script de la page le rend absolu ; ici, illisible
            "https://sushiscan.net/solo-leveling-vf-chapitre-1/" to "Chapitre 1",
            "https://sushiscan.net/one-piece-chapitre-1100/" to "One Piece 1100",
            "https://autre.example/solo-leveling-vf-chapitre-3/" to "ailleurs",
            "https://sushiscan.net/manga/solo-leveling-vf/" to "Solo Leveling",
            "https://sushiscan.net/catalogue/" to "Catalogue",
        )
        val got = ChapterCatalog.pick(page, links, 5)
        // 1, 2 et 10 trouvés ; 3 à 9 complétés d'après le modèle d'adresse du site
        T.eq((1..10).map { "https://sushiscan.net/solo-leveling-vf-chapitre-$it/" }, got.map { it.url })
        T.eq("Chapitre 10", got.last().title)
        T.eq(emptyList<KnownChapter>(), ChapterCatalog.pick("https://sushiscan.net/", links, 5))
        val madara = ChapterCatalog.pick("https://site.fr/manga/solo-leveling/chapitre-3/", listOf("https://site.fr/manga/solo-leveling/chapitre-4/" to "Chapitre suivant", "https://site.fr/manga/solo-leveling/chapitre-2/" to "Précédent"), 5)
        T.eq(listOf(1, 2, 3, 4).map { "https://site.fr/manga/solo-leveling/chapitre-$it/" }, madara.map { it.url })
        T.ok(ChapterCatalog.COLLECT_JS.startsWith("(function(){") && ChapterCatalog.COLLECT_JS.contains("out.length>=6000"), "script de la page")
    }
    T.test("chapitres ajoutés d'un site : « non lus » dans la fiche, rien de compté comme ouvert, retirés avec la fiche") {
        var l = mixed()
        val found = (1..8).map { KnownChapter("$VF$it", "Chapitre $it", 50) } + KnownChapter("${VF}3/", "Chapitre 3", 50)
        T.eq(listOf(4.0, 5.0, 6.0, 7.0, 8.0), l.catalogAdditions(found).map { BrowsingLibrary.chapterLabel(it.url, "")!!.removePrefix("Chapitre ").toDouble() })
        l = l.addCatalog(found)
        T.eq(5, l.catalog.size)
        T.ok(l.addCatalog(found) === l, "rien de nouveau : rien ne change")
        val chs = l.chapters(K_EN)
        T.eq(11, chs.size)
        T.eq(listOf(8.0, 7.0, 6.0, 5.0, 5.0, 4.0, 4.0), chs.take(7).map { it.number })
        T.ok(chs.filter { !it.opened }.all { it.french && it.key == K_VF && it.visits == 0 }, "non lus du site VF")
        val e = l.series().single()
        T.eq(8, e.chapters); T.eq(3, e.doneChapters); T.eq(3, e.frenchChapters)
        T.eq("${EN}4", l.nextChapter("${EN}3"))
        T.eq("${VF}4", l.nextChapter("${VF}3"))
        T.eq("${VF}6", l.nextChapter("${EN}5"))
        l = l.setFinished(K_EN, true, 60)
        T.ok(l.isFinished(K_EN), "les chapitres non lus ne remettent pas l'œuvre en cours")
        l = l.markDone(listOf("${VF}8"), true, 61)
        T.ok(l.chapters(K_EN).first { it.number == 8.0 }.done, "un non lu marqué lu")
        T.eq(4, l.removeChapters(listOf("${VF}8")).catalog.size)
        T.eq(BrowsingLibrary.parseCatalog(l.serializeCatalog()), l.catalog)
        T.ok(l.removeSeries(K_EN).catalog.isEmpty(), "partis avec la fiche")
        val alone = BrowsingLibrary().addCatalog(listOf(KnownChapter("https://z.test/manga/zeta-run/chapter-1", "", 1)))
        T.ok(alone.series().isEmpty(), "une liste seule ne fait pas une œuvre")
        T.ok(alone.prune().catalog.isEmpty(), "le ménage la retire")
    }
    T.test("effacer l'historique de lecture : parties choisies, depuis un moment") {
        val l = mixed().toggleFavorite("https://s.test/saved", "Page", 1050).toggleSeriesFavorite(K_EN, "Solo Leveling", 1060).addCatalog(listOf(KnownChapter("${VF}9", "", 1070)))
        val c = l.countParts(1000)
        T.eq(3, c[ReadingPart.HISTORY]); T.eq(1, c[ReadingPart.SAVED_PAGES]); T.eq(1, c[ReadingPart.CATALOG]); T.eq(1, c[ReadingPart.SERIES_FAVORITES])
        val h = l.clearParts(setOf(ReadingPart.HISTORY), 1000)
        T.eq(listOf("${VF}3", "${VF}2", "${VF}1"), h.history.map { it.url }); T.eq(l.progress, h.progress); T.eq(l.favorites, h.favorites)
        val all = l.clearParts(ReadingPart.values().toSet(), Long.MIN_VALUE)
        T.ok(all.history.isEmpty() && all.progress.isEmpty() && all.translations.isEmpty() && all.catalog.isEmpty() && all.favorites.isEmpty() && all.seriesFavorites.isEmpty(), "tout")
        T.ok(l.clearParts(emptySet(), 0) === l, "rien de choisi")
        val v = l.setFrenchWhere({ it.startsWith("https://asuracomic.net/") }, true)
        T.ok(v.history.all { it.french == true }, "site marqué VF à la main")
    }
    T.test("réglages : choix VF par site") {
        var st = AppSettings().withVfChoice("sushiscan.net", true).withVfChoice("asuracomic.net", false)
        T.eq(true, st.vfChoice("sushiscan.net")); T.eq(false, st.vfChoice("asuracomic.net")); T.eq(null, st.vfChoice("x.fr"))
        st = st.withVfChoice("sushiscan.net", false).withVfChoice("asuracomic.net", null)
        T.eq(false, st.vfChoice("sushiscan.net")); T.eq(null, st.vfChoice("asuracomic.net")); T.eq("", st.vfSites)
    }
    T.test("chapitres numérotés après le titre (« /read/murim-psychopath/12 ») : reconnus, rangés, suivant") {
        val u = "https://rimu-scans.com/read/murim-psychopath/12"
        T.eq("12", BrowsingLibrary.trailingChapter(u)); T.eq("Chapitre 12", BrowsingLibrary.chapterLabel(u, ""))
        T.ok(BrowsingLibrary.looksLikeChapter(u), "page de chapitre")
        T.eq("https://rimu-scans.com/read/murim-psychopath/13", ChapterNav.next(u)); T.eq("https://rimu-scans.com/read/murim-psychopath/11", ChapterNav.previous(u))
        T.eq("https://rimu-scans.com/read/murim-psychopath", BrowsingLibrary.seriesUrlOf(u))
        T.eq(null, BrowsingLibrary.trailingChapter("https://site.example/page/2"))
        T.eq(null, BrowsingLibrary.trailingChapter("https://site.example/manga/12345"))
        T.eq(null, BrowsingLibrary.trailingChapter("https://site.example/murim-psychopath/comments/2"))
        T.ok(!BrowsingLibrary.looksLikeChapter("https://rimu-scans.com/read/murim-psychopath"), "page de l'œuvre")
        val l = BrowsingLibrary().visit(u, "", 1).visit("https://rimu-scans.com/read/murim-psychopath/1", "", 2)
        T.eq(listOf(12.0, 1.0), l.chapters("rimu-scans.com|murim psychopath").map { it.number })
    }
    T.test("texte des images : du français (chapitre VF lu à tort comme à traduire), de l'anglais, trop peu") {
        // bulles réelles du journal du 08/12 (rimu-scans, Murim Psychopath chapitre 1, lu en anglais par l'OCR)
        val vf = listOf("EST-CE VRAIMENT LA SECTE DU MONT HUA QUE JE CONNAISSAIS AUTREFOIS..?", "C'ESTL'OEUVRE D'UN DEMON! QUI DONC A NOYE LE MONT HUA DANS LE SANG ?!", "ATTENDEZ, QUELQU'UN APPROCHE.")
        val (fr, en) = vf.map { PageLanguage.talkCounts(it) }.fold(0 to 0) { a, b -> (a.first + b.first) to (a.second + b.second) }
        T.ok(PageLanguage.imagesFrench(fr, en), "VF : $fr/$en")
        val one = PageLanguage.talkCounts("IL EST LA !! AT TAQUEZ !!")
        T.ok(!PageLanguage.imagesFrench(one.first, one.second), "une bulle seule ne suffit pas")
        val eng = listOf("IS THIS REALLY THE MOUNT HUA SECT I KNEW BEFORE..?", "THIS IS THE WORK OF A DEMON! WHO DROWNED MOUNT HUA IN BLOOD?!", "WAIT, SOMEONE IS COMING.", "I DON'T WANT TO DIE! PLEASE SPARE ME!", "LE... LEAVE ME ALONE")
        val (f2, e2) = eng.map { PageLanguage.talkCounts(it) }.fold(0 to 0) { a, b -> (a.first + b.first) to (a.second + b.second) }
        T.ok(!PageLanguage.imagesFrench(f2, e2), "anglais : $f2/$e2")
    }
    T.test("liste complétée : modèle « /titre/N » confirmé par le texte des liens, identifiants refusés, modèles mêlés refusés, zéros gardés") {
        val page = "https://rimu-scans.com/manga/murim-psychopath"
        val first = "https://rimu-scans.com/read/murim-psychopath/1" to "Chapitre 1"
        val last = "https://rimu-scans.com/read/murim-psychopath/42" to "Chapitre 42"
        val got = ChapterCatalog.pick(page, listOf(first, last, "https://rimu-scans.com/read/murim-psychopath/41" to "Chapitre 41 - La fin ?"), 7)
        T.eq(42, got.size); T.eq("https://rimu-scans.com/read/murim-psychopath/17", got[16].url)
        // numéros d'adresse qui ne sont pas ceux des chapitres (identifiants) : rien n'est inventé
        val ids = ChapterCatalog.pick(page, listOf("https://rimu-scans.com/read/murim-psychopath/9001" to "Chapitre 3", "https://rimu-scans.com/read/murim-psychopath/9002" to "Chapitre 4"), 7)
        T.eq(2, ids.size)
        // sans texte qui le confirme (« Précédent », « Suivant ») : seulement les liens trouvés
        T.eq(2, ChapterCatalog.pick(page, listOf("https://rimu-scans.com/read/murim-psychopath/5" to "Précédent", "https://rimu-scans.com/read/murim-psychopath/7" to "Suivant"), 7).size)
        // le mot « chapitre » dans l'adresse suffit : précédent / suivant d'une page de chapitre donnent tout ce qui précède
        T.eq(8, ChapterCatalog.pick("https://site.fr/manga/x-saga/chapitre-7/", listOf("https://site.fr/manga/x-saga/chapitre-6/" to "Précédent", "https://site.fr/manga/x-saga/chapitre-8/" to "Suivant"), 7).size)
        val padded = ChapterCatalog.pick("https://p.example/comics/zeta-run/", listOf("https://p.example/comics/zeta-run/chapter-003" to "3", "https://p.example/comics/zeta-run/chapter-005" to "5"), 7)
        T.eq(listOf("001", "002", "003", "004", "005"), padded.map { it.url.takeLast(3) })
        val mixed = ChapterCatalog.pick("https://m.example/comics/zeta-run/", listOf("https://m.example/comics/zeta-run/chapter-1" to "1", "https://m.example/comics/zeta-run/ch/9/read" to "9", "https://m.example/comics/zeta-run/chapter-3/" to "3"), 7)
        T.eq(3, mixed.size)
        val dec = ChapterCatalog.pick("https://d.example/comics/zeta-run/", listOf("https://d.example/comics/zeta-run/chapter-1" to "", "https://d.example/comics/zeta-run/chapter-4" to "", "https://d.example/comics/zeta-run/chapter-2.5" to ""), 7)
        T.eq(listOf(1.0, 2.0, 2.5, 3.0, 4.0), dec.map { BrowsingLibrary.chapterLabel(it.url, "")!!.removePrefix("Chapitre ").toDouble() })
    }
    T.test("page de l'œuvre repérée dans une page de chapitre ; raccourci en bas de la liste de son site, jamais compté") {
        val ch = "https://rimu-scans.com/read/murim-psychopath/1"
        val links = listOf(
            "https://rimu-scans.com/" to "Accueil", "https://rimu-scans.com/manga/murim-psychopath/commentaires" to "Commentaires",
            "https://rimu-scans.com/manga/murim-psychopath" to "Murim Psychopath", "https://rimu-scans.com/manga/murim-psychopath?tab=chapitres" to "Chapitres",
            "https://rimu-scans.com/read/murim-psychopath/2" to "Suivant", "https://rimu-scans.com/manga/autre-oeuvre" to "Autre",
        )
        val w = ChapterCatalog.workPage(ch, links, 9)!!
        T.eq("https://rimu-scans.com/manga/murim-psychopath", w.url); T.eq("Murim Psychopath", w.title)
        T.eq(null, ChapterCatalog.workPage(ch, links.filter { !it.first.endsWith("murim-psychopath") }, 9))
        val asura = "https://asuracomic.net/series/murim-psychopath-ab12cd34"
        var l = BrowsingLibrary().visit("$asura/chapter/49", "", 10).visit(asura, "Murim Psychopath | Asura Scans", 11).visit("$asura/chapter/50", "", 12)
            .visit(ch, "", 20).setFrench(ch, true)
        val kVf = "rimu-scans.com|murim psychopath"
        T.ok(!l.hasWorkPage(kVf) && l.hasWorkPage("asuracomic.net|murim psychopath"), "page de l'œuvre connue d'un seul site")
        l = l.setWorkPage(w)
        T.ok(l.hasWorkPage(kVf), "repérée")
        T.ok(l.setWorkPage(w) === l, "déjà retenue")
        val chs = l.chapters(kVf)
        val cuts = chs.filter { it.shortcut }
        T.eq(2, cuts.size)
        T.eq(setOf("Murim Psychopath | Asura Scans", "Murim Psychopath"), cuts.map { it.label }.toSet())
        T.ok(cuts.single { it.key == kVf }.french && !cuts.single { it.key != kVf }.french, "le raccourci du site VF est VF")
        val e = l.series().single()
        T.eq(3, e.chapters); T.eq(1, e.frenchChapters); T.ok(!e.onlyFrench, "VF et traduit : pas « VF »")
        T.eq(l, BrowsingLibrary.parse(l.serialize()))
        T.eq(listOf("https://rimu-scans.com/manga/murim-psychopath", "https://rimu-scans.com/read/murim-psychopath", ch), l.catalogSources(kVf))
        val vfOnly = BrowsingLibrary().visit(ch, "", 1).setFrench(ch, true)
        T.ok(vfOnly.series().single().onlyFrench, "que du VF : « VF »")
        T.ok(l.removeSeries(kVf).workPages.isEmpty(), "partie avec la fiche")
    }
    T.test("fusionner des œuvres choisies dans la liste ; titre d'une page arrivé après elle") {
        val a = "https://a.test/manga/le-retour-du-heros/chapitre-1"; val b = "https://b.test/series/return-of-the-hero-ab12cd/chapter/2"; val c = "https://c.test/comics/third-way/chapter-3"
        val l = BrowsingLibrary().visit(a, "", 1).visit(b, "", 2).visit(c, "", 3)
        val ka = BrowsingLibrary.seriesKey(a)!!; val kb = BrowsingLibrary.seriesKey(b)!!; val kc = BrowsingLibrary.seriesKey(c)!!
        val m = l.merge(listOf(ka, kb, kc), 9)
        T.eq(1, m.series().size); T.eq(3, m.series().single().chapters)
        T.ok(l.merge(listOf(ka), 9) === l, "une seule : rien à faire")
        val t = l.visit("https://a.test/manga/le-retour-du-heros", "", 5).retitle("https://a.test/manga/le-retour-du-heros", "Le retour du héros - Scan VF")
        T.eq("Le retour du héros - Scan VF", t.history.first().title); T.eq(1, t.history.first().visits)
        T.ok(t.retitle("https://a.test/manga/le-retour-du-heros", " ") === t, "titre vide ignoré")
    }
    T.test("numéro d'identifiant devant le titre dans l'adresse : retiré quand la page montre le titre sans lui, jamais sinon") {
        val u = "https://mangas-origines.fr/oeuvre/831-the-beginning-after-the-end/chapitre-5"
        val k = "mangas-origines.fr|831 the beginning after the end"
        T.eq("831 The Beginning After The End", SeriesHint.fromUrl(u))
        // titre de la page sans numéro : le numéro est l'identifiant du site
        T.eq(TitleFix(k, "The Beginning After The End"), BrowsingLibrary.idFix(u, "The Beginning After The End - Chapitre 5 - Mangas Origines"))
        // titre qui commence vraiment par un nombre : on n'y touche pas
        T.eq(null, BrowsingLibrary.idFix("https://x.test/manga/86-eighty-six/chapter-3", "86 Eighty-Six - Chapter 3"))
        T.eq(null, BrowsingLibrary.idFix(u, "831 The Beginning After The End - Chapitre 5"))
        // page sans titre, ou titre qui ne parle pas de l'œuvre : rien ne prouve que le numéro soit un identifiant
        T.eq(null, BrowsingLibrary.idFix(u, "")); T.eq(null, BrowsingLibrary.idFix(u, "Mangas Origines - Lire en ligne"))
        T.eq(null, BrowsingLibrary.idFix("https://asuracomic.net/series/solo-leveling-ab12cd34/chapter/3", "Solo Leveling Chapter 3"))
        // l'œuvre garde sa clé ; son titre (affiché, regroupé) perd le numéro
        var l = BrowsingLibrary().visit(u, "", 10)
        T.eq("831 The Beginning After The End", l.series().single().title)      // rien ne montre encore le titre
        l = l.visit(u, "The Beginning After The End - Chapitre 5 - Mangas Origines", 11)
        T.eq(k, l.series().single().key); T.eq("The Beginning After The End", l.series().single().title); T.eq("The Beginning After The End", l.titleOf(u))
        T.eq(listOf(TitleFix(k, "The Beginning After The End")), l.titleFixes)
        T.ok(l.visit(u, "The Beginning After The End - Chapitre 5 - Mangas Origines", 12).titleFixes == l.titleFixes, "retenu une seule fois")
        T.eq(l, BrowsingLibrary.parse(l.serialize()))
        T.ok(l.clearReading().titleFixes == l.titleFixes && l.removeSeries(k).titleFixes.isEmpty(), "gardé avec l'effacement de l'historique, perdu avec l'œuvre")
        // le titre arrivé après l'adresse (site qui change de page sans la recharger), ou une page connue avant ce suivi, donnent le même résultat
        val r = BrowsingLibrary().visit(u, "", 10).retitle(u, "The Beginning After The End | Mangas Origines")
        T.eq("The Beginning After The End", r.series().single().title)
        val old = BrowsingLibrary(history = listOf(VisitedPage(u, "The Beginning After The End - Mangas Origines", 5, 1, null)))
        T.eq("831 The Beginning After The End", old.series().single().title); T.eq("The Beginning After The End", old.withLearnedTitles().series().single().title)
        T.ok(old.withLearnedTitles().withLearnedTitles().let { it === it.withLearnedTitles() }, "rien de plus à retenir : la même bibliothèque")
        // le lien de la page de l'œuvre (« The Beginning After The End ») le montre aussi
        val w = BrowsingLibrary().visit(u, "", 10).setWorkPage(WorkPage("https://mangas-origines.fr/oeuvre/831-the-beginning-after-the-end/", "The Beginning After The End", 11))
        T.eq("The Beginning After The End", w.series().single().title)
    }
    T.test("sans le numéro, la même œuvre sur deux sites est réunie d'elle-même ; les titres à nombre restent séparés") {
        val a = "https://mangas-origines.fr/oeuvre/831-the-beginning-after-the-end/chapitre-5"
        val b = "https://asuracomic.net/series/the-beginning-after-the-end-ab12cd34/chapter/5"
        var l = BrowsingLibrary().visit(a, "", 1).visit(b, "The Beginning After The End Chapter 5", 2)
        T.eq(2, l.series().size)                               // « 831 … » et « … » : deux titres différents tant que rien ne prouve le numéro
        l = l.visit(a, "The Beginning After The End - Chapitre 5 - Mangas Origines", 3).setFrench(a, true)
        val s = l.series()
        T.eq(1, s.size); T.eq("The Beginning After The End", s.single().title); T.eq(2, s.single().members.size); T.eq(1, s.single().chapters)      // le chapitre 5, lu sur les deux sites, compte une fois
        T.eq(2, l.chapters(l.groupKeyOf("mangas-origines.fr|831 the beginning after the end")).size)
        val e = BrowsingLibrary().visit("https://x.test/manga/86-eighty-six/chapter-3", "86 Eighty-Six - Chapter 3", 1).visit("https://y.test/series/eighty-six-ab12cd34/chapter/3", "Eighty-Six Chapter 3", 2)
        T.eq(2, e.series().size)                               // le nombre fait partie du titre : le titre de la page le dit
        T.eq("86 Eighty Six", e.series().first { it.key.startsWith("x.test") }.title)
    }
}
