package app.manhwa

import android.app.Application
import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.manhwa.core.AppSettings
import app.manhwa.core.BlockEdit
import app.manhwa.core.EditApplier
import app.manhwa.core.EditOrigin
import app.manhwa.core.EditedImage
import app.manhwa.core.EditsCodec
import app.manhwa.core.OriginsCodec
import app.manhwa.core.BrowsingLibrary
import app.manhwa.core.Glossary
import app.manhwa.core.GlossaryEntry
import app.manhwa.core.NameSuggestions
import app.manhwa.core.SeriesTerm
import app.manhwa.core.TextCorrection
import app.manhwa.core.ResultCache
import app.manhwa.core.TranslationBatcher
import com.google.android.gms.tasks.Tasks
import com.google.mlkit.common.model.DownloadConditions
import com.google.mlkit.common.model.RemoteModelManager
import com.google.mlkit.nl.translate.TranslateRemoteModel
import java.io.File

class App : Application() {
    lateinit var graph: AppGraph
    override fun onCreate() {
        super.onCreate()
        ExitReasons.install(this)
        graph = AppGraph(this)
        ExitReasons.record(this, graph.journal, graph.bugs)
        graph.updater.onStart()
    }
}

/**
 * Pourquoi le processus précédent de l'application s'est arrêté (plantage, manque de mémoire, blocage, arrêt par le système…) : consigné au journal à chaque lancement,
 * pour savoir si une traduction « qui s'arrête » vient d'un arrêt de l'application elle-même.
 */
object ExitReasons {
    private fun name(r: Int) = when (r) {
        1 -> "arrêt volontaire"; 2 -> "tuée par un signal"; 3 -> "manque de mémoire"; 4 -> "plantage Java"; 5 -> "plantage natif"; 6 -> "application ne répond plus"
        7 -> "échec d'initialisation"; 8 -> "permission"; 9 -> "ressources excessives"; 10 -> "arrêt demandé par l'utilisateur"; 11 -> "arrêt par l'utilisateur"; 12 -> "dépendance arrêtée"
        13 -> "autre"; 14 -> "gel par le système"; 15 -> "permission modifiée"; 16 -> "état du paquet modifié"; 17 -> "mise à jour"; else -> "code $r"
    }

    private const val CRASH_FILE = "last_crash.txt"

    /**
     * À installer dès le lancement : une erreur imprévue de l'application (plantage Java) est notée avec sa pile avant que le processus ne s'arrête ; le lancement suivant la reprend au journal.
     */
    fun install(ctx: Context) {
        try {
            val previous = Thread.getDefaultUncaughtExceptionHandler()
            Thread.setDefaultUncaughtExceptionHandler { t, e ->
                try {
                    val w = java.io.StringWriter(); e.printStackTrace(java.io.PrintWriter(w))
                    File(ctx.filesDir, CRASH_FILE).writeText(System.currentTimeMillis().toString() + "\t" + t.name + "\n" + w.toString().take(8000))
                } catch (_: Throwable) {}
                previous?.uncaughtException(t, e)
            }
        } catch (_: Throwable) {}
    }

    fun record(ctx: Context, journal: TranslationJournal, bugs: BugJournal? = null) {
        // plantage Java du lancement précédent : sa pile complète
        try {
            val f = File(ctx.filesDir, CRASH_FILE)
            if (f.exists()) {
                val text = f.readText(); f.delete()
                val o = org.json.JSONObject().put("t", text.substringBefore('\t').toLongOrNull() ?: System.currentTimeMillis()).put("type", "crash").put("thread", text.substringAfter('\t').substringBefore('\n')).put("stack", text.substringAfter('\n'))
                journal.add(o)
                bugs?.add("plantage", org.json.JSONObject(o.toString()))
            }
        } catch (_: Throwable) {}
        if (android.os.Build.VERSION.SDK_INT < 30) return
        try {
            val prefs = ctx.getSharedPreferences("exit_reasons", Context.MODE_PRIVATE)
            val seen = prefs.getLong("seen", 0L)
            val am = ctx.getSystemService(android.app.ActivityManager::class.java) ?: return
            val list = am.getHistoricalProcessExitReasons(ctx.packageName, 0, 8).filter { it.timestamp > seen }.sortedBy { it.timestamp }
            for (e in list) {
                val o = org.json.JSONObject().put("t", e.timestamp).put("type", "exit").put("reason", e.reason).put("why", name(e.reason)).put("description", e.description ?: "")
                    .put("importance", e.importance).put("rssMb", e.rss shr 10).put("pssMb", e.pss shr 10).put("status", e.status)
                // blocage (« ne répond plus ») : ce que le fil principal et celui de la traduction attendaient
                if (e.reason == android.app.ApplicationExitInfo.REASON_ANR) {
                    try { e.traceInputStream?.use { st -> o.put("trace", app.manhwa.core.CrashTrace.excerpt(st.bufferedReader().readText().take(600_000), listOf("main", "traduction-groupee"))) } } catch (_: Throwable) {}
                }
                journal.add(o)
                bugs?.add("arret", org.json.JSONObject(o.toString()))
            }
            if (list.isNotEmpty()) prefs.edit().putLong("seen", list.last().timestamp).apply()
        } catch (_: Throwable) {}
    }
}

class AppGraph(ctx: Context) {
    val settingsStore = SettingsStore(ctx)
    val cache = ResultCache(File(ctx.filesDir, "cache"), maxEntries = 64, maxDiskBytes = 100L * 1024 * 1024)
    /** Dessin déjà fait des pages traduites (réaffichage sans redessiner, voir [app.manhwa.core.RenderCache]). */
    val renderCache = app.manhwa.core.RenderCache(File(ctx.filesDir, "render"))
    /** Images déjà traduites et leur clé de cache : dit au journal pourquoi une image est traduite une seconde fois (voir [app.manhwa.core.TranslationSeen]). */
    val seen = app.manhwa.core.TranslationSeen(File(ctx.filesDir, "seen_pages.tsv"))
    val glossary = GlossaryStore(File(ctx.filesDir, "glossary.tsv"))
    val models = TranslationModels(ctx)
    val library = LibraryStore(File(ctx.filesDir, "library.tsv"))
    /** « Ajouter tous les chapitres du site » depuis la fiche d'une œuvre (navigateur caché). */
    val chapterFetcher = ChapterListFetcher(ctx, library)
    /** Icônes des sites lus, pour les tuiles de l'accueil. */
    val favicons = FaviconStore(File(ctx.filesDir, "favicons"))
    /** Illustrations des œuvres de la bibliothèque (l'image que la page de l'œuvre annonce), et leur recherche en arrière-plan. */
    val covers = CoverStore(File(ctx.filesDir, "covers"))
    // les illustrations des œuvres lues récemment sont décodées dès le démarrage, en tâche de fond : l'accueil et la bibliothèque les trouvent prêtes
    init { covers.warm(library.library.series().take(24).map { it.key }) }
    val coverFetcher = CoverFetcher(ctx, covers, { library.library }, { controller.translating }, { settingsStore.settings.coversOnline }, { journal.add(it) })
    /** Synopsis des œuvres traduits en français, une fois par œuvre, en tâche de fond quand aucun chapitre ne se traduit (voir [SynopsisFrench]). */
    val synopsisFrench = SynopsisFrench(covers, { settingsStore.settings.synopsisFr }, { controller.translating || controller.thermalHot }, { text -> translateSynopsis(text) }, { journal.add(it) })
    val journal = TranslationJournal(File(ctx.filesDir, "journal.jsonl")).also { j -> j.limitBytes = { if (settingsStore.settings.collectOnly) 40L * 1024 * 1024 else 8L * 1024 * 1024 } }
    /** Journal de bug (voir [BugJournal]) : ne se remplit que si le réglage est activé. */
    val bugs = BugJournal(File(ctx.filesDir, "bugs.jsonl")) { settingsStore.settings.bugJournal }.also { b -> b.session(ctx, settingsStore.settings.serialize()) }
    /** Corrections manuelles des textes (zone, texte, position, taille, police), par image. */
    val edits = EditStore(File(ctx.filesDir, "edits.txt"), originsFile = File(ctx.filesDir, "edit_origins.txt"))
    /** Textes (dans une œuvre ou partout) et images (bandeaux de début ou de fin de chapitre) que l'utilisateur ne veut plus voir traduits. */
    val ignored = IgnoreStore(File(ctx.filesDir, "ignored.txt"), File(ctx.filesDir, "ignored"))
    init {
        library.onChanged = { ResumeShortcut.update(ctx, it) }
        ResumeShortcut.update(ctx, library.library)
    }
    val llm = LlmModelsManager(ctx)
    /** Module optionnel de lecture du japonais vertical (téléchargé à la demande). */
    val jaPack = JapanesePack(ctx)
    /** Module optionnel d'effacement par IA (LaMa entraîné sur des mangas, téléchargé à la demande) et son exécution, branchée dans l'effacement des textes posés sur un dessin. */
    val inpaintPack = InpaintPack(ctx)
    val lama = LamaInpainter({ inpaintPack.modelIfReady() }, { settingsStore.settings.aiErase })
    init { app.manhwa.core.Erasure.inpainter = lama }
    /** Mise à jour intégrée de l'application (vérification des publications, nouveautés, téléchargement, installation). */
    val updater = UpdateManager(ctx)
    val paddleModels = PaddleModels(ctx, jaPack)
    val gemma = GemmaTranslator(ctx, llm) { settingsStore.settings }
    /** Mémoire de chaque œuvre (personnages, narrateur, lettres mal lues, genre) : rappelée au modèle de traduction d'un chapitre à l'autre. */
    val seriesMemory = SeriesMemoryStore(File(ctx.filesDir, "series_memory"))
    /** Lecture PaddleOCR ; le dictionnaire et les noms du chapitre départagent les deux lecteurs anglais. */
    val paddle = PaddleOcr(paddleModels, { Lexicon.get(ctx) }, { gemma.chapterNames() })
    /** Traductions de plusieurs pages regroupées en un seul appel au moteur (le surcoût fixe de chaque appel est partagé). */
    val gemmaBatch = TranslationBatcher(gemma)
    /** Police du texte traduit : famille choisie une fois par page, mémorisée par série pour rester la même d'une page à l'autre. */
    val fontMemory = app.manhwa.core.StyleMatcher.Memory()
    /** Polices choisies à la main pour un style de lettrage d'une œuvre (éditeur, onglet « Police »). */
    val seriesFonts = app.manhwa.core.SeriesFonts(File(ctx.filesDir, "series-fonts.tsv"))
    /** Tests automatiques seulement : ML Kit passe aussi par un regroupeur, pour exercer la file parallèle sur l'émulateur. */
    val mlkitBatch by lazy { TranslationBatcher(MlKitTranslation(models)) }
    init {
        // dès qu'un modèle Gemma est prêt, on le choisit s'il n'y avait que ML Kit : meilleure traduction sans geste de l'utilisateur
        llm.onDownloaded = { spec ->
            settingsStore.update { st ->
                if (st.engine == app.manhwa.core.TranslationEngineChoice.MLKIT) st.copy(engine = if (spec == app.manhwa.core.LlmModels.E4B) app.manhwa.core.TranslationEngineChoice.GEMMA_E4B else app.manhwa.core.TranslationEngineChoice.GEMMA_E2B) else st
            }
        }
    }
    val gpuTest = GpuTester(ctx, this)
    init {
        // le premier usage du GPU avec cette version a fait planter l'application : on coupe l'accélération (sinon elle replanterait à chaque traduction), on le dit et on le note au journal
        gemma.gpuTripped?.let { why ->
            settingsStore.update { it.copy(useGpu = false) }
            gpuTest.notice("Le GPU a fait planter l'application juste après la mise à jour : il est désactivé. Vous pouvez le réactiver dans Performance ; « Tester CPU / GPU » le réactive seulement s'il est plus rapide.")
            try { journal.add(org.json.JSONObject().put("t", System.currentTimeMillis()).put("type", "gpuguard").put("why", why).put("build", BuildConfig.BUILD_NUMBER)) } catch (_: Throwable) {}
        }
        // calque de priorité du GPU coupé à ce lancement (plantage natif pendant son premier essai) : noté au journal
        gemma.prioNote?.let { why ->
            try { journal.add(org.json.JSONObject().put("t", System.currentTimeMillis()).put("type", "gpuprio").put("why", why).put("build", BuildConfig.BUILD_NUMBER)) } catch (_: Throwable) {}
        }
        // GPU en 32 bits coupé à ce lancement (plantage au premier essai, ou deux arrêts faute de mémoire) : retour au 16 bits, noté au journal
        gemma.gpu32Note?.let { why ->
            try { journal.add(org.json.JSONObject().put("t", System.currentTimeMillis()).put("type", "gpu32").put("why", why).put("build", BuildConfig.BUILD_NUMBER)) } catch (_: Throwable) {}
        }
    }
    val blockReader = GemmaBlockReader(gemma) { settingsStore.settings }
    val visionTest = VisionTester(ctx, gemma)
    /** Noms propres probables repérés pendant la lecture (propositions du glossaire) ; remis à zéro quand l'application redémarre. */
    val names = NameSuggestions()
    /** Listes de filtres du bloqueur de publicités (chargées en arrière-plan). */
    val adFilters = AdFilters(ctx).also { it.start() }
    val controller = TranslationController(ctx, this)
    /** Fluidité de l'écran pendant le travail, notée au journal (voir [SmoothnessMonitor]) ; créée à la première activité au premier plan. */
    val smoothness by lazy { SmoothnessMonitor(journal, { controller.stageCounts() }, { controller.translating }) }
    init {
        // le chapitre ouvert est retenu avec chaque correction (centre de corrections : corrections par chapitre)
        edits.originProvider = { controller.editOrigin() }
    }

    /**
     * Traduit un synopsis en français avec le moteur choisi pour la lecture : Gemma s'il est prêt, sinon ML Kit (paragraphe par paragraphe) si ses modèles sont téléchargés. Null si aucun des deux
     * ne peut le faire, ou si la réponse n'est pas une traduction entière. Appelé hors du fil principal.
     */
    private fun translateSynopsis(text: String): String? {
        val spec = app.manhwa.core.LlmModels.specFor(settingsStore.settings.engine)
        if (spec != null && llm.isReady(spec)) return gemma.translateSynopsis(text)
        return try {
            val lines = text.split('\n').map { it.trim() }
            val out = MlKitTranslation(models).translate(lines.filter { it.isNotEmpty() }, "auto", "fr")
            var i = 0
            app.manhwa.core.Synopsis.cleanFrench(lines.joinToString("\n") { if (it.isEmpty()) "" else out[i++] }, text)
        } catch (_: Throwable) { null }
    }
}

/** Historique de lecture, avancement par chapitre et favoris, conservés sur le téléphone (fichier texte). */
class LibraryStore(private val file: File) {
    /** Chapitres connus par les listes de sites (« Ajouter tous les chapitres ») : à part, ils peuvent être des milliers et changent rarement. */
    private val catalogFile = File(file.parentFile, "chapters.tsv")
    var library by mutableStateOf(
        BrowsingLibrary.parse(try { if (file.exists()) file.readText() else null } catch (e: Throwable) { null })
            .withCatalog(BrowsingLibrary.parseCatalog(try { if (catalogFile.exists()) catalogFile.readText() else null } catch (e: Throwable) { null }))
            .withLearnedTitles(),
    )
        private set
    /** Liste écrite en dernier dans [catalogFile] : on ne la réécrit que si elle a changé. */
    @Volatile private var writtenCatalog: List<app.manhwa.core.KnownChapter>? = library.catalog
    private var dirty = false
    private var lastWrite = 0L
    /** Appelé après chaque enregistrement (le raccourci « Reprendre la lecture » de l'icône s'y met à jour). */
    var onChanged: ((BrowsingLibrary) -> Unit)? = null

    // écriture du fichier et mise à jour du raccourci de l'icône sur un fil à part, dans l'ordre : elles se faisaient sur le fil principal toutes les 4 s pendant la
    // lecture (l'avancement change à chaque défilement), et le raccourci passe par le système (plusieurs millisecondes) : une image d'écran perdue à chaque fois
    private val writer = java.util.concurrent.Executors.newSingleThreadExecutor { r -> Thread(r, "mt-library").apply { isDaemon = true } }

    private fun write() {
        val snap = library        // instantané : la bibliothèque n'est jamais modifiée en place
        dirty = false; lastWrite = System.currentTimeMillis()
        writer.execute {
            try { file.writeText(snap.serialize()) } catch (_: Throwable) {}
            if (writtenCatalog !== snap.catalog) {
                try { catalogFile.writeText(snap.serializeCatalog()); writtenCatalog = snap.catalog } catch (_: Throwable) {}
            }
            try { onChanged?.invoke(snap) } catch (_: Throwable) {}
        }
    }

    private fun commit(f: (BrowsingLibrary) -> BrowsingLibrary) { if (Ninja.on) return; library = f(library); write() }

    fun visit(url: String, title: String) = commit { it.visit(url, title, System.currentTimeMillis()) }
    fun toggleFavorite(url: String, title: String) = commit { it.toggleFavorite(url, title, System.currentTimeMillis()) }
    fun removeHistory(url: String) = commit { it.removeHistory(url) }
    fun removeFavorite(url: String) = commit { it.removeFavorite(url) }
    fun clearHistory() = commit { it.clearHistory() }
    fun markDone(url: String, done: Boolean) = commit { it.markDone(url, done, System.currentTimeMillis()) }
    fun toggleSeriesFavorite(key: String, title: String) = commit { it.toggleSeriesFavorite(key, title, System.currentTimeMillis()) }
    fun removeSeries(key: String) = commit { it.removeSeries(key) }
    /** Oublie plusieurs œuvres d'un coup (chacune avec toute sa fiche : la même œuvre lue sur d'autres sites). */
    fun removeSeries(keys: Collection<String>) = commit { it.removeSeries(keys) }
    /** Retire des chapitres (toutes leurs pages) de la bibliothèque, avec leur avancement de lecture et de traduction. */
    fun removeChapters(urls: Collection<String>) = commit { it.removeChapters(urls) }
    fun markDone(urls: Collection<String>, done: Boolean) = commit { it.markDone(urls, done, System.currentTimeMillis()) }
    /** Marque une œuvre « terminée », ou la remet en cours. */
    fun setFinished(key: String, finished: Boolean) = commit { it.setFinished(key, finished, System.currentTimeMillis()) }
    /** Range l'œuvre [key] sous la fiche de [into] (la même œuvre sur un autre site), ou la sort de sa fiche. */
    fun link(key: String, into: String) = commit { it.link(key, into, System.currentTimeMillis()) }
    fun separate(key: String) = commit { it.separate(key, System.currentTimeMillis()) }
    /** La page ouverte est (ou n'est pas) en français : ses chapitres se rangent comme « VF » dans la bibliothèque. */
    fun setFrench(url: String, french: Boolean) {
        if (Ninja.on) return
        val next = library.setFrench(url, french)
        if (next !== library) { library = next; write() }
    }
    /** Titre d'une page arrivé après elle (site qui change de page sans la recharger). */
    fun retitle(url: String, title: String) {
        if (Ninja.on) return
        val next = library.retitle(url, title)
        if (next !== library) { library = next; write() }
    }
    /** Page d'une œuvre repérée par un lien (raccourci de la fiche). */
    fun setWorkPage(w: app.manhwa.core.WorkPage) {
        if (Ninja.on) return
        val next = library.setWorkPage(w)
        if (next !== library) { library = next; write() }
    }
    /** Réunit plusieurs œuvres sous une seule fiche (VF et traduit). */
    fun merge(keys: List<String>) = commit { it.merge(keys, System.currentTimeMillis()) }
    /** Pages d'un site marqué « VF » ou « pas VF » à la main : leur langue suit dans la bibliothèque. */
    fun setFrenchWhere(where: (String) -> Boolean, french: Boolean) {
        if (Ninja.on) return
        val next = library.setFrenchWhere(where, french)
        if (next !== library) { library = next; write() }
    }
    /** Ajoute les chapitres relevés sur la page d'une œuvre qui manquent à la bibliothèque (« Non lus ») ; renvoie combien ont été ajoutés. */
    fun addCatalog(found: List<app.manhwa.core.KnownChapter>): Int {
        if (Ninja.on) return 0
        val before = library
        val next = before.addCatalog(found)
        if (next === before) return 0
        library = next; write()
        return next.catalog.size - before.catalog.size
    }
    /** Efface les parties choisies de la lecture notées depuis [since] (voir [BrowsingLibrary.clearParts]). */
    fun clearParts(parts: Set<app.manhwa.core.ReadingPart>, since: Long) = commit { it.clearParts(parts, since) }
    /** Le chapitre [url] ne compte plus comme traduit (il s'est révélé en VF). */
    fun forgetTranslation(url: String) {
        val u = BrowsingLibrary.normalize(url) ?: return
        if (library.translations.none { it.url == u }) return
        commit { l -> l.retainTranslations { if (it.url == u) 0 else null } }
    }
    /** Le cache des traductions vient d'être vidé : plus aucun chapitre n'est traduit. */
    fun clearTranslations() { if (library.translations.isNotEmpty()) commit { it.clearTranslations() } }
    /** Remet la lecture à zéro (voir [BrowsingLibrary.clearReading]). */
    fun clearReading() = commit { it.clearReading() }

    /**
     * Actualise la bibliothèque : la traduction notée est ramenée à ce qui est encore dans le cache des traductions (voir [app.manhwa.core.TranslationAudit]) et le ménage est fait
     * ([BrowsingLibrary.prune]). Les fichiers sont regardés en tâche de fond ; la bibliothèque change sur le fil principal, et seulement s'il y a lieu. [done] reçoit le nombre de
     * chapitres qui ne passent plus pour traduits (ou moins qu'avant).
     */
    fun refresh(seen: app.manhwa.core.TranslationSeen, inCache: (String) -> Boolean, done: ((Int) -> Unit)? = null) {
        val snap = library
        writer.execute {
            val present = HashMap<String, Boolean>()
            val byChapter = try { seen.byChapter() } catch (_: Throwable) { emptyMap() }
            try {
                for (t in snap.translations) byChapter[app.manhwa.core.TranslationAudit.chapterId(t.url)]?.forEach { k -> if (k !in present) present[k] = inCache(k) }
            } catch (_: Throwable) {}
            main.post {
                if (Ninja.on) { done?.invoke(0); return@post }
                val before = library
                // une clé que l'on n'a pas regardée (chapitre traduit entre-temps) est tenue pour présente
                val next = app.manhwa.core.TranslationAudit.apply(before, byChapter) { present[it] ?: true }.withLearnedTitles().prune()
                val old = before.translations.associate { it.url to it.percent }
                val changed = before.translations.size - next.translations.size + next.translations.count { t -> (old[t.url] ?: 0) > t.percent }
                if (next != before) { library = next; write() }
                done?.invoke(changed)
            }
        }
    }
    private val main = android.os.Handler(android.os.Looper.getMainLooper())

    /**
     * Tests automatiques : trois œuvres de démonstration aux dates, à l'avancement et aux titres de page connus (Zulu Quest lue il y a 3 h, Mid Tale hier, Alpha Saga il y a 3 jours ;
     * Alpha Saga a tous ses chapitres lus, avec un titre de page brut que la bibliothèque ne doit jamais afficher).
     */
    fun testSeed() {
        val now = System.currentTimeMillis(); val hour = 3_600_000L; val day = 24 * hour
        val zulu = "https://seed.test/comics/zulu-quest-a1b2c3/chapter/"
        val alpha = "https://seed.test/comics/alpha-saga-d4e5f6/chapter/"
        val mid = "https://seed.test/comics/mid-tale-0a1b2c/chapter/"
        commit { l0 ->
            var l = l0
            for (i in 1..3) l = l.visit(zulu + i, "", now - 3 * hour - (3 - i) * 1000L)
            for (i in 1..5) l = l.visit(alpha + i, "Alpha Saga - Chapter $i | Super Scans", now - 3 * day + i).markDone(alpha + i, true, now - 3 * day)
            l = l.visit(mid + 1, "", now - day)
            // traduction déjà faite : le chapitre 5 d'Alpha Saga en entier, le 4 aux trois cinquièmes
            l = l.setTranslation(alpha + 5, 12, 12, now).setTranslation(alpha + 4, 3, 5, now)
            l.markDone(zulu + 1, true, now).markDone(zulu + 2, true, now)
        }
    }

    /** Avancement de la page ouverte : l'état est mis à jour tout de suite, le fichier au plus toutes les 4 s ([flush] à la fermeture). */
    fun progress(url: String, percent: Int) {
        if (Ninja.on) return
        val next = library.setProgress(url, percent, System.currentTimeMillis())
        if (next === library) return
        library = next; dirty = true
        if (System.currentTimeMillis() - lastWrite > 4000) write()
    }

    /**
     * Où en est la traduction de la page ouverte : [done] pages traitées sur [total] pages du chapitre. Même cadence que l'avancement de lecture : l'état est mis à jour tout de suite,
     * le fichier au plus toutes les 4 s ([flush] à la fermeture). Seul un meilleur résultat est retenu (voir [BrowsingLibrary.setTranslation]).
     */
    fun translation(url: String, done: Int, total: Int) {
        if (Ninja.on) return
        val next = library.setTranslation(url, done, total, System.currentTimeMillis())
        if (next === library) return
        library = next; dirty = true
        if (System.currentTimeMillis() - lastWrite > 4000) write()
    }

    /** Fermeture de l'application : ce qui reste à écrire l'est, et on attend la fin de l'écriture (2 s au plus). */
    fun flush() {
        if (dirty) write()
        try { writer.submit {}.get(2, java.util.concurrent.TimeUnit.SECONDS) } catch (_: Throwable) {}
    }

    /** Cœur du navigateur : l'œuvre quand l'adresse en désigne une, sinon la page elle-même. */
    fun isHeart(url: String): Boolean {
        val key = BrowsingLibrary.seriesKey(url)
        return if (key != null) library.isSeriesFavorite(key) else library.isFavorite(url)
    }

    fun toggleHeart(url: String, title: String) {
        val key = BrowsingLibrary.seriesKey(url)
        if (key != null) toggleSeriesFavorite(key, library.titleOf(url) ?: title) else toggleFavorite(url, title)
    }
}

class SettingsStore(ctx: Context) {
    private val prefs = ctx.getSharedPreferences("manhwa", Context.MODE_PRIVATE)
    var settings by mutableStateOf(AppSettings.parse(prefs.getString("settings", null)))
        private set

    fun update(f: (AppSettings) -> AppSettings) {
        settings = f(settings).sanitized()
        persist()
    }

    /** Mode Ninja : les sites où le bloqueur est coupé et les destinations autorisées gardent leurs valeurs d'avant ; les changements faits pendant le mode ne vont pas dans les préférences. */
    private var privateBase: Pair<String, String>? = null
    fun beginPrivate() { privateBase = settings.adAllowSites to settings.adAllowTargets }
    fun endPrivate() {
        val b = privateBase ?: return
        privateBase = null
        settings = settings.copy(adAllowSites = b.first, adAllowTargets = b.second)
        persist()
    }
    private fun persist() {
        val b = privateBase
        val s = if (b != null) settings.copy(adAllowSites = b.first, adAllowTargets = b.second) else settings
        prefs.edit().putString("settings", s.serialize()).apply()
    }
}

/**
 * Corrections manuelles par image (clé : empreinte de l'image) : zone du texte, texte, position, taille, police. Conservées sur disque, indépendamment du cache des résultats ; les images
 * les plus anciennes sont oubliées au-delà de [maxImages].
 *
 * L'image ne dit pas d'où elle vient : la page ouverte au moment d'une correction ([originProvider]) est retenue à part, dans [originsFile], pour que le centre de corrections range
 * les corrections par chapitre (celles d'avant ce suivi n'ont pas d'origine).
 */
class EditStore(private val file: File, private val maxImages: Int = 400, private val originsFile: File? = null) {
    private val images = LinkedHashMap<String, Pair<Long, MutableList<BlockEdit>>>()
    private val origins = LinkedHashMap<String, EditOrigin>()

    /** Donne la page ouverte (adresse, titre) : posé par l'application une fois le contrôleur créé. */
    @Volatile var originProvider: (() -> EditOrigin?)? = null
    /** Change à chaque modification : l'interface qui liste les corrections s'en sert pour se redessiner. */
    var version by mutableStateOf(0)
        private set

    init {
        try { if (file.exists()) images.putAll(EditsCodec.parse(file.readText())) } catch (_: Throwable) {}
        try { if (originsFile != null && originsFile.exists()) origins.putAll(OriginsCodec.parse(originsFile.readText())) } catch (_: Throwable) {}
        origins.keys.retainAll(images.keys)
    }

    @Synchronized fun forImage(key: String): List<BlockEdit> = images[key]?.second?.toList() ?: emptyList()

    /** Toutes les images corrigées, la dernière corrigée en dernier, avec leurs corrections. */
    @Synchronized fun snapshot(): List<EditedImage> = images.map { (k, v) -> EditedImage(k, v.first, v.second.toList()) }

    @Synchronized fun originsSnapshot(): Map<String, EditOrigin> = LinkedHashMap(origins)

    /** Nombre de corrections enregistrées (toutes images). */
    @Synchronized fun count(): Int = images.values.sumOf { it.second.size }

    /**
     * Mode Ninja : les corrections faites pendant le mode vivent en mémoire seulement (aucun fichier n'est écrit) et disparaissent à la sortie, qui rétablit les corrections d'avant.
     */
    private var privateBackup: Pair<LinkedHashMap<String, Pair<Long, MutableList<BlockEdit>>>, LinkedHashMap<String, EditOrigin>>? = null
    @Synchronized fun beginPrivate() {
        privateBackup = LinkedHashMap(images.mapValues { it.value.first to it.value.second.toMutableList() }) to LinkedHashMap(origins)
    }
    @Synchronized fun endPrivate() {
        val b = privateBackup ?: return
        privateBackup = null
        images.clear(); images.putAll(b.first); origins.clear(); origins.putAll(b.second)
        version++
    }

    @Synchronized fun upsert(key: String, edit: BlockEdit) {
        val next = EditApplier.upsert(images[key]?.second ?: emptyList(), edit)
        images.remove(key)
        if (next.isNotEmpty()) {
            images[key] = System.currentTimeMillis() to next.toMutableList()
            try { originProvider?.invoke()?.let { origins[key] = it } } catch (_: Throwable) {}
        } else origins.remove(key)
        while (images.size > maxImages) images.remove(images.keys.first())
        origins.keys.retainAll(images.keys)
        save()
    }

    @Synchronized fun remove(key: String, editId: String) {
        val cur = images[key] ?: return
        val next = cur.second.filter { it.id != editId }
        images.remove(key)
        if (next.isNotEmpty()) images[key] = System.currentTimeMillis() to next.toMutableList() else origins.remove(key)
        save()
    }

    private fun save() {
        if (privateBackup != null) { version++; return }
        try {
            val tmp = File(file.path + ".tmp")
            tmp.writeText(EditsCodec.serialize(images))
            if (!tmp.renameTo(file)) { file.writeText(tmp.readText()); tmp.delete() }
        } catch (_: Throwable) {}
        try {
            if (originsFile != null) {
                val tmp = File(originsFile.path + ".tmp")
                tmp.writeText(OriginsCodec.serialize(origins))
                if (!tmp.renameTo(originsFile)) { originsFile.writeText(tmp.readText()); tmp.delete() }
            }
        } catch (_: Throwable) {}
        version++
    }
}

/** Glossaire persistant. [current] renvoie une copie immuable, sûre à lire depuis les threads de traitement. */
class GlossaryStore(private val file: File) {
    private var glossary = if (file.exists()) Glossary.parse(file.readText()) else Glossary()
    @Volatile private var snapshot: Glossary = Glossary.parse(glossary.serialize())
    val terms = mutableStateListOf<GlossaryEntry>().apply { addAll(glossary.terms()) }
    /** Termes propres à une œuvre (clé d'œuvre : site + titre). */
    val seriesTerms = mutableStateListOf<SeriesTerm>().apply { addAll(glossary.seriesTerms()) }
    /** Traductions retenues pour un texte exact (corrections manuelles de bulles) : le centre de corrections les liste. */
    val corrections = mutableStateListOf<TextCorrection>().apply { addAll(glossary.corrections()) }

    /** Glossaire à utiliser pour une œuvre : termes communs puis termes de l'œuvre ([series] null : termes communs seuls). */
    fun current(series: String? = null): Glossary = snapshot.forSeries(series)

    /** Numéro de version du glossaire (il augmente à chaque terme ajouté ou modifié) : les pages en cache gardent celui avec lequel elles ont été traduites. */
    val revision: Long get() = snapshot.revision

    /** Copie complète du glossaire (termes communs et d'œuvre, versions comprises) : sert à simuler un ajout sans rien enregistrer. */
    fun copyAll(): Glossary = snapshot.copy()

    /** Ce terme est-il déjà enregistré tel quel (pour cette œuvre si [series] est donnée, sinon pour toutes) ? */
    fun has(series: String?, source: String, target: String): Boolean = snapshot.hasTerm(series, source, target)

    fun add(source: String, target: String) { glossary.addTerm(source, target); commit() }
    fun remove(source: String) { glossary.removeTerm(source); commit() }
    fun addForSeries(series: String, source: String, target: String) { glossary.addSeriesTerm(series, source, target); commit() }
    fun removeForSeries(series: String, source: String) { glossary.removeSeriesTerm(series, source); commit() }

    /** Correction manuelle d'une bulle : cette traduction sera reprise telle quelle chaque fois que ce texte apparaît. */
    fun addCorrection(sourceBlock: String, translation: String) { glossary.addCorrection(sourceBlock, translation); commit() }

    /** Oublie la traduction retenue pour ce texte : il est de nouveau traduit comme les autres. */
    fun removeCorrection(sourceBlock: String) { if (glossary.removeCorrection(sourceBlock)) commit() }

    /** Mode Ninja : termes et corrections ajoutés pendant le mode restent en mémoire (aucun fichier écrit) ; la sortie rétablit le glossaire d'avant. */
    private var privateBackup: String? = null
    fun beginPrivate() { privateBackup = glossary.serialize() }
    fun endPrivate() {
        val t = privateBackup ?: return
        privateBackup = null
        glossary = Glossary.parse(t)
        refresh(t)
    }

    private fun commit() {
        val data = glossary.serialize()
        if (privateBackup == null) file.writeText(data)
        refresh(data)
    }

    private fun refresh(data: String) {
        snapshot = Glossary.parse(data)
        terms.clear(); terms.addAll(glossary.terms())
        seriesTerms.clear(); seriesTerms.addAll(glossary.seriesTerms())
        corrections.clear(); corrections.addAll(glossary.corrections())
    }
}

/** Modèles de traduction ML Kit : téléchargés uniquement sur action explicite de l'utilisateur. */
class TranslationModels(private val ctx: Context) {
    /** L'anglais est intégré à ML Kit ; les autres langues se téléchargent une par une. */
    val languages = listOf("ja" to "Japonais", "ko" to "Coréen", "zh" to "Chinois", "fr" to "Français", "es" to "Espagnol", "de" to "Allemand")
    val status = mutableStateMapOf<String, String>() // ready | absent | downloading | error:…
    private val manager = RemoteModelManager.getInstance()

    fun refresh() {
        manager.getDownloadedModels(TranslateRemoteModel::class.java)
            .addOnSuccessListener { have ->
                val codes = have.map { it.language }.toSet()
                languages.forEach { (code, _) -> if (status[code] != "downloading") status[code] = if (code in codes) "ready" else "absent" }
            }
            .addOnFailureListener { e -> languages.forEach { (code, _) -> status[code] = "error:" + (e.message ?: "inconnu") } }
    }

    fun download(lang: String) {
        if (ctx.filesDir.usableSpace < 150L * 1024 * 1024) {
            status[lang] = "error:Espace de stockage insuffisant (150 Mo libres minimum)"
            return
        }
        status[lang] = "downloading"
        manager.download(TranslateRemoteModel.Builder(lang).build(), DownloadConditions.Builder().build())
            .addOnSuccessListener { status[lang] = "ready" }
            .addOnFailureListener { e -> status[lang] = "error:" + (e.message ?: "échec du téléchargement") }
    }

    fun delete(lang: String) {
        manager.deleteDownloadedModel(TranslateRemoteModel.Builder(lang).build())
            .addOnSuccessListener { status[lang] = "absent" }
            .addOnFailureListener { e -> status[lang] = "error:" + (e.message ?: "échec de la suppression") }
    }

    /** Synchrone, à appeler hors du thread principal. */
    fun isDownloaded(lang: String): Boolean =
        lang == "en" || Tasks.await(manager.isModelDownloaded(TranslateRemoteModel.Builder(lang).build()))
}
