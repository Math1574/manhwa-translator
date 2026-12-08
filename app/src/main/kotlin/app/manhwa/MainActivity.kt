package app.manhwa

import android.app.Activity
import android.os.Bundle
import android.view.ViewTreeObserver
import android.view.WindowManager
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Settings
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.changedToDownIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput

class MainActivity : ComponentActivity() {
    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        handleResume(intent)
        TestHooks.maybeRun(applicationContext, (application as App).graph, intent)
    }

    /** Ouverture par le raccourci « Reprendre la lecture » de l'icône. */
    private fun handleResume(intent: android.content.Intent?) {
        val url = intent?.getStringExtra(ResumeShortcut.EXTRA_URL) ?: return
        val pct = intent.getIntExtra(ResumeShortcut.EXTRA_PCT, 0)
        intent.removeExtra(ResumeShortcut.EXTRA_URL)
        (application as App).graph.controller.openFromShortcut(url, pct)
    }

    /** Mesure de fluidité de l'écran pendant le travail (journal) : suit la fenêtre tant qu'elle est au premier plan. */
    override fun onResume() {
        super.onResume()
        try { (application as App).graph.smoothness.attach(window) } catch (_: Throwable) {}
        try { (application as App).graph.bugs.add("application", org.json.JSONObject().put("etat", "au premier plan")) } catch (_: Throwable) {}
    }

    override fun onPause() {
        try { (application as App).graph.smoothness.detach(window) } catch (_: Throwable) {}
        try { (application as App).graph.bugs.add("application", org.json.JSONObject().put("etat", "en arrière-plan")) } catch (_: Throwable) {}
        super.onPause()
    }

    /** L'avancement de lecture n'est écrit qu'à intervalles espacés : on le range quand l'application quitte l'écran. */
    override fun onStop() {
        super.onStop()
        (application as App).graph.library.flush()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val graph = (application as App).graph
        handleResume(intent)
        TestHooks.maybeRun(applicationContext, graph, intent)
        setContent {
            ManhwaTheme(graph.settingsStore.settings) { Root(graph) }
        }
    }
}

/**
 * Le clavier est-il ouvert ? Lu dans les marges de la fenêtre à chaque mise en page (le clavier qui s'ouvre ou se ferme redimensionne la fenêtre), sans dépendre de la
 * façon dont l'application reçoit ces marges.
 */
@Composable
private fun rememberImeVisible(): State<Boolean> {
    val view = LocalView.current
    val state = remember { mutableStateOf(false) }
    DisposableEffect(view) {
        val check = ViewTreeObserver.OnGlobalLayoutListener {
            val up = ViewCompat.getRootWindowInsets(view)?.isVisible(WindowInsetsCompat.Type.ime()) == true
            if (up != state.value) state.value = up
        }
        view.viewTreeObserver.addOnGlobalLayoutListener(check)
        check.onGlobalLayout()
        onDispose { view.viewTreeObserver.removeOnGlobalLayoutListener(check) }
    }
    return state
}

@Composable
private fun Root(graph: AppGraph) {
    var tab by remember { mutableIntStateOf(0) }
    val c = graph.controller
    val tabs = listOf(NavTab("Lecture", AppIcons.Book), NavTab("Bibliothèque", AppIcons.Library), NavTab("Réglages", Icons.Filled.Settings, badge = graph.updater.hasNews()))

    // Retour : plein écran, puis onglet courant, puis historique du navigateur, sinon sortie.
    BackHandler(enabled = c.fullscreen || tab != 0 || c.canGoBack) {
        if (c.fullscreen) c.exitFullscreen() else if (tab != 0) tab = 0 else c.back()
    }

    // ouverture par le raccourci de l'icône : retour sur l'onglet Lecture
    LaunchedEffect(c.readingTick) { if (c.readingTick > 0) tab = 0 }
    // journal de bug : onglet affiché
    LaunchedEffect(tab) { graph.bugs.add("onglet", org.json.JSONObject().put("onglet", tabs.getOrNull(tab)?.label ?: "$tab")) }

    // Un nouvel appui sur l'onglet déjà ouvert ramène à sa page de base : l'accueil pour Lecture, la liste des œuvres pour Bibliothèque, l'accueil des réglages pour Réglages.
    // Les deux derniers sont reconstruits à neuf (la clé change) : la page ouverte, la recherche et le défilement repartent de zéro.
    var libraryReset by remember { mutableIntStateOf(0) }
    var settingsReset by remember { mutableIntStateOf(0) }
    val reselect: (Int) -> Unit = { i ->
        when (i) {
            0 -> { if (c.currentUrl.isNotEmpty()) c.goHome() }
            1 -> { libraryReset++ }
            else -> { settingsReset++ }
        }
    }

    // couleur des barres système : celle du fond choisi dans les réglages d'apparence
    val look = LocalLook.current
    val bgColor = if (look.background == "noir") Color.Black else androidx.compose.ui.graphics.Color.hsv(look.hue, 0.78f, 0.075f)
    val barActivity = LocalContext.current as? Activity
    SideEffect { barActivity?.window?.let { it.statusBarColor = bgColor.toArgb(); it.navigationBarColor = bgColor.toArgb() } }

    // Plein écran : barres système masquées (réapparition par balayage depuis le bord), contenu jusque dans l'encoche.
    val view = LocalView.current
    val activity = LocalContext.current as? Activity
    LaunchedEffect(c.fullscreen) {
        val window = activity?.window ?: return@LaunchedEffect
        val ctrl = WindowCompat.getInsetsController(window, view)
        if (c.fullscreen) {
            tab = 0
            WindowCompat.setDecorFitsSystemWindows(window, false)
            ctrl.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            ctrl.hide(WindowInsetsCompat.Type.systemBars())
            window.attributes = window.attributes.also { it.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES }
        } else {
            ctrl.show(WindowInsetsCompat.Type.systemBars())
            WindowCompat.setDecorFitsSystemWindows(window, true)
        }
    }

    // Mode Ninja : l'écran n'apparaît ni dans les applications récentes ni dans les captures d'écran
    LaunchedEffect(c.ninja) {
        val window = activity?.window ?: return@LaunchedEffect
        if (c.ninja) window.addFlags(WindowManager.LayoutParams.FLAG_SECURE) else window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
    }

    // Quand on lit en descendant, la barre d'onglets se range avec la barre d'adresse (elles reviennent en remontant ou d'un appui sur la page).
    val readingFree = tab == 0 && c.barsHidden && graph.settingsStore.settings.hideBarsWhileReading
    // onglet affiché par-dessus la lecture : on garde le dernier pour que son contenu ne change pas pendant l'animation de sortie
    var lastOther by remember { mutableIntStateOf(1) }
    val shownTab = if (tab != 0) tab else lastOther
    SideEffect { if (tab != 0) lastOther = tab }

    // Clavier ouvert (recherche, adresse, glossaire…) : la barre d'onglets se range et la mascotte s'efface. Sa fenêtre de dessin (posée sur toute l'application,
    // insensible au toucher) passerait sinon AU-DESSUS du clavier, et Android bloque les appuis qui traversent la fenêtre d'une autre application pour atteindre
    // le clavier : on ne pourrait plus rien taper. La fenêtre est donc retirée tant que le clavier est là.
    val imeUp = rememberImeVisible()

    // Mascotte : nid au bout de la barre d'onglets, mochi dessiné au-dessus de toute l'application (il flotte quand la barre se range)
    val dock = remember { MascotDock() }
    val barVisible = !c.fullscreen && !readingFree && !imeUp.value
    SideEffect { dock.barShown = barVisible }
    val mascotFeed = remember(c) {
        object : MascotFeed {
            override val visible get() = !c.fullscreen && !c.quickOpen && c.editTarget == null && !imeUp.value
            override val barShown get() = dock.barShown
            // en couleur : page traduite ; sur l'accueil (aucune page), traduction des chapitres en marche
            override val active get() = if (c.currentUrl.isNotEmpty()) c.active else c.translateOn
            override val running get() = c.active && c.done + c.failed < c.total
            override val pageKey get() = c.currentUrl.hashCode()
            override val bounce get() = graph.settingsStore.settings.mascotBounce
            override val pokes get() = dock.pokes
            override val glances get() = dock.glances
            override val glanceX get() = dock.glanceX
        }
    }
    // un onglet choisi : la mascotte (au bout de la barre, à droite) jette un coup d'œil vers lui
    val glanceReady = remember { booleanArrayOf(false) }
    LaunchedEffect(tab) {
        if (glanceReady[0]) dock.glance(when (tab) { 0 -> -0.95f; 1 -> -0.62f; else -> -0.3f })
        glanceReady[0] = true
    }
    val pageOpen = c.currentUrl.isNotEmpty()
    val mascotDescription = when {
        tab != 0 -> "Mascotte : revenir à la lecture"
        !pageOpen -> if (c.translateOn) "Mascotte : traduction des chapitres en marche (toucher pour l'arrêter)" else "Mascotte : traduction des chapitres à l'arrêt (toucher pour la mettre en marche)"
        c.active -> "Traduction activée : toucher pour revenir à l'original"
        c.translateOn -> "Traduire cette page"
        else -> "Traduire"
    }

    AppBackground(Modifier.fillMaxSize()) {
    // tout toucher de l'écran est vu au passage (sans rien intercepter) : la mascotte ne s'endort pas pendant qu'on lit
    Box(Modifier.fillMaxSize().pointerInput(dock) {
        awaitPointerEventScope {
            while (true) {
                val e = awaitPointerEvent(PointerEventPass.Initial)
                if (e.changes.any { it.changedToDownIgnoreConsumed() }) dock.poke()
            }
        }
    }) {
    Scaffold(
        containerColor = Color.Transparent, contentColor = MaterialTheme.colorScheme.onBackground,
        bottomBar = {
            AnimatedVisibility(visible = barVisible, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
                MochiNavBar(tabs, tab, onReselect = reselect, nest = { MascotNest(dock, lit = if (c.currentUrl.isNotEmpty()) c.translateOn && c.active else c.translateOn) }) { if (it == 1) UiProbe.tap(UiProbe.LIBRARY); tab = it }
            }
        },
    ) { pad ->
        Box(Modifier.fillMaxSize().padding(pad)) {
            // Le navigateur reste toujours composé pour conserver la page ouverte quand on change d'onglet.
            BrowserScreen(graph, onLibrary = { tab = 1 })
            // Bibliothèque et Réglages se posent sur la lecture en venant de la droite (là où sont leurs onglets) et repartent vers elle ; de l'un à l'autre,
            // le contenu glisse dans le sens du trajet de la goutte de sélection, sur un même fond (la page de lecture ne transparaît pas entre les deux)
            val motion = LocalMotion.current
            AnimatedVisibility(
                visible = tab != 0,
                // réponse dès la première image : la page apparaît déjà à moitié visible et ne glisse que d'un peu (le mouvement accompagne, il ne fait pas attendre)
                enter = if (motion.none) EnterTransition.None else fadeIn(motion.fade(150), initialAlpha = 0.45f) + slideInHorizontally(motion.enter()) { it / 14 },
                exit = if (motion.none) ExitTransition.None else fadeOut(motion.exit()) + slideOutHorizontally(motion.exit()) { it / 9 },
            ) {
                AppBackground(Modifier.fillMaxSize()) {
                    AnimatedContent(
                        targetState = shownTab, label = "onglets",
                        transitionSpec = {
                            val dir = if (targetState > initialState) 1 else -1
                            if (motion.none) EnterTransition.None togetherWith ExitTransition.None
                            else (fadeIn(motion.fade(150), initialAlpha = 0.35f) + slideInHorizontally(motion.enter()) { w -> dir * w / 9 }) togetherWith
                                (fadeOut(motion.exit()) + slideOutHorizontally(motion.exit()) { w -> -dir * w / 12 })
                        },
                    ) { t ->
                        when (t) {
                            1 -> key(libraryReset) { LibraryScreen(graph) { url, resumeAt -> c.load(url, resumeAt); tab = 0 } }
                            else -> key(settingsReset) { SettingsRoot(graph) }
                        }
                    }
                }
            }
        }
    }
    // la mascotte : un appui court = Original | Traduit (ou retour à la lecture depuis un autre onglet) ; un glissement la lance ; un appui long = réglages rapides
    MascotLayer(
        dock, mascotFeed, MascotKind.of(look.mascotName), look.hue, look.reducedMotion, c.ninja, mascotDescription, suspended = imeUp.value,
        onTap = {
            when {
                tab != 0 -> tab = 0
                c.currentUrl.isNotEmpty() -> c.onTranslateButton()
                // accueil : aucune page à traduire ; la mascotte met en marche (ou arrête) la traduction des chapitres qu'on ouvrira
                else -> graph.settingsStore.update { it.copy(readTranslate = !it.readTranslate) }
            }
        },
        onLongPress = { if (c.currentUrl.isNotEmpty()) { tab = 0; c.quickOpen = true; true } else false },
    )
    // correction d'un texte traduit : éditeur plein écran posé sur toute l'application (zone, texte, position, police, glossaire)
    c.editTarget?.let { et -> BlockEditor(graph, et) { c.dismissEdit() } }
    // nouveautés de la version qui vient d'être installée (une seule fois)
    UpdateHost(graph)
    // aperçu des textes concernés avant l'enregistrement de termes du glossaire (au-dessus de l'éditeur comme des réglages)
    TermPreviewHost(graph)
    }
    }
}
