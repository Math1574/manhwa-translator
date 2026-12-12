package app.manhwa

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Handler
import android.os.Looper
import android.os.Message
import android.os.SystemClock
import android.util.Base64
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.RenderProcessGoneDetail
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.webkit.ProfileStore
import androidx.webkit.WebSettingsCompat
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.manhwa.core.AdBlocker
import app.manhwa.core.AdVerdict
import app.manhwa.core.CdpClient
import app.manhwa.core.OcrEngine
import app.manhwa.core.TranslationEngine
import app.manhwa.core.AppSettings
import app.manhwa.core.DiscardedBlock
import app.manhwa.core.EnglishLexicon
import app.manhwa.core.Glossary
import app.manhwa.core.GlossaryEntry
import app.manhwa.core.SourceLang
import app.manhwa.core.BatchContext
import app.manhwa.core.NavDecision
import app.manhwa.core.Seams
import app.manhwa.core.ReadingOrder
import app.manhwa.core.NavigationPolicy
import app.manhwa.core.RequestTypes
import app.manhwa.core.ResType
import app.manhwa.core.Sites
import app.manhwa.core.BrowsingLibrary
import app.manhwa.core.ChapterNav
import app.manhwa.core.HomeView
import app.manhwa.core.CacheKey
import app.manhwa.core.EditsCodec
import app.manhwa.core.RenderCache
import app.manhwa.core.SeriesFonts
import app.manhwa.core.RenderEdit
import app.manhwa.core.ResultCache
import app.manhwa.core.DebugInfo
import app.manhwa.core.JunkFilter
import app.manhwa.core.OcrMerge
import app.manhwa.core.OcrRepair
import app.manhwa.core.Onomatopoeia
import app.manhwa.core.TranslationChecks
import app.manhwa.core.sha256Hex
import app.manhwa.core.LlmModels
import app.manhwa.core.PageJob
import app.manhwa.core.PageOutcome
import app.manhwa.core.BlockEdit
import app.manhwa.core.CorrectionItem
import app.manhwa.core.Corrections
import app.manhwa.core.EditOrigin
import app.manhwa.core.BlockGrouper
import app.manhwa.core.EditApplier
import app.manhwa.core.EditKind
import app.manhwa.core.IgnoredImage
import app.manhwa.core.IgnoredMatch
import app.manhwa.core.IgnoredText
import app.manhwa.core.OcrLine
import app.manhwa.core.Protected
import app.manhwa.core.RectF as CRect
import app.manhwa.core.SeriesHint
import app.manhwa.core.TermRefresh
import app.manhwa.core.TextNormalizer
import app.manhwa.core.TranslatedBlock
import app.manhwa.core.UserRegion
import app.manhwa.core.TextFormat
import app.manhwa.core.TextLook
import app.manhwa.core.ZoneShape
import app.manhwa.core.PagePipeline
import app.manhwa.core.PageResult
import app.manhwa.core.PageQueue
import app.manhwa.core.QueueListener
import app.manhwa.core.OrderedTurn
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.CompletableFuture
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread
import kotlin.math.abs

private data class Candidate(
    val id: String, val src: String, val top: Double, val scrollY: Double,
    /** Hauteur affichée de l'image et hauteur de l'écran (px CSS) au repérage ; taille d'origine de l'image. */
    val height: Double = 0.0, val viewportH: Double = 0.0, val naturalH: Int = 0,
    /** Image collée au-dessus (identifiant, adresse, hauteur d'origine) et hauteur d'origine de l'image collée dessous : pour joindre un texte coupé par le découpage du chapitre. */
    val prevId: String? = null, val prevSrc: String? = null, val prevH: Int = 0, val nextH: Int? = null,
    /** Rang de l'image dans la page (de haut en bas) : il ne change pas quand les images du dessus finissent de charger, contrairement à la position relevée au repérage. */
    val index: Int = -1,
) {
    /** Ordre de traitement pour une position de lecture donnée : visibles d'abord (de haut en bas), puis sous l'écran, puis au-dessus. */
    fun priorityAt(viewportY: Double, vh: Double): Int =
        ReadingOrder.priority(top, if (height > 0) height else 1.0, viewportY, if (vh > 0) vh else if (viewportH > 0) viewportH else 800.0, index)
}

/** Bulle sélectionnée par appui long pour une correction manuelle. */
data class EditTarget(val imageId: String, val bid: Int, val src: String, val tr: String, val x: Float = -1f, val y: Float = -1f)

/** Identifiant d'un texte à ajouter à la main (zone non traduite). */
const val NEW_BLOCK_ID = -2
/** Éditeur ouvert sur une zone à effacer (carré d'effacement) : même éditeur que l'ajout d'une traduction, avec l'effacement de toute la zone activé. */
const val NEW_WIPE_ID = -3

/** Zone non traduite touchée longuement : coordonnées dans l'image d'origine. */
class EmptySpot(val imageId: String, val x: Float, val y: Float)

/** Geste qui peut encore être défait : texte du bandeau (« Traduction supprimée ») et ce qu'il faut faire pour l'annuler. */
class UndoBanner(val message: String, val undo: () -> Unit, val label: String = "Annuler")

/** Ce que le contrôleur garde d'une page traitée pour pouvoir corriger ses blocs : fenêtre traitée, résultat avant et après corrections, empreinte de l'image. */
class WorkInfo(
    val imageId: String, val imageSrc: String, val imageKey: String, val bytes: ByteArray, val ctxH: Int,
    val result: PageResult, val applied: EditApplier.Applied, val series: String?,
    /** Octets de l'image telle que la page la donne (sans le contexte de l'image du dessus) et fenêtre de jonction construite : un retraitement (correction enregistrée) les reprend sans rien retélécharger. */
    val orig: ByteArray? = null, val seam: SeamWindow? = null,
)

/** Navigateur + orchestration de la traduction (collecte des images, file d'attente, overlay). */
class TranslationController(private val ctx: Context, private val graph: AppGraph) {
    private val main = Handler(Looper.getMainLooper())
    private val fonts by lazy { Typefaces(ctx) }
    private var webView: WebView? = null
    /** Change quand la page affichée est remplacée par une neuve (son processus d'affichage a disparu) : l'interface reconstruit alors la vue. */
    var webViewGeneration by mutableIntStateOf(0)
        private set
    /** Mode Ninja actif (navigation privée : voir [Ninja]). */
    var ninja by mutableStateOf(false)
        private set
    /** Profil isolé du navigateur pendant le mode Ninja ; page à rouvrir à la sortie (gardée en mémoire seulement). */
    private var ninjaProfile: String? = null
    private var ninjaBack: String? = null
    /** Le navigateur du mode Ninja est bien dans son profil isolé (sinon on n'efface rien du profil habituel en sortant). */
    private var ninjaIsolated = false
    private var leftoversPurged = false
    /** Nombre de fois où le processus d'affichage de la page a disparu depuis le lancement (tests automatiques). */
    @Volatile var rendererLost = 0
        private set
    private val rendererLosses = ArrayDeque<Long>()
    /** Lu une fois sur le thread principal : la WebView ne doit pas être appelée depuis les threads de traitement. */
    @Volatile private var userAgent: String = "Mozilla/5.0 (Linux; Android 16) AppleWebKit/537.36 Chrome/130 Mobile Safari/537.36"
    private val b64Waiters = ConcurrentHashMap<String, CompletableFuture<String>>()
    /** En-têtes que la WebView a elle-même envoyés pour chaque image (adresse → en-têtes) : le téléchargement séparé de secours les rejoue. */
    private val seenImageHeaders = object : LinkedHashMap<String, Map<String, String>>(256, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Map<String, String>>) = size > 400
    }
    /** Image → (comment ses octets ont été obtenus, durée en ms) : pour le journal de diagnostic. */
    private val fetchInfo = ConcurrentHashMap<String, Triple<String, Long, String>>()
    /** Image → durées en ms de la lecture du texte, de la traduction et de l'affichage (journal de diagnostic : où passe le temps). */
    private val stageInfo = ConcurrentHashMap<String, LongArray>()
    /** Effacement par IA pendant le rendu de chaque page : nombre de textes reconstruits et temps passé (journal). */
    private val aiInfo = ConcurrentHashMap<String, String>()
    /** Relit les images déjà chargées par la page dans la WebView elle-même (mêmes cookies, mêmes protections, aucun second téléchargement). */
    private val devTools = CdpClient({ ms -> openDevToolsSocket(ms) }, { currentUrl.ifEmpty { null } })

    // État observé par l'interface
    var currentUrl by mutableStateOf("")
    /** Vrai quand la page est lue presque jusqu'en bas (bouton « Chapitre suivant »). */
    var nearBottom by mutableStateOf(false)
    /**
     * Chapitre terminé : tout ce qui a été repéré est traduit, toutes les images de la colonne du chapitre sont chargées et le lecteur est en bas de la page depuis un moment.
     * Plus rien ne repart tout seul (commentaires qui se chargent, bannières) ; ce qui apparaît ensuite est proposé par un bouton discret ([lateOffer]).
     */
    var chapterDone by mutableStateOf(false)
        private set
    /** Images apparues après la fin du chapitre et pas traduites (commentaires, bannières) ; [lateDismissed] : nombre déjà écarté d'un geste par l'utilisateur. */
    var lateImages by mutableIntStateOf(0)
        private set
    private var lateDismissed by mutableIntStateOf(0)
    /** Le bouton discret « Traduire » est proposé : le chapitre est terminé et des images attendent sous lui. */
    val lateOffer: Boolean get() = active && chapterDone && lateImages > lateDismissed
    fun dismissLate() { lateDismissed = lateImages }
    private val latchCheck = Runnable { checkLatch() }
    /**
     * Suivi de la traduction par chapitre (bibliothèque : « Traduit à N % »). [countersUrl] : page dont [total] et [done] racontent la traduction, retenue au départ car l'adresse affichée change avant que les
     * compteurs soient remis à zéro ; [baseDone] et [baseTotal] : ce que les compteurs valaient quand le site a changé de page sans la recharger (le chapitre suivant compte à partir de là) ;
     * [trackPending] : images encore vides dans la colonne du chapitre à la dernière mesure (chargement différé), des pages à venir qui comptent dans le total.
     */
    private var countersUrl = ""
    private var baseDone = 0
    private var baseTotal = 0
    private var trackPending = 0
    private var trackedAt = 0L
    private val trackRun = Runnable { trackTranslation() }
    /** Titre de la page affichée (pour les favoris). */
    val pageTitle: String get() = webView?.title ?: ""
    /** Dernier titre de page relevé quand elle a fini de charger : lisible depuis n'importe quel fil (celui de la WebView ne l'est que du fil principal). */
    @Volatile private var lastTitle = ""

    /** La page ouverte (adresse, titre) : retenue avec chaque correction pour les ranger par chapitre dans le centre de corrections. Null hors d'une page web. */
    fun editOrigin(): EditOrigin? = currentUrl.takeIf { it.startsWith("http") }?.let { EditOrigin(it, lastTitle, System.currentTimeMillis()) }
    var loading by mutableStateOf(false)
    var progress by mutableIntStateOf(0)
    var pageError by mutableStateOf<String?>(null)
    /** Dernière erreur HTTP (400 et plus) de la page principale, en attente d'être jugée par [judgeHttpError] ; 0 : aucune. */
    private var httpError = 0
    var canGoBack by mutableStateOf(false)
    var canGoForward by mutableStateOf(false)
    var active by mutableStateOf(false)
    /** Une traduction est en cours (pages traitées < pages à traiter) : les tâches de fond, comme la recherche des illustrations, se font plus discrètes. */
    val translating: Boolean get() = active && done + failed < total
    var fullscreen by mutableStateOf(false)
    /** Barre d'adresse masquée parce qu'on lit en descendant ; elle revient en remontant ou en touchant la page. */
    var barsHidden by mutableStateOf(false)
    /** En plein écran : menu de lecture (quitter, chapitres, original/traduit) affiché après un appui sur la page. */
    var readerBar by mutableStateOf(false)
    /** Part de la page parcourue (0..100). */
    var pageProgress by mutableIntStateOf(0)
    var overlaysVisible by mutableStateOf(true)
    var total by mutableIntStateOf(0)
    var done by mutableIntStateOf(0)
    var failed by mutableIntStateOf(0)
    var noText by mutableIntStateOf(0)
    var lastError by mutableStateOf<String?>(null)

    var editTarget by mutableStateOf<EditTarget?>(null)
    /** Réglages rapides de la lecture ouverts (appui long sur la mascotte, ou sur Original | Traduit du menu plein écran). */
    var quickOpen by mutableStateOf(false)
    /** Le téléphone chauffe (état thermique « modéré » ou pire) : plus aucune page n'est préparée en avance, seule la page lue est traitée. */
    var thermalHot by mutableStateOf(false)
    /** Ouverture demandée par le raccourci de l'icône avant que le navigateur existe : adresse et avancement à reprendre. */
    private var pendingOpen: Pair<String, Int>? = null
    /** Incrémenté à chaque ouverture par le raccourci : l'interface revient sur l'onglet Lecture. */
    var readingTick by mutableIntStateOf(0)
    /** Œuvre de la page ouverte (clé site + titre), null si l'adresse n'en désigne pas. */
    val currentSeriesKey: String? get() = BrowsingLibrary.seriesKey(currentUrl)
    private var thermalWatching = false
    /** Traduction dont on regarde l'original (appui long) : l'interface propose de la corriger pendant quelques secondes. */
    var peekTarget by mutableStateOf<EditTarget?>(null)
    private val clearPeek = Runnable { peekTarget = null }
    /** Zone non traduite dont on touche longuement l'image : l'interface propose d'y ajouter un texte. */
    var peekEmpty by mutableStateOf<EmptySpot?>(null)
    private val clearPeekEmpty = Runnable { peekEmpty = null }
    /** Dernier geste qui peut être défait (suppression d'une traduction, texte ou image ignorés) : l'interface propose « Annuler » pendant [undoWindowMs]. */
    var undoBanner by mutableStateOf<UndoBanner?>(null)
    private val clearUndo = Runnable { undoBanner = null }
    /** Durée de la proposition d'annulation (3 s) ; allongée seulement par les tests automatiques pour laisser le temps de lire l'écran. */
    @Volatile var undoWindowMs = UNDO_MS
    /** Gomme active : un appui simple sur une traduction la supprime (même effet que la corbeille). Se coupe en changeant de page. */
    var eraser by mutableStateOf(false)
    /** Retraitements en attente après une série de suppressions rapprochées (une seule page redessinée pour plusieurs appuis) ; fil principal seulement. */
    private val refreshSoon = HashMap<String, Runnable>()
    /** Numéro du dernier retraitement lancé pour chaque page : un retraitement plus ancien encore en cours ne redessine pas la page (il écraserait le résultat à jour). */
    private val fixRuns = ConcurrentHashMap<String, Long>()
    /** Images dont une partie du texte est posée sur l'image du dessus (calque « ~up ») : si cette partie disparaît, le calque est vidé. */
    private val upSent = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()
    /** Nombre de corrections perdues notées au journal (plafonné) et dernière correction enregistrée à l'éditeur (pour dire à l'écran si elle ne s'affiche pas). */
    private val lostEntries = java.util.concurrent.atomic.AtomicInteger(0)
    @Volatile private var watchedEdit: String? = null
    /** Numéro de l'envoi de calque en cours : une partie de calque arrivée en retard d'un envoi plus ancien est ignorée par la page (voir PageScript.apply). */
    private val overlayGen = java.util.concurrent.atomic.AtomicLong(0)
    /** Mode « textes écartés » : chaque texte lu mais laissé de côté (onomatopée, débris, lecture peu sûre) est entouré, un appui simple le traduit. Se coupe en changeant de page. */
    var discardMode by mutableStateOf(false)
    /** Textes écartés de chaque page (identifiant d'image → liste, coordonnées de la fenêtre traitée) : établis à la lecture complète de la page, sinon relus à la demande. */
    private val discardedById = ConcurrentHashMap<String, List<DiscardedBlock>>()
    /** Pages dont les textes écartés sont en cours de relecture, textes écartés dont la traduction est en cours (« page:rang »). */
    private val scanning: MutableSet<String> = ConcurrentHashMap.newKeySet()
    private val busyDisc: MutableSet<String> = ConcurrentHashMap.newKeySet()
    /** Fenêtre « Retraduire les textes concernés ? » ouverte avant l'enregistrement de termes du glossaire ; null quand il n'y en a pas. */
    var termPreview by mutableStateOf<TermPreview?>(null)
        private set
    /** Tests automatiques : le résultat en cache est repris même en mode test (un test retraite tout par défaut), pour vérifier la mise à jour ciblée à l'affichage. */
    @Volatile var testCache = false
    /** Tests automatiques : textes retraduits à l'affichage (termes ajoutés depuis la traduction de la page) et textes mis à jour à l'enregistrement d'un aperçu. */
    val testRefreshed = java.util.concurrent.atomic.AtomicInteger(0)
    val testPatched = java.util.concurrent.atomic.AtomicInteger(0)
    /** Avancement à reprendre à l'ouverture de la page demandée (0 = aucun). */
    private var resumeTarget = 0
    private var resumeUrl = ""
    /** Chapitre commencé ouvert sans passer par la bibliothèque : proposition « Reprendre à X % ». */
    var resumeOffer by mutableIntStateOf(0)
    /**
     * La page ouverte est un chapitre en VF (site de scans français) et la traduction est en marche : la pastille « Chapitre en VF : pas de traduction » le dit. Un chapitre
     * en VF n'est jamais traduit (voir [vfBlocked] et [checkLanguage]).
     */
    var frenchPage by mutableStateOf(false)
    /** Langue de la page ouverte : vrai en français (VF), faux sinon, nul tant qu'on ne l'a pas regardée. Lu par le menu du lecteur (« Site en VF »). */
    var pageFrench by mutableStateOf<Boolean?>(null)
        private set
    /** Mots français et anglais lus sur les images du chapitre (voir [PageLanguage.imagesFrench]) : le filet quand la langue du site n'a rien dit. */
    private val vfFr = java.util.concurrent.atomic.AtomicInteger(0)
    private val vfEn = java.util.concurrent.atomic.AtomicInteger(0)
    /** Le texte des images s'est révélé français : plus rien de ce chapitre ne se dessine. */
    @Volatile private var vfFromImages = false
    private val candidatesById = ConcurrentHashMap<String, Candidate>()
    /** Change à chaque nouvelle page : un rafraîchissement différé (file pleine) d'une page quittée est abandonné. */
    @Volatile private var pageEpoch = 0
    /** Images laissées telles quelles parce que l'utilisateur ne veut jamais les voir traduites (identifiant de l'image de la page → règle qui la vise) : retraitées si la règle est retirée. */
    private val skipped = ConcurrentHashMap<String, IgnoredImage>()
    private val keysById = ConcurrentHashMap<String, CacheKey>()
    private val cacheHadById = java.util.concurrent.ConcurrentHashMap<String, Boolean>()
    /** Pages récemment traitées, avec de quoi corriger leurs blocs (éditeur) : les plus anciennes sont oubliées. */
    private val workInfos = object : LinkedHashMap<String, WorkInfo>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, WorkInfo>?): Boolean = size > 12
    }
    /** Gestes demandés (corriger, supprimer, ignorer, ajouter un texte…) sur une page qui n'est plus en mémoire : exécutés dès qu'elle a été retraitée. */
    private val afterWork = ConcurrentHashMap<String, java.util.concurrent.CopyOnWriteArrayList<() -> Unit>>()
    fun workInfo(imageId: String): WorkInfo? = synchronized(workInfos) { workInfos[imageId] }

    /**
     * Exécute [action] quand le résultat de la page [id] est en mémoire : tout de suite s'il y est, sinon après l'avoir retraitée (résultat en cache : quelques secondes).
     * Seules les 12 dernières pages traitées restent en mémoire ; sans cela un appui long sur une page plus ancienne ne faisait rien. Faux si la page n'est plus connue ou si la file est pleine.
     */
    private fun withWork(id: String, notify: Boolean = false, action: () -> Unit): Boolean {
        if (workInfo(id) != null) { action(); return true }
        val cand = candidatesById[id] ?: return false
        val list = java.util.concurrent.CopyOnWriteArrayList<() -> Unit>().also { it.add(action) }
        val waiting = afterWork.putIfAbsent(id, list)
        if (waiting != null) { waiting.add(action); return true }         // déjà en cours de retraitement : on attend le même
        val queued = queue.submit(PageJob(cand.id + "#edit" + System.nanoTime(), 0) { cancelled ->
            // même si le traitement échoue, les gestes en attente sont libérés (sinon une demande ultérieure sur cette page resterait bloquée)
            try { process(cand, cancelled) } finally {
                afterWork.remove(id)?.let { todo ->
                    main.post {
                        if (workInfo(id) != null) todo.forEach { it() } else lastError = "Cette page n'a pas pu être rechargée : rouvrez-la puis recommencez."
                    }
                }
            }
        })
        if (!queued) { afterWork.remove(id); return false }
        if (notify) android.widget.Toast.makeText(ctx, "Préparation de la page…", android.widget.Toast.LENGTH_SHORT).show()      // quelques secondes d'attente : on le dit
        return true
    }

    /** [withWork] pour un geste de l'utilisateur : si la page est introuvable, il en est averti au lieu que rien ne se passe. */
    private fun needWork(id: String, action: () -> Unit) {
        if (!withWork(id, notify = true, action = action)) lastError = "Cette page n'est plus en mémoire : rouvrez-la puis recommencez."
    }

    // ---------- blocage des publicités ----------
    /** Ancienne liste de domaines : filet de sécurité pendant que le moteur de filtres se charge. */
    private val legacyBlocker: AdBlocker by lazy {
        AdBlocker(try { ctx.assets.open("adblock/domains.txt").bufferedReader().use { it.readLines() } } catch (e: Throwable) { emptyList() })
    }
    @Volatile private var pageUrl: String? = null
    /** Dernier vrai lien visible touché par l'utilisateur (signalé par le script de garde) : sa destination est autorisée quelques secondes. */
    @Volatile private var trustedHref: String? = null
    @Volatile private var trustedAt = 0L
    private var guardAtDocumentStart = false
    /** Tests automatiques seulement : les noms de domaine en « .test » sont servis par le faux site local (après le filtrage). */
    @Volatile var testSiteProxy = false
    val testServed = ConcurrentLinkedQueue<String>()
    /** Navigation ou pop-up refusé, proposé à l'utilisateur quelques secondes (« Ouvrir quand même »). */
    class NavBlock(val url: String, val reason: String, val popup: Boolean)
    var navBlocked by mutableStateOf<NavBlock?>(null)
    private val clearNavBlocked = Runnable { navBlocked = null }
    @Volatile private var lastPopupPill = 0L

    private fun currentSite(): String? = Sites.hostOf(currentUrl)?.let { Sites.registrable(it) }
    private fun siteOf(url: String?): String? = Sites.hostOf(url)?.let { Sites.registrable(it) }
    private fun blockerOn(page: String?): Boolean {
        val st = graph.settingsStore.settings
        val site = siteOf(page)
        return st.blockAds && (site == null || site !in st.adAllowSiteSet)
    }
    private fun sameLink(a: String, b: String) = a.substringBefore('#').removeSuffix("/") == b.substringBefore('#').removeSuffix("/")

    /** Le bloqueur est-il actif sur la page affichée ? (réglage général et exception par site) */
    fun adsActiveHere(): Boolean = blockerOn(currentUrl)
    /** Nombre d'éléments bloqués depuis l'ouverture de la page. */
    fun adCountOnPage(): Int = graph.adFilters.log.pageCount.get()
    /** Active ou désactive le bloqueur pour le site affiché (puis recharge la page). */
    fun toggleAdsHere() {
        val site = currentSite() ?: return
        graph.settingsStore.update { st ->
            val set = st.adAllowSiteSet.toMutableSet()
            if (!set.add(site)) set.remove(site)
            st.copy(adAllowSites = set.joinToString(","))
        }
        reload()
    }

    private fun showNavBlocked(nb: NavBlock) {
        navBlocked = nb
        main.removeCallbacks(clearNavBlocked); main.postDelayed(clearNavBlocked, if (nb.popup) 3000 else 7000)
    }
    fun dismissNavBlocked() { navBlocked = null; main.removeCallbacks(clearNavBlocked) }
    /** « Ouvrir quand même » : autorise ce site comme destination puis ouvre l'adresse refusée. */
    fun openBlockedNav() {
        val nb = navBlocked ?: return
        dismissNavBlocked()
        if (nb.popup || nb.url.isEmpty()) return
        val site = siteOf(nb.url) ?: return
        graph.settingsStore.update { it.copy(adAllowTargets = (it.adAllowTargetSet + site).joinToString(",")) }
        webView?.loadUrl(nb.url)
    }

    private fun legacyVerdict(url: String, type: Int, page: String?): AdVerdict =
        if (type != ResType.IMAGE && legacyBlocker.isBlocked(Sites.hostOf(url), Sites.hostOf(page))) AdVerdict(true, "liste de secours") else AdVerdict.ALLOW

    private fun testProxy(request: WebResourceRequest): WebResourceResponse? {
        if (!testSiteProxy) return null
        val host = request.url.host ?: return null
        if (!host.endsWith(".test")) return null
        return try {
            val path = request.url.encodedPath ?: "/"
            val conn = URL("http://10.0.2.2:8000/__sites/$host$path").openConnection() as HttpURLConnection
            conn.connectTimeout = 5000; conn.readTimeout = 10000
            val code = conn.responseCode
            testServed.add(request.url.toString())
            val mime = conn.contentType?.substringBefore(';')?.trim()?.ifEmpty { null } ?: "text/plain"
            WebResourceResponse(mime, null, code, if (code == 200) "OK" else "Not Found", mapOf("Access-Control-Allow-Origin" to "*"), if (code in 200..299) conn.inputStream else conn.errorStream)
        } catch (t: Throwable) { null }
    }
    /** Texte normalisé → images (par contenu) où il est apparu : un texte qui revient sur au moins 4 images différentes est un filigrane. */
    private val seenTexts = ConcurrentHashMap<String, MutableSet<String>>()

    private fun repeatedAcrossPages(text: String, imageId: String): Boolean {
        val key = text.lowercase().filter { it.isLetterOrDigit() }
        if (key.length < 8) return false
        val set = seenTexts.getOrPut(key) { java.util.Collections.newSetFromMap(ConcurrentHashMap()) }
        set.add(imageId)
        return set.size >= 4
    }

    // Tests automatiques (builds debug) : journal détaillé de chaque image traitée
    @Volatile var testing = false
    /** Tests automatiques : coupe la lecture des images par la WebView pour essayer le téléchargement séparé seul. */
    @Volatile var testNoDevTools = false
    val testLog = ConcurrentLinkedQueue<JSONObject>()
    fun isReady(): Boolean = webView != null

    private val backlog = ArrayList<Candidate>()
    private val submitted = HashSet<String>()

    // suivi des traitements en cours (détection d'un blocage), position de lecture actuelle, exclusion mutuelle de la lecture du texte
    private val runStart = ConcurrentHashMap<String, Long>()
    private val runStage = ConcurrentHashMap<String, String>()

    /** Mesure de fluidité : nombre de pages en lecture du texte, en traduction (attente du modèle comprise), en dessin. */
    fun stageCounts(): IntArray {
        val r = IntArray(3)
        for (st in runStage.values) when (st) { "lecture du texte" -> r[0]++; "traduction" -> r[1]++; "affichage" -> r[2]++ }
        return r
    }
    private val stallReported = ConcurrentHashMap<String, Long>()
    private val batchInfo = ConcurrentHashMap<String, Pair<Int, Long>>()
    /** Détail des appels au modèle du groupe de chaque page (mesure pour le journal). */
    private val batchDetail = ConcurrentHashMap<String, String>()
    /** Notes de diagnostic et durées de lecture propres à chaque page (deux pages sont traitées en même temps : une variable commune mélangerait leurs notes). */
    private val pageNotes = ConcurrentHashMap<String, StringBuilder>()
    private val pageTiming = ConcurrentHashMap<String, String>()
    private val ocrLock = Any()
    /** Candidats confiés à la file (en attente ou en cours) : leur priorité de lecture sert au moteur de traduction, qui attend une page plus proche du lecteur encore en route. */
    private val jobCand = ConcurrentHashMap<String, Candidate>()
    /** Passages dans l'ordre de lecture : la lecture du texte et l'affichage se font une page à la fois, la plus proche du lecteur d'abord (un simple verrou laissait passer n'importe laquelle). */
    private val ocrTurns = OrderedTurn(holdMaxMs = 2000L).also { it.holdBack = { p, ignore -> earlierPageBeforeReading(p, ignore) } }
    private val renderTurns = OrderedTurn(holdMaxMs = 1000L).also { it.holdBack = { p, ignore -> earlierPageBeforeDisplay(p, ignore) } }
    /** Pages dont la traduction est arrivée du moteur (ou qui n'en avaient pas besoin) et qui n'ont pas encore passé la porte d'affichage : elles finissent leur travail, la porte les attend un instant. */
    private val finishing = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()
    /** Pages dont le traitement est terminé (réussi, sans texte ou en échec) : les autres, si le travail est interrompu, sont à redemander à la page. */
    private val finishedIds = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()
    private val failEntries = java.util.concurrent.atomic.AtomicInteger(0)
    private var idleTicks = 0
    /** L'affichage d'une page (effacement, dessin) est lourd en mémoire et en calcul : une seule à la fois. */
    private val renderLock = Any()
    @Volatile private var viewportY = 0.0
    @Volatile private var viewportH = 800.0
    /** Images récemment téléchargées (par adresse) : l'image du dessus sert de contexte à la suivante sans être redemandée. */
    private val recentBytes = object : LinkedHashMap<String, ByteArray>(8, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, ByteArray>?): Boolean = size > 4
    }
    /** Tests automatiques : ignore les jonctions d'images (comme avant), pour comparer avec et sans. */
    @Volatile var testNoSeam = false
    /** Tests automatiques : la traduction ML Kit passe aussi par le regroupeur, pour exercer la file parallèle sur l'émulateur. */
    @Volatile var testBatch = false

    private val queue = PageQueue(maxPending = 4, listener = object : QueueListener {
        override fun onStarted(id: String) {
            runStart[id] = SystemClock.uptimeMillis(); runStage[id] = "téléchargement"
            if (testing) android.util.Log.i("MT", "ordre : $id démarre")
        }
        // une page en attente a cédé sa place à une page plus proche du lecteur : elle retourne dans la liste d'attente, rien n'est perdu
        override fun onDisplaced(id: String) {
            val c = jobCand.remove(id) ?: return
            synchronized(backlog) { if (backlog.none { it.id == id }) backlog.add(c) }
        }
        override fun onFinished(id: String, outcome: PageOutcome) {
            runStart.remove(id); runStage.remove(id); jobCand.remove(id); finishing.remove(id)
            finishedIds.add(id)
            // un échec n'apparaissait nulle part dans le journal : on le note (étape et message), avec l'état de la mémoire, pour comprendre un arrêt
            if (outcome is PageOutcome.Failed && failEntries.incrementAndGet() <= 60) {
                graph.journal.add(JSONObject().put("t", System.currentTimeMillis()).put("type", "fail").put("img", id).put("stage", outcome.stage).put("message", outcome.message.take(300)).put("sys", diag()))
            }
            // un retraitement demandé après coup (correction, suppression, règle « ignorer ») n'est pas une image de plus à traduire : il ne compte pas dans l'avancement
            val extra = id.contains('#')
            main.post {
                when (outcome) {
                    is PageOutcome.Done -> if (!extra) done++
                    is PageOutcome.NoText -> if (!extra) { done++; noText++ }
                    is PageOutcome.Failed -> {
                        failed++; lastError = "${outcome.stage} : ${outcome.message}"
                        if (outcome.message.contains("Modèle de traduction")) {
                            // Inutile d'enchaîner des dizaines d'erreurs identiques : on arrête et on l'indique.
                            stopWork(); total = done + failed
                        }
                    }
                }
                maybeLatch()      // la dernière page du chapitre vient peut-être de finir
                trackTranslation()
            }
            pump()
        }
        override fun onCancelled(id: String) { runStart.remove(id); runStage.remove(id); jobCand.remove(id); finishing.remove(id); main.post { pump() } }
    }, workers = 4, onThreadStart = { WorkPriority.worker() })

    // ---------- plein écran et lecture ----------

    private val hideReaderBar = Runnable { readerBar = false }

    fun enterFullscreen() { fullscreen = true; readerBar = false; bugUi("plein-ecran", JSONObject().put("actif", true)) }
    fun exitFullscreen() { fullscreen = false; readerBar = false; setBarsQuiet(false, "sortie du plein écran"); main.removeCallbacks(hideReaderBar); bugUi("plein-ecran", JSONObject().put("actif", false)) }

    /** Menu de lecture du plein écran : il se referme seul après quelques secondes sans toucher. */
    fun showReaderBar(show: Boolean) {
        readerBar = show
        main.removeCallbacks(hideReaderBar)
        if (show) main.postDelayed(hideReaderBar, 5000)
    }

    /** Un doigt est posé sur le menu de lecture (appui long sur Original | Traduit) : il reste ouvert tant que l'appui dure, puis reprend ses 5 secondes de repos. */
    fun holdReaderBar(held: Boolean) {
        if (!readerBar) return
        main.removeCallbacks(hideReaderBar)
        if (!held) main.postDelayed(hideReaderBar, 5000)
    }

    private var lastBarChange = 0L
    private fun changeBars(hide: Boolean, why: String) {
        if (barsHidden != hide) { barsHidden = hide; lastBarChange = android.os.SystemClock.uptimeMillis(); bugBars(hide, why) }
    }
    /** Barres montrées ou rangées sans compter comme un geste (nouvelle page, sortie du plein écran) : le délai contre le clignotement ne repart pas. */
    private fun setBarsQuiet(hide: Boolean, why: String) { if (barsHidden != hide) { barsHidden = hide; bugBars(hide, why) } }

    /** Deux appuis rapides sur la page : entre dans le plein écran ou en sort (sauf pendant la gomme ou les textes écartés, où chaque appui a son rôle). */
    private fun onPageDoubleTap() {
        if (currentUrl.isEmpty() || eraser || discardMode) return
        if (fullscreen) exitFullscreen() else enterFullscreen()
    }

    // ---------- mode Ninja ----------

    /** Cookies du navigateur en cours : ceux du profil isolé en mode Ninja (null si indisponibles : aucun cookie n'est alors lu), sinon les habituels. */
    private fun cookieJar(): CookieManager? =
        ninjaProfile?.let { name -> try { ProfileStore.getInstance().getProfile(name)?.cookieManager } catch (_: Throwable) { null } } ?: if (ninjaProfile == null) CookieManager.getInstance() else null

    private fun dropWebView() {
        val wv = webView ?: return
        webView = null
        try { wv.stopLoading() } catch (_: Throwable) {}
        try { (wv.parent as? ViewGroup)?.removeView(wv) } catch (_: Throwable) {}
        try { wv.destroy() } catch (_: Throwable) {}
    }

    /**
     * Entre dans le mode Ninja : le chapitre en cours est noté tel qu'il est, puis le navigateur est remplacé par un navigateur neuf, isolé. À partir de là, plus rien n'est écrit
     * (voir [Ninja]) ; le cache des traductions vit en mémoire seulement.
     */
    fun enterNinja() {
        if (ninja) return
        if (!Ninja.supported()) {
            android.widget.Toast.makeText(ctx, "Le mode Ninja demande un navigateur du téléphone plus récent (mettez à jour Android System WebView ou Chrome).", android.widget.Toast.LENGTH_LONG).show()
            return
        }
        val back = currentUrl.takeIf { it.startsWith("http") }
        resetSession()
        graph.library.flush()
        exitFullscreen()
        dropWebView()
        graph.cache.beginIsolation(); graph.renderCache.beginIsolation()
        graph.edits.beginPrivate(); graph.glossary.beginPrivate(); graph.ignored.beginPrivate(); graph.settingsStore.beginPrivate()
        graph.adFilters.log.silent = true
        ninjaBack = back
        ninjaIsolated = false
        ninjaProfile = Ninja.newProfileName()
        Ninja.on = true; ninja = true
        currentUrl = ""; pageError = null; canGoBack = false; canGoForward = false; loading = false; pageProgress = 0
        webViewGeneration++
        android.widget.Toast.makeText(ctx, "Mode Ninja : rien n'est enregistré. Tout est effacé à la sortie.", android.widget.Toast.LENGTH_LONG).show()
    }

    /** Quitte le mode Ninja : cookies, cache, stockage des sites et historique du navigateur isolé sont effacés, le profil détruit ; la page quittée est rouverte. */
    fun exitNinja() {
        if (!ninja) return
        resetSession()
        val name = ninjaProfile
        if (ninjaIsolated) {
            try { webView?.clearCache(true); webView?.clearHistory(); webView?.clearFormData() } catch (_: Throwable) {}
            try {
                name?.let { ProfileStore.getInstance().getProfile(it) }?.let { p ->
                    p.cookieManager.removeAllCookies(null); p.cookieManager.flush(); p.webStorage.deleteAllData()
                }
            } catch (_: Throwable) {}
        }
        ninjaIsolated = false
        dropWebView()
        // refusé tant que le navigateur n'a pas relâché le profil : il est alors supprimé au prochain lancement (Ninja.purgeLeftovers)
        try { name?.let { ProfileStore.getInstance().deleteProfile(it) } } catch (_: Throwable) {}
        ninjaProfile = null
        Ninja.on = false; ninja = false
        graph.cache.endIsolation(); graph.renderCache.endIsolation()
        graph.edits.endPrivate(); graph.glossary.endPrivate(); graph.ignored.endPrivate(); graph.settingsStore.endPrivate(); graph.seriesMemory.endPrivate()
        graph.gemma.core.series = null
        graph.adFilters.log.silent = false
        exitFullscreen()
        currentUrl = ""; pageError = null; canGoBack = false; canGoForward = false; loading = false; pageProgress = 0
        val back = ninjaBack; ninjaBack = null
        pendingOpen = back?.let { it to 0 }
        webViewGeneration++
    }

    /** Appui simple sur la page : en plein écran il ouvre ou ferme le menu de lecture, sinon il montre ou masque la barre d'adresse. */
    private fun onPageTap() {
        if (fullscreen) showReaderBar(!readerBar) else if (graph.settingsStore.settings.hideBarsWhileReading) changeBars(!barsHidden, "appui sur la page")
        else bugUi("appui-sans-effet", JSONObject().put("pourquoi", "masquage des barres coupé dans les réglages"))
    }

    /**
     * Défilement vers le bas : la barre d'adresse se masque ; vers le haut : elle revient. Le changement de hauteur de la page qu'elle provoque peut lui-même
     * produire un défilement : on ignore le sens pendant une demi-seconde après chaque changement, pour ne pas la faire clignoter.
     */
    private fun onScrollDirection(down: Boolean) {
        if (fullscreen) { if (down && readerBar) showReaderBar(false); return }
        if (!graph.settingsStore.settings.hideBarsWhileReading) return
        if (android.os.SystemClock.uptimeMillis() - lastBarChange < 500) return
        changeBars(down, if (down) "défilement vers le bas" else "défilement vers le haut")
    }

    private fun onProgressReported(percent: Int) {
        pageProgress = percent
        if (currentUrl.startsWith("http")) graph.library.progress(currentUrl, percent)
    }

    // ---------- navigateur ----------

    private fun fillParent() = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)

    @SuppressLint("SetJavaScriptEnabled")
    fun obtainWebView(c: Context): WebView {
        webView?.let { (it.parent as? ViewGroup)?.removeView(it); it.layoutParams = fillParent(); return it }
        // sert uniquement à relire les images que la page a chargées (prise locale réservée à cette application) ; voir CdpClient
        WebView.setWebContentsDebuggingEnabled(true)
        val wv = WebView(c)
        // Hauteur « remplir le parent » déclarée à la vue web, et non celle par défaut d'une vue ajoutée sans paramètres (« s'adapter au contenu ») : avec celle-ci,
        // la vue web calcule la page sur une hauteur de fenêtre NULLE (réglage interne « force zero layout height ») et toutes les tailles en hauteur d'écran
        // (vh, dvh, svh) des sites valaient 0. Les fenêtres de recherche et les listes de chapitres, limitées à « 80 % de la hauteur de l'écran », s'ouvraient
        // écrasées à 2 pixels (leur bordure) : on ne voyait que leur voile flou ou un fin trait.
        wv.layoutParams = fillParent()
        // un profil Ninja laissé par une session interrompue est supprimé une fois par lancement
        if (!leftoversPurged && ninjaProfile == null) { leftoversPurged = true; Ninja.purgeLeftovers() }
        // mode Ninja : navigateur isolé (cookies, cache, stockage des sites, historique à part) ; à faire avant tout autre appel à la vue. Impossible : le mode est quitté, on ne navigue jamais dans le profil habituel
        ninjaProfile?.let { name ->
            try { WebViewCompat.setProfile(wv, name); ninjaIsolated = true } catch (_: Throwable) {
                main.post {
                    android.widget.Toast.makeText(ctx, "Le mode Ninja n'a pas pu isoler le navigateur : il est quitté.", android.widget.Toast.LENGTH_LONG).show()
                    exitNinja()
                }
            }
        }
        userAgent = wv.settings.userAgentString
        wv.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            setSupportMultipleWindows(true)            // sinon window.open et target=_blank remplaceraient la page ; onCreateWindow refuse chaque fenêtre
            javaScriptCanOpenWindowsAutomatically = false
            useWideViewPort = true
            loadWithOverviewMode = true
            setSupportZoom(true)
            builtInZoomControls = true
            displayZoomControls = false
            mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
        }
        if (ninjaProfile != null) {
            // rien ne part vers Google : ni vérification des adresses (navigation sécurisée), ni position
            wv.settings.setGeolocationEnabled(false)
            try { if (WebViewFeature.isFeatureSupported(WebViewFeature.SAFE_BROWSING_ENABLE)) WebSettingsCompat.setSafeBrowsingEnabled(wv.settings, false) } catch (_: Throwable) {}
        }
        cookieJar()?.setAcceptThirdPartyCookies(wv, ninjaProfile == null)
        // double appui rapide : plein écran. Détecté sur les gestes du doigt eux-mêmes et non dans la page : certains sites (liseuses à superpositions, images dans des liens) l'auraient masqué
        val slop = android.view.ViewConfiguration.get(c).scaledTouchSlop
        var downX = 0f; var downY = 0f
        val doubleTaps = android.view.GestureDetector(c, object : android.view.GestureDetector.SimpleOnGestureListener() {
            override fun onDoubleTapEvent(e: android.view.MotionEvent): Boolean {
                when (e.actionMasked) {
                    android.view.MotionEvent.ACTION_DOWN -> { downX = e.x; downY = e.y }
                    android.view.MotionEvent.ACTION_UP -> if (Math.abs(e.x - downX) <= slop && Math.abs(e.y - downY) <= slop) main.post { onPageDoubleTap() }
                }
                return false
            }
        })
        wv.setOnTouchListener { _, ev -> try { doubleTaps.onTouchEvent(ev) } catch (_: Throwable) {}; false }
        wv.addJavascriptInterface(Bridge(), "AndroidMT")
        watchViewForBugs(wv)
        // script de garde (pop-ups, superpositions, masquage) : exécuté avant les scripts du site si la WebView le permet, sinon injecté au début de chaque page
        guardAtDocumentStart = try {
            WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT).also { ok -> if (ok) WebViewCompat.addDocumentStartJavaScript(wv, AdGuardScript.JS, setOf("*")) }
        } catch (_: Throwable) { false }
        wv.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                val st = graph.settingsStore.settings
                val target = request.url.toString()
                val page = pageUrl
                val trusted = trustedHref?.let { SystemClock.uptimeMillis() - trustedAt < 4000 && sameLink(it, target) } == true
                val d = NavigationPolicy.decide(target, page, request.isForMainFrame, request.isRedirect, trusted, st.adAllowTargetSet, blockerOn(page), graph.adFilters.engine)
                if (bugOn && bugAllow("lien", 40)) graph.bugs.add("lien", JSONObject().put("vers", target.take(300)).put("depuis", (page ?: "").take(200)).put("principal", request.isForMainFrame)
                    .put("redirection", request.isRedirect).put("geste", request.hasGesture()).put("lienDuSite", trusted).put("decision", if (d is NavDecision.Block) "bloqué (${d.reason})" else "suivi"))
                if (d is NavDecision.Block) {
                    graph.adFilters.log.add(if (d.rule != null) "redirection (liste)" else "redirection", target, d.rule, siteOf(page))
                    if (target.startsWith("http")) main.post { showNavBlocked(NavBlock(target, d.reason, false)) }
                    return true
                }
                return false
            }

            override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse? {
                if (request.isForMainFrame) {
                    // la page demandée devient la page courante dès maintenant : ses premières sous-requêtes peuvent partir avant onPageStarted
                    if (request.url.scheme?.startsWith("http") == true) pageUrl = request.url.toString()
                    return testProxy(request)
                }
                request.requestHeaders.let { h ->
                    val accept = (h["Accept"] ?: "").lowercase()
                    if (h["Sec-Fetch-Dest"] == "image" || accept.startsWith("image/") || accept.contains("image/avif") || accept.contains("image/webp")) rememberImageHeaders(request.url.toString(), h)
                }
                val h = request.requestHeaders
                // page inconnue (aucune page encore chargée) : le Referer de la requête désigne la page qui l'a émise
                val page = pageUrl ?: h["Referer"]?.takeIf { it.startsWith("http") }
                if (!blockerOn(page)) return testProxy(request)
                val url = request.url.toString()
                val type = RequestTypes.infer(false, h["Accept"], url, request.method, h["X-Requested-With"], h["Sec-Fetch-Dest"])
                graph.adFilters.awaitEngine(10_000)
                val eng = graph.adFilters.engine
                val v = if (eng != null) eng.check(url, page, type) else legacyVerdict(url, type, page)
                if (!v.blocked) return testProxy(request)
                graph.adFilters.log.add(when (type) { ResType.IMAGE -> "image"; ResType.SUBDOCUMENT -> "cadre"; ResType.SCRIPT -> "script"; else -> "requête" }, url, v.rule, siteOf(page))
                if (bugOn && bugAllow("bloque", 60)) graph.bugs.add("bloque", JSONObject().put("genre", resTypeName(type)).put("requete", url.take(300)).put("regle", v.rule ?: "").put("page", (page ?: "").take(200)))
                return AdFilters.blockedResponse(type, h["Origin"])
            }

            override fun onPageStarted(view: WebView, url: String, favicon: Bitmap?) {
                currentUrl = if (url.startsWith("http")) url else ""
                lastTitle = ""
                pageEpoch++
                pageUrl = if (url.startsWith("http")) url else null
                graph.adFilters.log.newPage()
                frenchPage = false; pageFrench = null; pageStartedAt = System.currentTimeMillis()
                // les modèles se chargent pendant que la page arrive (pas sur un site VF : on n'y traduira pas)
                if (translateOn && url.startsWith("http") && (testing || BrowsingLibrary.looksLikeChapter(url)) && !(siteVf(url) == true && targetsFrench())) warmUp()
                try { view.settings.setSupportMultipleWindows(blockerOn(url)) } catch (_: Throwable) {}   // bloqueur éteint : comportement normal du navigateur
                if (!guardAtDocumentStart) view.evaluateJavascript(AdGuardScript.JS, null)
                graph.gemma.seriesTitle = if (url.startsWith("http")) app.manhwa.core.SeriesHint.fromUrl(url) else null
                graph.gemma.seriesPremise = try { BrowsingLibrary.seriesKey(url)?.let { k -> graph.covers.synopsisFrench(k) ?: graph.covers.synopsisOf(k) } } catch (_: Throwable) { null }
                // mémoire de l'œuvre (personnages, narrateur, lettres mal lues, genre) : elle suit le chapitre, d'une page à l'autre et d'un chapitre au suivant
                graph.gemma.core.series = try { if (url.startsWith("http")) BrowsingLibrary.seriesKey(url)?.let { graph.seriesMemory.get(it) } else null } catch (_: Throwable) { null }
                graph.gemma.core.chapterKey = if (url.startsWith("http")) url.substringBefore('#') else ""
                loading = true
                nearBottom = false
                setBarsQuiet(false, "nouvelle page"); pageProgress = 0; showReaderBar(false); resumeOffer = 0; peekTarget = null; undoBanner = null
                pageError = null; httpError = 0; pageFieldAt = 0L
                if (bugOn) graph.bugs.add("page-debut", bugState(false).put("url", url.take(400)))
                if (testing) android.util.Log.i("MT", "page : début $url (translateOn=$translateOn active=$active total=$total)")
                resetSession()
                view.evaluateJavascript(pageScript(), null)
            }

            override fun onPageFinished(view: WebView, reported: String) {
                // Quand une page est demandée pendant que l'accueil vide (goHome) se charge encore, WebView annonce parfois la fin de CETTE page sous l'adresse « about:blank » :
                // la traduction ne démarrait alors jamais (aucune image repérée, pas de reprise de lecture, pas d'historique). On prend dans ce cas l'adresse réellement affichée.
                val url = realPageUrl(view, reported)
                if (testing) android.util.Log.i("MT", "page : fin $reported (affichée : ${if (url != reported) url else "idem"}) (translateOn=$translateOn active=$active total=$total)")
                loading = false
                lastTitle = view.title ?: ""
                if (bugOn) {
                    graph.bugs.add("page-fin", JSONObject().put("url", url.take(400)).put("annoncee", reported.take(200)).put("titre", lastTitle.take(120))
                        .put("duree", System.currentTimeMillis() - pageStartedAt).put("bloquesSurLaPage", adCountOnPage()))
                    val epoch = pageEpoch
                    main.postDelayed({ if (epoch == pageEpoch) bugSnapshot("fin de chargement") }, 1500L)
                }
                if (url.startsWith("http")) graph.library.visit(url, view.title ?: "")
                view.evaluateJavascript(pageScript(), null)
                if (url.startsWith("http")) {
                    if (resumeTarget > 0 && BrowsingLibrary.normalize(url) == resumeUrl) {
                        view.evaluateJavascript("window.__mt&&window.__mt.resumeTo($resumeTarget)", null); resumeTarget = 0; resumeOffer = 0
                    } else {
                        val p = if (ninja) null else graph.library.library.progressOf(url)      // mode Ninja : l'historique habituel n'est pas consulté
                        resumeOffer = if (p != null && !p.done && p.percent in 5..93) p.percent else 0
                    }
                }
                // traduction pendant la lecture (bouton Original | Traduit) : seulement les pages de chapitre, pas les accueils ni les listes d'œuvres, et pas les pages en français ;
                // la langue de toute page est regardée (et notée dans la bibliothèque : ses chapitres s'y rangent comme « VF »)
                if (url.startsWith("http")) checkLanguage(view, url, translateOn && (testing || BrowsingLibrary.looksLikeChapter(url)))
                if (url.startsWith("http")) discoverWorkPage(view, url, 600L)
                if (httpError != 0) judgeHttpError(view, 0)
            }

            override fun doUpdateVisitedHistory(view: WebView, url: String, isReload: Boolean) {
                canGoBack = view.canGoBack(); canGoForward = view.canGoForward()
                if (bugOn) graph.bugs.add("navigation", JSONObject().put("url", url.take(400)).put("rechargement", isReload).put("chargement", loading).put("avant", currentUrl.take(200)))
                if (url.startsWith("http")) {
                    val before = currentUrl
                    currentUrl = url
                    if (!isReload && !loading && before.startsWith("http") && pagePath(before) != pagePath(url)) internalNavigation()
                }
            }

            override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) {
                if (request.isForMainFrame) pageError = "Chargement impossible : ${error.description} (code ${error.errorCode})"
                if (bugOn && bugAllow("erreur-reseau", 40, request.url.toString().take(200))) graph.bugs.add("erreur-reseau", JSONObject().put("requete", request.url.toString().take(300))
                    .put("principal", request.isForMainFrame).put("methode", request.method).put("code", error.errorCode).put("description", "${error.description}".take(200)).put("page", (pageUrl ?: "").take(200)))
            }

            override fun onReceivedHttpError(view: WebView, request: WebResourceRequest, errorResponse: WebResourceResponse) {
                // pas de bannière tout de suite : un site derrière un contrôle anti-robot répond 403/503 avec une vraie page, une application répond 503 puis se remplit (voir judgeHttpError)
                if (request.isForMainFrame && errorResponse.statusCode >= 400) httpError = errorResponse.statusCode
                if (bugOn && bugAllow("erreur-http", 40, request.url.toString().take(200))) graph.bugs.add("erreur-http", JSONObject().put("requete", request.url.toString().take(300))
                    .put("principal", request.isForMainFrame).put("code", errorResponse.statusCode).put("motif", errorResponse.reasonPhrase ?: "").put("type", errorResponse.mimeType ?: "")
                    .put("serveur", errorResponse.responseHeaders?.entries?.firstOrNull { it.key.equals("server", true) }?.value ?: "").put("page", (pageUrl ?: "").take(200)))
            }

            /** Le processus qui dessine la page a disparu : sans réponse de notre part, Android arrête toute l'application. */
            override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean {
                if (bugOn) graph.bugs.add("rendu-perdu", JSONObject().put("plantage", detail.didCrash()).put("priorite", detail.rendererPriorityAtExit()).put("url", currentUrl.take(300)).put("memoire", diag()))
                rendererGone(view, detail.didCrash())
                return true
            }
        }
        wv.webChromeClient = object : WebChromeClient() {
            override fun onProgressChanged(view: WebView, newProgress: Int) { progress = newProgress }

            /** Icône du site reçue avec la page : gardée pour la tuile de l'accueil. */
            override fun onReceivedIcon(view: WebView, icon: Bitmap?) {
                if (ninja) return
                try { HomeView.siteKey(view.url ?: return)?.let { graph.favicons.save(it, icon) } } catch (_: Throwable) {}
            }

            /** Une page n'ouvre jamais de fenêtre : on refuse (les liens en nouvel onglet du site lui-même sont suivis dans la page par le script de garde). */
            override fun onCreateWindow(view: WebView, isDialog: Boolean, isUserGesture: Boolean, resultMsg: Message): Boolean {
                graph.adFilters.log.add("pop-up", "(fenêtre demandée${if (isUserGesture) " après un geste" else ""})", null, siteOf(pageUrl))
                main.post { notePopupBlocked("") }
                return false
            }
            override fun onJsBeforeUnload(view: WebView, url: String, message: String, result: android.webkit.JsResult): Boolean { result.confirm(); return true }

            /** Messages de la console des pages (erreurs de script d'un site qui se bloque, avertissements…) : au journal de bug, avec ce que le bloqueur a retiré. */
            override fun onConsoleMessage(m: android.webkit.ConsoleMessage): Boolean {
                try { noteConsole(m) } catch (_: Throwable) {}
                return super.onConsoleMessage(m)
            }
        }
        webView = wv
        bugWebView()
        val pending = pendingOpen
        if (pending != null) { pendingOpen = null; load(pending.first, pending.second) } else goHome()
        watchThermal()
        return wv
    }

    @Volatile private var pageStartedAt = 0L

    /**
     * Message de la console de la page ouverte (erreur, avertissement, information) : au journal de bug, soixante différents par page au plus (les répétitions et ce qui
     * dépasse sont comptés, voir [bugAllow]) ; une erreur emporte les dernières adresses retirées par le bloqueur sur la page.
     */
    private fun noteConsole(m: android.webkit.ConsoleMessage) {
        if (!bugOn) return
        val message = m.message() ?: ""
        if (!bugAllow("console", 60, message.take(160))) return
        val o = JSONObject().put("niveau", m.messageLevel().name).put("message", message.take(500)).put("source", (m.sourceId() ?: "").take(200)).put("ligne", m.lineNumber())
            .put("url", currentUrl.take(300))
        if (m.messageLevel() == android.webkit.ConsoleMessage.MessageLevel.ERROR)
            o.put("derniersBloques", JSONArray(graph.adFilters.log.recent().filter { it.time >= pageStartedAt }.take(5).map { it.kind + " " + it.url.take(140) }))
        graph.bugs.add("console", o)
    }

    /** Protection contre la chauffe (Android 10 et plus) : on suit l'état thermique du téléphone et on suspend la préparation en avance quand il chauffe. */
    private fun watchThermal() {
        if (thermalWatching || android.os.Build.VERSION.SDK_INT < 29) return
        thermalWatching = true
        try {
            val pm = ctx.getSystemService(Context.POWER_SERVICE) as android.os.PowerManager
            fun apply(status: Int) { val hot = status >= android.os.PowerManager.THERMAL_STATUS_MODERATE; if (hot != thermalHot) { thermalHot = hot; pump() } }
            apply(pm.currentThermalStatus)
            pm.addThermalStatusListener(ctx.mainExecutor) { status -> apply(status) }
        } catch (_: Throwable) { thermalWatching = false }
    }

    /**
     * Le processus qui dessine la page a disparu (plantage, ou arrêt par Android faute de mémoire : le modèle de traduction en occupe beaucoup). Sans réponse prévue, Android arrête alors toute
     * l'application, et c'est ce qui arrivait. On remplace la page perdue par une neuve et on rouvre la même adresse, là où la lecture en était. Si cela se répète en boucle (une page qui le fait
     * planter à chaque ouverture), on revient à l'accueil plutôt que de recharger sans fin.
     */
    private fun rendererGone(dead: WebView, crashed: Boolean) {
        rendererLost++
        android.util.Log.i("MT", "page : processus d'affichage perdu (plantage=$crashed, pertes=$rendererLost)")
        try { graph.journal.add(JSONObject().put("t", System.currentTimeMillis()).put("type", "renderer").put("crashed", crashed).put("url", currentUrl).put("sys", diag())) } catch (_: Throwable) {}
        try { (dead.parent as? ViewGroup)?.removeView(dead) } catch (_: Throwable) {}
        try { dead.destroy() } catch (_: Throwable) {}
        if (dead !== webView) return          // cette page avait déjà été remplacée
        webView = null
        val now = SystemClock.uptimeMillis()
        rendererLosses.addLast(now)
        while (rendererLosses.isNotEmpty() && now - rendererLosses.first() > 120_000L) rendererLosses.removeFirst()
        val again = rendererLosses.size <= 3
        val url = currentUrl
        stopWork(); active = false; loading = false
        pendingOpen = if (again && url.startsWith("http")) url to pageProgress.coerceIn(0, 100) else null
        webViewGeneration++
        android.widget.Toast.makeText(ctx, if (again) "La page a dû être rechargée (incident du navigateur du téléphone)." else "Cette page fait planter le navigateur du téléphone : retour à l'accueil.", android.widget.Toast.LENGTH_LONG).show()
    }

    /** Raccourci « Reprendre la lecture » de l'icône : ouvre le chapitre et se replace là où la lecture s'était arrêtée. */
    fun openFromShortcut(url: String, percent: Int) {
        readingTick++
        if (webView != null) load(url, percent) else pendingOpen = url to percent
    }

    fun load(url: String, resumeAt: Int = 0) {
        if (url.isNotEmpty()) {
            pageError = null; resumeTarget = resumeAt; resumeUrl = BrowsingLibrary.normalize(url) ?: url; webView?.loadUrl(url)
            if (url.startsWith("http")) currentUrl = url      // l'accueil se retire tout de suite ; la page annonce ensuite son adresse définitive
        }
    }

    /** Se replace dans le chapitre là où la lecture s'était arrêtée. */
    fun resumeNow() {
        val p = resumeOffer; resumeOffer = 0
        if (p > 0) webView?.evaluateJavascript("window.__mt&&window.__mt.resumeTo($p)", null)
    }
    fun dismissResumeOffer() { resumeOffer = 0 }

    /** Ouvre la correction de la traduction dont on vient de regarder l'original. */
    fun openPeekEdit() { peekTarget?.let { openEdit(it) }; peekTarget = null; main.removeCallbacks(clearPeek) }

    /**
     * Supprime la traduction touchée longuement (petit artefact pris pour du texte) sans passer par l'éditeur : l'original est rétabli à cet endroit. Le bloc reste repérable (appui long)
     * pour pouvoir être rétabli, et la suppression est conservée avec les autres corrections de l'image.
     */
    fun deletePeek() {
        val t = peekTarget ?: return
        peekTarget = null; main.removeCallbacks(clearPeek)
        deleteTarget(t, soon = false)
    }

    /** Gomme (un appui simple sur une traduction) : même suppression que la corbeille ; la page n'est redessinée qu'une fois, quelques instants après le dernier appui d'une série. */
    fun eraseTouched(t: EditTarget) { deleteTarget(t, soon = true) }

    /** Active ou coupe la gomme : les traductions supprimables sont entourées, les appuis ne servent plus qu'à les effacer. */
    fun switchEraser(on: Boolean) {
        eraser = on
        if (on && discardMode) switchDiscard(false)
        if (on) { peekTarget = null; peekEmpty = null; main.removeCallbacks(clearPeek); main.removeCallbacks(clearPeekEmpty) }
        webView?.evaluateJavascript("window.__mt&&window.__mt.setErase($on)", null)
    }

    /** Texte à écarter d'une page (filigrane, débris de lecture, texte qui revient de page en page) : mêmes règles pour la lecture complète et pour la relecture des textes écartés. */
    private fun junkRule(c: Candidate, s: AppSettings, lexicon: EnglishLexicon): (String, Float, Boolean) -> Boolean = { t, rel, anchored ->
        s.source.code != "ja" && s.source.code != "ko" && s.source.code != "zh" && (JunkFilter.isWatermark(t) || JunkFilter.isGibberish(t, lexicon) || ((rel < 1.6f || !anchored) && JunkFilter.isDebris(t, lexicon)) ||
            // un seul petit mot inconnu (« IE », « TE », « SA ») : reste de décor lu comme du texte, laissé de côté quelle que soit sa taille ; les noms du chapitre et les cris sont épargnés
            (try { JunkFilter.isTinyDebris(t, lexicon, graph.gemma.chapterNames()) } catch (_: Throwable) { false }) || repeatedAcrossPages(t, keysById[c.id]?.imageHash ?: c.id))
    }

    /** Fragment hors bulle sans contenu (« of of », « At. », « ING ») : laissé tel quel, comme un débris (voir JunkFilter.isFragment) ; les noms du chapitre sont épargnés. */
    private fun fragmentRule(s: AppSettings, lexicon: EnglishLexicon): (String) -> Boolean = { t ->
        s.source.code != "ja" && s.source.code != "ko" && !s.source.code.startsWith("zh") &&
            (try { JunkFilter.isFragment(t, lexicon, graph.gemma.chapterNames()) } catch (_: Throwable) { false })
    }

    // ---------- textes écartés : les voir et les traduire d'un appui ----------

    /**
     * Active ou coupe le mode « textes écartés » : les textes lus mais laissés de côté sont entourés et un appui simple en traduit un. Il coupe la gomme (les deux se disputent l'appui).
     * Les pages reprises du cache n'ont pas passé par la lecture complète : leur liste est établie par une relecture à part, sans traduction.
     */
    fun switchDiscard(on: Boolean) {
        discardMode = on
        if (on) {
            if (eraser) { eraser = false; webView?.evaluateJavascript("window.__mt&&window.__mt.setErase(false)", null) }
            peekTarget = null; peekEmpty = null; main.removeCallbacks(clearPeek); main.removeCallbacks(clearPeekEmpty)
        }
        webView?.evaluateJavascript("window.__mt&&window.__mt.setDisc($on)", null)
        if (on) for (id in workIds()) refreshDiscards(id)
    }

    /** Textes écartés de la page encore à proposer : ceux qu'une traduction affichée (ajoutée à la main, par exemple) ne recouvre pas déjà. */
    private fun visibleDiscards(info: WorkInfo): List<DiscardedBlock> {
        val list = discardedById[info.imageId] ?: return emptyList()
        val shown = info.applied.page.blocks.filter { info.applied.editByBlock[it.id]?.hidden != true }
        return list.filter { d -> shown.none { it.box.overlapRatio(d.box) > 0.5f } }
    }

    /** Pose les cadres des textes écartés sur la page (fil principal). Liste inconnue (page reprise du cache) : relue à part, seulement si le mode est actif. */
    fun refreshDiscards(id: String) {
        val info = workInfo(id) ?: return
        if (!discardedById.containsKey(id)) { if (discardMode) scanDiscarded(id); return }
        val arr = JSONArray()
        for (d in visibleDiscards(info)) {
            val r = imageRect(d.box, info.ctxH)
            arr.put(JSONObject().put("id", d.id).put("x", r.left.toDouble()).put("y", r.top.toDouble()).put("w", r.width.toDouble()).put("h", r.height.toDouble()))
        }
        val w = info.result.imageWidth; val h = info.result.imageHeight - info.ctxH
        webView?.evaluateJavascript("window.__mt&&window.__mt.setDiscs(${JSONObject.quote(id)}, $arr, $w, $h)", null)
    }

    /** Relit la page sans la traduire pour établir ses textes écartés ; passe par la file comme la lecture des pages (une seule lecture du texte à la fois). */
    private fun scanDiscarded(id: String) {
        val cand = candidatesById[id] ?: return
        if (!scanning.add(id)) return
        val epoch = pageEpoch
        val accepted = queue.submit(PageJob(cand.id + "#disc" + System.nanoTime(), 0) { cancelled ->
            var w = 0; var h = 0
            try {
                val info = workInfo(id)
                if (info != null && !cancelled() && epoch == pageEpoch) {
                    w = info.result.imageWidth; h = info.result.imageHeight
                    val list = scanPipeline(cand, info).scanDiscarded(info.bytes)
                    if (epoch == pageEpoch) { discardedById[id] = list; main.post { refreshDiscards(id) } }
                }
            } catch (e: Throwable) {
                android.util.Log.w("MT", "textes écartés : relecture impossible", e)
                main.post { lastError = "Textes écartés : relecture impossible (${e.message ?: e.javaClass.simpleName})" }
            } finally { scanning.remove(id) }
            PageOutcome.NoText(w, h)       // l'identifiant porte un « # » : cette lecture ne compte pas dans l'avancement
        })
        if (!accepted) { scanning.remove(id); main.postDelayed({ if (discardMode && epoch == pageEpoch) refreshDiscards(id) }, 1500) }
    }

    /** Lecteur de page sans traduction : mêmes règles d'écart que la lecture complète (voir [process]), pour les pages reprises du cache. */
    private fun scanPipeline(c: Candidate, info: WorkInfo): PagePipeline {
        val s = graph.settingsStore.settings
        val lexicon = Lexicon.get(ctx)
        val enhanced = s.enhancedOcr && graph.paddleModels.available
        val ocrEngine = CombinedOcr(s.source, MlKitOcr(s.source), if (enhanced) graph.paddle else null, lexicon, parallel = !thermalHot, names = { graph.gemma.chapterNames() })
        val skipSfx = !s.translateSfx && s.source.code != "ja" && s.source.code != "ko" && s.source.code != "zh"
        val ctxH = info.ctxH
        val imageH = info.result.imageHeight - ctxH
        val nextTakes = !testNoSeam && Seams.nextTakesOver(c.nextH)
        val timedOcr = OcrEngine { b -> synchronized(ocrLock) { ocrEngine.recognize(b) } }
        return PagePipeline(
            graph.cache, timedOcr, TranslationEngine { t, _, _ -> t }, "scan",
            junk = junkRule(c, s, lexicon),
            fragment = fragmentRule(s, lexicon),
            isSfx = { t, kind, rel -> skipSfx && Onomatopoeia.isSfx(t, kind, rel, lexicon) },
            owns = { b -> !(ctxH > 0 || nextTakes) || Seams.owns(b.box, b.container, b.zone, ctxH, imageH, nextTakes) },
        )
    }

    /** Appui sur un texte écarté (mode actif) : il est traduit comme le ferait « Traduire » de l'éditeur, puis ajouté à la page comme un texte ajouté à la main ; « Annuler » le retire. */
    fun translateDiscarded(rawId: String, did: Int) {
        if (!discardMode) return
        val id = rawId.removeSuffix("~up")
        val info = workInfo(id) ?: return
        val d = discardedById[id]?.firstOrNull { it.id == did } ?: return
        if (!busyDisc.add("$id:$did")) return
        thread(name = "discard-translate", isDaemon = true) {
            val tr = try { translateText(cleanForTranslation(d.source)).trim() } catch (e: Throwable) { android.util.Log.w("MT", "texte écarté : traduction impossible", e); null }
            main.post {
                busyDisc.remove("$id:$did")
                if (tr.isNullOrEmpty()) { lastError = "Ce texte n'a pas pu être traduit."; refreshDiscards(id); return@post }
                val edit = discardEdit(info, d, tr)
                graph.edits.upsert(info.imageKey, edit)
                graph.journal.add(JSONObject().put("t", System.currentTimeMillis()).put("type", "correction").put("url", currentUrl).put("src", d.source).put("after", tr).put("edit", "texte écarté traduit (${d.reason})"))
                reprocess(id)
                showUndo("Texte traduit") {
                    graph.edits.remove(info.imageKey, edit.id)
                    graph.journal.add(JSONObject().put("t", System.currentTimeMillis()).put("type", "correction").put("url", currentUrl).put("src", d.source).put("edit", "texte écarté : traduction annulée"))
                    reprocess(id)
                }
            }
        }
    }

    /** Le texte tel que la lecture complète l'aurait envoyé à la traduction (mots collés, chiffres parasites réparés). */
    private fun cleanForTranslation(text: String): String = try {
        val lexicon = Lexicon.get(ctx)
        OcrRepair.dropJunkTail(OcrRepair.repair(text, lexicon, graph.gemma.chapterNames()), lexicon).ifBlank { text }
    } catch (e: Throwable) { text }

    /** Texte ajouté à la main sur la zone du texte écarté : même lecture (lignes, bulle, zone), traduction obtenue. */
    private fun discardEdit(info: WorkInfo, d: DiscardedBlock, translation: String): BlockEdit {
        val shift = info.ctxH
        return BlockEdit(
            "e" + java.util.UUID.randomUUID().toString().take(8), EditKind.MANUAL, null, "", UserRegion(imageRect(d.zone ?: d.box, shift)), d.source, translation, false, 0f, 0f, 1f, null,
            d.vertical, d.lineHeight, d.lineBoxes.map { imageRect(it, shift) }, d.lineTexts, d.kind, d.bubble?.let { imageRect(it, shift) }, false,
        )
    }

    /** Tests automatiques : un appui simple au centre du premier cadre de texte écarté visible, comme au doigt (le mode doit être actif). */
    fun testDiscardTap() { webView?.evaluateJavascript("window.__mt&&window.__mt.testDisc()", null) }

    /** Tests automatiques : nombre de textes écartés proposés (cadres) sur les pages en mémoire, et nombre de pages dont la liste est connue. */
    fun testDiscardCounts(): Pair<Int, Int> {
        var n = 0
        for (id in workIds()) { val info = workInfo(id) ?: continue; n += visibleDiscards(info).size }
        return n to discardedById.size
    }

    /** Tests automatiques : un appui simple au centre de la première traduction visible, comme au doigt (la gomme doit être active). */
    fun testEraseTap() { webView?.evaluateJavascript("window.__mt&&window.__mt.testErase()", null) }

    private fun deleteTarget(t: EditTarget, soon: Boolean) {
        val id = t.imageId.removeSuffix("~up")
        val info = workInfo(id) ?: run { needWork(id) { deleteTarget(t, soon) }; return }
        val shown = info.applied.page.blocks.firstOrNull { it.id == t.bid } ?: return
        val prev = info.applied.editByBlock[shown.id]?.takeUnless { it.id.startsWith(IGNORE_EDIT_PREFIX) }      // une règle « ignorer » n'est pas une correction : jamais enregistrée comme telle
        val orig = info.result.blocks.firstOrNull { it.id == shown.id } ?: shown
        val edit = prev?.copy(hidden = true) ?: BlockEdit(
            "e" + java.util.UUID.randomUUID().toString().take(8), EditKind.ADJUST, imageRect(orig.box, info.ctxH), orig.source, hidden = true,
        )
        graph.edits.upsert(info.imageKey, edit)
        graph.journal.add(JSONObject().put("t", System.currentTimeMillis()).put("type", "correction").put("url", currentUrl).put("src", shown.source).put("before", shown.translated).put("edit", "supprimé"))
        // le patch disparaît tout de suite ; la page est ensuite redessinée sans lui (résultat en cache)
        webView?.evaluateJavascript("window.__mt&&window.__mt.dropPatch(${JSONObject.quote(t.imageId)},${t.bid})", null)
        if (soon) reprocessSoon(id) else reprocess(id)
        // la suppression reste annulable quelques secondes : un bandeau « Annuler » est proposé, puis il disparaît et la suppression est définitive
        showUndo("Traduction supprimée") {
            if (prev != null) graph.edits.upsert(info.imageKey, prev) else graph.edits.remove(info.imageKey, edit.id)
            graph.journal.add(JSONObject().put("t", System.currentTimeMillis()).put("type", "correction").put("url", currentUrl).put("src", shown.source).put("edit", "suppression annulée"))
            reprocess(id)
        }
    }

    /** Redessine la page un instant après le dernier appel (une série d'appuis de la gomme ne redessine la page qu'une fois) ; fil principal. */
    private fun reprocessSoon(id: String, delayMs: Long = 350) {
        refreshSoon.remove(id)?.let { main.removeCallbacks(it) }
        val epoch = pageEpoch
        val r = Runnable { refreshSoon.remove(id); reprocess(id, 0, epoch) }
        refreshSoon[id] = r
        main.postDelayed(r, delayMs)
    }

    /** Propose « Annuler » pendant [undoWindowMs] ; la proposition précédente est remplacée (son geste devient définitif). */
    fun showUndo(message: String, undo: () -> Unit) { showUndo(message, "Annuler", undo) }

    fun showUndo(message: String, label: String, undo: () -> Unit) {
        undoBanner = UndoBanner(message, undo, label)
        main.removeCallbacks(clearUndo); main.postDelayed(clearUndo, undoWindowMs)
    }

    /** Défait le dernier geste proposé par le bandeau. */
    fun runUndo() {
        val u = undoBanner ?: return
        undoBanner = null; main.removeCallbacks(clearUndo)
        u.undo()
    }

    // ---------- ignorer un texte ou une image ----------

    /** Pages dont les blocs sont gardés en mémoire (les plus récentes). */
    fun workIds(): List<String> = synchronized(workInfos) { workInfos.keys.toList() }

    /** Redessine les pages en mémoire qui portent ce texte (résultat en cache : quelques instants) : après l'ajout ou le retrait d'une règle de texte. */
    fun reprocessForText(text: String) {
        val n = IgnoredMatch.normalize(text)
        for (id in workIds()) {
            val info = workInfo(id) ?: continue
            if (info.result.blocks.any { IgnoredMatch.same(IgnoredMatch.normalize(it.source), n) }) reprocess(id)
        }
    }

    /** Redessine les images données, celles qui ont les mêmes octets et celles laissées telles quelles : après l'ajout ou le retrait d'une règle d'image. */
    fun reprocessForImages(ids: List<String> = emptyList()) {
        val keys = ids.mapNotNull { workInfo(it)?.imageKey }.toSet()
        val all = LinkedHashSet<String>(ids)
        for (id in workIds()) if (workInfo(id)?.imageKey in keys) all.add(id)
        all.addAll(skipped.keys)
        for (id in all) reprocess(id)
    }

    /**
     * Centre de corrections : défait des corrections. Chacune disparaît de son image ; si une traduction écrite à la main avait été retenue pour ce texte (reprise partout où il est lu),
     * elle s'en va aussi, sauf si une autre correction restante la porte. Les pages ouvertes qui portent ces images sont redessinées (résultat en cache : quelques instants) ;
     * les autres retrouvent leur traduction automatique à leur prochain affichage.
     */
    fun undoCorrections(items: List<CorrectionItem>) {
        if (items.isEmpty()) return
        val removing = items.map { it.imageKey to it.edit.id }.toSet()
        val remaining = graph.edits.snapshot().flatMap { img -> img.edits.filter { (img.key to it.id) !in removing } }
        val g = graph.glossary.current(null)
        val keys = HashSet<String>()
        for (item in items) {
            Corrections.retainedTextToDrop(item.edit, remaining, g)?.let { text -> graph.glossary.removeCorrection(text) }
            graph.edits.remove(item.imageKey, item.edit.id)
            keys.add(item.imageKey)
            graph.journal.add(JSONObject().put("t", System.currentTimeMillis()).put("type", "correction").put("src", item.edit.matchSource.ifEmpty { item.edit.source ?: "" }).put("edit", "défaite depuis le centre de corrections (${item.label})"))
        }
        for (id in workIds()) if (workInfo(id)?.imageKey in keys) reprocess(id)
    }

    /** Le texte touché longuement est-il ignoré par une règle ? L'interface propose alors de le rétablir plutôt que de le corriger. */
    fun peekIgnored(): Boolean {
        val t = peekTarget ?: return false
        val info = workInfo(t.imageId.removeSuffix("~up")) ?: return false
        return info.applied.editByBlock[t.bid]?.id?.startsWith(IGNORE_EDIT_PREFIX) == true
    }

    /** Garde la proposition « Corriger / supprimer » affichée pendant le choix « Ignorer ce texte… » (sinon elle s'effacerait au bout de 7 s). */
    fun holdPeek() { peekHeld = true; main.removeCallbacks(clearPeek) }

    /** La fenêtre « Ignorer ce texte… » est ouverte : le défilement de la page ne referme pas la proposition. */
    @Volatile private var peekHeld = false

    /** La page défile : les propositions ouvertes par un appui long (corriger, supprimer, ignorer, ajouter une traduction) disparaissent tout de suite. */
    fun dismissPeek() {
        if (peekHeld) return
        if (peekTarget != null) { peekTarget = null; main.removeCallbacks(clearPeek) }
        if (peekEmpty != null) { peekEmpty = null; main.removeCallbacks(clearPeekEmpty) }
    }

    /** Petite vibration quand l'appui long de 0,75 s a été pris en compte (rien ne change à l'écran tant que la proposition n'apparaît pas en bas). */
    private fun longPressTick() { try { webView?.performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS) } catch (_: Throwable) {} }

    /** Texte lu du bloc touché avant toute correction : c'est celui que les règles « ignorer » comparent au texte lu sur la page (une correction manuelle du texte n'y change rien). */
    private fun readSource(info: WorkInfo, bid: Int, fallback: String): String =
        (info.result.blocks.firstOrNull { it.id == bid }?.source ?: info.applied.page.blocks.firstOrNull { it.id == bid }?.source ?: fallback).trim()

    /** La règle peut-elle se limiter à cette œuvre ? (la page ouverte doit être reconnue comme une œuvre) */
    fun peekHasSeries(): Boolean {
        val t = peekTarget ?: return false
        return workInfo(t.imageId.removeSuffix("~up"))?.series != null
    }

    /** Ne plus traduire ce texte, dans cette œuvre ou partout : la règle est enregistrée, les pages ouvertes sont redessinées et « Annuler » est proposé. */
    fun ignorePeekText(everywhere: Boolean) {
        val t = peekTarget ?: return
        peekTarget = null; main.removeCallbacks(clearPeek)
        ignoreTextNow(t, everywhere)
    }

    private fun ignoreTextNow(t: EditTarget, everywhere: Boolean) {
        val id = t.imageId.removeSuffix("~up")
        val info = workInfo(id) ?: run { needWork(id) { ignoreTextNow(t, everywhere) }; return }
        val src = readSource(info, t.bid, t.src)
        val scope = if (everywhere) IgnoredText.EVERYWHERE else (info.series ?: IgnoredText.EVERYWHERE)
        if (src.isEmpty() || !graph.ignored.addText(scope, src)) return
        graph.journal.add(JSONObject().put("t", System.currentTimeMillis()).put("type", "correction").put("url", currentUrl).put("src", src).put("edit", if (scope == IgnoredText.EVERYWHERE) "texte ignoré partout" else "texte ignoré dans l'œuvre"))
        webView?.evaluateJavascript("window.__mt&&window.__mt.dropPatch(${JSONObject.quote(t.imageId)},${t.bid})", null)
        reprocessForText(src)
        showUndo("Texte ignoré") { graph.ignored.removeText(scope, src); reprocessForText(src) }
    }

    /** Rétablit un texte ignoré (appui long sur son emplacement) : toutes les règles qui le visent sont retirées. */
    fun unignorePeek() {
        val t = peekTarget ?: return
        peekTarget = null; main.removeCallbacks(clearPeek)
        unignoreTextNow(t)
    }

    private fun unignoreTextNow(t: EditTarget) {
        val id = t.imageId.removeSuffix("~up")
        val info = workInfo(id) ?: run { needWork(id) { unignoreTextNow(t) }; return }
        val src = readSource(info, t.bid, t.src)
        val n = IgnoredMatch.normalize(src)
        val hits = graph.ignored.rules.texts.filter { r -> (r.scope == IgnoredText.EVERYWHERE || r.scope == info.series) && IgnoredMatch.same(n, IgnoredMatch.normalize(r.text)) }
        if (hits.isEmpty()) return
        for (r in hits) graph.ignored.removeText(r.scope, r.text)
        reprocessForText(src)
        showUndo("Texte rétabli") { for (r in hits) graph.ignored.addText(r.scope, r.text); reprocessForText(src) }
    }

    /** Page de l'image touchée longuement, avec ou sans traduction à cet endroit. */
    private fun peekImageId(): String? = (peekTarget?.imageId ?: peekEmpty?.imageId)?.removeSuffix("~up")

    /** Ne jamais traduire cette image (bandeau de début ou de fin de chapitre) : empreinte et vignette enregistrées, la traduction qu'elle portait est retirée et « Annuler » est proposé. */
    fun ignorePeekImage() {
        val id = peekImageId() ?: return
        peekTarget = null; peekEmpty = null; main.removeCallbacks(clearPeek); main.removeCallbacks(clearPeekEmpty)
        ignoreImageNow(id)
    }

    private fun ignoreImageNow(id: String) {
        val info = workInfo(id) ?: run { needWork(id) { ignoreImageNow(id) }; return }
        // octets d'origine : ceux de la fenêtre traitée, sauf si elle porte le bas de l'image du dessus (on reprend alors l'image telle qu'elle a été téléchargée)
        val orig = if (info.ctxH == 0) info.bytes else synchronized(recentBytes) { recentBytes[info.imageSrc] }
        val fp = orig?.let { ImagePrint.of(it) }
        val w = fp?.width ?: info.applied.page.imageWidth
        val h = fp?.height ?: (info.applied.page.imageHeight - info.ctxH)
        val rule = IgnoredImage("g" + java.util.UUID.randomUUID().toString().take(8), info.imageKey, w, h, if (fp != null && fp.usable) fp.hex() else "", "", System.currentTimeMillis())
        graph.ignored.addImage(rule, orig?.let { ImagePrint.thumbnail(it) })
        graph.journal.add(JSONObject().put("t", System.currentTimeMillis()).put("type", "correction").put("url", currentUrl).put("src", info.imageSrc.takeLast(120)).put("edit", "image ignorée ${w}×$h"))
        reprocessForImages(listOf(id))
        showUndo("Image ignorée") { graph.ignored.removeImage(rule.id); reprocessForImages() }
    }

    /** L'image touchée longuement est-elle ignorée ? Elle est alors laissée telle quelle : on propose de la rétablir plutôt que d'y ajouter une traduction. */
    fun peekImageIgnored(): Boolean = peekImageId()?.let { skipped.containsKey(it) } == true

    /** Rétablit l'image ignorée touchée longuement : sa règle est retirée, la page est traduite à nouveau et « Annuler » est proposé. */
    fun unignorePeekImage() {
        val id = peekImageId() ?: return
        peekTarget = null; peekEmpty = null; main.removeCallbacks(clearPeek); main.removeCallbacks(clearPeekEmpty)
        val rule = skipped[id] ?: return
        val thumb = try { graph.ignored.thumbFile(rule.id).takeIf { it.exists() }?.readBytes() } catch (_: Throwable) { null }
        graph.ignored.removeImage(rule.id)
        graph.journal.add(JSONObject().put("t", System.currentTimeMillis()).put("type", "correction").put("url", currentUrl).put("src", rule.sha.takeLast(12)).put("edit", "image rétablie"))
        reprocessForImages(listOf(id))
        showUndo("Image rétablie") { graph.ignored.addImage(rule, thumb); reprocessForImages(listOf(id)) }
    }

    // ---------- tests automatiques (builds debug) : gestes de l'appui long rejoués sans toucher la page ----------

    fun testWorkIds(): List<String> = workIds()

    /** Comme un appui long sur une image sans traduction : la première image laissée telle quelle (sinon la première page en mémoire) ; la proposition s'affiche 30 s. Faux s'il n'y a aucune image. */
    fun testPeekEmpty(): Boolean {
        val id = skipped.keys.firstOrNull() ?: testWorkIds().firstOrNull() ?: return false
        peekTarget = null; peekEmpty = EmptySpot(id, 0f, 0f)
        main.removeCallbacks(clearPeekEmpty); main.postDelayed(clearPeekEmpty, 30_000)
        return true
    }

    /** Nombre d'images de la page actuellement laissées telles quelles par une règle d'image. */
    fun testSkippedCount(): Int = skipped.size

    /** Tests automatiques : la mémoire des pages traitées est vidée, comme après un long chapitre (seules les 12 dernières pages y restent). */
    fun testEvict() { synchronized(workInfos) { workInfos.clear() } }
    /** Nombre de pages ouvertes depuis le lancement (une nouvelle page, ou la même rouverte, l'augmente). */
    fun testPageEpoch(): Int = pageEpoch
    /** Vrai tant qu'une image attend ou subit sa traduction par le moteur de langage. */
    fun testGenerating(): Boolean = runStage.values.any { it == "traduction" }
    /** Étapes en cours des pages (tests automatiques, pour comprendre où un traitement en est). */
    fun testStages(): String = runStage.values.sorted().joinToString(",")
    /** Fait disparaître le processus d'affichage de la page, comme un manque de mémoire (adresse spéciale du navigateur prévue pour cela). */
    fun testCrashRenderer() { webView?.loadUrl("chrome://crash") }
    /** Tests automatiques (suite « nav ») : la page a été changée alors que le moteur de langage traduisait ; et le plus long retard de réponse du fil principal relevé ensuite (−1 : pas encore relevé). */
    @Volatile var testNavGen = false
    @Volatile var testNavMaxLag = -1L

    /** Tests automatiques : où poser un vrai doigt (pixels de l'écran) — au centre d'une traduction affichée (tx, ty) et sur une zone d'image sans traduction (ex, ey). */
    @Volatile var testProbeJson: JSONObject? = null
    fun testProbe() {
        val wv = webView ?: return
        testProbeJson = null
        // textes supprimés ou ignorés selon l'application : écartés du choix (juste après « Ignorer ce texte… dans toutes les œuvres », une autre page qui contient le même texte
        // peut encore le montrer, le temps d'être redessinée ; l'appui long y proposait « Rétablir » et le test le prenait pour une traduction)
        val bad = JSONObject()
        for (id in testWorkIds()) {
            val info = workInfo(id) ?: continue
            val hidden = JSONArray()
            for (b in info.applied.page.blocks) if (info.applied.editByBlock[b.id]?.hidden == true) hidden.put(b.id)
            if (hidden.length() > 0) bad.put(id, hidden)
        }
        wv.evaluateJavascript("window.__mt&&window.__mt.probe($bad)") { raw ->
            try {
                val str = org.json.JSONTokener(raw).nextValue() as? String ?: return@evaluateJavascript
                val o = JSONObject(str)
                val loc = IntArray(2); wv.getLocationOnScreen(loc)
                val out = JSONObject()
                for (k in listOf("tx", "ex")) if (o.has(k)) out.put(k, o.getInt(k) + loc[0])
                for (k in listOf("ty", "ey")) if (o.has(k)) out.put(k, o.getInt(k) + loc[1])
                testProbeJson = out
            } catch (_: Throwable) {}
        }
    }

    /** Comme un appui long sur la première traduction non supprimée : la proposition « Corriger / supprimer » s'affiche 30 s. Faux s'il n'y a aucune traduction. */
    fun testPeek(ignored: Boolean = false): Boolean {
        for (id in testWorkIds()) {
            val info = workInfo(id) ?: continue
            // première traduction non supprimée ; avec [ignored], premier texte masqué par une règle « ignorer »
            val b = info.applied.page.blocks.firstOrNull { val e = info.applied.editByBlock[it.id]; if (ignored) e?.id?.startsWith(IGNORE_EDIT_PREFIX) == true else e?.hidden != true } ?: continue
            peekEmpty = null; peekTarget = EditTarget(id, b.id, b.source, b.translated)
            main.removeCallbacks(clearPeek); main.postDelayed(clearPeek, 30_000)
            return true
        }
        return false
    }

    /** Ouvre l'éditeur sur la première traduction non supprimée (comme « Corriger cette traduction » du menu d'un appui long, mais depuis n'importe quel onglet). */
    fun testEdit(): Boolean {
        for (id in testWorkIds()) {
            val info = workInfo(id) ?: continue
            val b = info.applied.page.blocks.firstOrNull { info.applied.editByBlock[it.id]?.hidden != true } ?: continue
            openEdit(EditTarget(id, b.id, b.source, b.translated))
            return true
        }
        return false
    }

    /** Pose une traduction écrite à la main sur la première traduction non supprimée (comme l'éditeur), puis redessine la page. */
    fun testSetTranslation(text: String): Boolean {
        for (id in testWorkIds()) {
            val info = workInfo(id) ?: continue
            val shown = info.applied.page.blocks.firstOrNull { info.applied.editByBlock[it.id]?.hidden != true } ?: continue
            val orig = info.result.blocks.firstOrNull { it.id == shown.id } ?: shown
            val prev = info.applied.editByBlock[shown.id]?.takeUnless { it.id.startsWith(IGNORE_EDIT_PREFIX) }
            val edit = prev?.copy(translation = text) ?: BlockEdit("e" + java.util.UUID.randomUUID().toString().take(8), EditKind.ADJUST, imageRect(orig.box, info.ctxH), orig.source, translation = text)
            graph.edits.upsert(info.imageKey, edit); reprocess(id)
            return true
        }
        return false
    }

    /**
     * Tests automatiques : « Enregistrer » de l'éditeur ouvert sur la première traduction visible, avec la traduction [text] écrite à la main (et sans terme) : même chemin que l'éditeur,
     * donc la correction est enregistrée avec la page ouverte pour origine et la traduction est aussi retenue pour ce texte. Faux s'il n'y a aucune traduction.
     */
    fun testSaveTranslation(text: String): Boolean {
        for (id in testWorkIds()) {
            val info = workInfo(id) ?: continue
            val shown = info.applied.page.blocks.firstOrNull { info.applied.editByBlock[it.id]?.hidden != true } ?: continue
            val orig = info.result.blocks.firstOrNull { it.id == shown.id } ?: shown
            val sn = EditSession(info, shown, null, null)
            val edit = BlockEdit("e" + java.util.UUID.randomUUID().toString().take(8), EditKind.ADJUST, imageRect(orig.box, info.ctxH), orig.source, translation = text)
            saveEdit(sn, edit, emptyList(), false)
            return true
        }
        return false
    }

    /** Retire toutes les corrections des pages en mémoire et les redessine. */
    fun testClearEdits() {
        for (id in testWorkIds()) {
            val info = workInfo(id) ?: continue
            for (e in graph.edits.forImage(info.imageKey)) graph.edits.remove(info.imageKey, e.id)
            reprocess(id)
        }
    }

    /** Ajoute un texte à la main à l'endroit touché (zone non traduite) : l'éditeur s'ouvre sur un rectangle à ajuster. */
    fun openNewEdit() {
        val sp = peekEmpty ?: return
        peekEmpty = null; main.removeCallbacks(clearPeekEmpty)
        openEdit(EditTarget(sp.imageId, NEW_BLOCK_ID, "", "", sp.x, sp.y))      // page plus en mémoire : retraitée d'abord, l'éditeur s'ouvre ensuite
    }

    /** Efface une zone à la main à l'endroit touché (carré d'effacement) : l'éditeur s'ouvre sur un rectangle à ajuster, avec l'effacement de toute la zone activé. */
    fun openNewWipe() {
        val sp = peekEmpty ?: return
        peekEmpty = null; main.removeCallbacks(clearPeekEmpty)
        openEdit(EditTarget(sp.imageId, NEW_WIPE_ID, "", "", sp.x, sp.y))
    }
    /**
     * Adresse de la page dont WebView annonce la fin. Si elle est annoncée sous une adresse qui n'est pas celle d'un site (« about:blank ») alors que la page affichée est bien celle qu'on suit
     * (celle de [currentUrl], posée au début du chargement), c'est cette page-là qui vient de finir. Après un retour à l'accueil, [currentUrl] est vide : rien n'est rattaché à une ancienne page.
     */
    private fun realPageUrl(view: WebView, reported: String): String {
        if (reported.startsWith("http") || currentUrl.isEmpty()) return reported
        val shown = try { view.url } catch (_: Throwable) { null }
        return if (shown != null && shown == currentUrl) shown else reported
    }

    /** Revient à l'accueil : la page affichée est vidée (l'accueil lui-même est dessiné par l'application, voir [HomeScreen]) et plus aucune page n'est lue. */
    fun goHome() {
        webView?.loadDataWithBaseURL(null, "<html><body style='background:#0E0F1A'></body></html>", "text/html", "utf-8", null)
        currentUrl = ""; pageError = null; resetSession()
    }
    /** Incrémenté pour demander à la barre d'adresse de s'ouvrir en saisie (tuile « Ajouter » de l'accueil) ; [pinOnGo] : le site saisi est aussi épinglé à l'accueil. */
    var addressTick by mutableIntStateOf(0)
    var pinOnGo by mutableStateOf(false)
    fun requestAddress(pin: Boolean) { pinOnGo = pin; addressTick++ }
    /** Épingle à l'accueil le site d'une adresse (par défaut celui de la page ouverte) ; retire de l'accueil le site de la clé [key]. */
    fun pinSite(url: String = currentUrl) { if (!Ninja.on && url.startsWith("http")) graph.settingsStore.update { HomeView.withPinned(it, url) } }
    fun hideSite(key: String) { if (!Ninja.on) graph.settingsStore.update { HomeView.withHidden(it, key) } }
    fun restoreSites() { graph.settingsStore.update { HomeView.withoutHidden(it) } }
    /** Tests automatiques : évalue du JavaScript dans la page et rend le résultat. */
    fun evalForTest(js: String, cb: (String?) -> Unit) { webView?.evaluateJavascript(js, cb) }
    /** Tests automatiques : un appui du doigt aux coordonnées de la page (pixels CSS), comme un vrai toucher. */
    fun tapForTest(xCss: Float, yCss: Float) {
        val wv = webView ?: return
        val d = wv.resources.displayMetrics.density
        val t = SystemClock.uptimeMillis()
        val down = android.view.MotionEvent.obtain(t, t, android.view.MotionEvent.ACTION_DOWN, xCss * d, yCss * d, 0); wv.dispatchTouchEvent(down); down.recycle()
        val up = android.view.MotionEvent.obtain(t, t + 70, android.view.MotionEvent.ACTION_UP, xCss * d, yCss * d, 0); wv.dispatchTouchEvent(up); up.recycle()
    }
    fun back() { webView?.goBack() }
    fun forward() { webView?.goForward() }
    fun reload() { pageError = null; httpError = 0; webView?.reload() }
    fun stopLoading() { webView?.stopLoading() }

    // ---------- traduction ----------

    /**
     * Lance la traduction des images de la page ; force = retraiter aussi les images déjà vues (réglages modifiés) ; all = donner aussi ce qui est sous le chapitre
     * (commentaires, bannières : bouton « Traduire » de [lateOffer]). Tout départ lève l'arrêt de fin de chapitre ([chapterDone]) : il est rétabli plus tard si le chapitre est de nouveau terminé.
     */
    fun start(force: Boolean, all: Boolean = false) {
        val wv = webView ?: return
        if (currentUrl.isEmpty()) return
        // un chapitre en VF n'est jamais traduit, quel que soit le chemin (bouton, mascotte, réglages rapides, reprise, chapitre suivant)
        if (vfBlocked()) { if (active) { stopWork(); showOverlays(false) }; active = false; frenchPage = translateOn; return }
        if (testing) android.util.Log.i("MT", "départ : force=$force all=$all url=$currentUrl total=$total")
        if (force) { stopWork(); resetCounters() }
        main.removeCallbacks(latchCheck); chapterDone = false; lateImages = 0; lateDismissed = 0
        if (countersUrl.isEmpty()) countersUrl = currentUrl
        active = true
        if (graph.settingsStore.settings.collectOnly) { collectActive = true; collectNote = null; main.removeCallbacks(collectRun); main.postDelayed(collectRun, COLLECT_TICK_MS) }
        warmUp()
        wv.evaluateJavascript(pageScript(), null)
        // page de chapitre : seules les images de la colonne du chapitre sont données (pas les commentaires, vignettes et bandeaux du site sous le dernier chapitre) ;
        // page où la traduction a été demandée à la main : toutes les images assez grandes
        val strict = BrowsingLibrary.looksLikeChapter(currentUrl)
        // chargement différé des sites : une seule fois par page (les images encore vides sont chargées sans défiler, voir PageScript wake)
        if (wokenEpoch != pageEpoch) { wokenEpoch = pageEpoch; wv.evaluateJavascript("window.__mt.wake($strict)", null) }
        wv.evaluateJavascript("window.__mt.collect($force, $strict, $all)") { r -> onCandidates(r) }
    }
    private var wokenEpoch = -1

    // ---------- mode collecte (provisoire) ----------

    /** Mode collecte : les chapitres se traduisent sans rien afficher ni effacer, l'un après l'autre, pour remplir le journal de traduction. */
    val collectMode: Boolean get() = graph.settingsStore.settings.collectOnly
    /** Une collecte est en cours (jauge affichée) ; chapitres terminés et pages traduites depuis son début ; message de fin. */
    var collectActive by mutableStateOf(false)
        private set
    var collectChapters by mutableIntStateOf(0)
        private set
    var collectPages by mutableIntStateOf(0)
        private set
    var collectNote by mutableStateOf<String?>(null)
        private set
    private var collectCalm = 0
    private var collectWait = 0
    private val collectRun = object : Runnable { override fun run() { collectTick(); if (collectActive && collectMode) main.postDelayed(this, COLLECT_TICK_MS) } }

    /** Arrête l'enchaînement des chapitres (et la traduction en cours) ; [note] s'affiche à la place de la jauge. */
    fun stopCollect(note: String? = null) {
        main.removeCallbacks(collectRun)
        collectActive = false; collectNote = note; collectCalm = 0; collectWait = 0
        stopWork(); active = false
    }

    /** Remet les compteurs de la collecte à zéro (réglage coupé puis rallumé). */
    fun resetCollect() { stopCollect(null); collectChapters = 0; collectPages = 0 }

    /**
     * Toutes les 2 s : le chapitre est fini quand toutes ses pages sont traitées, que plus rien n'est en attente et qu'aucune image de la colonne n'est encore vide, deux contrôles de suite.
     * Il est alors noté au journal et le chapitre suivant s'ouvre. Une page qui n'avance plus (images jamais chargées, aucune image) est abandonnée au bout d'une minute.
     */
    private fun collectTick() {
        val wv = webView
        if (wv == null || !collectMode || !collectActive) return
        if (loading || currentUrl.isEmpty()) { collectCalm = 0; return }
        val busy = synchronized(backlog) { backlog.isNotEmpty() } || queue.snapshot().let { it.running > 0 || it.pending > 0 }
        val allDone = active && total > 0 && done + failed >= total
        if (busy || (total > 0 && !allDone)) { collectCalm = 0; collectWait = 0; return }
        val epoch = pageEpoch
        val strict = BrowsingLibrary.looksLikeChapter(currentUrl)
        wv.evaluateJavascript("window.__mt?window.__mt.chainPending($strict):-1") { r ->
            if (epoch != pageEpoch || !collectMode || !collectActive) return@evaluateJavascript
            val pending = r?.trim()?.toIntOrNull() ?: -1
            if (allDone && pending == 0) collectCalm++ else { collectCalm = 0; collectWait++ }
            if (collectCalm >= 2 || collectWait >= 30) collectChapterDone()
        }
    }

    private fun collectChapterDone() {
        collectCalm = 0; collectWait = 0
        val url = currentUrl
        collectChapters++; collectPages += done
        graph.journal.add(JSONObject().put("t", System.currentTimeMillis()).put("type", "collect").put("url", url).put("pages", done).put("failed", failed).put("noText", noText).put("total", total))
        if (total > 0 && failed * 2 > total) { stopCollect("Collecte arrêtée : trop d'erreurs sur ce chapitre ($failed sur $total pages). Voir le journal."); return }
        val next = ChapterNav.next(url)
        if (next == null) { stopCollect("Collecte terminée : $collectChapters chapitre(s), $collectPages page(s)."); return }
        stopWork(); active = false
        load(next)
        // la page suivante n'est pas un chapitre (le site s'arrête là) : aucune traduction ne démarre
        main.postDelayed({ if (collectActive && collectMode && !active && !loading && currentUrl == next) stopCollect("Collecte terminée : le site n'a plus de chapitre suivant ($collectChapters chapitre(s), $collectPages page(s)).") }, 45_000L)
    }

    /** Bouton discret « Traduire » du bas de chapitre : traduit aussi les images qui sont apparues sous le chapitre. */
    fun translateLate() { start(false, all = true) }

    /**
     * La page a changé après la fin du chapitre : les pages du chapitre chargées en retard (empilées sous la dernière page traduite, même sorte qu'elles) sont traduites tout de suite,
     * sans lever l'arrêt de fin de chapitre ; le reste (commentaires, bannières) est seulement compté pour le bouton « Traduire ».
     */
    private fun continueTail() {
        val wv = webView ?: return
        val strict = BrowsingLibrary.looksLikeChapter(currentUrl)
        val epoch = pageEpoch
        wv.evaluateJavascript("window.__mt?window.__mt.collectTail($strict):null") { r ->
            if (epoch != pageEpoch) return@evaluateJavascript
            if (testing && r != null && r != "null" && r != "[]") android.util.Log.i("MT", "fin de chapitre : page du chapitre arrivée en retard, traduite")
            onCandidates(r)
            if (chapterDone) refreshLate()
        }
    }

    /** Images en attente sous le chapitre (voir [lateImages]) : relevées quand la page change après la fin du chapitre. */
    private fun refreshLate() {
        val strict = BrowsingLibrary.looksLikeChapter(currentUrl)
        webView?.evaluateJavascript("window.__mt?window.__mt.waiting($strict):0") { r -> if (chapterDone) lateImages = r?.trim()?.toIntOrNull() ?: 0 }
    }

    /**
     * Le chapitre semble terminé : tout ce qui a été repéré est traité (rien en attente ni en cours) et le lecteur est en bas de la page. Si cela dure [LATCH_SETTLE_MS] sans rien de nouveau,
     * [checkLatch] arrête les reprises automatiques.
     */
    private fun maybeLatch() {
        main.removeCallbacks(latchCheck)
        if (chapterDone || !active || total <= 0 || !nearBottom || loading || done + failed < total) return
        main.postDelayed(latchCheck, LATCH_SETTLE_MS)
    }

    private fun checkLatch() {
        val wv = webView ?: return
        if (chapterDone || !active || total <= 0 || !nearBottom || loading || done + failed < total) return
        val busy = synchronized(backlog) { backlog.isNotEmpty() } || queue.snapshot().let { it.running > 0 || it.pending > 0 }
        if (busy) return
        val strict = BrowsingLibrary.looksLikeChapter(currentUrl)
        val epoch = pageEpoch
        // images de la colonne encore vides (chargement différé) : le chapitre n'est pas complet, ce que l'on lit en remontant sera encore à traduire
        wv.evaluateJavascript("window.__mt?window.__mt.chainPending($strict):-1") { r ->
            // jugé à nouveau au retour : la page a pu changer, une image arriver ou le lecteur remonter pendant l'appel
            if (epoch == pageEpoch && r?.trim() == "0" && !chapterDone && active && nearBottom && total > 0 && done + failed >= total) {
                chapterDone = true
                if (testing) android.util.Log.i("MT", "chapitre terminé : plus de reprise automatique (total=$total)")
                refreshLate()
                trackPending = 0
                trackTranslation(now = true)
            }
        }
    }

    /** Lève l'arrêt de fin de chapitre (voir [chapterDone]) : la traduction automatique peut reprendre. */
    private fun releaseLatch() { main.removeCallbacks(latchCheck); chapterDone = false; lateImages = 0; lateDismissed = 0 }

    /**
     * Note dans la bibliothèque où en est la traduction du chapitre ouvert : pages traitées sur pages du chapitre (celles qui ont été repérées, plus les places encore vides de la colonne, des pages à venir).
     * Au plus toutes les [TRACK_EVERY_MS] (un seul rappel attend) ; [now] : tout de suite (fin du chapitre) ; [leaving] : page quittée, sans relire la page web (la dernière mesure des places vides sert).
     * Un chapitre n'est suivi que si une traduction l'a vraiment commencé : sans page traitée, rien n'est noté.
     */
    private fun trackTranslation(now: Boolean = false, leaving: Boolean = false) {
        main.removeCallbacks(trackRun)
        if (vfFromImages) return      // chapitre en VF : rien n'y a été traduit pour de bon
        val url = countersUrl
        if (url.isEmpty() || total - baseTotal <= 0 || done - baseDone <= 0) return
        if (leaving) { graph.library.translation(url, done - baseDone, total - baseTotal + trackPending); return }
        val t = SystemClock.uptimeMillis()
        if (!now && t - trackedAt < TRACK_EVERY_MS) { main.postDelayed(trackRun, TRACK_EVERY_MS - (t - trackedAt)); return }
        trackedAt = t
        val wv = webView
        if (wv == null || loading) { graph.library.translation(url, done - baseDone, total - baseTotal + trackPending); return }
        val epoch = pageEpoch
        val strict = BrowsingLibrary.looksLikeChapter(url)
        wv.evaluateJavascript("window.__mt?window.__mt.chainPending($strict):-1") { r ->
            if (epoch != pageEpoch || url != countersUrl) return@evaluateJavascript
            trackPending = if (chapterDone) 0 else (r?.trim()?.toIntOrNull() ?: 0).coerceAtLeast(0)
            graph.library.translation(url, done - baseDone, total - baseTotal + trackPending)
        }
    }

    /**
     * Le site a répondu par une erreur HTTP (503, 403, 404…) pour la page ouverte. La bannière « Le site a répondu avec l'erreur HTTP … » n'est montrée que si la page est vide : un contrôle
     * anti-robot (« Un instant… ») répond 403 ou 503 puis laisse place à la vraie page, une application (Next.js…) répond 503 et se remplit, une page d'erreur habillée par le site dit déjà
     * tout : la bannière, restée à l'écran sur une page qui s'affichait très bien, ne servait qu'à inquiéter. La page est regardée un instant après la fin du chargement, puis une seconde fois
     * (le temps que son script la remplisse) ; une page de contrôle porte son propre message et n'a pas de bannière non plus.
     */
    private fun judgeHttpError(view: WebView, attempt: Int) {
        val code = httpError
        if (code == 0) return
        val epoch = pageEpoch
        main.postDelayed({
            if (epoch != pageEpoch || httpError != code) return@postDelayed
            view.evaluateJavascript(HTTP_PROBE_JS) { r ->
                if (epoch != pageEpoch || httpError != code) return@evaluateJavascript
                val filled = (r ?: "").trim().trim('"').toIntOrNull() ?: 0
                when {
                    filled > 0 -> httpError = 0                  // une vraie page (ou un contrôle) : rien à signaler
                    attempt == 0 -> judgeHttpError(view, 1)
                    else -> { pageError = "Le site a répondu avec l'erreur HTTP $code"; httpError = 0 }
                }
            }
        }, if (attempt == 0) 700L else 2500L)
    }

    /** Chemin d'une adresse (sans requête ni fragment) : ce qui distingue une page d'une autre pour le site. */
    private fun pagePath(url: String): String = url.substringBefore('#').substringBefore('?')

    /**
     * Le site a changé de page sans la recharger (navigation interne : le chemin de l'adresse change, aucun début de page n'est annoncé). Pour la traduction c'est une nouvelle page : le chapitre
     * quitté est noté tel qu'il est, ce qui lui restait à traduire est abandonné, l'arrêt de fin de chapitre est levé et les images du nouveau chapitre sont repérées tout de suite (comme après
     * un chargement, la traduction ne reprend que sur une page de chapitre).
     */
    private fun internalNavigation() {
        pageError = null; httpError = 0       // l'erreur (HTTP) de la page d'avant ne vaut plus pour celle-ci
        trackTranslation(leaving = true)
        if (active) stopWork()
        baseDone = done; baseTotal = total; countersUrl = ""
        pageEpoch++
        releaseLatch()
        active = false
        val url = currentUrl
        val wv = webView ?: return
        if (!url.startsWith("http")) return
        // site « application » (Next.js…) qui change de page sans la recharger : la page compte comme ouverte (historique, bibliothèque) dès maintenant ; son titre,
        // que le site pose un peu après, suit ; sa langue est regardée, et la traduction repart sur une page de chapitre comme après un chargement complet
        graph.library.visit(url, "")
        val epoch = pageEpoch
        main.postDelayed({ if (epoch == pageEpoch) webView?.title?.let { t -> if (t.isNotBlank()) { lastTitle = t; graph.library.retitle(url, t) } } }, 1500L)
        checkLanguage(wv, url, translateOn && BrowsingLibrary.looksLikeChapter(url))
        discoverWorkPage(wv, url, 1800L)
    }

    /**
     * Page de chapitre d'une œuvre dont on ne connaît pas encore la page sur ce site : on cherche, parmi les liens de la page, celui qui mène à la page de l'œuvre (titre de
     * l'œuvre, « Tous les chapitres ») ; la fiche en fait un raccourci vers la liste de ses chapitres. Rien en mode Ninja.
     */
    private fun discoverWorkPage(view: WebView, url: String, delayMs: Long) {
        if (ninja || !BrowsingLibrary.looksLikeChapter(url)) return
        val key = BrowsingLibrary.seriesKey(url) ?: return
        if (graph.library.library.hasWorkPage(key)) return
        val epoch = pageEpoch
        main.postDelayed({
            if (epoch != pageEpoch) return@postDelayed
            view.evaluateJavascript(app.manhwa.core.ChapterCatalog.COLLECT_JS) { r ->
                if (epoch != pageEpoch) return@evaluateJavascript
                val w = parseLinks(r, url)?.let { (page, links) -> app.manhwa.core.ChapterCatalog.workPage(page, links, System.currentTimeMillis()) }
                if (w != null) graph.library.setWorkPage(w)
            }
        }, delayMs)
    }

    /** Réponse du relevé des liens d'une page ([app.manhwa.core.ChapterCatalog.COLLECT_JS]) : adresse de la page et liens (adresse, texte) ; null si illisible. */
    private fun parseLinks(r: String?, fallback: String): Pair<String, List<Pair<String, String>>>? = try {
        val o = org.json.JSONObject(org.json.JSONArray("[${r ?: "null"}]").optString(0, ""))
        val a = o.optJSONArray("links")
        val links = if (a == null) emptyList() else (0 until a.length()).mapNotNull { i -> a.optJSONArray(i)?.let { it.optString(0) to it.optString(1) } }
        o.optString("url").ifEmpty { fallback } to links
    } catch (_: Throwable) { null }

    /**
     * Regarde la langue de la page (voir [PageLanguage]) et la note dans la bibliothèque ; puis, si [thenStart], lance la traduction, sauf sur un chapitre en VF quand on
     * traduit vers le français : il n'est jamais traduit (la pastille « Chapitre en VF » le dit). Le choix fait à la main pour le site (menu du lecteur) l'emporte ;
     * sinon, une page qui n'a presque rien à lire (son script ne l'a pas encore remplie) est relue un peu plus tard, puis jugée d'après ce que le site a déjà montré.
     * Une traduction partie entre-temps (bouton touché avant la réponse) s'arrête si la page se révèle en VF.
     */
    private fun checkLanguage(view: WebView, url: String, thenStart: Boolean, attempt: Int = 0) {
        val epoch = pageEpoch
        view.evaluateJavascript(app.manhwa.core.PageLanguage.PROBE_JS) { r ->
            if (epoch != pageEpoch) return@evaluateJavascript
            val signals = try {
                val raw = org.json.JSONArray("[${r ?: "null"}]").optString(0, "")
                if (raw.isEmpty() || raw == "null") null
                else org.json.JSONObject(raw).let { o -> app.manhwa.core.PageLanguage.Signals(o.optString("lang"), o.optString("og"), o.optString("cl"), o.optString("title"), url, o.optString("text")) }
            } catch (_: Throwable) { null }
            val choice = siteChoice(url)
            var verdict = when {
                choice != null -> if (choice) app.manhwa.core.PageLanguage.Verdict.FRENCH else app.manhwa.core.PageLanguage.Verdict.OTHER
                signals != null -> app.manhwa.core.PageLanguage.verdict(signals)
                else -> app.manhwa.core.PageLanguage.Verdict.UNSURE
            }
            if (verdict == app.manhwa.core.PageLanguage.Verdict.UNSURE) {
                val known = siteSeen(url)
                when {
                    known != null -> verdict = if (known) app.manhwa.core.PageLanguage.Verdict.FRENCH else app.manhwa.core.PageLanguage.Verdict.OTHER
                    attempt == 0 && !testing -> {
                        // page pas encore remplie par son script : on la relit dans un instant, sans rien traduire d'ici là
                        main.postDelayed({ if (epoch == pageEpoch) webView?.let { checkLanguage(it, url, thenStart, 1) } }, 1500L)
                        return@evaluateJavascript
                    }
                    else -> verdict = app.manhwa.core.PageLanguage.Verdict.OTHER
                }
            }
            val french = verdict == app.manhwa.core.PageLanguage.Verdict.FRENCH
            pageFrench = french
            if (!ninja && (signals != null || choice != null)) graph.library.setFrench(url, french)
            if (french && targetsFrench()) {
                if (active) { stopWork(); active = false; showOverlays(false) }
                if (thenStart || translateOn) frenchPage = true
                if (testing) android.util.Log.i("MT", "chapitre en VF : pas de traduction ($url)")
                return@evaluateJavascript
            }
            if (thenStart) start(false)
        }
    }

    /**
     * Le texte lu sur les images du chapitre est du français : c'est un chapitre en VF. La traduction s'arrête et ce qui en était affiché disparaît ; la page et son site
     * sont notés VF (dans la bibliothèque, et comme choix du site : le menu ⋮ du lecteur permet de le défaire) ; ce chapitre ne compte pas comme traduit.
     */
    private fun onImagesFrench(url: String, fr: Int, en: Int) {
        if (url != currentUrl) return      // page déjà quittée
        val site = siteOf(url)
        if (site != null && siteChoice(url) == null) graph.settingsStore.update { it.withVfChoice(site, true) }
        if (!ninja) {
            graph.library.setFrench(url, true)
            if (site != null) graph.library.setFrenchWhere({ siteOf(it) == site }, true)
            graph.library.forgetTranslation(url)
        }
        pageFrench = true
        baseDone = done; baseTotal = total; trackPending = 0
        stopWork(); active = false; showOverlays(false)
        frenchPage = true
        graph.journal.add(JSONObject().put("t", System.currentTimeMillis()).put("type", "vf").put("action", "texte des images en français").put("url", url).put("fr", fr).put("en", en))
        if (testing) android.util.Log.i("MT", "chapitre en VF reconnu à ses images ($fr mots français, $en anglais) : traduction arrêtée")
    }

    /** La traduction va vers le français : un chapitre en VF n'a rien à traduire. */
    private fun targetsFrench(): Boolean = graph.settingsStore.settings.target.code == "fr"

    /** Un chapitre en VF ne se traduit pas : la page ouverte est en français et la traduction va vers le français. */
    private fun vfBlocked(): Boolean = pageFrench == true && targetsFrench()

    /** Choix fait à la main pour le site de [url] (menu du lecteur) : vrai VF, faux pas VF, nul aucun. */
    private fun siteChoice(url: String): Boolean? = siteOf(url)?.let { graph.settingsStore.settings.vfChoice(it) }

    /** Ce que le site de [url] a déjà montré (pages de l'historique) : vrai s'il a été vu en français, faux s'il a été vu dans une autre langue, nul s'il est inconnu. */
    private fun siteSeen(url: String): Boolean? {
        if (ninja) return null
        val site = siteOf(url) ?: return null
        var other = false
        for (h in graph.library.library.history) {
            val f = h.french ?: continue
            if (siteOf(h.url) != site) continue
            if (f) return true else other = true
        }
        return if (other) false else null
    }

    /** Le site de [url] est en VF : choix fait à la main, sinon ce qu'il a déjà montré. */
    private fun siteVf(url: String): Boolean? = siteChoice(url) ?: siteSeen(url)

    /**
     * Marque le site de la page ouverte comme site de scans en VF (jamais traduit) ou comme site à traduire, à la main (menu du lecteur) : les pages déjà lues de ce site
     * suivent dans la bibliothèque, et la page ouverte s'arrête ou se traduit aussitôt.
     */
    fun setSiteVf(vf: Boolean) {
        val site = siteOf(currentUrl) ?: return
        graph.settingsStore.update { it.withVfChoice(site, vf) }
        if (!ninja) graph.library.setFrenchWhere({ siteOf(it) == site }, vf)
        pageFrench = vf
        if (vf && targetsFrench()) {
            if (active) { stopWork(); active = false; showOverlays(false) }
            frenchPage = translateOn
        } else {
            frenchPage = false
            if (translateOn && (testing || BrowsingLibrary.looksLikeChapter(currentUrl))) { showOverlays(true); start(false) }
        }
    }

    /**
     * « Ajouter les chapitres de cette œuvre » : relève dans la page ouverte (page de l'œuvre, ou menu des chapitres d'une page de chapitre) les liens vers les chapitres
     * de la même œuvre, et ajoute à la bibliothèque ceux qu'elle ne connaît pas (« Non lus »). [done] reçoit le nombre ajouté et le nombre trouvé (-1 : page illisible).
     */
    fun collectChapters(done: (added: Int, found: Int) -> Unit) {
        val wv = webView ?: return done(0, -1)
        val url = currentUrl
        wv.evaluateJavascript(app.manhwa.core.ChapterCatalog.COLLECT_JS) { r ->
            val parsed = parseLinks(r, url)
            if (parsed == null) { done(0, -1); return@evaluateJavascript }
            val found = app.manhwa.core.ChapterCatalog.pick(parsed.first, parsed.second, System.currentTimeMillis())
            // la page de l'œuvre, si elle n'est pas connue, est retenue au passage (raccourci de la fiche)
            if (!ninja) app.manhwa.core.ChapterCatalog.workPage(parsed.first, parsed.second, System.currentTimeMillis())?.let { w ->
                BrowsingLibrary.seriesKey(w.url)?.let { k -> if (!graph.library.library.hasWorkPage(k)) graph.library.setWorkPage(w) }
            }
            done(graph.library.addCatalog(found), found.size)
        }
    }

    /** Œuvre reconnue dans l'adresse de la page ouverte (le menu du lecteur propose alors d'en ajouter tous les chapitres). */
    val pageSeries: String? get() = if (currentUrl.startsWith("http")) app.manhwa.core.SeriesHint.fromUrl(currentUrl) else null

    /** Traduire pendant la lecture (bouton Original | Traduit) : réglage mémorisé entre les lancements. */
    val translateOn: Boolean get() = graph.settingsStore.settings.readTranslate || graph.settingsStore.settings.collectOnly

    private fun showOverlays(visible: Boolean) {
        overlaysVisible = visible
        webView?.evaluateJavascript("window.__mt&&(window.__mt.motion(${!graph.settingsStore.settings.reducedMotion}),window.__mt.setVisible($visible))", null)
    }

    /** Active ou désactive la traduction pendant la lecture. Désactivée : le travail en cours s'arrête et l'original réapparaît ; la page garde ses traductions en cache. */
    fun setTranslate(on: Boolean) {
        graph.settingsStore.update { it.copy(readTranslate = on) }
        if (on) {
            showOverlays(true)
            // chapitre en VF : la traduction est en marche pour la suite, cette page reste telle quelle (start le refuse et le dit)
            start(false)
        } else { stopWork(); active = false; showOverlays(false); frenchPage = false }
    }

    /** Appui sur le bouton Original | Traduit : traduit la page (puis les chapitres suivants), ou, si elle l'est déjà, revient à l'original. */
    fun onTranslateButton() {
        when {
            !translateOn -> setTranslate(true)
            vfBlocked() -> frenchPage = true   // chapitre en VF : rien à traduire (la pastille le redit)
            !active -> { showOverlays(true); start(false) }   // activé, mais cette page n'est pas traduite (ce n'est pas un chapitre) : on la traduit maintenant
            else -> setTranslate(false)
        }
    }

    fun clearOverlays() {
        webView?.evaluateJavascript("window.__mt&&window.__mt.clear()", null)
    }

    private fun resetSession() {
        trackTranslation(leaving = true)      // le chapitre quitté est noté tel qu'il est, avant que les compteurs repartent de zéro
        stopWork(); resetCounters(); skipped.clear(); active = false; overlaysVisible = true
        discardMode = false; discardedById.clear(); scanning.clear(); busyDisc.clear()
        eraser = false; fixRuns.clear(); refreshSoon.values.forEach { main.removeCallbacks(it) }; refreshSoon.clear()      // nouvelle page : la gomme se coupe, les redessins en attente de l'ancienne n'ont plus d'objet
        graph.gemma.resetContext()
    }

    private fun resetCounters() {
        total = 0; done = 0; failed = 0; noText = 0; lastError = null; finishedIds.clear()
        main.removeCallbacks(latchCheck); chapterDone = false; lateImages = 0; lateDismissed = 0
        main.removeCallbacks(trackRun); countersUrl = ""; baseDone = 0; baseTotal = 0; trackPending = 0; trackedAt = 0L
        vfFr.set(0); vfEn.set(0); vfFromImages = false
    }

    private fun stopWork() {
        queue.cancelAll()
        ocrTurns.forgetGiveUps(); renderTurns.forgetGiveUps()      // les identifiants des images repartent de zéro à la prochaine page : un ancien abandon d'attente ne vaut plus
        afterWork.clear()      // les gestes en attente d'un retraitement n'ont plus d'objet : la page est quittée ou le travail arrêté
        val lost: List<String>
        synchronized(backlog) {
            lost = submitted.filter { it !in finishedIds }
            backlog.clear(); submitted.clear()
        }
        // Les images qui attendaient ou étaient en cours sont perdues pour la collecte : la page les croit déjà données. Sans cela, après un passage sur « Original »
        // puis un retour sur « Traduit », elles n'étaient jamais redemandées (la barre de progression restait bloquée sous la moitié). On les fait oublier à la page :
        // elles seront redonnées au prochain départ, et retirées du total en attendant.
        if (lost.isNotEmpty()) {
            total = (total - lost.size).coerceAtLeast(done + failed)
            webView?.evaluateJavascript("window.__mt&&window.__mt.forget(${JSONArray(lost)})", null)
        }
    }

    /**
     * Page plus proche du lecteur que [priority] encore en route vers le moteur de traduction (téléchargement, assemblage, lecture du texte) : le moteur l'attend un instant
     * plutôt que de traduire d'abord des pages plus loin dans le chapitre. Les pages dont il a renoncé à attendre la fin ([ignore]) ne comptent plus.
     */
    private fun earlierPageComing(priority: Double, ignore: Set<String>): String? {
        for (id in queue.runningIds()) {
            if (id in ignore) continue
            val stage = runStage[id] ?: continue
            if (stage == "traduction" || stage == "affichage") continue
            val c = jobCand[id] ?: continue
            if (c.priorityAt(viewportY, viewportH) < priority) return id
        }
        return null
    }

    /**
     * Page plus proche du lecteur que [priority] encore en téléchargement ou en assemblage, ou arrivée à la porte de la lecture sans y être encore inscrite (et dont l'attente n'a pas été abandonnée,
     * [ignore]) : la lecture du texte (une page à la fois, 5 à 10 s) l'attend un instant (2 s au plus) au lieu de partir avec une page plus loin, dont le téléchargement a simplement fini quelques
     * centaines de millisecondes plus tôt. Plusieurs pages arrivent souvent au même instant (elles attendaient toutes la même initialisation) : sans ce dernier cas, celle qui prenait le verrou
     * la première passait devant, même si la première page du chapitre était juste derrière.
     */
    private fun earlierPageBeforeReading(priority: Int, ignore: Set<String>): String? {
        var found: String? = null
        val seen: StringBuilder? = if (testing) StringBuilder() else null
        for (id in queue.runningIds()) {
            val stage = runStage[id]
            val c = jobCand[id]
            if (seen != null) seen.append(' ').append(id).append('=').append(stage ?: "?").append('/').append(c?.priorityAt(viewportY, viewportH) ?: -1)
            if (found != null || id in ignore) continue
            if (stage == null || c == null) continue
            // « attente de la lecture du texte » compte aussi : une page plus proche, déjà annoncée à la porte mais pas encore inscrite (elle attend le verrou que l'appelant tient), serait sinon doublée
            if (stage != "téléchargement" && !stage.startsWith("assemblage") && stage != "attente de la lecture du texte") continue
            if (c.priorityAt(viewportY, viewportH) < priority) found = id
        }
        // tests automatiques : ce que la porte de lecture a vu (pour comprendre un ordre inattendu)
        if (seen != null) android.util.Log.i("MT", "ordre : lecture (priorité $priority) " + (if (found != null) "attend $found" else "passe") + " ; en route :" + seen)
        return found
    }

    /**
     * Page plus proche du lecteur dont la traduction vient d'arriver et qui n'a pas encore passé la porte d'affichage (elle finit son travail, ou attend le verrou à l'entrée) : l'affichage
     * (une page à la fois, 1 à 5 s) l'attend un instant (1 s au plus). Les pages d'un même groupe de traduction finissent en même temps : sans cela, c'est celle qui arrivait la première
     * à la porte qui s'affichait la première, pas celle que le lecteur attend.
     */
    private fun earlierPageBeforeDisplay(priority: Int, ignore: Set<String>): String? {
        for (id in queue.runningIds()) {
            if (id in ignore || id !in finishing) continue
            val c = jobCand[id] ?: continue
            if (c.priorityAt(viewportY, viewportH) < priority) return id
        }
        return null
    }

    private fun onCandidates(raw: String?) {
        if (raw.isNullOrBlank() || raw == "null") return
        val arr = try { JSONArray(raw) } catch (e: Exception) { lastError = "page : réponse du script illisible"; return }
        var added = 0
        synchronized(backlog) {
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                val pv = o.optJSONObject("prev"); val nx = o.optJSONObject("next")
                val c = Candidate(
                    o.getString("id"), o.getString("src"), o.getDouble("top"), o.getDouble("sy"),
                    height = o.optDouble("dh", 0.0), viewportH = o.optDouble("vh", 0.0), naturalH = o.optInt("h", 0),
                    prevId = pv?.optString("id")?.ifEmpty { null }, prevSrc = pv?.optString("src")?.ifEmpty { null }, prevH = pv?.optInt("h", 0) ?: 0, nextH = nx?.optInt("h", 0)?.takeIf { it > 0 },
                    index = o.optInt("n", -1),
                )
                if (submitted.add(c.id)) { backlog.add(c); added++ }
            }
            if (arr.length() > 0) { val last = arr.getJSONObject(arr.length() - 1); viewportY = last.optDouble("sy", viewportY); last.optDouble("vh", 0.0).takeIf { it > 0 }?.let { viewportH = it } }
            backlog.sortBy { it.priorityAt(viewportY, viewportH) }
        }
        total += added
        if (testing && arr.length() > 0) {
            val lots = StringBuilder()
            for (i in 0 until arr.length()) { val o = arr.getJSONObject(i); lots.append(' ').append(o.optString("id")).append("(n=").append(o.optInt("n", -1)).append(",haut=").append(o.optDouble("top", 0.0).toInt()).append(')') }
            android.util.Log.i("MT", "ordre : repérage$lots ; vue ${viewportY.toInt()}/${viewportH.toInt()} ; ajoutées $added")
        }
        pump()
        if (added == 0) maybeLatch()      // rien de nouveau à traduire : le chapitre est peut-être terminé
    }

    private fun pump() {
        synchronized(backlog) {
            queue.maxPending = if (thermalHot) 1 else graph.settingsStore.settings.maxPrefetchPages + 1
            queue.maxExpress = if (thermalHot) 0 else 2
            ensureWatchdog()
            backlog.sortBy { it.priorityAt(viewportY, viewportH) }
            while (backlog.isNotEmpty()) {
                val c = backlog.first()
                // la priorité est relue à chaque choix : on traite ce que le lecteur regarde maintenant, pas ce qui était proche au repérage de l'image
                jobCand[c.id] = c
                if (queue.submit(PageJob(c.id, c.priorityAt(viewportY, viewportH), { c.priorityAt(viewportY, viewportH) }) { cancelled -> process(c, cancelled) })) backlog.removeAt(0) else { jobCand.remove(c.id); break }
            }
        }
    }

    private fun process(c: Candidate, cancelled: () -> Boolean, fix: Boolean = false): PageOutcome {
        // retraitement demandé après coup (suppression, correction…) : si un plus récent démarre pendant que celui-ci travaille encore, c'est lui qui redessine la page (celui-ci ne verrait pas les derniers gestes)
        val fixRun = if (fix) (fixRuns.merge(c.id, 1L) { a, b -> a + b } ?: 0L) else 0L
        fun staleFix() = fix && fixRuns[c.id] != fixRun
        val pageUrl = currentUrl
        val pageSeries = BrowsingLibrary.seriesKey(pageUrl)
        val seriesMem = try { pageSeries?.let { graph.seriesMemory.get(it) } } catch (_: Throwable) { null }
        BatchContext.cancelled.set(cancelled); BatchContext.order.set(c.top); BatchContext.priority.set { c.priorityAt(viewportY, viewportH) }; BatchContext.lastBatch.remove(); BatchContext.lastDetail.remove()
        // retraitement après une correction : l'image et sa fenêtre de jonction sont déjà en mémoire, on ne retélécharge rien (un site qui refuse un second téléchargement, ou une
        // connexion coupée, faisait perdre la correction sans rien afficher)
        val reuse: WorkInfo? = if (fix) workInfo(c.id)?.takeIf { it.imageSrc == c.src && it.orig != null } else null
        runStage[c.id] = if (reuse != null) "préparation" else "téléchargement"
        val bytes = reuse?.orig ?: try { fetch(c, pageUrl) } catch (e: Exception) {
            val f = PageOutcome.Failed("image", e.message ?: "téléchargement impossible")
            if (testing) logForTest(c, f, null, null, 0)
            return f
        }
        if (cancelled()) return PageOutcome.Failed("annulé", "")
        // image que l'utilisateur ne veut jamais voir traduite (bandeau de début ou de fin de chapitre) : ni lecture ni traduction, et la traduction qu'elle portait est retirée
        val ignoreRules = graph.ignored.rules
        if (ignoreRules.images.isNotEmpty()) {
            val hit = ignoreRules.imageMatch(sha256Hex(bytes), app.manhwa.ImagePrint.of(bytes))
            if (hit != null) {
                candidatesById[c.id] = c; skipped[c.id] = hit
                if (!cancelled()) sendOverlay(c.id, JSONObject().put("w", hit.width).put("h", hit.height).put("patches", JSONArray()))
                return PageOutcome.NoText(hit.width, hit.height)
            }
        }
        skipped.remove(c.id)
        val s = graph.settingsStore.settings
        val t0 = System.currentTimeMillis()
        // jonction avec l'image du dessus : l'image est traitée avec le bas de celle du dessus collé au-dessus d'elle, pour lire en entier un texte que le découpage a coupé en deux ;
        // chaque texte n'est traduit que par une des deux images (voir Seams.owns)
        synchronized(recentBytes) { recentBytes[c.src] = bytes }
        val imageH = if (c.naturalH > 0) c.naturalH else boundsHeight(bytes)
        val nextTakes = !testNoSeam && Seams.nextTakesOver(c.nextH)
        // (une image ignorée du dessus, bandeau de début de chapitre par exemple, ne sert pas de contexte : son texte ne doit pas être lu avec la page)
        val ctxWanted = if (testNoSeam || c.prevSrc == null || c.prevId == null || c.prevId?.let { skipped.containsKey(it) } == true) 0 else Seams.windowContext(imageH, c.prevH.takeIf { it > 0 })
        val window: SeamWindow? = if (reuse != null) reuse.seam else if (ctxWanted > 0) {
            runStage[c.id] = "assemblage avec l'image du dessus"
            val prevSrc = c.prevSrc!!; val prevId = c.prevId!!
            val prevBytes = synchronized(recentBytes) { recentBytes[prevSrc] }
                ?: try { fetchImage(prevId, prevSrc, pageUrl).also { b -> synchronized(recentBytes) { recentBytes[prevSrc] = b } } } catch (_: Exception) { null }
            if (prevBytes != null) SeamWindows.build(bytes, prevBytes, ctxWanted) else null
        } else null
        val workBytes = window?.bytes ?: bytes
        val ctxH = window?.ctxH ?: 0
        val seamTag = if (ctxH > 0 || nextTakes) "+sm$ctxH" + (if (nextTakes) "n" else "") else ""
        // mode collecte « texte seulement » : la lecture se fait comme d'habitude, mais rien n'est traduit (le texte lu est recopié tel quel) ; Gemma ne sert pas du tout
        val ocrOnly = s.collectOnly && s.collectOcrOnly
        val spec = if (ocrOnly) null else LlmModels.specFor(s.engine)
        val translator: TranslationEngine = if (ocrOnly) TranslationEngine { texts, _, _ -> texts } else if (spec == null) (if (testBatch) graph.mlkitBatch.also { it.holdBack = { p, ignore -> earlierPageComing(p, ignore) } } else MlKitTranslation(graph.models))
        else graph.gemmaBatch.also { it.holdBack = { p, ignore -> earlierPageComing(p, ignore) } }
        val enhanced = s.enhancedOcr && graph.paddleModels.available
        val ocrEngine = CombinedOcr(s.source, MlKitOcr(s.source), if (enhanced) graph.paddle else null, Lexicon.get(ctx), parallel = !thermalHot, names = { graph.gemma.chapterNames() })
        val rereadOn = spec != null && s.source.code == "en" && graph.blockReader.available
        // « pp6 » : pp5 + signes japonais lus à la place de lettres remis en lettres (« IしEA »), noms du chapitre mal lus corrigés, noms courts appris, accords tu/vous et genre du narrateur contrôlés à la traduction : clé distincte, pour ne pas reprendre d'anciennes traductions
        // « pp5 » : lecture des lignes inclinées sur recadrage redressé + réparation du texte lu de la version 3 (« ... » mal lus, apostrophes perdues, parasites, guillemets et « ... » lus « 99 88 », crochet parasite) + croisement des deux lecteurs anglais et de ML Kit mot par mot avec le dictionnaire, relecture élargie des lignes douteuses, ponctuation finale et « I » de début coupés par la boîte retrouvés ; « rr » : relecture des textes douteux par Gemma (résultats différents, cache à part)
        // onomatopées laissées telles quelles (anglais) : clé de cache distincte, pour ne pas reprendre d'anciens résultats où elles étaient traduites
        val skipSfx = !s.translateSfx && s.source.code != "ja" && s.source.code != "ko" && s.source.code != "zh"
        // relecture (seconde passe de Gemma) : une page traduite sans elle n'est pas reprise du cache quand on l'active, et inversement
        val refineTag = if (spec != null && s.refinePass) "+rl1" else ""
        // « al2 » : réponses de Gemma relues dans l'ordre (dizaine perdue, ligne sautée replacée), phrases coupées signalées (23/11) : clé distincte, pour ne pas reprendre d'anciennes
        // traductions décalées d'une bulle
        val alignTag = if (spec != null) "+al2" else ""
        val engineId = (if (ocrOnly) "ocr-seul" else if (spec == null) MlKitTranslation.ID else GemmaTranslator.engineId(spec)) + (if (enhanced) "+pp6" else "") + (if (rereadOn) "+rr1" else "") + (if (skipSfx) "+sfx0" else "") + refineTag + alignTag + seamTag
        var debug: DebugInfo? = null
        val lexicon = Lexicon.get(ctx)
        candidatesById[c.id] = c
        keysById[c.id] = CacheKey(sha256Hex(workBytes), s.source.code, s.target.code, engineId)
        // le cache avait-il cette page AVANT ce passage ? (relevé ici : après la traduction, la page vient d'y être rangée et le journal disait toujours « oui »)
        cacheHadById[c.id] = try { !graph.cache.isolated && graph.cache.hasFile(keysById[c.id]!!.id) } catch (_: Throwable) { false }
        // durées mesurées pour le journal : lecture du texte, traduction (le rendu est mesuré plus bas)
        val stages = LongArray(3)
        stageInfo[c.id] = stages
        // une seule lecture du texte à la fois (elle occupe déjà tous les cœurs) ; pendant ce temps l'autre page peut attendre sa traduction ou s'afficher
        val timedOcr = OcrEngine { b ->
            runStage[c.id] = "attente de la lecture du texte"
            val tGate = SystemClock.uptimeMillis()
            if (testing) android.util.Log.i("MT", "ordre : ${c.id} arrive à la lecture du texte (priorité ${c.priorityAt(viewportY, viewportH)})")
            // les pages qui attendent leur tour passent dans l'ordre de lecture (la plus proche du lecteur d'abord), pas dans un ordre quelconque
            ocrTurns.run({ c.priorityAt(viewportY, viewportH) }) {
                synchronized(ocrLock) {
                    runStage[c.id] = "lecture du texte"
                    if (testing) android.util.Log.i("MT", "ordre : ${c.id} lit le texte (attente ${SystemClock.uptimeMillis() - tGate} ms)")
                    val t = SystemClock.uptimeMillis()
                    try { ocrEngine.recognize(b).also { pageNotes[c.id] = StringBuilder(OcrDebug.note); pageTiming[c.id] = OcrDebug.timing } } finally { stages[0] += SystemClock.uptimeMillis() - t }
                }
            }
        }
        val timedTr = TimedTranslator(translator, { stages[1] += it }, enter = { runStage[c.id] = "traduction"; finishing.remove(c.id) }, leave = { finishing.add(c.id) })
        val pipeline = PagePipeline(
            graph.cache, timedOcr, timedTr, engineId,
            glossary = { graph.glossary.current(pageSeries) },
            useCache = !s.diagnostic && !s.collectOnly && (!testing || testCache), // en diagnostic on veut voir la détection réelle, pas un résultat en cache
            debugSink = { debug = it },
            // l'anglais est lu par OCR avec beaucoup de bruit : on écarte filigranes et débris, puis on répare mots collés et chiffres parasites
            // un texte libre sans zone du détecteur est écarté s'il ne contient aucun mot reconnu, même en gros lettrage (décor lu comme du texte : « IC », « RIC », « PY »)
            junk = junkRule(c, s, lexicon),
            fragment = fragmentRule(s, lexicon),
            isSfx = { t, kind, rel -> skipSfx && Onomatopoeia.isSfx(t, kind, rel, lexicon) },
            // lettres que le lettrage de l'œuvre fait lire de travers (« P » pour « D » dans tout un chapitre) : apprises au fil des pages, corrigées avant le reste de la réparation ;
            // noms coupés par la lecture (« PEN ELOPE ») recollés d'après les noms de l'œuvre et de son synopsis
            repair = { t ->
                try { OcrRepair.repairWithSeries(t, lexicon, graph.gemma.chapterNames(), seriesMem, graph.gemma.seriesPremise) } catch (e: Throwable) { t }
            },
            junkTail = { t -> try { OcrRepair.junkTail(t, lexicon) } catch (e: Throwable) { "" } },
            reader = if (rereadOn) graph.blockReader else null,
            // part de vrais mots anglais (noms propres du chapitre compris) : repère les lectures absurdes et vérifie les relectures
            plausibility = { t -> try { val names = graph.gemma.chapterNames(); OcrMerge.plausibility(t, lexicon, names) } catch (e: Throwable) { 1f } },
            log = { msg -> pageNotes.getOrPut(c.id) { StringBuilder() }.let { if (it.length < 3000) it.append(" [").append(msg).append("]") }; android.util.Log.i("MT", msg) },
            owns = { b -> !(ctxH > 0 || nextTakes) || Seams.owns(b.box, b.container, b.zone, ctxH, imageH, nextTakes) },
            discardSink = { list -> discardedById[c.id] = list },
        )
        val out = pipeline.process(workBytes, s.source.code, s.target.code)
        if (out is PageOutcome.Done && out.refreshed > 0) testRefreshed.addAndGet(out.refreshed)
        // filet : le texte lu sur les images est du français (chapitre VF que la langue du site n'a pas trahi) : la traduction s'arrête, rien ne se dessine, le site est retenu
        // comme VF ; sauf si l'on a dit à la main que ce site n'est pas en VF
        if (out is PageOutcome.Done && !vfFromImages && s.target.code == "fr" && s.source.code !in setOf("ja", "ko", "zh", "fr") && siteChoice(pageUrl) != false) {
            val (f, e) = app.manhwa.core.PageLanguage.talkCounts(out.result.blocks.joinToString(" ") { it.source })
            val fr = vfFr.addAndGet(f); val en = vfEn.addAndGet(e)
            if (app.manhwa.core.PageLanguage.imagesFrench(fr, en)) { vfFromImages = true; val u = pageUrl; main.post { onImagesFrench(u, fr, en) } }
        }
        seriesMem?.let { graph.seriesMemory.saveSoon(it) }
        // noms qui reviennent d'une page à l'autre : proposés dans le glossaire de l'œuvre (anglais seulement, le lexique est anglais)
        if (out is PageOutcome.Done && s.source.code != "ja" && s.source.code != "ko" && s.source.code != "zh") {
            if (!ninja) try { synchronized(graph.names) { graph.names.observe(pageSeries, c.id, out.result.blocks.map { it.source }, lexicon) } } catch (_: Throwable) {}
        }
        // corrections manuelles de l'utilisateur (zone, texte, position, taille, police) : réappliquées à chaque affichage, indépendamment du cache
        val imageKey = sha256Hex(bytes)
        // une page où rien n'a été détecté garde aussi sa fenêtre : on peut y ajouter un texte à la main
        val basePage: PageResult? = when (out) {
            is PageOutcome.Done -> out.result
            is PageOutcome.NoText -> PageResult(out.imageWidth, out.imageHeight, emptyList())
            else -> null
        }
        // textes ignorés (dans cette œuvre ou partout) : même effet qu'une suppression, sans rien écrire dans les corrections ni toucher au résultat en cache ; la règle se retire à tout moment
        val ignoreEdits = if (basePage != null && ignoreRules.texts.isNotEmpty()) {
            basePage.blocks.filter { ignoreRules.textIgnored(pageSeries, it.source) }.map { b -> BlockEdit(IGNORE_EDIT_PREFIX + b.id, EditKind.ADJUST, imageRect(b.box, ctxH), b.source, hidden = true) }
        } else emptyList()
        // les corrections sont relues juste avant le dessin (voir plus bas) : une correction enregistrée pendant que la page attendait son tour d'affichage est prise en compte,
        // au lieu de dessiner la page avec l'état d'avant (deux retraitements de la même image ne peuvent plus s'écraser l'un l'autre avec une version périmée)
        fun editsNow(): List<BlockEdit> = graph.edits.forImage(imageKey) + ignoreEdits
        fun applyEdits(list: List<BlockEdit>): EditApplier.Applied? = if (basePage != null) try { EditApplier.apply(basePage, list, ctxH.toFloat()) } catch (e: Throwable) { null } else null
        var usedEdits = editsNow()
        var applied: EditApplier.Applied? = applyEdits(usedEdits)
        fun remember() {
            val a = applied
            if (basePage != null && !staleFix()) synchronized(workInfos) {
                workInfos[c.id] = WorkInfo(c.id, c.src, imageKey, workBytes, ctxH, basePage, a ?: EditApplier.Applied(basePage, emptyMap(), emptyList(), emptyMap()), pageSeries, bytes, window)
            }
        }
        remember()
        var overlayForLog: JSONObject? = null
        var overlayUpForLog: JSONObject? = null
        BatchContext.lastBatch.get()?.let { batchInfo[c.id] = it }
        BatchContext.lastDetail.get()?.let { batchDetail[c.id] = it }
        runStage[c.id] = "affichage"; finishing.add(c.id)
        // le journal (diagnostic) ne fait jamais échouer une page traduite : le 07/12, un motif refusé par Android dans un contrôle noté au journal faisait échouer toutes les pages
        if (out is PageOutcome.Done && !out.fromCache) try { journalPage(c, pageUrl, engineId, s.target.code, out, System.currentTimeMillis() - t0) } catch (e: Throwable) { android.util.Log.w("MT", "journal de la page : $e") }
        if (!cancelled() && !staleFix() && !s.collectOnly && !vfFromImages) {      // mode collecte : rien n'est dessiné ni effacé ; chapitre VF : rien non plus
            val tRender = SystemClock.uptimeMillis()
            val ai0 = graph.lama.runs.get(); val aiMs0 = graph.lama.busyMs.get(); val aiFail0 = graph.lama.fails.get()
            if (testing) android.util.Log.i("MT", "ordre : ${c.id} arrive à l'affichage (priorité ${c.priorityAt(viewportY, viewportH)})")
            // dessin repris tel quel s'il a déjà été fait avec exactement les mêmes données (page réaffichée : voir RenderCache) ; sinon dessiné, puis mis de côté
            var renderHit = false
            fun drawPage(page: PageResult, map: Map<Int, RenderEdit>): JSONObject {
                val tDraw = SystemClock.uptimeMillis()
                val parts = if (debug == null && !s.diagnostic) renderParts(keysById[c.id], page, usedEdits, s, pageSeries) else null
                val key = parts?.let { RenderCache.key(it) }
                if (key != null) graph.renderCache.get(key)?.let { e ->
                    try {
                        val j = JSONObject(e.payload); graph.fontMemory.replay(e.tape); renderHit = true
                        if (testing) drawInfo[c.id] = "repris ${SystemClock.uptimeMillis() - tDraw} ms"
                        return j
                    } catch (_: Throwable) {}
                }
                if (testing && parts != null) renderMissDiag(keysById[c.id], parts, c.id)
                val fails0 = graph.lama.fails.get()
                val (j, tape) = graph.fontMemory.recording { PageRenderer.render(fonts, workBytes, page, s, debug, graph.fontMemory, pageSeries, map, seriesFonts = graph.seriesFonts) }
                // un effacement par IA qui a échoué (mémoire, modèle) n'est pas gardé : la prochaine fois, la page sera redessinée, peut-être avec lui
                val kept = key != null && graph.lama.fails.get() == fails0
                if (kept) graph.renderCache.put(key!!, RenderCache.Entry(j.toString(), tape))
                if (testing) drawInfo[c.id] = "dessiné ${SystemClock.uptimeMillis() - tDraw} ms" + (if (kept) "" else " (non gardé)")
                return j
            }
            val json = renderTurns.run({ c.priorityAt(viewportY, viewportH) }) { finishing.remove(c.id); if (testing) android.util.Log.i("MT", "ordre : ${c.id} s'affiche (attente ${SystemClock.uptimeMillis() - tRender} ms)"); synchronized(renderLock) {
                var round = 0
                var drawn: JSONObject?
                do {
                    // corrections relues au moment de dessiner ; si l'une d'elles change pendant le dessin (enregistrée entre-temps), on redessine une fois avec la dernière
                    val now = editsNow()
                    if (round > 0 || now != usedEdits) { usedEdits = now; applied = applyEdits(now); remember() }
                    val a = applied
                    drawn = when {
                        out is PageOutcome.Done -> drawPage(a?.page ?: out.result, a?.render ?: emptyMap())
                        // page sans texte détecté mais avec des textes ajoutés à la main
                        out is PageOutcome.NoText && a != null && a.page.blocks.isNotEmpty() -> drawPage(a.page, a.render)
                        s.diagnostic && debug != null -> OverlayBuilder.debugOnly(debug!!)
                        else -> null
                    }
                    round++
                } while (round < 2 && drawn != null && editsNow() != usedEdits)
                drawn
            } }
            stages[2] = SystemClock.uptimeMillis() - tRender
            val aiN = graph.lama.runs.get() - ai0; val aiF = graph.lama.fails.get() - aiFail0
            if (aiN > 0 || aiF > 0) aiInfo[c.id] = "$aiN texte(s), ${graph.lama.busyMs.get() - aiMs0} ms" + (if (aiF > 0) ", $aiF échec(s) : ${graph.lama.lastError}" else "") else aiInfo.remove(c.id)
            // corrections de cette page qui n'ont retrouvé aucun texte : elles ne s'affichent pas ; on le note au journal, et la correction qui vient d'être enregistrée le dit à l'écran
            val lost = applied?.lost(usedEdits.filter { !it.id.startsWith(IGNORE_EDIT_PREFIX) }) ?: emptyList()
            if (lost.isNotEmpty()) {
                if (lostEntries.incrementAndGet() <= 40) graph.journal.add(
                    JSONObject().put("t", System.currentTimeMillis()).put("type", "editlost").put("img", c.id).put("fix", fix)
                        .put("edits", JSONArray(lost.map { e -> JSONObject().put("id", e.id).put("src", e.matchSource.take(40)).put("tr", (e.translation ?: "").take(40)) })),
                )
                val watch = watchedEdit
                if (fix && watch != null && lost.any { it.id == watch }) { watchedEdit = null; main.post { showUndo("La correction n'a trouvé aucun texte à cet endroit", "Réessayer") { reprocess(c.id) } } }
            }
            json?.optJSONArray("blocks")?.let { arr ->
                val m = HashMap<Int, String>()
                val st = HashMap<Int, FloatArray>()
                for (i in 0 until arr.length()) {
                    val r = arr.getJSONObject(i); if (!r.has("bid")) continue
                    m[r.getInt("bid")] = r.optString("family")
                    r.optJSONArray("style")?.let { a -> st[r.getInt("bid")] = FloatArray(a.length()) { a.optDouble(it).toFloat() } }
                }
                fontByBlock[c.id] = m; styleByBlock[c.id] = st
            }
            var own = json; var up: JSONObject? = null
            if (json != null && window != null && (out is PageOutcome.Done || out is PageOutcome.NoText)) {
                // la superposition couvre la fenêtre : la partie sous la jonction se pose sur cette image, celle au-dessus sur l'image du dessus
                val sp = SeamOverlay.split(json, window.ctxH, window.width, window.imageH, c.prevH, c.prevId!!)
                own = sp.own; up = sp.up
            }
            if (own != null) sendOverlay(c.id, own)
            if (up != null) { sendOverlay(c.id + "~up", up, c.prevId); upSent.add(c.id) }
            // la partie posée sur l'image du dessus n'existe plus (texte corrigé, déplacé ou supprimé) : l'ancienne ne doit pas rester affichée
            else if (window != null && c.prevId != null && upSent.remove(c.id)) sendOverlay(c.id + "~up", JSONObject().put("w", window.width).put("h", kotlin.math.max(1, c.prevH)).put("patches", JSONArray()), c.prevId)
            if (basePage != null) main.post { refreshDiscards(c.id) }
            overlayForLog = own; overlayUpForLog = up
            if (own != null && out is PageOutcome.Done) journalLayout(c, pageUrl, out, own, renderHit)
        }
        if (testing) logForTest(c, out, debug, overlayForLog, System.currentTimeMillis() - t0, if (window != null) window.width to window.imageH else null, overlayUpForLog)
        // les informations propres à cette page ne servent plus
        pageNotes.remove(c.id); pageTiming.remove(c.id); batchInfo.remove(c.id); batchDetail.remove(c.id); fetchInfo.remove(c.id); stageInfo.remove(c.id)
        return out
    }

    /**
     * Clé du dessin d'une page (voir RenderCache) : tout ce dont il dépend. L'image, les langues et le moteur ([k]) ; la page telle qu'elle sera dessinée (textes,
     * zones, après corrections) et les corrections elles-mêmes (position, police, zone d'effacement…) ; les réglages du dessin ; l'œuvre (mémoire des polices) ;
     * l'effacement par IA (réglage et modèle installé) ; le dictionnaire ; le numéro de version de l'application (le code du dessin change d'une version à l'autre).
     */
    private fun renderParts(k: CacheKey?, page: PageResult, edits: List<BlockEdit>, s: AppSettings, series: String?): List<String>? {
        if (k == null) return null
        val ai = if (s.aiErase) (graph.inpaintPack.modelIfReady()?.length() ?: 0L) else -1L
        return listOf(
            "rc1", BuildConfig.BUILD_NUMBER.toString(), k.id, ResultCache.encode(page), edits.joinToString("\u0001") { EditsCodec.encode(it) },
            s.renderSignature(), (series ?: "") + "|" + graph.seriesFonts.signature(series), "ai=$ai", "lex=${Lexicon.peek() != null}",
        )
    }

    /**
     * Tests automatiques : une page dont la traduction est reprise mais pas le dessin dit au journal quelle partie de la clé a changé depuis son dernier dessin
     * (parties gardées à côté, par image : version, image, page, corrections, réglages, œuvre, effacement par IA, dictionnaire).
     */
    private fun renderMissDiag(k: CacheKey?, parts: List<String>, id: String) {
        if (k == null) return
        try {
            val dir = java.io.File(ctx.filesDir, "render-diag").apply { mkdirs() }
            val f = java.io.File(dir, sha256Hex(k.id.toByteArray()).take(24) + ".parts")
            val names = listOf("format", "version", "image", "page", "corrections", "réglages", "œuvre", "effacement IA", "dictionnaire")
            if (f.exists()) {
                val old = f.readText().split("\u0002")
                val diff = parts.indices.filter { it >= old.size || old[it] != parts[it] }
                val detail = diff.firstOrNull()?.let { i ->
                    val a = old.getOrElse(i) { "" }.lines(); val b = parts[i].lines()
                    val la = a.firstOrNull { it !in b } ?: ""; val lb = b.firstOrNull { it !in a } ?: ""
                    " — avant : « ${la.take(240)} » ; maintenant : « ${lb.take(240)} »"
                } ?: ""
                android.util.Log.i("MT", "dessin : $id non repris, parties changées : ${diff.joinToString { names.getOrElse(it) { "$it" } }}$detail")
            }
            f.writeText(parts.joinToString("\u0002"))
        } catch (_: Throwable) {}
    }

    /**
     * Géométrie du rendu de chaque bloc (texte d'origine, zone détectée, bulle, mode d'effacement, taille, lignes) : permet de rejouer à l'identique un défaut
     * d'affichage signalé avec le journal, sans l'image.
     */
    private fun journalLayout(c: Candidate, pageUrl: String, out: PageOutcome.Done, json: JSONObject, reused: Boolean) {
        try {
            val rep = json.optJSONArray("blocks") ?: return
            val blocks = JSONArray()
            for (i in 0 until rep.length()) {
                val r = rep.getJSONObject(i)
                blocks.put(
                    JSONObject().put("t", r.optString("t").replace('\n', ' ').take(40)).put("kind", r.optString("kind")).put("mode", r.optString("mode"))
                        .put("fs", Math.round(r.optDouble("fs") * 10) / 10.0).put("lines", r.optInt("lines")).put("fits", r.optBoolean("fits")).put("shape", r.optBoolean("shape"))
                        .put("bubbleOk", r.optBoolean("bubbleOk")).put("rectBubble", r.optBoolean("rectBubble")).put("erase", r.optInt("erase")).put("lay", r.optString("lay"))
                        .put("family", r.optString("family")).put("fontInfo", r.optString("fontInfo")).put("fg", r.optString("fg")).put("orig", r.opt("orig")).put("cont", r.opt("cont")).put("zone", r.opt("zoneBox"))
                        .put("out", JSONArray(listOf("x", "y", "w", "h").map { k -> Math.round(r.optDouble(k)) }))
                        .apply { r.optString("edit").takeIf { it.isNotEmpty() }?.let { put("edit", it) } },
                )
            }
            graph.journal.add(JSONObject().put("t", System.currentTimeMillis()).put("type", "layout").put("url", pageUrl).put("img", c.id).put("renderMs", stageInfo[c.id]?.get(2) ?: 0L).put("aiErase", aiInfo[c.id] ?: "").put("w", out.result.imageWidth).put("h", out.result.imageHeight).put("skipped", json.optInt("skipped"))
                .apply { if (reused) put("reused", true) }.put("blocks", blocks))
        } catch (_: Throwable) {}
    }

    /** Ajoute la page au journal de traduction : texte lu, traduction et problèmes détectés par les contrôles automatiques. */
    private fun journalPage(c: Candidate, pageUrl: String, engineId: String, target: String, out: PageOutcome.Done, ms: Long) {
        val blocks = JSONArray()
        val ocrOnly = engineId.startsWith("ocr-seul")
        out.result.blocks.forEach { b ->
            // texte seulement : pas de traduction à noter ni à contrôler
            if (ocrOnly) { blocks.put(JSONObject().put("src", b.source).put("rep", b.repaired).put("k", b.kind)); return@forEach }
            blocks.put(
                JSONObject().put("src", b.source).put("rep", b.repaired).put("tr", b.translated).put("k", b.kind)
                    .put("p", JSONArray(TranslationChecks.problems(b.repaired.ifEmpty { b.source }, b.translated, target).map { it.code })),
            )
        }
        // image déjà traduite : depuis quand, sous quelle clé, et si sa page rangée existe encore (la raison d'une retraduction se lit dans le journal)
        val seenBefore = try {
            keysById[c.id]?.takeIf { !graph.cache.isolated }?.let { key ->
                val pk = app.manhwa.core.TranslationSeen.pageKey(pageUrl, c.id)
                val desc = "${key.source}|${key.engineId}|${key.imageHash.take(12)}"
                val now = System.currentTimeMillis()
                val prev = graph.seen.lookup(pk)
                graph.seen.record(pk, key.id, desc, now)
                prev?.let { p ->
                    // « rangeeAvant » : la page de cette clé était dans le cache avant ce passage (vrai avec la même clé : le cache n'a pas servi, à chercher pourquoi)
                    JSONObject().put("h", Math.round((now - p.time) / 360_000.0) / 10.0).put("memeCle", p.keyId == key.id)
                        .put("rangeeAvant", if (p.keyId == key.id) (cacheHadById[c.id] ?: false) else graph.cache.hasFile(p.keyId))
                        .apply { if (p.keyId != key.id) put("avant", p.desc).put("maintenant", desc) }
                }
            }
        } catch (_: Throwable) { null }
        graph.journal.add(
            JSONObject().put("t", System.currentTimeMillis()).put("type", "page").put("url", pageUrl).put("series", app.manhwa.core.SeriesHint.fromUrl(pageUrl) ?: "")
                .apply { if (seenBefore != null) put("dejaTraduite", seenBefore) }
                .put("memory", try { graph.gemma.core.series?.let { m -> synchronized(m) { m.summary() } } ?: "" } catch (_: Throwable) { "" })
                .put("engine", engineId).put("img", c.id).put("w", out.result.imageWidth).put("h", out.result.imageHeight).put("ms", ms)
                .put("fetch", fetchInfo[c.id]?.first ?: "").put("fetchMs", fetchInfo[c.id]?.second ?: 0L).put("fetchWhy", fetchInfo[c.id]?.third ?: "")
                .put("ocrMs", stageInfo[c.id]?.get(0) ?: 0L).put("trMs", stageInfo[c.id]?.get(1) ?: 0L).put("ocrT", pageTiming[c.id] ?: "").put("batch", batchInfo[c.id]?.first ?: 0).put("trEngineMs", batchInfo[c.id]?.second ?: 0L).put("engineDetail", batchDetail[c.id] ?: "").put("sys", diag())
                .put("backend", graph.gemma.backendLabel).put("gpuSetting", graph.settingsStore.settings.useGpu).put("gpuPrio", GpuPriority.summary())
                .put("dbg", (pageNotes[c.id]?.toString() ?: "").takeLast(1500)).put("blocks", blocks),
        )
    }

    // ---------- éditeur de correction d'un texte ----------

    /** Texte lu dans une zone dessinée, sa traduction et la géométrie de ses lignes (coordonnées de la fenêtre traitée). */
    class RegionRead(val source: String, val translation: String, val lineBoxes: List<CRect>, val lineTexts: List<String>, val vertical: Boolean, val lineHeight: Float)

    /** Bloc en cours de correction : page traitée, bloc visé (dans la page corrigée), correction déjà enregistrée pour lui, nom de l'œuvre. */
    class EditSession(val info: WorkInfo, val block: TranslatedBlock, val existing: BlockEdit?, val seriesName: String?, val isNew: Boolean = false, val startWipe: Boolean = false)

    /** Aperçu en direct : couches d'effacement et de texte du bloc, mises en page avec la correction en cours. À recycler après usage. */
    class EditPreview(val sink: LayerSink)

    /** Champs saisis dans l'éditeur (coordonnées de la fenêtre traitée). */
    class EditFields(
        val src: String, val translation: String, val hidden: Boolean, val region: UserRegion?, val zoneChanged: Boolean, val read: RegionRead?,
        val dx: Float, val dy: Float, val scale: Float, val fontId: String?, val precise: Boolean = false,
        /** Centre posé à la main pour le texte traduit (voir BlockEdit.anchorX) ; null : pas de position choisie. */
        val anchorX: Float? = null, val anchorY: Float? = null,
        /** Mise en forme (alignement, lignes, interligne, casse, rotation), apparence (couleur, contour, lueur) et effacement de toute la zone. */
        val format: TextFormat = TextFormat(), val look: TextLook = TextLook(), val wipe: Boolean = false,
    )

    /** Police de la bibliothèque (aperçu des polices dans l'éditeur). */
    fun typeface(id: String): android.graphics.Typeface = fonts.family(id)

    /** Police retenue par le dernier rendu de chaque bloc (page → bloc → police) : l'aperçu de l'éditeur montre la même que la page. */
    private val fontByBlock = ConcurrentHashMap<String, Map<Int, String>>()
    /** Style de lettrage mesuré de chaque bloc au dernier dessin (point de l'espace de style commun) : la police choisie à la main peut valoir pour tout ce style dans l'œuvre. */
    private val styleByBlock = ConcurrentHashMap<String, Map<Int, FloatArray>>()

    /** Ouvre l'éditeur sur un texte ; si la page n'est plus en mémoire, elle est d'abord retraitée (résultat en cache : quelques secondes). */
    fun openEdit(t: EditTarget) {
        val id = t.imageId.removeSuffix("~up")      // la partie d'un texte posée sur l'image du dessus a été traitée par cette image-ci
        val tt = t.copy(imageId = id)
        needWork(id) { editTarget = tt }
    }

    fun editSession(t: EditTarget): EditSession? {
        val info = workInfo(t.imageId) ?: return null
        val name = currentSeriesKey?.let { graph.library.library.titleOf(currentUrl) ?: it }
        if (t.bid == NEW_BLOCK_ID || t.bid == NEW_WIPE_ID) {
            // texte à ajouter (ou zone à effacer) : rectangle de départ autour du point touché (coordonnées de l'image, décalées du contexte de la fenêtre)
            val iw = info.result.imageWidth.toFloat(); val ih = info.result.imageHeight.toFloat()
            val w = (iw * 0.45f).coerceIn(160f, 520f).coerceAtMost(iw); val h = kotlin.math.min(130f, ih)
            val cx = (if (t.x >= 0f) t.x else iw / 2f); val cy = (if (t.y >= 0f) t.y else ih / 2f) + info.ctxH
            val l = (cx - w / 2f).coerceIn(0f, kotlin.math.max(0f, iw - w)); val tp = (cy - h / 2f).coerceIn(0f, kotlin.math.max(0f, ih - h))
            val box = CRect(l, tp, kotlin.math.min(iw, l + w), kotlin.math.min(ih, tp + h))
            return EditSession(info, TranslatedBlock(NEW_BLOCK_ID, box, "", "", false, 40f, emptyList(), emptyList()), null, name, isNew = true, startWipe = t.bid == NEW_WIPE_ID)
        }
        val b = info.applied.page.blocks.firstOrNull { it.id == t.bid } ?: return null
        return EditSession(info, b, info.applied.editByBlock[b.id]?.takeUnless { it.id.startsWith(IGNORE_EDIT_PREFIX) }, name)
    }

    /** Police automatique du bloc, telle que le dernier rendu de la page l'a choisie. */
    fun autoFont(info: WorkInfo, blockId: Int): String? = fontByBlock[info.imageId]?.get(blockId)

    /** Vrai si la police de ce texte peut être retenue pour tous les textes de même style de l'œuvre : œuvre connue et style du texte mesuré. */
    fun canSetSeriesFont(sn: EditSession): Boolean = styleByBlock[sn.info.imageId]?.get(sn.block.id) != null

    /**
     * Police [fontId] (null : automatique) pour tous les textes de l'œuvre dont le lettrage a le style de ce texte (voir SeriesFonts) ; les autres pages ouvertes de l'œuvre sont redessinées
     * (celle de l'éditeur l'est par l'enregistrement de la correction).
     */
    private fun setSeriesFont(sn: EditSession, fontId: String?, allSeries: Boolean) {
        val series = if (allSeries) SeriesFonts.ALL else sn.info.series ?: return
        val z = styleByBlock[sn.info.imageId]?.get(sn.block.id) ?: return
        graph.seriesFonts.set(series, z, fontId)
        graph.journal.add(JSONObject().put("t", System.currentTimeMillis()).put("type", "policeoeuvre").put("series", series).put("font", fontId ?: "auto").put("src", sn.block.source.take(40)))
        for (id in workIds()) if (id != sn.info.imageId && (allSeries || workInfo(id)?.series == series)) reprocess(id)
    }

    private fun imageRect(r: CRect, ctxH: Int) = r.offset(0f, -ctxH.toFloat())

    /** Correction correspondant aux champs saisis (coordonnées de l'image). */
    fun makeEdit(sn: EditSession, f: EditFields): BlockEdit {
        val info = sn.info; val shift = info.ctxH
        val orig = info.result.blocks.firstOrNull { it.id == sn.block.id }          // bloc détecté (null pour un bloc défini à la main)
        val prev = sn.existing
        val manual = sn.isNew || prev?.kind == EditKind.MANUAL || f.zoneChanged || f.wipe
        val id = prev?.id ?: ("e" + java.util.UUID.randomUUID().toString().take(8))
        val shown = sn.block
        val newSrc = f.src.trim(); val newTr = f.translation.trim()
        // les retours à la ligne d'une traduction automatique sont des espaces (seuls ceux tapés par l'utilisateur comptent, voir BlockEdit.hasBreaks)
        val shownTr = if (prev?.hasBreaks == true) shown.translated.trim() else shown.translated.trim().replace('\n', ' ')
        val boxes = (f.read?.lineBoxes ?: shown.lineBoxes).map { imageRect(it, shift) }
        val texts = f.read?.lineTexts ?: shown.lineTexts
        val matchBox = if (prev?.kind == EditKind.MANUAL) prev.match else (orig?.box?.let { imageRect(it, shift) } ?: prev?.match)
        val matchSrc = if (prev?.kind == EditKind.MANUAL) prev.matchSource else (orig?.source ?: prev?.matchSource ?: "")
        return if (manual) {
            val region = f.region?.shifted(-shift.toFloat()) ?: prev?.region ?: UserRegion(imageRect(shown.zone ?: shown.box, shift))
            BlockEdit(
                id, EditKind.MANUAL, matchBox, matchSrc, region, newSrc, newTr, f.hidden, f.dx, f.dy, f.scale, f.fontId,
                f.read?.vertical ?: shown.vertical, f.read?.lineHeight ?: shown.lineHeight, boxes, texts, shown.kind, shown.bubble?.let { imageRect(it, shift) }, f.precise,
                anchorX = f.anchorX, anchorY = f.anchorY?.minus(shift.toFloat()), format = f.format, look = f.look, wipe = f.wipe,
            )
        } else {
            BlockEdit(
                id, EditKind.ADJUST, matchBox, matchSrc, null,
                if (newSrc != shown.source.trim()) newSrc else prev?.source,
                if (newTr != shownTr) newTr.ifEmpty { null } else prev?.translation,
                f.hidden, f.dx, f.dy, f.scale, f.fontId, precise = f.precise, anchorX = f.anchorX, anchorY = f.anchorY?.minus(shift.toFloat()), format = f.format, look = f.look,
            )
        }
    }

    /** Aperçu du bloc avec la correction en cours : même chemin que l'affichage définitif (corrections appliquées au résultat de la page, puis rendu du seul bloc visé). */
    fun renderEditPreview(sn: EditSession, draft: BlockEdit): EditPreview? {
        val info = sn.info
        val others = graph.edits.forImage(info.imageKey).filter { it.id != draft.id }
        val withAuto = if (draft.fontId == null) autoFont(info, sn.block.id) else null            // police automatique du dernier rendu, pour que l'aperçu soit fidèle
        val applied = EditApplier.apply(info.result, others + draft.copy(fontId = draft.fontId ?: withAuto, dx = 0f, dy = 0f, anchorX = null, anchorY = null), info.ctxH.toFloat())
        val id = applied.editByBlock.entries.firstOrNull { it.value.id == draft.id }?.key ?: return null
        val sink = LayerSink()
        synchronized(renderLock) { PageRenderer.render(fonts, info.bytes, applied.page, graph.settingsStore.settings, null, null, null, applied.render, only = id, sink = sink) }
        return if (sink.erase != null && sink.text != null && sink.rect != null) EditPreview(sink) else { sink.recycle(); null }
    }

    /** Traduction d'un texte, comme la page le ferait (corrections et glossaire de l'œuvre compris). */
    fun translateText(text: String): String {
        val s = graph.settingsStore.settings
        val g = graph.glossary.current(currentSeriesKey)
        g.correctionFor(text)?.let { return it }
        val spec = LlmModels.specFor(s.engine)
        val translator: TranslationEngine = if (spec == null) MlKitTranslation(graph.models) else graph.gemma
        val llm = translator.usesGlossaryPrompt()
        val prot = if (llm) Protected(TextNormalizer.fixCase(text), emptyMap()) else g.protect(text).let { it.copy(text = TextNormalizer.fixCase(it.text)) }
        val terms = if (llm) g.terms().filter { t -> text.contains(t.source, ignoreCase = true) } else emptyList()
        val out = (if (llm) translator.translateWithGlossary(listOf(prot.text), s.source.code, s.target.code, terms) else translator.translate(listOf(prot.text), s.source.code, s.target.code)).single()
        val restored = if (llm) out else (g.restore(out, prot) ?: translator.translate(listOf(text), s.source.code, s.target.code).single())
        return TextNormalizer.matchCase(text, restored)
    }

    /** Lit le texte d'une zone dessinée (lecture du texte sur un recadrage) puis le traduit ; null si rien n'a pu être lu. */
    fun readRegion(info: WorkInfo, region: UserRegion): RegionRead? {
        val iw = info.result.imageWidth.toFloat(); val ih = info.result.imageHeight.toFloat()
        val b = region.bounds
        val pad = kotlin.math.max(8f, 0.06f * kotlin.math.max(b.width, b.height))
        val crop = CRect(kotlin.math.max(0f, b.left - pad), kotlin.math.max(0f, b.top - pad), kotlin.math.min(iw, b.right + pad), kotlin.math.min(ih, b.bottom + pad))
        if (crop.width < 8f || crop.height < 8f) return null
        val dec = decodeCrop(info.bytes, crop, 2400) ?: return null
        var bmp = dec.first; var scale = dec.second
        // petit recadrage : agrandi, la lecture du texte est bien meilleure sur des lettres de 25 px que de 10 px
        if (kotlin.math.max(bmp.width, bmp.height) < 500) {
            val k = 2f
            val big = Bitmap.createScaledBitmap(bmp, (bmp.width * k).toInt(), (bmp.height * k).toInt(), true)
            bmp.recycle(); bmp = big; scale *= k
        }
        val jpg = ByteArrayOutputStream().also { bmp.compress(Bitmap.CompressFormat.JPEG, 94, it) }.toByteArray()
        bmp.recycle()
        val s = graph.settingsStore.settings
        val enhanced = s.enhancedOcr && graph.paddleModels.available
        val lexicon = Lexicon.get(ctx)
        val ocr = CombinedOcr(s.source, MlKitOcr(s.source), if (enhanced) graph.paddle else null, lexicon, parallel = !thermalHot, names = { graph.gemma.chapterNames() })
        val res = synchronized(ocrLock) { ocr.recognize(jpg) }
        val lines = res.lines.map { l -> l.copy(box = CRect(crop.left + l.box.left / scale, crop.top + l.box.top / scale, crop.left + l.box.right / scale, crop.top + l.box.bottom / scale)) }
            .filter { l -> l.text.any { it.isLetterOrDigit() } && region.contains(l.box.centerX, l.box.centerY) }
        if (lines.isEmpty()) return null
        val blocks = BlockGrouper().group(lines, emptyList())
        val sorted: List<OcrLine> = blocks.flatMap { it.lines }
        val raw = blocks.joinToString(" ") { it.text }.trim()
        if (raw.isEmpty()) return null
        val names = graph.gemma.chapterNames()
        val text = try { OcrRepair.dropJunkTail(OcrRepair.repair(raw, lexicon, names), lexicon) } catch (e: Throwable) { raw }
        val tr = try { translateText(text) } catch (e: Throwable) { "" }
        val vertical = blocks.firstOrNull()?.vertical ?: false
        val hs = sorted.map { if (vertical) it.box.width else it.lineHeight }.sorted()
        return RegionRead(text, tr, sorted.map { it.box }, sorted.map { it.text }, vertical, if (hs.isEmpty()) 0f else hs[hs.size / 2])
    }

    /**
     * « Enregistrer » de l'éditeur : la correction et les termes du glossaire sont enregistrés. Si des termes sont ajoutés et que des textes de pages ouvertes en dépendent, un aperçu
     * (avant → après) est d'abord proposé : l'éditeur reste ouvert dessous, et rien n'est enregistré avant la confirmation.
     */
    fun saveEdit(sn: EditSession, edit: BlockEdit, terms: List<GlossaryEntry>, termsForSeries: Boolean, fontScope: Int = 0) {
        // [fontScope] : police choisie dans l'éditeur pour tout ce style (0 : ce texte seulement, 1 : cette œuvre, 2 : toutes les œuvres ; la police seule, ni couleur ni effet) ; police à retenir pour ce style dans toute l'œuvre (réglée avant le redessin de la page, qui la reprend)
        if (fontScope > 0) try { setSeriesFont(sn, edit.fontId, fontScope == 2) } catch (e: Throwable) { android.util.Log.w("MT", "police de l'œuvre : $e") }
        // un texte ajouté sans traduction n'a rien à afficher : on n'enregistre pas de zone vide (sauf une zone à effacer, qui n'a pas de traduction)
        if (sn.isNew && edit.translation.isNullOrBlank() && !edit.wipe) { editTarget = null; return }
        val series = if (termsForSeries) sn.info.series else null
        proposeTerms(terms, series, sn, edit) { afterTerms -> doSaveEdit(sn, edit, terms, termsForSeries, afterTerms) }
    }

    /** Enregistre la correction, les termes du glossaire, la consigne au journal, puis redessine la page. [afterTerms] : appelé une fois les termes ajoutés, avant que la page ne soit redessinée. */
    private fun doSaveEdit(sn: EditSession, edit: BlockEdit, terms: List<GlossaryEntry>, termsForSeries: Boolean, afterTerms: () -> Unit = {}) {
        val info = sn.info
        editTarget = null
        graph.edits.upsert(info.imageKey, edit)
        watchedEdit = edit.id
        val series = info.series
        var termAdded = false
        for (t in terms) {
            val a = t.source.trim(); val bb = t.target.trim()
            if (a.isEmpty() || bb.isEmpty()) continue
            if (termsForSeries && series != null) graph.glossary.addForSeries(series, a, bb) else graph.glossary.add(a, bb)
            termAdded = true
        }
        afterTerms()
        // la même traduction est reprise partout où le même texte est lu (comme avant) ; la correction porte sur le texte détecté, pas sur celui que l'on vient de corriger à la main
        val detected = info.result.blocks.firstOrNull { it.id == sn.block.id }?.source ?: sn.block.source
        val manualTr = edit.translation
        if (manualTr != null && manualTr.isNotBlank() && edit.kind == EditKind.ADJUST && detected.isNotBlank()) graph.glossary.addCorrection(detected, manualTr)
        val summary = buildList {
            if (edit.kind == EditKind.MANUAL) add("zone" + (edit.region?.shape?.takeIf { it != ZoneShape.RECT }?.let { " " + it.name.lowercase() } ?: ""))
            if (edit.wipe) add("zone effacée")
            if (edit.translation != null) add("traduction")
            if (edit.source != null) add("lecture")
            if (edit.hidden) add("non traduit")
            if (edit.dx != 0f || edit.dy != 0f || edit.anchored) add("position %.0f,%.0f".format(java.util.Locale.ROOT, edit.dx, edit.dy) + (if (edit.anchored) " ancrée %.0f,%.0f".format(java.util.Locale.ROOT, edit.anchorX, edit.anchorY) else ""))
            if (edit.scale != 1f) add("taille %.2f".format(java.util.Locale.ROOT, edit.scale))
            if (edit.fontId != null) add("police ${edit.fontId}")
            if (!edit.format.isDefault) add("mise en forme ${edit.format.encode()}")
            if (!edit.look.isDefault) add("apparence ${edit.look.encode()}")
            if (termAdded) add("glossaire")
        }.joinToString(", ")
        graph.journal.add(
            JSONObject().put("t", System.currentTimeMillis()).put("type", "correction").put("url", currentUrl).put("src", sn.block.source).put("before", sn.block.translated)
                .put("after", edit.translation ?: "").put("edit", summary).put("term", terms.filter { it.source.isNotBlank() && it.target.isNotBlank() }.joinToString("; ") { "${it.source} = ${it.target}" }),
        )
        // les termes ajoutés ne retraduisent que les textes qui les contiennent (au redessin de la page, résultat en cache repris pour le reste) ; une traduction saisie à la main passe avant
        reprocess(info.imageId)
    }

    // ---------- termes du glossaire : retraduction ciblée, avec aperçu ----------

    /**
     * Page dont des textes dépendent de termes en cours d'ajout : ses blocs concernés, le glossaire tel qu'il sera après l'ajout, et si ces blocs sont les seuls en retard sur le glossaire
     * ([complete] : aucun autre texte de la page n'attend un terme plus ancien).
     */
    private class TermPlan(val info: WorkInfo, val glossary: Glossary, val indices: List<Int>, val complete: Boolean) {
        /** Retraductions calculées pour l'aperçu (indice du bloc → traduction) ; vide tant que rien n'est calculé. */
        @Volatile var changes: Map<Int, String> = emptyMap()
    }

    /** Bloc dont le texte affiché est un choix de l'utilisateur (traduction saisie, texte masqué ou ignoré) : un terme du glossaire n'y touche pas. */
    private fun userFixed(info: WorkInfo, b: TranslatedBlock): Boolean =
        info.applied.editByBlock[b.id]?.let { it.hidden || it.translation != null } == true

    /** Pages ouvertes (en mémoire) dont des textes dépendent des termes [changes] ; la page de l'éditeur d'abord. Le glossaire est simulé tel qu'il sera après l'ajout (termes d'œuvre compris). */
    private fun planTerms(changes: List<GlossaryEntry>, series: String?, edited: EditSession?, edit: BlockEdit?): List<TermPlan> {
        val sim = graph.glossary.copyAll()
        val r0 = sim.revision
        for (t in changes) if (series != null) sim.addSeriesTerm(series, t.source, t.target) else sim.addTerm(t.source, t.target)
        val ids = workIds().reversed()
        val first = edited?.info?.imageId
        val ordered = if (first != null && first in ids) listOf(first) + ids.filter { it != first } else ids
        val plans = ArrayList<TermPlan>()
        for (id in ordered) {
            val info = workInfo(id) ?: continue
            val g = sim.forSeries(info.series)
            val ownText = edited != null && edit?.translation != null && info.imageId == edited.info.imageId     // la traduction saisie dans l'éditeur passe avant le glossaire
            val skip: (TranslatedBlock) -> Boolean = { b -> userFixed(info, b) || (ownText && b.id == edited!!.block.id) }
            val idx = TermRefresh.concerned(info.result, g, r0, skip)
            if (idx.isEmpty()) continue
            val entryRev = keysById[id]?.let { graph.cache.revisionOf(it) } ?: 0L
            plans.add(TermPlan(info, g, idx, complete = TermRefresh.concerned(info.result, g, entryRev, skip).size == idx.size))
        }
        return plans
    }

    /**
     * Termes à ajouter au glossaire. Si des textes de pages ouvertes en dépendent, une fenêtre montre ce qu'ils deviendraient (avant → après) et rien n'est enregistré avant la confirmation ;
     * sinon l'ajout se fait tout de suite. [commit] enregistre vraiment les termes (et ce qui les accompagne) ; il reçoit de quoi mettre le cache à jour entre l'ajout des termes et le redessin des pages.
     * Les pages qui ne sont pas ouvertes se mettent à jour à leur affichage (voir PagePipeline).
     */
    private fun proposeTerms(terms: List<GlossaryEntry>, series: String?, edited: EditSession?, edit: BlockEdit?, commit: (afterTerms: () -> Unit) -> Unit) {
        val changes = terms.map { GlossaryEntry(it.source.trim(), it.target.trim()) }
            .filter { it.source.isNotEmpty() && it.target.isNotEmpty() && !graph.glossary.has(series, it.source, it.target) }
        val plans = if (changes.isEmpty()) emptyList() else planTerms(changes, series, edited, edit)
        if (plans.isEmpty()) { commit {}; refreshOpenPages(setOfNotNull(edited?.info?.imageId)); return }
        termPreview?.cancelled = true
        val pv = TermPreview(changes, if (series != null) "cette œuvre" else "toutes les œuvres")
        pv.onConfirm = {
            termPreview = null
            commit { patchPlans(plans) }
            val skip = setOfNotNull(edited?.info?.imageId)                       // l'éditeur redessine sa page lui-même
            for (p in plans) if (p.info.imageId !in skip) reprocess(p.info.imageId)
            refreshOpenPages(skip + plans.map { it.info.imageId })
        }
        termPreview = pv
        computePreview(pv, plans)
    }

    /** Calcule l'aperçu à part (le moteur de traduction peut mettre quelques secondes) : les retraductions de la page de l'éditeur d'abord, au plus [PREVIEW_MAX_TEXTS] textes. */
    private fun computePreview(pv: TermPreview, plans: List<TermPlan>) {
        val s = graph.settingsStore.settings
        val spec = LlmModels.specFor(s.engine)
        val translator: TranslationEngine = if (spec == null) MlKitTranslation(graph.models) else graph.gemma     // le même moteur que « Traduire » de l'éditeur
        val src = s.source.code; val dst = s.target.code
        thread(name = "term-preview", isDaemon = true) {
            val refresher = TermRefresh(translator)
            val rows = ArrayList<TermPreviewRow>()
            var others = 0; var computed = 0; var failedPages = 0
            try {
                for (p in plans) {
                    if (pv.cancelled) return@thread
                    if (computed >= PREVIEW_MAX_TEXTS) { others += p.indices.size; continue }
                    val changes = refresher.retranslate(p.info.result, p.indices, p.glossary, src, dst)
                    p.changes = changes
                    if (changes.isEmpty()) failedPages++
                    computed += p.indices.size
                    for ((i, tr) in changes) {
                        val b = p.info.result.blocks[i]
                        if (tr != b.translated) rows.add(TermPreviewRow(b.source.trim(), b.translated.trim(), tr.trim()))
                    }
                }
            } catch (e: Throwable) { failedPages++ }
            val shown = rows.distinctBy { Triple(it.original, it.before, it.after) }          // le même texte sur plusieurs pages (bannière, onomatopée) n'est montré qu'une fois
            main.post {
                if (pv.cancelled || termPreview !== pv) return@post
                pv.rows.addAll(shown); pv.others = others; pv.failed = failedPages > 0 && shown.isEmpty(); pv.computing = false
                // les retraductions sont identiques aux traductions actuelles : rien à montrer, on enregistre
                if (shown.isEmpty() && others == 0 && failedPages == 0) pv.onConfirm()
            }
        }
    }

    /** À la confirmation : les textes dont l'aperçu a été calculé sont mis à jour dans le cache (ce qui a été montré est ce qui sera affiché), avec la version actuelle du glossaire. */
    private fun patchPlans(plans: List<TermPlan>) {
        val rev = graph.glossary.revision
        for (p in plans) {
            // calcul incomplet, ou page en retard sur d'autres termes plus anciens : sa mise à jour se fera à l'affichage
            if (!p.complete || p.changes.size != p.indices.size) continue
            val key = keysById[p.info.imageId] ?: continue
            graph.cache.put(key, TermRefresh.withTranslations(p.info.result, p.changes), rev)
            testPatched.addAndGet(p.changes.size)
        }
    }

    /** Pages ouvertes dont des textes dépendent de termes plus récents que leur traduction : redessinées (ces textes sont retraduits seuls, le reste vient du cache). */
    fun refreshOpenPages(skip: Set<String> = emptySet()) {
        for (id in workIds()) {
            if (id in skip) continue
            val info = workInfo(id) ?: continue
            val key = keysById[id] ?: continue
            val g = graph.glossary.current(info.series)
            if (TermRefresh.concerned(info.result, g, graph.cache.revisionOf(key)) { b -> userFixed(info, b) }.isNotEmpty()) reprocess(id)
        }
    }

    /** Réglages › Glossaire : ajoute des termes, avec l'aperçu des textes concernés quand des pages ouvertes en dépendent. [done] : appelé une fois les termes enregistrés. */
    fun addTermsWithPreview(terms: List<GlossaryEntry>, series: String?, done: () -> Unit = {}) {
        proposeTerms(terms, series, null, null) { afterTerms ->
            var added = false
            for (t in terms) {
                val a = t.source.trim(); val b = t.target.trim()
                if (a.isEmpty() || b.isEmpty()) continue
                if (series != null) graph.glossary.addForSeries(series, a, b) else graph.glossary.add(a, b)
                added = true
            }
            if (added) graph.journal.add(JSONObject().put("t", System.currentTimeMillis()).put("type", "glossaire").put("url", currentUrl).put("term", terms.filter { it.source.isNotBlank() && it.target.isNotBlank() }.joinToString("; ") { "${it.source} = ${it.target}" }))
            afterTerms()
            done()
        }
    }

    fun confirmTermPreview() { termPreview?.let { if (!it.computing) it.onConfirm() } }

    fun cancelTermPreview() { termPreview?.cancelled = true; termPreview = null }

    /** Tests automatiques : ajout d'un terme par le même chemin que Réglages › Glossaire (avec aperçu) ou, sans aperçu, comme les suggestions « Garder tel quel ». */
    fun testTermAdd(source: String, target: String, forSeries: Boolean, preview: Boolean) {
        val series = if (forSeries) currentSeriesKey else null
        if (preview) addTermsWithPreview(listOf(GlossaryEntry(source, target)), series)
        else { if (series != null) graph.glossary.addForSeries(series, source, target) else graph.glossary.add(source, target); refreshOpenPages() }
    }

    /**
     * Tests automatiques : « Enregistrer » de l'éditeur ouvert sur la première traduction visible, sans autre correction que le terme ajouté au glossaire (pour toutes les œuvres) :
     * même chemin que l'éditeur, avec l'aperçu des textes concernés. Faux s'il n'y a aucune traduction.
     */
    fun testSaveWithTerm(source: String, target: String): Boolean {
        for (id in testWorkIds()) {
            val info = workInfo(id) ?: continue
            val shown = info.applied.page.blocks.firstOrNull { info.applied.editByBlock[it.id]?.hidden != true } ?: continue
            val orig = info.result.blocks.firstOrNull { it.id == shown.id } ?: shown
            val sn = EditSession(info, shown, null, null)
            val edit = BlockEdit("e" + java.util.UUID.randomUUID().toString().take(8), EditKind.ADJUST, imageRect(orig.box, info.ctxH), orig.source)
            saveEdit(sn, edit, listOf(GlossaryEntry(source, target)), false)
            return true
        }
        return false
    }

    /** Tests automatiques : retire un terme commun ou d'œuvre (nettoyage). */
    fun testTermDel(source: String) {
        graph.glossary.remove(source)
        currentSeriesKey?.let { graph.glossary.removeForSeries(it, source) }
    }

    /** Rétablit la détection et la traduction automatiques d'un bloc. */
    fun resetEdit(sn: EditSession) {
        val e = sn.existing ?: run { editTarget = null; return }
        editTarget = null
        graph.edits.remove(sn.info.imageKey, e.id)
        graph.journal.add(JSONObject().put("t", System.currentTimeMillis()).put("type", "correction").put("url", currentUrl).put("src", sn.block.source).put("edit", "rétabli"))
        reprocess(sn.info.imageId)
    }

    private fun reprocess(imageId: String, attempt: Int = 0, epoch: Int = pageEpoch, redo: Int = 0) {
        if (epoch != pageEpoch) return   // on a changé de page entre-temps : l'ancienne image n'est plus là
        val cand = candidatesById[imageId] ?: return
        val accepted = queue.submit(PageJob(cand.id + "#fix" + System.nanoTime(), 0) { cancelled ->
            val out = process(cand, cancelled, fix = true)
            // le retraitement n'a rien affiché (annulé par un changement de file, image illisible, erreur) : il est relancé, puis l'écran le dit au lieu de se taire
            if ((cancelled() || out is PageOutcome.Failed) && epoch == pageEpoch) {
                if (redo < 3) main.postDelayed({ reprocess(imageId, 0, epoch, redo + 1) }, 2000L * (redo + 1))
                else main.post { showUndo("La page n'a pas pu être redessinée", "Réessayer") { reprocess(imageId) } }
            }
            out
        })
        // la file est pleine (le chapitre se traduit encore) : le rafraîchissement n'est pas perdu, on réessaie dans un instant (une suppression ou son annulation s'affichent alors à coup sûr)
        if (!accepted && attempt < 40) main.postDelayed({ reprocess(imageId, attempt + 1, epoch, redo) }, 750)
    }

    /** Recadrage d'une image encodée (coordonnées de la fenêtre) ramené à [maxSide] pixels au plus : bitmap et échelle (pixels du bitmap par pixel de la fenêtre). */
    fun decodeCrop(bytes: ByteArray, crop: CRect, maxSide: Int): Pair<Bitmap, Float>? {
        return try {
            val dec = android.graphics.BitmapRegionDecoder.newInstance(bytes, 0, bytes.size, false) ?: return null
            try {
                val l = crop.left.toInt().coerceIn(0, dec.width - 1); val t = crop.top.toInt().coerceIn(0, dec.height - 1)
                val r = crop.right.toInt().coerceIn(l + 1, dec.width); val b = crop.bottom.toInt().coerceIn(t + 1, dec.height)
                var sample = 1
                while (kotlin.math.max(r - l, b - t) / sample > maxSide) sample *= 2
                val opts = BitmapFactory.Options().apply { inSampleSize = sample; inPreferredConfig = Bitmap.Config.ARGB_8888 }
                val bmp = dec.decodeRegion(android.graphics.Rect(l, t, r, b), opts) ?: return null
                bmp to (bmp.width.toFloat() / (r - l))
            } finally { dec.recycle() }
        } catch (e: Throwable) { null }
    }

    fun dismissEdit() { editTarget = null }

    /** Envoie l'overlay à la page par morceaux d'environ 1,2 Mo : évite une énorme chaîne JavaScript d'un seul bloc. */
    private fun sendOverlay(id: String, json: JSONObject, target: String? = null) {
        val patches = json.optJSONArray("patches") ?: JSONArray()
        val gen = overlayGen.incrementAndGet()      // tous les morceaux d'un même envoi portent son numéro : la page écarte ceux d'un envoi plus ancien arrivés après un plus récent
        val chunks = ArrayList<JSONObject>()
        var cur = JSONArray(); var size = 0
        for (i in 0 until patches.length()) {
            val p = patches.getJSONObject(i)
            val len = p.optString("png").length
            if (size > 0 && size + len > 1_200_000) { chunks.add(JSONObject().put("w", json.get("w")).put("h", json.get("h")).put("patches", cur).put("gen", gen).also { if (target != null) it.put("target", target) }); cur = JSONArray(); size = 0 }
            cur.put(p); size += len
        }
        val first = JSONObject().put("w", json.get("w")).put("h", json.get("h")).put("patches", cur).put("gen", gen).also { if (target != null) it.put("target", target) }
        json.optJSONArray("dbg")?.let { first.put("dbg", it) }
        chunks.add(first)
        // le texte du script (jusqu'à 1,2 Mo d'images en base64 par morceau) est écrit ici, sur le fil qui a dessiné la page : sur le fil principal, l'écrire bloquait
        // l'écran le temps de recopier chaque caractère (une ou deux images d'écran perdues à chaque page posée pendant qu'on fait défiler)
        chunks.forEachIndexed { i, ch ->
            if (i > 0) ch.put("append", true)
            val script = "window.__mt&&window.__mt.apply('$id', $ch)"
            WorkCounters.overlays.incrementAndGet()
            main.post { webView?.evaluateJavascript(script, null) }
        }
    }

    /** Tests automatiques : dessin de chaque page repris (et en combien de temps) ou refait. */
    private val drawInfo = java.util.concurrent.ConcurrentHashMap<String, String>()

    private fun logForTest(c: Candidate, out: PageOutcome, debug: DebugInfo?, overlay: JSONObject?, ms: Long, dims: Pair<Int, Int>? = null, overlayUp: JSONObject? = null) {
        val e = JSONObject().put("id", c.id).put("src", c.src).put("ms", ms).put("fetch", fetchInfo[c.id]?.first ?: "").put("fetchMs", fetchInfo[c.id]?.second ?: 0L).put("fetchWhy", fetchInfo[c.id]?.third ?: "")
            .put("ocrMs", stageInfo[c.id]?.get(0) ?: 0L).put("trMs", stageInfo[c.id]?.get(1) ?: 0L).put("renderMs", stageInfo[c.id]?.get(2) ?: 0L).put("ocrT", pageTiming[c.id] ?: "").put("batch", batchInfo[c.id]?.first ?: 0)
            .put("draw", drawInfo[c.id] ?: "")
        when (out) {
            is PageOutcome.Done -> {
                e.put("outcome", if (out.fromCache) "done-cache" else "done").put("w", out.result.imageWidth).put("h", out.result.imageHeight)
                val bl = JSONArray()
                out.result.blocks.forEach { b ->
                    bl.put(JSONObject().put("id", b.id).put("x0", b.box.left.toDouble()).put("y0", b.box.top.toDouble()).put("x1", b.box.right.toDouble()).put("y1", b.box.bottom.toDouble())
                        .put("src", b.source).put("tr", b.translated).put("vertical", b.vertical).put("lineH", b.lineHeight.toDouble()))
                }
                e.put("blocks", bl)
            }
            is PageOutcome.NoText -> e.put("outcome", "notext").put("w", out.imageWidth).put("h", out.imageHeight)
            is PageOutcome.Failed -> e.put("outcome", "failed").put("stage", out.stage).put("message", out.message)
        }
        if (dims != null) e.put("w", dims.first).put("h", dims.second).put("seam", true)       // fenêtre de jonction : la taille est celle de l'image, pas de la fenêtre
        if (overlay != null) e.put("overlay", overlay)
        if (overlayUp != null) e.put("overlayUp", overlayUp)
        if (debug != null) {
            val ocr = JSONArray()
            debug.lines.forEach { l -> ocr.put(JSONObject().put("x0", l.box.left.toDouble()).put("y0", l.box.top.toDouble()).put("x1", l.box.right.toDouble()).put("y1", l.box.bottom.toDouble()).put("t", l.text).put("c", l.confidence.toDouble()).put("s", l.status)) }
            e.put("ocr", ocr).put("w", debug.imageWidth).put("h", debug.imageHeight)
        }
        testLog.add(e)
    }

    private val replayedHeaders = setOf("referer", "accept", "user-agent", "accept-language", "sec-ch-ua", "sec-ch-ua-mobile", "sec-ch-ua-platform", "sec-fetch-dest", "sec-fetch-mode", "sec-fetch-site")

    private fun rememberImageHeaders(url: String, h: Map<String, String>) {
        val keep = HashMap<String, String>()
        for ((k, v) in h) if (k.lowercase() in replayedHeaders) keep[k] = v
        if (keep.isNotEmpty()) synchronized(seenImageHeaders) { seenImageHeaders[url] = keep }
    }

    private fun openDevToolsSocket(readTimeoutMs: Int): CdpClient.Conn {
        val sock = android.net.LocalSocket()
        try {
            sock.connect(android.net.LocalSocketAddress("webview_devtools_remote_" + android.os.Process.myPid(), android.net.LocalSocketAddress.Namespace.ABSTRACT))
            sock.soTimeout = readTimeoutMs
        } catch (e: Throwable) { try { sock.close() } catch (_: Throwable) {}; throw e }
        return CdpClient.Conn(sock.inputStream, sock.outputStream, { ms -> try { sock.soTimeout = ms } catch (_: Throwable) {} }) {
            try { sock.shutdownInput() } catch (_: Throwable) {}
            try { sock.shutdownOutput() } catch (_: Throwable) {}
            try { sock.close() } catch (_: Throwable) {}
        }
    }

    private fun originOf(url: String): String? = try { java.net.URI(url).let { if (it.scheme != null && it.authority != null) "${it.scheme}://${it.authority}" else null } } catch (_: Throwable) { null }

    /** Séries d'en-têtes à essayer pour un téléchargement séparé : d'abord exactement ceux que la WebView a envoyés, puis des variantes du Referer (origine seule, adresse complète, aucun). */
    private fun downloadAttempts(src: String, pageUrl: String): List<Map<String, String>> {
        val seen = synchronized(seenImageHeaders) { seenImageHeaders[src] }
        val origin = originOf(pageUrl)
        val sameOrigin = origin != null && originOf(src) == origin
        val site = if (sameOrigin) "same-origin" else if (Sites.sameSite(Sites.hostOf(src), Sites.hostOf(pageUrl))) "same-site" else "cross-site"
        fun base() = java.util.TreeMap<String, String>(String.CASE_INSENSITIVE_ORDER).also {
            it["User-Agent"] = userAgent
            it["Accept"] = "image/avif,image/webp,image/apng,image/svg+xml,image/*,*/*;q=0.8"
            it["Accept-Language"] = java.util.Locale.getDefault().toLanguageTag() + ",en;q=0.8"
            it["Sec-Fetch-Dest"] = "image"; it["Sec-Fetch-Mode"] = "no-cors"; it["Sec-Fetch-Site"] = site
        }
        val list = ArrayList<Map<String, String>>()
        if (seen != null) list.add(base().also { m -> for ((k, v) in seen) m[k] = v })
        list.add(base().also { if (pageUrl.isNotEmpty()) it["Referer"] = if (sameOrigin) pageUrl else (origin ?: pageUrl) + "/" })
        if (pageUrl.isNotEmpty()) list.add(base().also { it["Referer"] = pageUrl })
        list.add(base())
        return list.distinct()
    }

    /** Téléchargement séparé : code HTTP et, si 200, les octets. */
    private fun download(src: String, headers: Map<String, String>): Pair<Int, ByteArray?> {
        val conn = URL(src).openConnection() as HttpURLConnection
        try {
            conn.connectTimeout = 15_000
            conn.readTimeout = 30_000
            for ((k, v) in headers) conn.setRequestProperty(k, v)
            cookieJar()?.getCookie(src)?.let { conn.setRequestProperty("Cookie", it) }
            val code = conn.responseCode
            if (code != 200) return code to null
            val out = ByteArrayOutputStream()
            conn.inputStream.use { input ->
                val buf = ByteArray(64 * 1024)
                while (true) {
                    val n = input.read(buf)
                    if (n < 0) break
                    out.write(buf, 0, n)
                    if (out.size() > MAX_IMAGE_BYTES) throw IOException("Image trop volumineuse")
                }
            }
            return 200 to out.toByteArray()
        } finally {
            conn.disconnect()
        }
    }

    /**
     * Récupère l'image à traduire, du plus fidèle au plus fragile :
     *  1. les octets que la page a déjà chargés, lus dans la WebView (mêmes cookies, mêmes protections anti-copie, aucun second téléchargement) ;
     *  2. un téléchargement séparé avec les en-têtes que la WebView a elle-même envoyés (puis variantes du Referer) ;
     *  3. un fetch dans la page (marche si le serveur d'images autorise la lecture inter-sites).
     * Aucune protection n'est contournée : on ne lit que ce que la page a elle-même chargé et affiche.
     */
    private fun fetch(c: Candidate, pageUrl: String): ByteArray = fetchImage(c.id, c.src, pageUrl, record = true)

    private fun boundsHeight(bytes: ByteArray): Int {
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, o)
        return o.outHeight
    }

    /** Octets d'une image de la page : lus dans la WebView, sinon téléchargés avec les en-têtes de la page, sinon demandés à la page. [record] : note l'origine et la durée au journal. */
    private fun fetchImage(id: String, src: String, pageUrl: String, record: Boolean = false): ByteArray {
        val t0 = SystemClock.uptimeMillis()
        if (record) { fetchInfo.remove(id); stageInfo.remove(id) }
        var why = ""
        fun got(b: ByteArray, how: String): ByteArray { if (record) fetchInfo[id] = Triple(how, SystemClock.uptimeMillis() - t0, why); return b }
        if (src == "js:") return got(fetchViaPage(id), "page (blob)")
        val scheme = src.substringBefore(':').lowercase()
        if (scheme != "http" && scheme != "https") throw IOException("Adresse d'image non prise en charge")
        if (!testNoDevTools) devTools.imageBytes(src, MAX_IMAGE_BYTES)?.let { return got(it, "page") }
        why = if (testNoDevTools) "lecture par la WebView coupée (test)" else devTools.lastReason
        var code = 0
        var failure: String? = null
        for (headers in downloadAttempts(src, pageUrl)) {
            try {
                val r = download(src, headers)
                if (r.first == 200 && r.second != null) return got(r.second!!, "réseau")
                code = r.first
                if (code != 401 && code != 403) break
            } catch (e: IOException) { failure = e.message; break }
        }
        try { return got(fetchViaPage(id), "page (fetch)") } catch (_: Exception) {}
        throw IOException(if (code != 0) "HTTP $code : le site refuse le téléchargement séparé de l'image, et la page ne l'a pas fournie ($why)" else (failure ?: "téléchargement impossible"))
    }

    /** Images blob: ou data: : le script de la page renvoie les octets en base64. */
    private fun fetchViaPage(id: String): ByteArray {
        val future = CompletableFuture<String>()
        b64Waiters[id] = future
        main.post { webView?.evaluateJavascript("window.__mt.getB64('$id')", null) }
        try {
            val b64 = future.get(30, TimeUnit.SECONDS)
            if (b64.isEmpty()) throw IOException("Image de la page illisible")
            return Base64.decode(b64, Base64.DEFAULT)
        } finally {
            b64Waiters.remove(id)
        }
    }

    private inner class Bridge {
        @JavascriptInterface fun onBottom(nb: Boolean) { main.post { nearBottom = nb; if (nb) maybeLatch() else main.removeCallbacks(latchCheck) } }
        @JavascriptInterface fun onScrollDir(down: Boolean) { main.post { onScrollDirection(down) } }
        @JavascriptInterface fun onProgress(percent: Int) { main.post { onProgressReported(percent) } }
        @JavascriptInterface fun onTap() { main.post { onPageTap() } }
        @JavascriptInterface fun onPeek(id: String, bid: String, src: String, tr: String) {
            main.post {
                peekHeld = false; peekEmpty = null; peekTarget = EditTarget(id, bid.toIntOrNull() ?: -1, src, tr); main.removeCallbacks(clearPeek); main.postDelayed(clearPeek, 7000)
                longPressTick()
            }
        }
        // appui long sur une image sans traduction à cet endroit (texte non détecté, zone ignorée) : seulement si l'image a été traitée, même si ses résultats ne sont plus en mémoire
        @JavascriptInterface fun onPeekEmpty(id: String, x: Double, y: Double) {
            main.post {
                // (une image ignorée n'a pas de résultat en mémoire, mais on peut la rétablir d'un appui long dessus)
                val bare = id.removeSuffix("~up")
                if (workInfo(bare) != null || skipped.containsKey(bare) || (candidatesById.containsKey(bare) && finishedIds.contains(bare))) {
                    peekHeld = false; peekTarget = null; peekEmpty = EmptySpot(bare, x.toFloat(), y.toFloat()); main.removeCallbacks(clearPeekEmpty); main.postDelayed(clearPeekEmpty, 7000)
                    longPressTick()
                }
            }
        }
        // la page défile : les propositions de l'appui long disparaissent tout de suite
        @JavascriptInterface fun onPeekGone() { main.post { dismissPeek() } }
        // appui simple sur une traduction pendant que la gomme est active : suppression, « Annuler » proposé
        @JavascriptInterface fun onErase(id: String, bid: String, src: String, tr: String) {
            main.post { if (eraser) eraseTouched(EditTarget(id, bid.toIntOrNull() ?: -1, src, tr)) }
        }
        // appui simple sur un texte écarté pendant que le mode est actif : traduction du texte
        @JavascriptInterface fun onDiscard(id: String, did: String) {
            main.post { if (discardMode) translateDiscarded(id, did.toIntOrNull() ?: return@post) }
        }
        // chapitre terminé : une image qui apparaît (commentaire, bannière) ne relance rien, elle est seulement comptée pour le bouton discret
        @JavascriptInterface fun onImagesChanged() { main.post { if (active) { if (chapterDone) continueTail() else start(false) } } }
        // le lecteur a défilé : les pages en attente sont reclassées (celles qu'il regarde maintenant prennent la place des plus lointaines)
        @JavascriptInterface fun onViewport(y: Double, h: Double) { viewportY = y; if (h > 0) viewportH = h; if (active) pump() }
        @JavascriptInterface fun onB64(id: String, data: String) { b64Waiters[id]?.complete(data) }
        // script de garde du bloqueur
        @JavascriptInterface fun adsOn(host: String): Boolean {
            val st = graph.settingsStore.settings
            val site = if (host.isEmpty()) null else Sites.registrable(host)
            return st.blockAds && (site == null || site !in st.adAllowSiteSet)
        }
        @JavascriptInterface fun adBlocked(kind: String, url: String) {
            graph.adFilters.log.add(kind, url, null, siteOf(pageUrl))
            if (kind == "pop-up") main.post { notePopupBlocked(url) }
        }
        @JavascriptInterface fun genuineLink(href: String) { trustedHref = href; trustedAt = SystemClock.uptimeMillis() }
        /** La page vient de mettre le curseur dans un de ses champs, juste après un appui (voir PageScript) : le clavier s'ouvre, comme dans Chrome. */
        @JavascriptInterface fun wantKeyboard() { main.post { pageFieldAt = SystemClock.uptimeMillis(); showPageKeyboard(pageFieldAt) } }
        /** Le champ de la page a perdu le focus : plus de clavier à ouvrir pour lui. */
        @JavascriptInterface fun leftField() { main.post { pageFieldAt = 0L } }
        /**
         * Fenêtre du site ouverte par un appui (recherche, liste des chapitres, menu), relevée un instant après par le script de page : au journal (`fenetre-site`),
         * avec l'état du clavier et des barres, pour voir ce qui s'affiche si elle ne se comporte pas comme dans Chrome (huit relevés par session au plus).
         */
        @JavascriptInterface fun siteWindow(info: String) {
            if (!bugOn || siteWindowReports.incrementAndGet() > 60) return
            main.post {
                try {
                    val o = JSONObject(info.take(20000))
                    o.put("url", pageUrl ?: "").put("vueApp", bugState(false))
                    graph.bugs.add("fenetre-site", o)
                } catch (_: Throwable) {}
            }
        }
        /** Journal de bug : décisions et relevés du script de page (appuis et ce qu'ils ont fait, état de la page). */
        @JavascriptInterface fun bug(info: String) {
            if (!bugOn) return
            main.post {
                try {
                    val o = JSONObject(info.take(20000))
                    val type = o.optString("type").ifEmpty { "page" }; o.remove("type")
                    if (!bugAllow(type, 120)) return@post
                    o.put("url", (pageUrl ?: "").take(300)).put("barresRangees", barsHidden).put("pleinEcran", fullscreen).put("clavier", imeShown())
                    graph.bugs.add(type, o)
                } catch (_: Throwable) {}
            }
        }
        @JavascriptInterface fun cosmeticCss(host: String): String = try { graph.adFilters.cosmeticCss(host) } catch (_: Throwable) { "" }
    }

    /**
     * Ouvre le clavier pour le champ de la page qui vient de prendre le focus juste après un appui (voir [Bridge.wantKeyboard]). La vue web ne l'ouvre d'elle-même que
     * pour un appui posé sur le champ : la recherche ou la liste des chapitres d'un site, qui s'ouvre par-dessus la page et met le curseur dans son champ, restait
     * sans clavier (on ne voyait que son voile flou). La vue web reçoit le focus d'Android au besoin ; la demande part un instant après, quand elle sait quel
     * champ a le focus (l'ouverture du clavier est sans effet si plus aucun champ ne l'a).
     */
    private fun showPageKeyboard(at: Long) {
        val wv = webView ?: return
        if (!wv.isAttachedToWindow) return
        if (!wv.hasFocus()) wv.requestFocus()
        // 1) un instant après (la vue web sait alors quel champ a le focus), si elle ne l'a pas ouvert elle-même ; 2) encore une fois si le clavier n'est toujours pas
        // là 0,6 s après, le champ ayant toujours le focus ; 3) toujours pas de clavier à 1,4 s : au journal (« clavier-page »), pour comprendre pourquoi
        val tries = JSONArray()
        fun attempt(): Boolean {
            if (pageFieldAt != at || webView !== wv || !wv.isAttachedToWindow) return false
            if (imeShown()) return false
            if (!wv.hasFocus()) wv.requestFocus()
            val ok = try { imm()?.showSoftInput(wv, 0) == true } catch (_: Throwable) { false }
            tries.put(JSONObject().put("focusVue", wv.hasFocus()).put("fenetreActive", wv.hasWindowFocus()).put("accepte", ok))
            bugUi("clavier-demande", JSONObject().put("accepte", ok).put("focusVue", wv.hasFocus()).put("fenetreActive", wv.hasWindowFocus()))
            return true
        }
        main.postDelayed({ attempt() }, 80L)
        main.postDelayed({ attempt() }, 600L)
        main.postDelayed({
            if (pageFieldAt != at || webView !== wv || imeShown() || !bugOn || pageKeyboardReports.incrementAndGet() > 30) return@postDelayed
            graph.bugs.add("clavier-page", bugState(false).put("url", (pageUrl ?: "").take(300)).put("essais", tries))
        }, 1400L)
    }
    /** Moment (horloge depuis le démarrage) où la page a mis le curseur dans un champ juste après un appui ; 0 : aucun champ de la page n'attend le clavier. */
    private var pageFieldAt = 0L
    private val pageKeyboardReports = java.util.concurrent.atomic.AtomicInteger(0)
    private val siteWindowReports = java.util.concurrent.atomic.AtomicInteger(0)
    private fun imm() = ctx.getSystemService(Context.INPUT_METHOD_SERVICE) as? android.view.inputmethod.InputMethodManager

    // ---------- journal de bug ----------

    /** Le journal de bug collecte-t-il ? (réglage activé, hors mode Ninja ; voir [BugJournal]) */
    private val bugOn: Boolean get() = graph.bugs.on

    /** Script de page à injecter, avec l'interrupteur du journal de bug (le script n'envoie ses décisions que s'il est activé). */
    private fun pageScript(): String = PageScript.INJECT + PageScript.motion(!graph.settingsStore.settings.reducedMotion) + PageScript.debug(bugOn)

    /** Nature d'une requête (masque de [ResType]) en clair. */
    private fun resTypeName(t: Int): String = listOf(ResType.SCRIPT to "script", ResType.IMAGE to "image", ResType.STYLESHEET to "style", ResType.SUBDOCUMENT to "cadre",
        ResType.XHR to "xhr", ResType.MEDIA to "média", ResType.FONT to "police", ResType.WEBSOCKET to "websocket", ResType.PING to "ping", ResType.OBJECT to "objet",
        ResType.OTHER to "autre", ResType.DOCUMENT to "page", ResType.POPUP to "fenêtre").filter { (bit, _) -> t and bit != 0 }.joinToString("|") { it.second }.ifEmpty { "$t" }

    /** Évènement de l'interface au journal de bug, avec l'adresse de la page. */
    private fun bugUi(type: String, o: JSONObject) { if (bugOn) graph.bugs.add(type, o.put("url", (pageUrl ?: currentUrl).take(300))) }

    private fun bugBars(hidden: Boolean, why: String) {
        if (!bugOn) return
        graph.bugs.add("barres", JSONObject().put("rangees", hidden).put("pourquoi", why).put("url", (pageUrl ?: "").take(300))
            .put("vue", webView?.let { "${it.width}x${it.height}" } ?: "").put("clavier", imeShown()).put("pleinEcran", fullscreen))
    }

    /**
     * Plafonds par page des évènements nombreux (console, erreurs réseau, requêtes bloquées, liens, appuis) : au-delà, et pour un message déjà noté sur la page ([key]),
     * l'évènement est seulement compté ; les totaux de la page vont au journal à la page suivante (« totaux-page »).
     */
    private val bugCaps = HashMap<String, Int>()
    private val bugSeen = HashSet<String>()
    private var bugCapsEpoch = -1
    private var bugCapsUrl = ""
    private fun bugAllow(kind: String, max: Int, key: String? = null): Boolean = synchronized(bugCaps) {
        if (bugCapsEpoch != pageEpoch) {
            if (bugCaps.isNotEmpty()) graph.bugs.add("totaux-page", JSONObject().put("url", bugCapsUrl).also { o -> bugCaps.forEach { (k, v) -> o.put(k, v) } })
            bugCaps.clear(); bugSeen.clear(); bugCapsEpoch = pageEpoch; bugCapsUrl = (pageUrl ?: currentUrl).take(300)
        }
        bugCaps["$kind (total)"] = (bugCaps["$kind (total)"] ?: 0) + 1
        if (key != null && (bugSeen.size >= 3000 || !bugSeen.add("$kind:$key"))) return@synchronized false     // déjà noté sur cette page
        val n = (bugCaps[kind] ?: 0) + 1; bugCaps[kind] = n
        n <= max
    }

    /**
     * État de la vue web et de l'interface pour le journal de bug : tailles (vue, parent, fenêtre, paramètres de mise en page : « contenu » en hauteur rendait nulles
     * les hauteurs d'écran des sites), position, focus, clavier, barres du système et de l'application ; [memory] : mémoire et état du téléphone en plus.
     */
    private fun bugState(memory: Boolean = true): JSONObject {
        val o = JSONObject()
        try {
            val wv = webView
            if (wv != null) {
                fun dim(v: Int) = when (v) { ViewGroup.LayoutParams.MATCH_PARENT -> "remplir"; ViewGroup.LayoutParams.WRAP_CONTENT -> "contenu"; else -> "$v" }
                val lp = wv.layoutParams
                val loc = IntArray(2); wv.getLocationOnScreen(loc)
                val parent = wv.parent as? android.view.View
                o.put("vue", "${wv.width}x${wv.height}").put("parametres", if (lp == null) "aucun" else "${dim(lp.width)} x ${dim(lp.height)}")
                    .put("parent", if (parent != null) "${parent.javaClass.simpleName} ${parent.width}x${parent.height}" else "aucun").put("ecranXY", "${loc[0]},${loc[1]}")
                    .put("fenetre", "${wv.rootView.width}x${wv.rootView.height}").put("focusVue", wv.hasFocus()).put("fenetreActive", wv.hasWindowFocus())
                    .put("affichee", wv.isShown).put("progression", wv.progress)
                val ins = androidx.core.view.ViewCompat.getRootWindowInsets(wv)
                if (ins != null) {
                    val ime = androidx.core.view.WindowInsetsCompat.Type.ime()
                    val bars = ins.getInsets(androidx.core.view.WindowInsetsCompat.Type.systemBars())
                    o.put("clavier", if (ins.isVisible(ime)) "ouvert (${ins.getInsets(ime).bottom} px)" else "fermé").put("barresSysteme", "haut ${bars.top}, bas ${bars.bottom}")
                }
            }
            o.put("barresRangees", barsHidden).put("pleinEcran", fullscreen).put("menuLecture", readerBar).put("chargement", loading)
                .put("traduireLecture", translateOn).put("traductionActive", active).put("champPage", pageFieldAt != 0L)
            if (memory) o.put("memoire", diag())
        } catch (_: Throwable) {}
        return o
    }

    /**
     * Relevé complet au journal de bug (« etat-page ») : l'état de la vue web ([bugState]) et celui de la page vu par son script (hauteur d'écran des sites — 50vh mesurés
     * contre la hauteur de la fenêtre —, défilement, calques fixes, champ actif, cadres, éléments au centre…). Si la page ne répond pas en 3 secondes, l'état de la vue part seul.
     */
    fun bugSnapshot(reason: String) {
        if (!bugOn) return
        val wv = webView ?: return
        val o = bugState().put("raison", reason).put("url", (pageUrl ?: currentUrl).take(300))
        val sent = java.util.concurrent.atomic.AtomicBoolean(false)
        main.postDelayed({ if (sent.compareAndSet(false, true)) graph.bugs.add("etat-page", o.put("page", "sans réponse du script de page")) }, 3000L)
        try {
            wv.evaluateJavascript("(function(){try{return window.__mt&&window.__mt.state?window.__mt.state(true):'script de page absent'}catch(e){return 'erreur '+e}})()") { r ->
                if (!sent.compareAndSet(false, true)) return@evaluateJavascript
                val v = try { org.json.JSONTokener(r ?: "null").nextValue() } catch (_: Throwable) { r }
                val page: Any = if (v is String && v.startsWith("{")) (try { JSONObject(v) } catch (_: Throwable) { v }) else (v ?: "null")
                graph.bugs.add("etat-page", o.put("page", page))
            }
        } catch (_: Throwable) {}
    }

    /** Réglage du journal de bug changé : à l'activation, le téléphone, la vue web et la page ouverte sont relevés tout de suite ; le script de page suit le réglage. */
    fun bugJournalChanged(on: Boolean) {
        try { webView?.evaluateJavascript(PageScript.debug(on && bugOn), null) } catch (_: Throwable) {}
        if (!on || !bugOn) return
        graph.bugs.session(ctx, graph.settingsStore.settings.serialize())
        bugWebView()
        bugSnapshot("journal activé")
    }

    /** Ce que la vue web sait faire et comment elle est réglée. */
    private fun bugWebView() {
        if (!bugOn) return
        val wv = webView ?: return
        try {
            val st = wv.settings
            graph.bugs.add("vue-web", JSONObject().put("agent", (st.userAgentString ?: "").take(300)).put("scriptAuDebut", guardAtDocumentStart)
                .put("fenetresMultiples", st.supportMultipleWindows()).put("zoomTexte", st.textZoom).put("vueLarge", st.useWideViewPort).put("vueEnsemble", st.loadWithOverviewMode)
                .put("bloqueurParDefaut", graph.settingsStore.settings.blockAds).put("filtres", graph.adFilters.summary.take(200)))
        } catch (_: Throwable) {}
    }

    /**
     * Écouteurs passifs de la vue web pour le journal de bug (ils ne changent rien) : taille de la vue (avant → après), clavier ouvert ou fermé, focus gagné ou perdu,
     * vue attachée à la fenêtre ou retirée. Réinstallés à chaque attachement (la fenêtre peut changer).
     */
    private fun watchViewForBugs(wv: WebView) {
        var lastIme: Boolean? = null
        val layout = android.view.ViewTreeObserver.OnGlobalLayoutListener {
            if (!bugOn || webView !== wv) return@OnGlobalLayoutListener
            val ime = imeShown()
            if (lastIme != null && ime != lastIme) graph.bugs.add("clavier", bugState(false).put("ouvert", ime).put("url", (pageUrl ?: "").take(300)))
            lastIme = ime
        }
        val focus = android.view.ViewTreeObserver.OnGlobalFocusChangeListener { old, new ->
            if (!bugOn || (old !== wv && new !== wv)) return@OnGlobalFocusChangeListener
            graph.bugs.add("focus", JSONObject().put("vueWeb", if (new === wv) "gagné" else "perdu").put("avant", old?.javaClass?.simpleName ?: "aucun")
                .put("apres", new?.javaClass?.simpleName ?: "aucun").put("url", (pageUrl ?: "").take(300)))
        }
        fun listen(v: android.view.View) { try { v.viewTreeObserver.addOnGlobalLayoutListener(layout); v.viewTreeObserver.addOnGlobalFocusChangeListener(focus) } catch (_: Throwable) {} }
        wv.addOnAttachStateChangeListener(object : android.view.View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(v: android.view.View) { listen(v); if (bugOn) graph.bugs.add("vue-attachee", bugState(false)) }
            override fun onViewDetachedFromWindow(v: android.view.View) {
                try { v.viewTreeObserver.removeOnGlobalLayoutListener(layout); v.viewTreeObserver.removeOnGlobalFocusChangeListener(focus) } catch (_: Throwable) {}
                if (bugOn) graph.bugs.add("vue-retiree", JSONObject().put("vue", "${v.width}x${v.height}"))
            }
        })
        if (wv.isAttachedToWindow) listen(wv)
        wv.addOnLayoutChangeListener { _, l, t, r, b, ol, ot, or, ob ->
            if (bugOn && webView === wv && (r - l != or - ol || b - t != ob - ot))
                graph.bugs.add("taille-vue", bugState(false).put("avant", "${or - ol}x${ob - ot}").put("url", (pageUrl ?: "").take(300)))
        }
    }
    /** Le clavier est-il affiché ? (marges de la fenêtre) */
    private fun imeShown(): Boolean = try {
        webView?.let { androidx.core.view.ViewCompat.getRootWindowInsets(it)?.isVisible(androidx.core.view.WindowInsetsCompat.Type.ime()) } == true
    } catch (_: Throwable) { false }

    private fun notePopupBlocked(url: String) {
        val now = SystemClock.uptimeMillis()
        if (now - lastPopupPill < 2500) return
        lastPopupPill = now
        showNavBlocked(NavBlock(url, "Pop-up bloqué", true))
    }

    /** Enveloppe qui mesure le temps passé dans le moteur de traduction (somme des appels de la page). */
    private class TimedTranslator(private val inner: TranslationEngine, private val add: (Long) -> Unit, private val enter: () -> Unit = {}, private val leave: () -> Unit = {}) : TranslationEngine {
        private inline fun <T> timed(f: () -> T): T { enter(); val t = SystemClock.uptimeMillis(); try { return f().also { leave() } } finally { add(SystemClock.uptimeMillis() - t) } }
        override fun translate(texts: List<String>, source: String, target: String): List<String> = timed { inner.translate(texts, source, target) }
        override fun usesGlossaryPrompt(): Boolean = inner.usesGlossaryPrompt()
        override fun translateWithGlossary(texts: List<String>, source: String, target: String, glossary: List<GlossaryEntry>): List<String> = timed { inner.translateWithGlossary(texts, source, target, glossary) }
    }

    // ---------- veille des traitements ----------
    private val watchdogOn = java.util.concurrent.atomic.AtomicBoolean(false)

    private fun ensureWatchdog() {
        if (!watchdogOn.compareAndSet(false, true)) return
        Thread({
            while (true) {
                try { Thread.sleep(10_000) } catch (_: InterruptedException) { return@Thread }
                try {
                    val now = SystemClock.uptimeMillis()
                    for ((id, t0) in runStart.entries.toList()) {
                        val el = now - t0
                        if (el > STALL_REPORT_MS && now - (stallReported[id] ?: 0L) > 120_000) { stallReported[id] = now; graph.journal.add(stallEntry(id, el)) }
                        if (el > STALL_ABANDON_MS) { runStart.remove(id); queue.abandon(id) }   // un fil bloqué est remplacé : la file continue avec les pages suivantes
                    }
                    // du travail attend mais rien ne tourne depuis 20 s : les fils manquants sont relancés, la file est relancée, et le cas est noté au journal
                    val snap = queue.snapshot()
                    val waiting = synchronized(backlog) { backlog.size }
                    if (waiting > 0 && snap.running == 0) {
                        if (++idleTicks >= 2) {
                            idleTicks = 0
                            val restarted = queue.ensureWorkers()
                            graph.journal.add(
                                JSONObject().put("t", System.currentTimeMillis()).put("type", "idle").put("backlog", waiting).put("pending", snap.pending).put("alive", snap.alive).put("restarted", restarted)
                                    .put("total", total).put("done", done).put("failed", failed).put("maxPending", queue.maxPending).put("sys", diag()),
                            )
                            main.post { pump() }
                        }
                    } else idleTicks = 0
                } catch (_: Throwable) {}
            }
        }, "mt-watchdog").also { it.isDaemon = true; it.start() }
    }

    /** Journal : une page est bloquée depuis longtemps (étape, mémoire, pile des fils de traitement) : indique où le travail est coincé. */
    private fun stallEntry(id: String, elapsedMs: Long): JSONObject {
        val threads = JSONObject()
        for ((t, frames) in Thread.getAllStackTraces()) {
            if (t.name.startsWith("page-queue") || t.name.startsWith("lecture-ocr") || t.name.startsWith("traduction-groupee") || t.name.startsWith("warm-up") || t.name.startsWith("mt-llm"))
                threads.put(t.name, JSONArray(frames.take(14).map { it.toString() }))
        }
        return JSONObject().put("t", System.currentTimeMillis()).put("type", "stall").put("page", id).put("elapsedMs", elapsedMs).put("stage", runStage[id] ?: "")
            .put("running", JSONArray(queue.runningIds())).put("sys", diag()).put("threads", threads)
    }

    /** Mémoire (Java, native, disponible) et état thermique : à joindre aux entrées du journal pour comprendre un ralentissement ou un arrêt. */
    private fun diag(): JSONObject = try {
        val rt = Runtime.getRuntime()
        val mi = android.app.ActivityManager.MemoryInfo()
        ctx.getSystemService(android.app.ActivityManager::class.java)?.getMemoryInfo(mi)
        val pm = ctx.getSystemService(android.os.PowerManager::class.java)
        JSONObject().put("java", (rt.totalMemory() - rt.freeMemory()) shr 20).put("javaMax", rt.maxMemory() shr 20)
            .put("native", android.os.Debug.getNativeHeapAllocatedSize() shr 20).put("avail", mi.availMem shr 20).put("low", mi.lowMemory)
            .put("thermal", if (android.os.Build.VERSION.SDK_INT >= 29) (pm?.currentThermalStatus ?: -1) else -1).put("hot", thermalHot)
            .also { phoneState(it, pm) }
    } catch (_: Throwable) { JSONObject() }

    /**
     * Mesures de l'état du téléphone pour étudier la consommation et la chauffe (rien n'en dépend) : batterie (%, °C, branchée ou non), charge restante en µAh et courant instantané en µA
     * (la différence de charge entre deux pages donne ce que la traduction a consommé), mode économie d'énergie, marge avant bridage thermique (1,0 = bridage imminent) et fréquences des processeurs
     * (courante/plafond actuel/maximum d'usine en MHz : un plafond sous le maximum veut dire que le téléphone ralentit à cause de la chaleur). Chaque mesure est prise à part : une qui manque n'empêche pas les autres.
     */
    private fun phoneState(o: JSONObject, pm: android.os.PowerManager?) {
        try {
            val bi = ctx.registerReceiver(null, android.content.IntentFilter(android.content.Intent.ACTION_BATTERY_CHANGED))
            if (bi != null) {
                val lvl = bi.getIntExtra(android.os.BatteryManager.EXTRA_LEVEL, -1); val scale = bi.getIntExtra(android.os.BatteryManager.EXTRA_SCALE, 100)
                if (lvl >= 0 && scale > 0) o.put("batt", lvl * 100 / scale)
                val temp = bi.getIntExtra(android.os.BatteryManager.EXTRA_TEMPERATURE, Int.MIN_VALUE)
                if (temp != Int.MIN_VALUE) o.put("battC", temp / 10.0)
                o.put("plug", bi.getIntExtra(android.os.BatteryManager.EXTRA_PLUGGED, 0))
            }
        } catch (_: Throwable) {}
        try {
            val bm = ctx.getSystemService(android.os.BatteryManager::class.java)
            if (bm != null) {
                val chg = bm.getLongProperty(android.os.BatteryManager.BATTERY_PROPERTY_CHARGE_COUNTER); if (chg != Long.MIN_VALUE) o.put("chgUah", chg)
                val cur = bm.getLongProperty(android.os.BatteryManager.BATTERY_PROPERTY_CURRENT_NOW); if (cur != Long.MIN_VALUE) o.put("curUa", cur)
            }
        } catch (_: Throwable) {}
        try { if (pm != null) o.put("saver", pm.isPowerSaveMode) } catch (_: Throwable) {}
        try {
            if (android.os.Build.VERSION.SDK_INT >= 30 && pm != null) { val h = pm.getThermalHeadroom(10); if (!h.isNaN() && !h.isInfinite()) o.put("headroom", Math.round(h * 100) / 100.0) }
        } catch (_: Throwable) {}
        try {
            val dirs = java.io.File("/sys/devices/system/cpu/cpufreq").listFiles { f -> f.name.startsWith("policy") }?.sortedBy { it.name } ?: emptyList()
            fun mhz(f: java.io.File, n: String): String = try { (java.io.File(f, n).readText().trim().toLong() / 1000).toString() } catch (_: Throwable) { "?" }
            val freq = dirs.joinToString(";") { d -> d.name.removePrefix("policy") + ":" + mhz(d, "scaling_cur_freq") + "/" + mhz(d, "scaling_max_freq") + "/" + mhz(d, "cpuinfo_max_freq") }
            if (freq.isNotEmpty()) o.put("mhz", freq)
        } catch (_: Throwable) {}
    }

    // ---------- préchargement des modèles ----------
    private val warming = java.util.concurrent.atomic.AtomicBoolean(false)
    @Volatile private var lastWarm = 0L

    /**
     * Charge à l'avance, en tâche de fond, les modèles de lecture (ML Kit, PaddleOCR, détecteur de bulles) et de traduction (Gemma met 10 à 30 s à se charger) :
     * la première page d'un chapitre ne paie plus ces chargements. Sans effet s'ils sont déjà chargés.
     */
    fun warmUp() {
        val now = SystemClock.uptimeMillis()
        if (now - lastWarm < 60_000 || !warming.compareAndSet(false, true)) return
        lastWarm = now
        WorkPriority.warmUp(Thread({
            try {
                WorkPriority.worker()
                val st = graph.settingsStore.settings
                try { Recognizers.warmUp(st.source) } catch (_: Throwable) {}
                if (st.enhancedOcr && graph.paddleModels.available) try { graph.paddleModels.warmUp(when (st.source) { SourceLang.JA -> "ja"; SourceLang.KO -> "ko"; SourceLang.ZH_HANS, SourceLang.ZH_HANT -> "zh"; else -> "en" }) } catch (_: Throwable) {}
                if (LlmModels.specFor(st.engine) != null && !(st.collectOnly && st.collectOcrOnly)) try { graph.gemma.warmUp() } catch (_: Throwable) {}
            } finally { warming.set(false) }
        }, "warm-up")).also { it.isDaemon = true }.start()
    }

    companion object {
        /** Une traduction supprimée d'un geste peut être rétablie pendant 3 secondes. */
        const val UNDO_MS = 3000L
        /** Nombre de textes retraduits au plus pour l'aperçu d'un ajout de termes (les pages ouvertes suivantes sont mises à jour à l'enregistrement, sans aperçu). */
        const val PREVIEW_MAX_TEXTS = 8
        /** Les corrections issues d'un texte ignoré ne sont jamais enregistrées : leur identifiant commence ainsi. */
        const val IGNORE_EDIT_PREFIX = "ign:"
        const val MAX_IMAGE_BYTES = 30 * 1024 * 1024
        /** Une page bloquée depuis 1 min est signalée au journal ; depuis 4 min, son fil est abandonné et remplacé. */
        const val STALL_REPORT_MS = 60_000L
        const val STALL_ABANDON_MS = 240_000L
        /** Fin de chapitre : durée pendant laquelle tout doit rester calme (traduction finie, lecteur en bas de la page) avant d'arrêter les reprises automatiques. */
        const val LATCH_SETTLE_MS = 2000L
        /** Suivi de la traduction par chapitre : au plus un enregistrement dans la bibliothèque toutes les 2,5 s. */
        const val TRACK_EVERY_MS = 2500L
        const val COLLECT_TICK_MS = 2000L
        /**
         * Juge si la page affichée a quelque chose à lire malgré une erreur HTTP (voir [judgeHttpError]) : 1 si elle a du texte, des images ou des liens, ou si c'est une page de contrôle
         * anti-robot ou d'erreur de Cloudflare (elle porte son propre message) ; 0 si elle est vide.
         */
        val HTTP_PROBE_JS = """(function(){try{var d=document,b=d.body;if(!b)return 0;var t=(b.innerText||'').replace(/\s+/g,' ').trim().length;
if(t>=400||d.links.length>=15||(d.images.length>=3&&t>=80))return 1;
if(/just a moment|un instant|attention required|checking your browser|security check/i.test(d.title||''))return 1;
if(d.querySelector('#challenge-form,#cf-challenge-running,#challenge-running,.cf-browser-verification,#cf-wrapper,[id^=cf-chl]'))return 1;
return 0}catch(e){return 0}})()"""
    }
}
