package app.manhwa

import androidx.activity.compose.BackHandler
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import app.manhwa.core.SeriesHint
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.util.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.manhwa.core.BrowsingLibrary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import app.manhwa.core.ChapterEntry
import app.manhwa.core.ChapterNav
import app.manhwa.core.LibraryView
import app.manhwa.core.PageTitles
import app.manhwa.core.RelativeTime
import app.manhwa.core.SeriesEntry
import app.manhwa.core.SeriesFilter
import app.manhwa.core.SeriesSort

/** Fiche où l'œuvre [key] est rangée (elle a pu rejoindre une autre œuvre, ou changer de clé de fiche) ; nulle si elle n'est plus dans la bibliothèque. */
private fun BrowsingLibrary.entryOf(key: String): SeriesEntry? = groupKeyOf(key).let { g -> series().firstOrNull { it.key == g } }

/** Part de la page à partir de laquelle on propose de reprendre là où l'on s'était arrêté (en dessous, on repart du début). */
private fun resumeAt(percent: Int, done: Boolean) = if (!done && percent in 4..93) percent else 0

/** Ce qui est tapé ou choisi dans la liste des œuvres : conservé quand on ouvre une œuvre puis qu'on revient (avec l'endroit où la liste était défilée). */
private class LibraryUi {
    var query by mutableStateOf("")
    var filter by mutableStateOf(SeriesFilter.ALL)
    val seen = librarySeen
    /** Sélection de plusieurs œuvres (pour les oublier d'un coup) : clés des fiches choisies. */
    var selecting by mutableStateOf(false)
    var selected by mutableStateOf(setOf<String>())
    fun endSelection() { selecting = false; selected = emptySet() }
}

/** Lignes, chapitres et jauges déjà apparus (pendant la session) : revenir à la bibliothèque ne rejoue pas leur arrivée. */
private val librarySeen = HashSet<Any>()

/** Page de la bibliothèque : la liste, la fiche d'une œuvre et ses sous-pages, l'historique. [depth] : profondeur (pour le sens des transitions). */
@Immutable
private data class Route(val kind: Int, val key: String? = null) {
    val depth get() = when (kind) { HOME -> 0; SERIES, HISTORY -> 1; else -> 2 }
    companion object { const val HOME = 0; const val SERIES = 1; const val GLOSSARY = 2; const val MEMORY = 3; const val HISTORY = 4 }
}

// ---------- couverture qui vole entre la liste et la fiche ----------

/**
 * Vol de la couverture d'une œuvre entre sa ligne dans la liste et l'en-tête de sa fiche (et retour). Une copie de la couverture glisse et grandit par-dessus les deux
 * pages pendant qu'elles se croisent ; la vraie couverture d'arrivée attend, invisible, d'être rejointe. Rien de plus n'est mesuré (une transition « partagée » de
 * Compose mesure toute la bibliothèque deux fois, à chaque mise en page) et la copie ne bouge que par sa couche graphique. Positions dans le repère de la bibliothèque.
 */
@Stable
private class CoverFlight {
    /** œuvre dont la couverture vole (nulle : aucun vol) */
    var key by mutableStateOf<String?>(null); private set
    var title = ""; private set
    var from = Rect.Zero; private set
    /** arrivée : relevée quand la couverture d'arrivée se place (aller), connue d'avance (retour) */
    var to by mutableStateOf<Rect?>(null)
    /** avancement du vol (0 au départ, 1 à l'arrivée) ; remis à 0 dès le lancement, avant même la première image */
    var p by mutableFloatStateOf(0f)
    /** repère de la bibliothèque, et couverture de la fiche ouverte (départ du retour) */
    var root: LayoutCoordinates? = null
    var header: LayoutCoordinates? = null
    /** où était la couverture de chaque œuvre ouverte depuis la liste (arrivée du retour) */
    private val rows = HashMap<String, Rect>()

    fun launch(key: String, title: String, from: Rect, to: Rect?) { this.title = title; this.from = from; this.to = to; p = 0f; this.key = key }
    fun end() { key = null; to = null }
    fun rowOf(key: String): Rect? = rows[key]
    fun keepRow(key: String, r: Rect) { rows[key] = r }
    /** Rectangle de [c] dans le repère de la bibliothèque (nul si l'un des deux n'est plus à l'écran). */
    fun rectOf(c: LayoutCoordinates?): Rect? {
        val r = root
        if (r == null || c == null || !r.isAttached || !c.isAttached) return null
        val b = r.localBoundingBoxOf(c, clipBounds = false)
        // hors de la bibliothèque (ligne sortie de l'écran) : pas de vol
        return if (b.width > 1f && b.height > 1f && b.bottom > 0f && b.top < r.size.height) b else null
    }
}

/** La copie qui vole, au-dessus des pages ; elle attend sur la ligne que la fiche soit placée, et le vol s'arrête de lui-même s'il ne trouve pas son arrivée. */
@Composable
private fun CoverFlightLayer(graph: AppGraph, flight: CoverFlight) {
    val k = flight.key ?: return
    val target = flight.to
    LaunchedEffect(k) { delay(700); if (flight.to == null && flight.key == k) flight.end() }
    if (target != null) LaunchedEffect(k, target) {
        animate(0f, 1f, animationSpec = spring(0.82f, 420f)) { v, _ -> flight.p = v }
        flight.end()
    }
    val box = target ?: flight.from
    if (box.width <= 0f || box.height <= 0f) return
    val d = LocalDensity.current
    CoverTile(
        graph, k, flight.title,
        Modifier.size(with(d) { box.width.toDp() }, with(d) { box.height.toDp() }).graphicsLayer {
            val f = flight.from; val to = flight.to
            if (to == null) { translationX = f.left; translationY = f.top; return@graphicsLayer }
            val p = flight.p
            transformOrigin = TransformOrigin(0f, 0f)
            scaleX = lerp(f.width / to.width, 1f, p); scaleY = lerp(f.height / to.height, 1f, p)
            translationX = lerp(f.left, to.left, p); translationY = lerp(f.top, to.top, p)
        },
        raised = true,
    )
}

private val LocalCoverFlight = compositionLocalOf<CoverFlight?> { null }

/**
 * Bibliothèque : œuvres lues (recherche, filtre En cours / Terminées / Favoris, tri), chapitres de chaque œuvre, pages enregistrées et historique. La reprise de lecture est sur l'accueil.
 * [onOpen] reçoit l'adresse et l'avancement à reprendre (0 = depuis le début). Les titres sont toujours simples : l'œuvre et le chapitre, pas le titre brut de la page.
 * Passer d'une page à l'autre s'enfonce (vers une fiche) ou remonte (vers la liste) ; la couverture de l'œuvre vole de la liste à la fiche.
 */
@Composable
fun LibraryScreen(graph: AppGraph, onOpen: (url: String, resumeAt: Int) -> Unit) {
    val lib = graph.library.library
    val ui = remember { LibraryUi() }
    val listState = rememberLazyListState()
    var seriesKey by remember { mutableStateOf<String?>(null) }
    var history by remember { mutableStateOf(false) }
    var glossary by remember { mutableStateOf(false) }
    var memory by remember { mutableStateOf(false) }
    val motion = LocalMotion.current
    val flight = remember { CoverFlight() }
    // ouvrir une œuvre depuis sa ligne : sa couverture part de la ligne ; refermer la fiche : elle y retourne (si elle venait de la liste)
    val openSeries: (String, String, Rect?) -> Unit = { k, title, from ->
        if (motion.lively && from != null) { flight.keepRow(k, from); flight.launch(k, title, from, null) }
        seriesKey = k
    }
    // à chaque visite, la traduction notée est vérifiée contre le cache des traductions (cache vidé, place libérée) : rien n'est attendu, la liste se corrige si besoin
    LaunchedEffect(Unit) { graph.library.refresh(graph.seen, graph.cache::hasFile) }
    val closeSeries: () -> Unit = {
        val k = seriesKey
        val from = flight.rectOf(flight.header)
        val back = k?.let { flight.rowOf(it) }
        val title = k?.let { kk -> lib.entryOf(kk)?.title }
        if (motion.lively && k != null && from != null && back != null && title != null) flight.launch(k, title, from, back)
        seriesKey = null
    }
    BackHandler(enabled = seriesKey != null || history) { if (history) history = false else if (glossary) glossary = false else if (memory) memory = false else closeSeries() }
    val key = seriesKey
    val entry = if (key == null) null else lib.entryOf(key)
    val exists = key == null || entry != null
    if (key != null && !exists) LaunchedEffect(key) { seriesKey = null; glossary = false; memory = false }
    val route = when {
        history -> Route(Route.HISTORY)
        key != null && entry != null && glossary -> Route(Route.GLOSSARY, key)
        key != null && entry != null && memory -> Route(Route.MEMORY, key)
        key != null && exists -> Route(Route.SERIES, key)
        else -> Route(Route.HOME)
    }
    Box(Modifier.fillMaxSize().onPlaced { flight.root = it }) {
        CompositionLocalProvider(LocalCoverFlight provides flight) {
            AnimatedContent(
                targetState = route, label = "bibliothèque",
                transitionSpec = {
                    if (motion.none) EnterTransition.None togetherWith ExitTransition.None
                    // une couverture vole : les pages se croisent en fondu, sans bouger (le mouvement, c'est la couverture)
                    else if (flight.key != null) fadeIn(motion.fade(160), initialAlpha = 0.3f) togetherWith fadeOut(motion.exit())
                    else if (targetState.depth >= initialState.depth) {
                        // on s'enfonce : la page arrive d'un peu plus près, l'autre recule
                        (fadeIn(motion.fade(160), initialAlpha = 0.3f) + scaleIn(motion.enter(), initialScale = motion.startScale(0.96f))) togetherWith
                            (fadeOut(motion.exit()) + scaleOut(motion.exit(), targetScale = motion.startScale(1.03f)))
                    } else {
                        (fadeIn(motion.fade(160), initialAlpha = 0.3f) + scaleIn(motion.enter(), initialScale = motion.startScale(1.03f))) togetherWith
                            (fadeOut(motion.exit()) + scaleOut(motion.exit(), targetScale = motion.startScale(0.96f)))
                    }
                },
            ) { r ->
                val e = r.key?.let { k -> lib.entryOf(k) }
                when (r.kind) {
                    Route.HISTORY -> HistoryPage(graph, onBack = { history = false }, onOpen = { u -> onOpen(u, 0) })
                    Route.GLOSSARY -> if (e != null) SubPageBody("Glossaire · ${e.title}", onBack = { glossary = false }) { GlossaryScreen(graph, e.key to e.title) }
                    Route.MEMORY -> if (e != null) SubPageBody("Mémoire · ${e.title}", onBack = { memory = false }) { SeriesMemoryScreen(graph, e.key) }
                    Route.SERIES -> if (r.key != null) SeriesPage(graph, r.key, onBack = closeSeries, onGlossary = { glossary = true }, onMemory = { memory = true }, onOpen = onOpen)
                    else -> LibraryHome(graph, ui, listState, onOpenSeries = openSeries, onHistory = { history = true }, onOpen = onOpen)
                }
            }
        }
        CoverFlightLayer(graph, flight)
    }
}

@Composable
private fun LibraryHome(graph: AppGraph, ui: LibraryUi, listState: LazyListState, onOpenSeries: (String, String, Rect?) -> Unit, onHistory: () -> Unit, onOpen: (String, Int) -> Unit) {
    val lib = graph.library.library
    val cs = MaterialTheme.colorScheme
    val ctx = LocalContext.current
    val haptics = rememberHaptics()
    val now = System.currentTimeMillis()
    val series = remember(lib) { lib.series() }
    val sort = SeriesSort.of(graph.settingsStore.settings.librarySort)
    val shown = remember(series, ui.query, ui.filter, sort) { LibraryView.series(series, ui.query, ui.filter, sort) }
    val counts = remember(series, ui.query) { LibraryView.counts(series, ui.query) }
    val saved = remember(lib.favorites, lib.titleFixes, ui.query) {
        lib.favorites.map { it to PageTitles.simple(it.url, it.title, lib) }.filter { (f, t) -> LibraryView.matches(ui.query, t.main, t.detail ?: "", PageTitles.site(f.url)) }
    }
    val read = series.sumOf { it.doneChapters }
    val finished = series.count { it.finished }
    var confirm by remember { mutableStateOf(false) }
    var confirmMerge by remember { mutableStateOf(false) }
    // une œuvre choisie a pu disparaître (oubliée ailleurs) ou changer de clé de fiche (regroupée) : la sélection ne garde que ce qui est encore là
    val selected = remember(ui.selected, series) { ui.selected.filterTo(LinkedHashSet()) { k -> series.any { it.key == k } } }
    if (ui.selecting && series.isEmpty()) LaunchedEffect(Unit) { ui.endSelection() }
    BackHandler(enabled = ui.selecting) { ui.endSelection() }
    // les illustrations qui manquent sont cherchées en arrière-plan, celles de l'écran d'abord ; elles apparaissent une à une
    LaunchedEffect(shown, series) { graph.coverFetcher.request(shown); graph.coverFetcher.request(series) }
    if (confirm) {
        val chosen = series.filter { it.key in selected }
        val n = chosen.size
        MochiDialog(
            onDismissRequest = { confirm = false }, title = if (n > 1) "Oublier ces $n œuvres ?" else "Oublier cette œuvre ?",
            buttons = { d ->
                TextAction("Annuler", { d.close { confirm = false } })
                PrimaryButton("Oublier", {
                    d.close {
                        confirm = false
                        graph.library.removeSeries(chosen.map { it.key })
                        chosen.flatMap { it.members }.forEach { graph.covers.forget(it) }
                        ui.endSelection()
                        Toast.makeText(ctx, if (n > 1) "$n œuvres oubliées" else "Œuvre oubliée", Toast.LENGTH_SHORT).show()
                    }
                }, compact = true)
            },
        ) {
            Text(
                (if (n > 1) "Leurs chapitres, leur avancement et leurs favoris seront retirés de la bibliothèque" else "Ses chapitres, leur avancement et son favori seront retirés de la bibliothèque") +
                    " (sur tous les sites où vous l'avez lue). Les traductions déjà calculées restent en cache.",
                style = MaterialTheme.typography.bodyMedium,
            )
            chosen.take(6).forEach { Text("· ${it.title}", style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis) }
            if (n > 6) Text("… et ${n - 6} autre${if (n - 6 > 1) "s" else ""}", style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
        }
    }
    if (confirmMerge) {
        val chosen = series.filter { it.key in selected }
        MochiDialog(
            onDismissRequest = { confirmMerge = false }, title = "Fusionner ces ${chosen.size} œuvres ?",
            buttons = { d ->
                TextAction("Annuler", { d.close { confirmMerge = false } })
                PrimaryButton("Fusionner", {
                    d.close {
                        confirmMerge = false
                        graph.library.merge(chosen.map { it.key })
                        ui.endSelection()
                        Toast.makeText(ctx, "Œuvres fusionnées : une seule fiche", Toast.LENGTH_SHORT).show()
                    }
                }, compact = true)
            },
        ) {
            Text(
                "Elles n'auront plus qu'une fiche : les chapitres VF et les chapitres traduits y sont réunis, chacun dans sa partie. « Séparer les sites… » dans la fiche permet de défaire.",
                style = MaterialTheme.typography.bodyMedium,
            )
            chosen.take(6).forEach { Text("· ${it.title}" + (if (it.onlyFrench) " (VF)" else ""), style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis) }
        }
    }
    Column(Modifier.fillMaxSize()) {
        PopIn(ui.selecting, origin = TransformOrigin(0.5f, 0f)) {
            val all = shown.map { it.key }.toSet()
            SelectionBar(
                if (selected.isEmpty()) "Touchez des œuvres" else "${selected.size} sélectionnée${if (selected.size > 1) "s" else ""}",
                allSelected = all.isNotEmpty() && selected.containsAll(all),
                onAll = { ui.selected = if (selected.containsAll(all)) selected - all else selected + all },
                onClose = { ui.endSelection() },
            ) {
                // la même œuvre lue en VF sur un site et traduite sur un autre (titres différents) : une seule fiche
                if (selected.size >= 2) TextAction("Fusionner", { confirmMerge = true })
                MochiIconButton(Icons.Filled.Delete, "Oublier les œuvres sélectionnées", { confirm = true }, enabled = selected.isNotEmpty(), tint = cs.error)
            }
        }
        LazyColumn(Modifier.weight(1f).fillMaxWidth().probeDrawn(UiProbe.LIBRARY).padding(horizontal = 18.dp), state = listState, verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item {
                ScreenHeader(
                    "Bibliothèque",
                    if (series.isEmpty()) "Vos lectures apparaîtront ici"
                    else "${series.size} œuvre${if (series.size > 1) "s" else ""} · $read chapitre${if (read > 1) "s" else ""} lu${if (read > 1) "s" else ""}" +
                        (if (finished > 0) " · $finished terminée${if (finished > 1) "s" else ""}" else ""),
                )
            }
            if (series.isEmpty()) {
                item {
                    MochiCard(Modifier.fillMaxWidth(), contentPadding = 22.dp, shape = Forms.hero) {
                        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { MascotPortrait(132.dp, always = true) }
                        Spacer(Modifier.height(8.dp))
                        Text("Rien à reprendre pour l'instant", style = MaterialTheme.typography.titleLarge)
                        Spacer(Modifier.height(6.dp))
                        Text(
                            "Ouvrez un chapitre dans l'onglet Lecture : l'œuvre, ses chapitres et l'endroit où vous vous êtes arrêté s'ajouteront ici tout seuls. Les chapitres lus en français sur un site de scans VF et ceux traduits par l'application se rangent ensemble.",
                            color = cs.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                }
            } else {
                item {
                    // recherche, tri (menu), historique et autres actions sur une seule ligne : la liste des œuvres reste en vue
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.weight(1f)) { SearchField(ui.query, { ui.query = it }, "Rechercher une œuvre") }
                        var menu by remember { mutableStateOf(false) }
                        Box {
                            MochiIconButton(AppIcons.Sort, "Trier", { menu = true }, tint = if (sort != SeriesSort.RECENT) cs.primary else cs.onSurfaceVariant)
                            MochiMenu(expanded = menu, onDismissRequest = { menu = false }) {
                                SeriesSort.values().forEach { option ->
                                    MochiMenuItem(option.label, { menu = false; graph.settingsStore.update { it.copy(librarySort = option.id) } }, checked = option == sort)
                                }
                            }
                        }
                        MochiIconButton(AppIcons.Clock, "Historique", onHistory, tint = cs.onSurfaceVariant)
                        var more by remember { mutableStateOf(false) }
                        Box {
                            MochiIconButton(Icons.Filled.MoreVert, "Plus d'actions", { more = true }, tint = cs.onSurfaceVariant)
                            MochiMenu(expanded = more, onDismissRequest = { more = false }) {
                                MochiMenuItem("Sélectionner des œuvres", { more = false; ui.selecting = true }, leading = Icons.Filled.CheckCircle)
                                MochiMenuItem("Actualiser la bibliothèque", {
                                    more = false
                                    graph.library.refresh(graph.seen, graph.cache::hasFile) { n ->
                                        Toast.makeText(ctx, if (n == 0) "Bibliothèque à jour" else "Bibliothèque actualisée : $n chapitre${if (n > 1) "s" else ""} ne ${if (n > 1) "sont" else "est"} plus traduit${if (n > 1) "s" else ""} (traduction effacée du cache)", Toast.LENGTH_LONG).show()
                                    }
                                }, leading = Icons.Filled.Refresh)
                            }
                        }
                    }
                }
                item {
                    val filters = SeriesFilter.values().toList()
                    ChipRow(
                        filters.map { f -> "${f.label} (${counts[f] ?: 0})" }, filters.indexOf(ui.filter), { i -> ui.filter = filters[i] },
                        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(vertical = 2.dp),
                    )
                }
                if (shown.isEmpty()) {
                    item {
                        Text(
                            when {
                                ui.query.isNotBlank() -> "Aucune œuvre ne correspond à « ${ui.query.trim()} »."
                                ui.filter == SeriesFilter.FAVORITES -> "Aucun favori : touchez le cœur dans la barre de lecture ou dans la fiche d'une œuvre."
                                ui.filter == SeriesFilter.FINISHED -> "Aucune œuvre terminée : ouvrez une œuvre et choisissez « Terminée »."
                                else -> "Aucune œuvre en cours."
                            },
                            color = cs.onSurfaceVariant, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(horizontal = 4.dp),
                        )
                    }
                }
                items(shown.withIndex().toList(), key = { it.value.key }) { (i, e) ->
                    Entrance(e.key, i + 1, ui.seen) {
                        SeriesRow(
                            graph, e, now, ui.seen, selecting = ui.selecting, selected = e.key in selected,
                            onLongClick = { if (!ui.selecting) { haptics.long(); ui.selecting = true; ui.selected = setOf(e.key) } },
                        ) { from ->
                            if (ui.selecting) { haptics.tick(); ui.selected = if (e.key in selected) selected - e.key else selected + e.key }
                            else onOpenSeries(e.key, e.title, from)
                        }
                    }
                }
            }
            if (saved.isNotEmpty() && !ui.selecting) {
                item { SectionLabel("Pages enregistrées") }
                items(saved, key = { "f" + it.first.url }) { (f, t) ->
                    MochiCard(Modifier.fillMaxWidth(), onClick = { onOpen(f.url, 0) }, contentPadding = 0.dp, style = PressStyle.ROW) {
                        Row(Modifier.padding(start = 16.dp, top = 6.dp, bottom = 6.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(t.main, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(listOfNotNull(t.detail, PageTitles.site(f.url)).joinToString(" · "), style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant, maxLines = 1)
                            }
                            MochiIconButton(Icons.Filled.Delete, "Retirer", { graph.library.removeFavorite(f.url) }, tint = cs.onSurfaceVariant)
                        }
                    }
                }
            }
            item { Spacer(Modifier.height(24.dp)) }
        }
    }
}

/**
 * Barre de sélection (plusieurs œuvres, plusieurs chapitres) : fermer, combien sont choisis, tout choisir ou ne rien choisir, puis les actions. Elle reste en haut pendant
 * que la liste défile.
 */
@Composable
private fun SelectionBar(label: String, allSelected: Boolean, onAll: () -> Unit, onClose: () -> Unit, actions: @Composable RowScope.() -> Unit) {
    val cs = MaterialTheme.colorScheme
    MochiCard(Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, top = 6.dp, bottom = 4.dp), contentPadding = 0.dp, level = Pate.RAISED, tint = cs.primary) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
            MochiIconButton(Icons.Filled.Close, "Terminer la sélection", onClose)
            Text(label, Modifier.weight(1f).padding(horizontal = 4.dp), style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            TextAction(if (allSelected) "Aucun" else "Tout", onAll)
            actions()
        }
    }
}

/** Rond de sélection d'une ligne : vide, ou plein avec une coche. */
@Composable
private fun SelectMark(selected: Boolean, modifier: Modifier = Modifier) {
    val cs = MaterialTheme.colorScheme
    Box(
        modifier.size(26.dp).clip(CircleShape)
            .background(if (selected) cs.primary else Color.Transparent)
            .border(2.dp, if (selected) cs.primary else cs.onSurfaceVariant.copy(alpha = 0.6f), CircleShape),
        contentAlignment = Alignment.Center,
    ) { if (selected) Icon(Icons.Filled.Check, null, Modifier.size(17.dp), tint = cs.onPrimary) }
}

/**
 * Synopsis de l'œuvre : cinq lignes, puis « Lire la suite » quand le texte est plus long ; un appui déplie ou replie (la carte s'ouvre en douceur). Il s'affiche en
 * français dès que la traduction faite sur le téléphone est là ([french]), avec « Voir l'original » pour lire le texte du site ; en attendant (ou si la traduction
 * n'est pas possible) c'est l'original, avec la mention « Traduction en cours… » tant qu'elle se fait.
 */
@Composable
private fun SynopsisCard(original: String, french: String?, translating: Boolean) {
    val cs = MaterialTheme.colorScheme
    val motion = LocalMotion.current
    var showOriginal by remember(original) { mutableStateOf(false) }
    val text = if (french != null && !showOriginal) french else original
    var expanded by remember(text) { mutableStateOf(false) }
    var overflow by remember(text) { mutableStateOf(false) }
    MochiCard(Modifier.fillMaxWidth(), onClick = { expanded = !expanded }, contentPadding = 16.dp, style = PressStyle.ROW) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Synopsis", style = MaterialTheme.typography.titleSmall, color = cs.onSurfaceVariant, modifier = Modifier.weight(1f))
            if (french != null) {
                TextAction(if (showOriginal) "Voir la traduction" else "Voir l'original", { showOriginal = !showOriginal })
            } else if (translating) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    MochiLoader(size = 14.dp)
                    Spacer(Modifier.width(6.dp))
                    Text("Traduction en cours…", style = MaterialTheme.typography.labelMedium, color = cs.onSurfaceVariant)
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(
            text, style = MaterialTheme.typography.bodyMedium,
            maxLines = if (expanded) Int.MAX_VALUE else 5, overflow = TextOverflow.Ellipsis,
            onTextLayout = { if (!expanded) overflow = it.hasVisualOverflow },
            modifier = if (motion.none) Modifier else Modifier.animateContentSize(motion.glide()),
        )
        if (overflow || expanded) {
            Spacer(Modifier.height(6.dp))
            Text(if (expanded) "Réduire" else "Lire la suite", style = MaterialTheme.typography.labelLarge, color = cs.primary)
        }
    }
}

/** Une œuvre de la liste : couverture (qui volera vers la fiche), titre, statut, avancement en chapitres (jauge) et cœur. */
@Composable
private fun SeriesRow(
    graph: AppGraph, e: SeriesEntry, now: Long, seen: MutableSet<Any>, selecting: Boolean = false, selected: Boolean = false, onLongClick: (() -> Unit)? = null,
    onClick: (coverAt: Rect?) -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    val flight = LocalCoverFlight.current
    // la couverture se souvient seulement d'où elle est placée (aucun calcul à chaque défilement) ; son rectangle n'est calculé qu'à l'appui
    val coverAt = remember { arrayOfNulls<LayoutCoordinates>(1) }
    MochiCard(
        Modifier.fillMaxWidth(), onClick = { if (!selecting) UiProbe.tap(UiProbe.SERIES); onClick(flight?.rectOf(coverAt[0])) }, onLongClick = onLongClick, contentPadding = 0.dp,
        tint = if (selected) cs.primary else Color.Unspecified,
    ) {
        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.padding(start = 10.dp, top = 10.dp, bottom = 10.dp)) {
                CoverTile(
                    graph, e.key, e.title,
                    Modifier.width(60.dp).height(86.dp).onPlaced { coverAt[0] = it }
                        // pendant le vol (aller ou retour), c'est la copie qui se montre
                        .graphicsLayer { alpha = if (flight?.key == e.key) 0f else 1f },
                    raised = true,
                )
            }
            Column(Modifier.weight(1f).padding(horizontal = 14.dp, vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                // la pastille « Terminée » suit le titre : la ligne de détails garde toute la largeur et ne se coupe jamais au milieu d'une date
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(e.title, Modifier.weight(1f, fill = false), style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    if (e.finished) StatusPill("Terminée", cs.primary)
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    // lue en VF sur un site de scans français, traduite par l'application, ou les deux
                    sourceLabel(e)?.let { StatusPill(it, cs.primary) }
                    Text(
                        listOfNotNull(
                            if (e.chapters > 0) "${e.chapters} chapitre${if (e.chapters > 1) "s" else ""}" else null,
                            if (e.doneChapters > 0) "${e.doneChapters} lu${if (e.doneChapters > 1) "s" else ""}" else null,
                            RelativeTime.fr(now, e.lastVisited),
                        ).joinToString(" · "),
                        style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                }
                if (e.chapters > 0 && e.doneChapters > 0) {
                    MochiProgress((e.doneChapters.toFloat() / e.chapters).coerceIn(0f, 1f), Modifier.fillMaxWidth(0.72f).padding(top = 4.dp), height = 5.dp, key = "row:" + e.key + e.doneChapters, seen = seen)
                }
            }
            if (selecting) SelectMark(selected, Modifier.padding(end = 14.dp))
            else PopToggle(
                e.favorite, Icons.Filled.Favorite, Icons.Filled.FavoriteBorder, if (e.favorite) "Retirer des favoris" else "Ajouter aux favoris",
                { graph.library.toggleSeriesFavorite(e.key, e.title) }, Modifier.padding(end = 4.dp),
            )
        }
    }
}

/** « VF » quand tous les chapitres ouverts de l'œuvre ont été lus en français sur un site de scans ; rien quand elle mêle VF et traduit, ou n'a rien en VF. */
private fun sourceLabel(e: SeriesEntry): String? = if (e.onlyFrench) "VF" else null

/**
 * Fiche d'une œuvre : en-tête à sa couleur (couverture, titre, sites, statut), continuer, chapitre suivant, page de l'œuvre et liste des chapitres avec leur avancement.
 * Les chapitres lus en VF sur un site de scans français et ceux traduits par l'application sont ensemble, dans l'ordre, chacun marqué de sa provenance. Un appui long (ou le menu)
 * permet d'en choisir plusieurs pour les retirer ou les marquer lus d'un coup.
 */
@Composable
private fun SeriesPage(graph: AppGraph, key: String, onBack: () -> Unit, onGlossary: () -> Unit, onMemory: () -> Unit, onOpen: (String, Int) -> Unit) {
    val lib = graph.library.library
    val cs = MaterialTheme.colorScheme
    val ctx = LocalContext.current
    val haptics = rememberHaptics()
    val now = System.currentTimeMillis()
    // [key] : l'œuvre ouverte depuis la liste ; sa fiche peut avoir pris la clé d'une autre œuvre (regroupement) : tout ce qui est propre à la fiche suit [entry]
    val entry = remember(lib, key) { lib.entryOf(key) }
    val chapters = remember(lib, key) { lib.chapters(key) }
    var menu by remember { mutableStateOf(false) }
    var confirm by remember { mutableStateOf(false) }
    var linkDialog by remember { mutableStateOf(false) }
    var splitDialog by remember { mutableStateOf(false) }
    var chapterQuery by remember { mutableStateOf("") }
    var selecting by remember { mutableStateOf(false) }
    var picked by remember { mutableStateOf(setOf<String>()) }
    var confirmChapters by remember { mutableStateOf(false) }
    val shownChapters = remember(chapters, chapterQuery) { LibraryView.chapters(chapters, chapterQuery) }
    val seen = librarySeen
    BackHandler(enabled = selecting) { selecting = false; picked = emptySet() }
    if (entry == null) return
    val gk = entry.key
    val multi = entry.hosts.size > 1
    var addDialog by remember { mutableStateOf(false) }
    val fetching = entry.members.any { it in graph.chapterFetcher.busy }
    // « Ajouter tous les chapitres du site » : la page de l'œuvre est lue dans un navigateur caché ; le résultat est dit à la fin, la fiche se complète d'elle-même
    val addAll: (String) -> Unit = { member ->
        val host = lib.chapters(member).firstOrNull { it.key == member }?.host ?: member.substringBefore('|')
        Toast.makeText(ctx, "Lecture de la liste des chapitres sur $host…", Toast.LENGTH_SHORT).show()
        graph.chapterFetcher.fetch(member, graph.library.library.catalogSources(member)) { added, found ->
            Toast.makeText(
                ctx,
                when {
                    found == 0 -> "Aucune liste de chapitres lisible sur $host. Ouvrez la page de l'œuvre dans le lecteur, puis ⋮ › Ajouter les chapitres de cette œuvre."
                    added == 0 -> "Les $found chapitres de $host sont déjà dans la fiche"
                    else -> "$added chapitre${if (added > 1) "s" else ""} ajouté${if (added > 1) "s" else ""} depuis $host"
                },
                Toast.LENGTH_LONG,
            ).show()
        }
    }
    LaunchedEffect(gk) { graph.coverFetcher.request(listOf(entry)) }
    if (confirm) {
        MochiDialog(
            onDismissRequest = { confirm = false }, title = "Oublier cette œuvre ?",
            buttons = { d ->
                TextAction("Annuler", { d.close { confirm = false } })
                PrimaryButton("Oublier", { d.close { confirm = false; graph.library.removeSeries(gk); entry.members.forEach { graph.covers.forget(it) }; onBack() } }, compact = true)
            },
        ) {
            Text(
                "Ses chapitres, leur avancement et son favori seront retirés de la bibliothèque" + (if (multi) " (VF et traduits)" else "") +
                    ". Les traductions déjà calculées restent en cache.",
                style = MaterialTheme.typography.bodyMedium,
            )
        }
    }
    // chapitres choisis encore présents (un chapitre a pu être retiré entre-temps)
    val chosen = remember(picked, chapters) { chapters.filter { it.url in picked } }
    if (confirmChapters) {
        val n = chosen.size
        MochiDialog(
            onDismissRequest = { confirmChapters = false }, title = if (n > 1) "Retirer ces $n chapitres ?" else "Retirer ce chapitre ?",
            buttons = { d ->
                TextAction("Annuler", { d.close { confirmChapters = false } })
                PrimaryButton("Retirer", {
                    d.close {
                        confirmChapters = false
                        graph.library.removeChapters(chosen.flatMap { it.urls })
                        selecting = false; picked = emptySet()
                        Toast.makeText(ctx, if (n > 1) "$n chapitres retirés" else "Chapitre retiré", Toast.LENGTH_SHORT).show()
                    }
                }, compact = true)
            },
        ) {
            Text(
                (if (n > 1) "Ils disparaissent" else "Il disparaît") + " de la fiche avec leur avancement de lecture et de traduction. Les traductions restent en cache : rouvrir un chapitre le remet ici.",
                style = MaterialTheme.typography.bodyMedium,
            )
            if (n == chapters.count { !it.shortcut }) Text("Ce sont tous les chapitres : l'œuvre quittera peut-être la bibliothèque.", style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
        }
    }
    if (linkDialog) LinkSeriesDialog(graph, entry) { linkDialog = false }
    if (addDialog) AddChaptersDialog(graph, entry, addAll) { addDialog = false }
    if (splitDialog) SplitSeriesDialog(graph, entry) { splitDialog = false }
    val synopsis = entry.members.firstNotNullOfOrNull { graph.covers.synopsis.textOf(it) }
    val synopsisKey = entry.members.firstOrNull { graph.covers.synopsis.textOf(it) != null } ?: gk
    val synopsisFr = graph.covers.synopsis.frenchOf(synopsisKey)
    // la traduction française du synopsis se prépare dès que la fiche est ouverte (et que le synopsis est connu) ; elle attend un moment où aucun chapitre ne se traduit
    LaunchedEffect(synopsisKey, synopsis) { if (synopsis != null) graph.synopsisFrench.request(synopsisKey) }
    val lastDone = lib.progressOf(entry.lastUrl)?.done == true
    val resume = resumeAt(entry.percent, lastDone)
    // chapitre suivant : celui que la fiche connaît (ouvert ou ajouté depuis la liste du site), sinon deviné d'après l'adresse
    val nextUrl = if (lastDone) (lib.nextChapter(entry.lastUrl) ?: ChapterNav.next(entry.lastUrl)) else null
    val seriesUrl = BrowsingLibrary.seriesUrlOf(entry.lastUrl)
    Column(Modifier.fillMaxSize()) {
        PopIn(selecting, origin = TransformOrigin(0.5f, 0f)) {
            val all = shownChapters.filter { !it.shortcut }.map { it.url }.toSet()
            val allDone = chosen.isNotEmpty() && chosen.all { it.done }
            SelectionBar(
                if (chosen.isEmpty()) "Touchez des chapitres" else "${chosen.size} chapitre${if (chosen.size > 1) "s" else ""}",
                allSelected = all.isNotEmpty() && picked.containsAll(all),
                onAll = { picked = if (picked.containsAll(all)) picked - all else picked + all },
                onClose = { selecting = false; picked = emptySet() },
            ) {
                MochiIconButton(
                    AppIcons.DoneAll, if (allDone) "Marquer comme non lus" else "Marquer comme lus",
                    { graph.library.markDone(chosen.flatMap { it.urls }, !allDone); haptics.confirm() }, enabled = chosen.isNotEmpty(), tint = if (allDone) cs.primary else cs.onSurfaceVariant,
                )
                MochiIconButton(Icons.Filled.Delete, "Retirer les chapitres sélectionnés", { confirmChapters = true }, enabled = chosen.isNotEmpty(), tint = cs.error)
            }
        }
        LazyColumn(Modifier.weight(1f).fillMaxWidth().probeDrawn(UiProbe.SERIES).padding(horizontal = 18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item {
                Row(Modifier.fillMaxWidth().padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    MochiIconButton(Icons.AutoMirrored.Filled.ArrowBack, "Retour", onBack)
                    Spacer(Modifier.weight(1f))
                    PopToggle(entry.favorite, Icons.Filled.Favorite, Icons.Filled.FavoriteBorder, if (entry.favorite) "Retirer des favoris" else "Ajouter aux favoris", { graph.library.toggleSeriesFavorite(gk, entry.title) })
                    Box {
                        MochiIconButton(Icons.Filled.MoreVert, "Plus d'actions", { menu = true })
                        MochiMenu(expanded = menu, onDismissRequest = { menu = false }) {
                            MochiMenuItem("Sélectionner des chapitres", { menu = false; selecting = true }, enabled = chapters.isNotEmpty(), leading = Icons.Filled.CheckCircle)
                            MochiMenuItem(
                                if (fetching) "Lecture de la liste des chapitres…" else if (multi) "Ajouter tous les chapitres d'un site…" else "Ajouter tous les chapitres du site",
                                { menu = false; if (multi) addDialog = true else addAll(entry.members.first()) }, enabled = !fetching, leading = AppIcons.Book,
                            )
                            MochiMenuItem("Regrouper avec une autre œuvre…", { menu = false; linkDialog = true })
                            if (multi) MochiMenuItem("Séparer les sites…", { menu = false; splitDialog = true })
                            MochiMenuItem("Chercher l'illustration", { menu = false; graph.coverFetcher.retry(listOf(entry)) })
                            MochiMenuItem("Oublier cette œuvre", { menu = false; confirm = true }, destructive = true)
                        }
                    }
                }
            }
            item {
                // en-tête : une pâte éclairée de la couleur de l'œuvre
                MochiCard(Modifier.fillMaxWidth(), contentPadding = 14.dp, shape = Forms.hero, tint = seriesColor(gk)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        val flight = LocalCoverFlight.current
                        CoverTile(
                            graph, gk, entry.title,
                            Modifier.width(108.dp).height(156.dp)
                                .onPlaced { c ->
                                    flight?.header = c
                                    // aller : l'arrivée du vol, relevée une fois la fiche placée
                                    if (flight != null && flight.key == key && flight.to == null) flight.to = flight.rectOf(c)
                                }
                                .graphicsLayer { alpha = if (flight?.key == key) 0f else 1f },
                            raised = true,
                        )
                        Spacer(Modifier.width(16.dp))
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(entry.title, style = MaterialTheme.typography.headlineSmall, maxLines = 3, overflow = TextOverflow.Ellipsis)
                            Text(entry.host, style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            if (entry.frenchChapters > 0) {
                                Text(
                                    "${entry.frenchChapters} en VF" + (if (entry.translatedChapters > 0) " · ${entry.translatedChapters} traduit${if (entry.translatedChapters > 1) "s" else ""}" else ""),
                                    style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant,
                                )
                            }
                            Spacer(Modifier.height(4.dp))
                            Segmented(listOf("En cours", "Terminée"), if (entry.finished) 1 else 0, { i -> graph.library.setFinished(gk, i == 1) }, compact = true)
                        }
                    }
                    PopIn(entry.finished) {
                        Text("Elle repasse en cours dès que vous ouvrez un nouveau chapitre.", style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant, modifier = Modifier.padding(top = 10.dp))
                    }
                }
            }
            if (synopsis != null) item { SynopsisCard(synopsis, synopsisFr, synopsisKey in graph.synopsisFrench.pending) }
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 4.dp)) {
                    if (nextUrl != null) {
                        PrimaryButton("Lire le chapitre suivant", { onOpen(nextUrl, 0) }, Modifier.fillMaxWidth())
                        SoftButton("Relire · ${entry.chapter ?: "dernière page"}", { onOpen(entry.lastUrl, 0) }, Modifier.fillMaxWidth())
                    } else {
                        PrimaryButton(
                            if (resume > 0) "Reprendre · ${entry.chapter ?: "dernière page"} ($resume %)" else "Continuer · ${entry.chapter ?: "dernière page"}",
                            { onOpen(entry.lastUrl, resume) }, Modifier.fillMaxWidth(),
                        )
                    }
                    if (seriesUrl != null) SoftButton("Page de l'œuvre sur le site", { onOpen(seriesUrl, 0) }, Modifier.fillMaxWidth())
                }
            }
            item {
                val n = graph.glossary.seriesTerms.count { it.series == gk }
                LinkCard(
                    AppIcons.Bookmark, "Glossaire de cette œuvre",
                    if (n == 0) "Aucun terme : noms et mots à traduire comme vous le voulez" else "$n terme${if (n > 1) "s" else ""} propre${if (n > 1) "s" else ""} à cette œuvre",
                    onGlossary,
                )
            }
            item {
                // ce que la traduction a retenu de l'œuvre (personnages, narrateur, termes, lettres mal lues) : à voir et à corriger
                // lue en tâche de fond : la première lecture passe par le disque, et une traduction en cours peut tenir la mémoire de l'œuvre un instant ; la fiche
                // s'ouvre sans attendre, le résumé arrive aussitôt prêt
                val summary by produceState<String?>(null, gk) {
                    value = withContext(Dispatchers.IO) { memorySummary(try { graph.seriesMemory.stored(gk).let { m -> synchronized(m) { m.view(null, Lexicon.peek()) } } } catch (_: Throwable) { null }) }
                }
                LinkCard(AppIcons.Book, "Mémoire de cette œuvre", summary ?: "Ce que la traduction a retenu de cette œuvre", onMemory)
            }
            // chapitres lus en VF et chapitres traduits : chacun dans sa partie (un même numéro lu des deux côtés ne saute plus d'une place à l'autre selon la dernière
            // lecture) ; la partie qui va le plus loin d'abord. Le raccourci vers la page de l'œuvre d'un site ferme la partie de ce site, sans compter comme chapitre.
            val real = chapters.count { !it.shortcut }
            val parts = chapterParts(shownChapters, chapters)
            if (parts.size <= 1) item { SectionLabel(if (chapterQuery.isBlank()) "Chapitres ($real)" else "Chapitres (${shownChapters.count { !it.shortcut }} sur $real)") }
            if (chapters.size > 8) item { SearchField(chapterQuery, { chapterQuery = it }, "Chercher un chapitre (numéro ou mot)") }
            if (shownChapters.isEmpty() && chapterQuery.isNotBlank()) item { Text("Aucun chapitre ne correspond.", style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant) }
            for ((pi, part) in parts.withIndex()) {
                if (parts.size > 1) item(key = "part-${part.french}") {
                    val total = chapters.count { !it.shortcut && it.french == part.french }
                    val shown = part.list.count { !it.shortcut }
                    SectionLabel((if (part.french) "Chapitres VF" else "Chapitres traduits") + if (chapterQuery.isBlank()) " ($total)" else " ($shown sur $total)")
                }
                itemsIndexed(part.list, key = { _, c -> c.url }) { i, ch ->
                    Entrance(ch.url, pi * 1000 + i, seen) {
                        if (ch.shortcut) WorkPageRow(ch, selecting) { onOpen(ch.url, 0) }
                        else ChapterRow(graph, ch, now, seen, selecting, ch.url in picked,
                            onToggle = { haptics.tick(); picked = if (ch.url in picked) picked - ch.url else picked + ch.url },
                            onSelectStart = { haptics.long(); selecting = true; picked = setOf(ch.url) },
                            onOpen = { onOpen(ch.url, 0) })
                    }
                }
            }
            item { Spacer(Modifier.height(24.dp)) }
        }
    }
}

/** Une partie de la liste des chapitres d'une fiche : ceux lus en VF, ou ceux des sites traduits. */
private class ChapterPart(val french: Boolean, val list: List<ChapterEntry>)

/**
 * Parties de la liste : une seule quand l'œuvre n'a qu'une sorte de chapitres ; sinon les chapitres traduits et les chapitres VF, chacun dans l'ordre des numéros, celle
 * qui va le plus loin d'abord (à égalité, la VF). [all] : tous les chapitres de la fiche (pour savoir quelles parties existent même quand une recherche en vide une).
 */
private fun chapterParts(shown: List<ChapterEntry>, all: List<ChapterEntry>): List<ChapterPart> {
    val hasFr = all.any { it.french && !it.shortcut }
    val hasTr = all.any { !it.french && !it.shortcut }
    if (!(hasFr && hasTr)) return listOf(ChapterPart(hasFr, shown))
    fun top(fr: Boolean) = all.filter { it.french == fr && !it.shortcut }.mapNotNull { it.number }.maxOrNull() ?: -1.0
    val order = if (top(false) > top(true)) listOf(false, true) else listOf(true, false)
    return order.map { fr -> ChapterPart(fr, shown.filter { it.french == fr }) }
}

/** Ligne d'un chapitre de la fiche : numéro (et « VF » s'il a été lu en français), état de lecture, part traduite, avancement ; appui long : sélection. */
@Composable
private fun ChapterRow(
    graph: AppGraph, ch: ChapterEntry, now: Long, seen: MutableSet<Any>, selecting: Boolean, on: Boolean,
    onToggle: () -> Unit, onSelectStart: () -> Unit, onOpen: () -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    // un chapitre s'ouvre en haut : l'endroit où l'on s'était arrêté est proposé par le bouton « Reprendre à N % » (et par « Reprendre » plus haut), pas imposé
    MochiCard(
        Modifier.fillMaxWidth(),
        onClick = { if (selecting) onToggle() else onOpen() },
        onLongClick = { if (!selecting) onSelectStart() },
        contentPadding = 0.dp, tint = if (on) cs.primary else Color.Unspecified,
    ) {
        Row(Modifier.fillMaxWidth().padding(start = 16.dp, top = 4.dp, bottom = 4.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).padding(vertical = 8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(ch.label, Modifier.weight(1f, fill = false), style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    // lu en français sur un site de scans (VF) ; un chapitre traduit par l'application porte « Traduit à N % » plus bas
                    if (ch.french) StatusPill("VF", cs.primary)
                }
                Row(Modifier.padding(top = 3.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    val chipColor = if (ch.done) cs.primary else if (ch.percent > 0) cs.tertiary else cs.onSurfaceVariant
                    StatusPill(
                        if (ch.done) "Lu" else if (ch.percent > 0) "En cours · ${ch.percent} %" else if (ch.opened) "Ouvert" else "Non lu",
                        if (ch.opened || ch.done || ch.percent > 0) chipColor else cs.onSurfaceVariant.copy(alpha = 0.7f),
                    )
                    // un chapitre seulement connu par la liste du site n'a pas d'heure de lecture
                    if (ch.opened) Text(RelativeTime.fr(now, ch.lastVisited), style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                // part du chapitre déjà traduite (notée pendant la lecture) ; rien n'est affiché pour un chapitre lu avant que ce suivi existe
                if (ch.translated > 0) StatusPill("Traduit à ${ch.translated} %", cs.secondary, Modifier.padding(top = 5.dp))
                if (!ch.done && ch.percent > 0) {
                    MochiProgress(ch.percent / 100f, Modifier.fillMaxWidth().padding(top = 7.dp, end = 14.dp), color = cs.tertiary, height = 5.dp, key = ch.url + ch.percent, seen = seen)
                }
            }
            if (selecting) SelectMark(on, Modifier.padding(horizontal = 9.dp))
            else PopToggle(
                ch.done, AppIcons.DoneAll, AppIcons.DoneAll, if (ch.done) "Marquer comme non lu" else "Marquer comme lu",
                { graph.library.markDone(ch.urls, !ch.done) }, colorOn = cs.primary, colorOff = cs.onSurfaceVariant.copy(alpha = 0.45f),
            )
        }
    }
}

/** Raccourci vers la page de l'œuvre sur un site (la liste de tous ses chapitres) : en bas de la partie de ce site ; ce n'est pas un chapitre (ni compté, ni sélectionnable). */
@Composable
private fun WorkPageRow(ch: ChapterEntry, selecting: Boolean, onOpen: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    MochiCard(Modifier.fillMaxWidth().graphicsLayer { alpha = if (selecting) 0.5f else 1f }, onClick = { if (!selecting) onOpen() }, contentPadding = 0.dp, style = PressStyle.ROW) {
        Row(Modifier.fillMaxWidth().padding(start = 16.dp, top = 12.dp, bottom = 12.dp, end = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(ch.label, Modifier.weight(1f, fill = false), style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (ch.french) StatusPill("VF", cs.primary)
                }
                Text("Page de l'œuvre · tous les chapitres du site", style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant, modifier = Modifier.padding(top = 3.dp))
            }
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = cs.onSurfaceVariant)
        }
    }
}

/**
 * « Regrouper avec une autre œuvre » : la même œuvre lue sur un autre site sous un autre titre (« Le retour de la secte du mont Hua » en VF, « Return of the Mount Hua Sect »
 * traduite). L'œuvre choisie et celle-ci n'ont plus qu'une fiche ; leurs chapitres se rangent ensemble.
 */
@Composable
private fun LinkSeriesDialog(graph: AppGraph, entry: SeriesEntry, onDone: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val ctx = LocalContext.current
    val lib = graph.library.library
    var query by remember { mutableStateOf("") }
    val others = remember(lib, entry.key) { lib.series().filter { it.key != entry.key } }
    val shown = remember(others, query) { LibraryView.series(others, query, SeriesFilter.ALL, SeriesSort.RECENT).take(40) }
    MochiDialog(onDismissRequest = onDone, title = "Regrouper avec…", buttons = { d -> TextAction("Annuler", { d.close(onDone) }) }) { d ->
        Text("Choisissez la même œuvre lue sur un autre site (en VF, ou sous un autre titre) : ses chapitres rejoindront cette fiche, dans l'ordre.", style = MaterialTheme.typography.bodyMedium)
        if (others.isEmpty()) {
            Text("Aucune autre œuvre dans la bibliothèque.", style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
            return@MochiDialog
        }
        if (others.size > 6) SearchField(query, { query = it }, "Chercher une œuvre")
        shown.forEach { o ->
            MochiCard(
                Modifier.fillMaxWidth(),
                onClick = {
                    d.close {
                        graph.library.link(o.key, entry.key)
                        onDone()
                        Toast.makeText(ctx, "« ${o.title} » regroupée avec « ${entry.title} »", Toast.LENGTH_SHORT).show()
                    }
                },
                contentPadding = 12.dp, style = PressStyle.ROW,
            ) {
                Text(o.title, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(
                    listOfNotNull(o.hosts.joinToString(" · "), sourceLabel(o), "${o.chapters} chapitre${if (o.chapters > 1) "s" else ""}").joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (shown.isEmpty()) Text("Aucune œuvre ne correspond.", style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
    }
}

/** « Ajouter tous les chapitres d'un site » quand l'œuvre est lue sur plusieurs sites : on choisit le site (VF ou celui qu'on traduit). */
@Composable
private fun AddChaptersDialog(graph: AppGraph, entry: SeriesEntry, addAll: (String) -> Unit, onDone: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val lib = graph.library.library
    val chapters = remember(lib, entry.key) { lib.chapters(entry.key) }
    MochiDialog(onDismissRequest = onDone, title = "Ajouter tous les chapitres", buttons = { d -> TextAction("Fermer", { d.close(onDone) }) }) { d ->
        Text("La liste des chapitres du site choisi est lue ; ceux qui manquent entrent dans la fiche comme « Non lus ».", style = MaterialTheme.typography.bodyMedium)
        entry.members.forEach { m ->
            val own = chapters.filter { it.key == m && !it.shortcut }
            val host = own.firstOrNull()?.host ?: m.substringBefore('|')
            Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(host, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        (if (own.isNotEmpty() && own.all { it.french }) "VF · " else "") + "${own.size} chapitre${if (own.size > 1) "s" else ""} dans la fiche",
                        style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant, maxLines = 1,
                    )
                }
                TextAction(if (m in graph.chapterFetcher.busy) "En cours…" else "Ajouter", { d.close { addAll(m); onDone() } }, enabled = m !in graph.chapterFetcher.busy)
            }
        }
    }
}

/** « Séparer les sites » : une œuvre réunie à tort (même titre, autre œuvre) reprend sa propre fiche ; elle ne sera plus réunie d'elle-même. */
@Composable
private fun SplitSeriesDialog(graph: AppGraph, entry: SeriesEntry, onDone: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val lib = graph.library.library
    val chapters = remember(lib, entry.key) { lib.chapters(entry.key) }
    MochiDialog(onDismissRequest = onDone, title = "Sites de cette œuvre", buttons = { d -> TextAction("Fermer", { d.close(onDone) }) }) { d ->
        Text("Une œuvre réunie ici par erreur peut reprendre sa propre fiche.", style = MaterialTheme.typography.bodyMedium)
        entry.members.forEach { m ->
            val own = chapters.filter { it.key == m && !it.shortcut }
            val host = own.firstOrNull()?.host ?: m.substringBefore('|')
            val title = own.firstOrNull()?.url?.let { lib.titleOf(it) } ?: m.substringAfter('|')
            Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(title, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(
                        "$host · ${own.size} chapitre${if (own.size > 1) "s" else ""}" + (if (own.isNotEmpty() && own.all { it.french }) " · VF" else ""),
                        style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                }
                TextAction("Séparer", { d.close { graph.library.separate(m); onDone() } })
            }
        }
    }
}

/** Carte qui mène à une autre page : pastille d'icône, titre, résumé et chevron. */
@Composable
internal fun LinkCard(icon: ImageVector, title: String, summary: String, onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    MochiCard(Modifier.fillMaxWidth(), onClick = onClick, contentPadding = 14.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconBlob(icon, size = 40.dp)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                Text(summary, style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
            }
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = cs.onSurfaceVariant)
        }
    }
}

/** Historique des pages ouvertes, la plus récente d'abord, en titres simples (l'œuvre et le chapitre) ; la recherche porte sur ces titres et sur le site. */
@Composable
private fun HistoryPage(graph: AppGraph, onBack: () -> Unit, onOpen: (String) -> Unit) {
    val lib = graph.library.library
    val cs = MaterialTheme.colorScheme
    val now = System.currentTimeMillis()
    var query by remember { mutableStateOf("") }
    val titled = remember(lib.history, lib.titleFixes) { lib.history.map { it to PageTitles.simple(it.url, it.title, lib) } }
    val rows = remember(titled, query) {
        (if (query.isBlank()) titled else titled.filter { (h, t) -> LibraryView.matches(query, t.main, t.detail ?: "", PageTitles.site(h.url)) }).take(200)
    }
    val seen = remember { HashSet<Any>() }
    LazyColumn(Modifier.fillMaxSize().padding(horizontal = 18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item {
            Row(Modifier.fillMaxWidth().padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                MochiIconButton(Icons.AutoMirrored.Filled.ArrowBack, "Retour", onBack)
                Text("Historique", style = MaterialTheme.typography.headlineSmall, modifier = Modifier.weight(1f).padding(start = 4.dp))
                TextAction("Tout effacer", { graph.library.clearHistory() }, enabled = lib.history.isNotEmpty())
            }
        }
        if (lib.history.isNotEmpty()) item { SearchField(query, { query = it }, "Rechercher dans l'historique") }
        if (lib.history.isEmpty()) item { Text("Aucune page ouverte pour l'instant.", color = cs.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 8.dp)) }
        else if (rows.isEmpty()) item { Text("Aucune page ne correspond.", color = cs.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 8.dp)) }
        items(rows.withIndex().toList(), key = { "h" + it.value.first.url }) { (i, row) ->
            val (h, t) = row
            Entrance(h.url, i, seen) {
                MochiCard(Modifier.fillMaxWidth(), onClick = { onOpen(h.url) }, contentPadding = 0.dp, style = PressStyle.ROW) {
                    Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f).padding(vertical = 10.dp)) {
                            Text(t.main, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(listOfNotNull(t.detail, PageTitles.site(h.url), RelativeTime.fr(now, h.visitedAt)).joinToString(" · "), style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant, maxLines = 1)
                        }
                        MochiIconButton(Icons.Filled.Delete, "Supprimer", { graph.library.removeHistory(h.url) }, tint = cs.onSurfaceVariant)
                    }
                }
            }
        }
        item { Spacer(Modifier.height(24.dp)) }
    }
}
