@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)

package app.manhwa

import androidx.compose.foundation.Image
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.manhwa.core.HomeView
import app.manhwa.core.PageTitles
import app.manhwa.core.RelativeTime
import app.manhwa.core.ResumePlan
import app.manhwa.core.SeriesEntry
import app.manhwa.core.SiteTile
import app.manhwa.core.SourceLang
import app.manhwa.core.TargetLang

/** Nombre de tuiles de sites par ligne. */
private const val SITE_COLUMNS = 4

/** Jauges et entrées déjà jouées sur l'accueil (pendant la session) : revenir à l'accueil ne les rejoue pas. */
private val homeSeen = HashSet<Any>()

/**
 * Accueil de l'onglet Lecture, affiché tant qu'aucune page n'est ouverte : « Reprendre » en un geste, les œuvres en cours avec leur avancement et les sites que vous lisez.
 * Ce n'est pas la bibliothèque : ni recherche, ni tri, ni statut, ni historique, seulement des raccourcis (« Tout voir » mène à la bibliothèque).
 */
@Composable
fun HomeScreen(graph: AppGraph, onLibrary: () -> Unit) {
    val c = graph.controller
    val lib = graph.library.library
    val s = graph.settingsStore.settings
    val now = System.currentTimeMillis()
    val series = remember(lib) { lib.series() }
    val ongoing = remember(series) { HomeView.ongoing(series) }
    val hero = ongoing.firstOrNull()
    val others = remember(ongoing) { ongoing.drop(1).take(HomeView.MAX_ONGOING) }
    val sites = remember(lib, s.homeSites, s.homeHidden) { HomeView.sites(lib, HomeView.pinned(s), HomeView.hidden(s), series = series) }
    val hiddenCount = remember(s.homeHidden) { HomeView.hidden(s).size }
    val saved = remember(lib.favorites, lib.titleFixes) { lib.favorites.take(12).map { it to PageTitles.simple(it.url, it.title, lib) } }
    val seen = homeSeen
    AppBackground(Modifier.fillMaxSize().pointerInput(Unit) { detectTapGestures { } }) {
        LazyColumn(
            Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 6.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item { HomeHeader(s.source, s.target) }
            if (series.isEmpty() && sites.isEmpty() && saved.isEmpty()) {
                item { Entrance("welcome", 0, seen) { Welcome(graph) } }
            } else {
                if (hero != null) item { Entrance("hero", 0, seen) { ResumeCard(graph, hero, now, seen) } }
                else if (series.isNotEmpty()) item { Entrance("done", 0, seen) { AllFinished(onLibrary) } }
                if (others.isNotEmpty()) {
                    item { SectionTitle("En cours") { TextAction("Tout voir", onLibrary) } }
                    item {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(14.dp), contentPadding = PaddingValues(vertical = 6.dp)) {
                            items(others, key = { it.key }) { e ->
                                val plan = remember(lib, e) { HomeView.resumePlan(lib, e) }
                                PosterTile(graph, e, plan, seen) { c.load(plan.url, plan.resumeAt) }
                            }
                        }
                    }
                }
                item { SectionTitle("Vos sites") }
                item { SiteGrid(graph, sites) }
                if (hiddenCount > 0) item { TextAction("Rétablir les sites retirés ($hiddenCount)", { c.restoreSites() }) }
                if (saved.isNotEmpty()) {
                    item { SectionTitle("Favoris") }
                    item {
                        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            saved.forEach { (f, t) -> MochiChip(t.main, selected = false, onClick = { c.load(f.url) }, leading = Icons.Filled.Favorite, action = true) }
                        }
                    }
                }
            }
        }
    }
}

/** Nom de l'application, langues de la traduction en cours (dans un petit galet) et mascotte. */
@Composable
private fun HomeHeader(source: SourceLang, target: TargetLang) {
    val cs = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth().padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text("Manhwa Translator", style = MaterialTheme.typography.headlineSmall)
            Spacer(Modifier.height(5.dp))
            Row(
                Modifier.drawBehind {
                    drawRoundRect(cs.primary.copy(alpha = 0.12f), cornerRadius = CornerRadius(size.height / 2f))
                    drawRoundRect(cs.primary.copy(alpha = 0.22f), cornerRadius = CornerRadius(size.height / 2f), style = Stroke(1.dp.toPx()))
                }.padding(horizontal = 10.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(AppIcons.Translate, null, Modifier.size(15.dp), tint = cs.primary)
                Spacer(Modifier.width(6.dp))
                Text(
                    (if (source == SourceLang.AUTO) "Langue détectée" else sourceNames.getValue(source)) + " → " + targetNames.getValue(target) + " · sur le téléphone",
                    style = MaterialTheme.typography.labelMedium, color = cs.onSurface.copy(alpha = 0.9f), maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
        }
        MascotPortrait(64.dp)
    }
}

/** Première ouverture : rien n'a encore été lu. */
@Composable
private fun Welcome(graph: AppGraph) {
    val cs = MaterialTheme.colorScheme
    val m = LocalMatter.current
    MochiCard(Modifier.fillMaxWidth(), contentPadding = 20.dp, shape = Forms.hero) {
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { MascotPortrait(104.dp, always = true) }
        Text("Commencez par un site de lecture", style = MaterialTheme.typography.titleLarge)
        Spacer(Modifier.height(12.dp))
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            listOf(
                "Entrez l'adresse du site que vous lisez.",
                "Ouvrez un chapitre, puis touchez la mascotte au bout de la barre du bas pour le traduire (un second appui revient à l'original).",
                "Avant la première traduction, téléchargez les modèles dans Réglages › Modèles de traduction.",
            ).forEachIndexed { i, step ->
                Row(verticalAlignment = Alignment.Top) {
                    // numéro dans une petite boule de pâte d'accent
                    Box(Modifier.size(26.dp).accentFill(m, CircleShape, glow = false), contentAlignment = Alignment.Center) {
                        Text("${i + 1}", style = MaterialTheme.typography.labelLarge, color = cs.onPrimary)
                    }
                    Spacer(Modifier.width(12.dp))
                    Text(step, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 3.dp))
                }
            }
            Text("Vos œuvres, votre avancement et vos sites s'afficheront ici tout seuls.", style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
        }
        Spacer(Modifier.height(16.dp))
        PrimaryButton("Saisir une adresse", { graph.controller.requestAddress(pin = true) }, Modifier.fillMaxWidth())
    }
}

/** Toutes les œuvres lues sont marquées terminées : rien à reprendre. */
@Composable
private fun AllFinished(onLibrary: () -> Unit) {
    MochiCard(Modifier.fillMaxWidth(), contentPadding = 18.dp, shape = Forms.hero) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Rien en cours", style = MaterialTheme.typography.titleLarge)
                Spacer(Modifier.height(4.dp))
                Text("Toutes vos œuvres sont marquées terminées. Retrouvez-les, ou rouvrez-en une, dans la bibliothèque.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            MascotPortrait(72.dp)
        }
        Spacer(Modifier.height(12.dp))
        SoftButton("Ouvrir la bibliothèque", onLibrary)
    }
}

/**
 * « Reprendre » : la dernière œuvre lue, dans une carte éclairée de sa couleur, avec sa couverture, son avancement (une jauge qui se remplit en arrivant) et un bouton
 * qui rouvre le chapitre là où la lecture s'était arrêtée (ou ouvre le suivant s'il est lu).
 */
@Composable
private fun ResumeCard(graph: AppGraph, e: SeriesEntry, now: Long, seen: MutableSet<Any>) {
    val c = graph.controller
    val cs = MaterialTheme.colorScheme
    val lib = graph.library.library
    val plan = remember(lib, e) { HomeView.resumePlan(lib, e) }
    val open = { c.load(plan.url, plan.resumeAt) }
    MochiCard(Modifier.fillMaxWidth(), onClick = open, contentPadding = 16.dp, shape = Forms.hero, tint = seriesColor(e.key)) {
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
            CoverTile(graph, e.key, e.title, Modifier.width(92.dp).height(134.dp), raised = true)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Dernière lecture", style = MaterialTheme.typography.labelMedium, color = cs.onSurfaceVariant)
                Text(e.title, style = MaterialTheme.typography.titleLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(HomeView.caption(e, plan), style = MaterialTheme.typography.bodyMedium, color = cs.onSurface.copy(alpha = 0.9f))
                if (!plan.next && e.percent > 0) {
                    Row(Modifier.padding(top = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                        MochiProgress(e.percent / 100f, Modifier.weight(1f), color = cs.tertiary, height = 7.dp, key = "hero:" + e.key + e.percent, seen = seen)
                        Spacer(Modifier.width(8.dp))
                        Text("${e.percent} %", style = MaterialTheme.typography.labelMedium, color = cs.tertiary)
                    }
                }
                Text(
                    listOfNotNull(if (e.doneChapters > 0) "${e.doneChapters} chapitre${if (e.doneChapters > 1) "s" else ""} lu${if (e.doneChapters > 1) "s" else ""}" else null, RelativeTime.fr(now, e.lastVisited)).joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant,
                )
                Spacer(Modifier.height(4.dp))
                PrimaryButton(if (plan.next) "Chapitre suivant" else "Reprendre", open, Modifier.fillMaxWidth(), compact = true)
            }
        }
    }
}

/**
 * Une œuvre en cours : sa couverture (qu'on peut pencher sous le doigt, avec un reflet), une jauge dans le bas de la couverture (ou l'étiquette « Suivant » quand
 * le chapitre est lu), son titre et où elle en est.
 */
@Composable
private fun PosterTile(graph: AppGraph, e: SeriesEntry, plan: ResumePlan, seen: MutableSet<Any>, onOpen: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val m = LocalMatter.current
    val motion = LocalMotion.current
    val src = remember { MutableInteractionSource() }
    val fx = rememberPressFx(src)
    Column(
        Modifier.width(132.dp).followFinger(fx).combinedClickable(interactionSource = src, indication = null, role = Role.Button, onClick = onOpen),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        // l'ombre reste posée ; seule la couverture penche (dessinée à plat puis inclinée d'un bloc pendant l'appui)
        Box(Modifier.fillMaxWidth().height(178.dp).softShadow(Forms.cover, alpha = 0.55f, spread = 8.dp, offsetY = 5.dp).pressTransform(fx, PressStyle.COVER, motion)) {
            CoverTile(graph, e.key, e.title, Modifier.fillMaxSize(), light = fx)
            if (plan.next) {
                Text(
                    "Suivant", Modifier.align(Alignment.TopEnd).padding(8.dp).accentFill(m, CircleShape, glow = false).padding(horizontal = 9.dp, vertical = 2.dp),
                    style = MaterialTheme.typography.labelSmall, color = cs.onPrimary,
                )
            } else if (e.percent > 0) {
                Box(
                    Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(34.dp)
                        .clip(Forms.cover)
                        .drawBehind { drawRect(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.55f)))) },
                ) {
                    MochiProgress(e.percent / 100f, Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(horizontal = 9.dp, vertical = 9.dp), color = cs.tertiary, height = 5.dp, key = "tile:" + e.key + e.percent, seen = seen)
                }
            }
        }
        Text(e.title, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
        Text(HomeView.caption(e, plan), style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** Les sites sur [SITE_COLUMNS] colonnes, avec en dernier la tuile « Ajouter ». */
@Composable
private fun SiteGrid(graph: AppGraph, sites: List<SiteTile>) {
    val cells: List<SiteTile?> = sites + listOf<SiteTile?>(null)
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        cells.chunked(SITE_COLUMNS).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                row.forEach { cell ->
                    Box(Modifier.weight(1f)) { if (cell == null) AddSiteCell(graph) else SiteCell(graph, cell) }
                }
                repeat(SITE_COLUMNS - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

/** Pastille d'un site : son icône posée sur une pâte claire quand le navigateur l'a reçue, sinon sa première lettre sur une pâte à sa couleur. */
@Composable
private fun SiteIcon(graph: AppGraph, site: SiteTile, size: Dp, modifier: Modifier = Modifier) {
    val icon = remember(site.key) { graph.favicons.get(site.key) }
    val m = LocalMatter.current
    val shape = Squircle(size * 0.32f)
    val tile = if (icon != null) Modifier.pate(m, shape, Pate.RAISED) else Modifier.accentFill(m, shape, top = seriesColor(site.key), bottom = seriesColor(site.key + "·").copy(alpha = 0.85f), glow = false)
    Box(modifier.size(size).then(tile), contentAlignment = Alignment.Center) {
        if (icon != null) Image(icon, null, Modifier.size(size * 0.56f))
        else Text(site.name.take(1).uppercase(), style = MaterialTheme.typography.titleLarge, color = Color.White.copy(alpha = 0.95f))
    }
}

/** Tuile d'un site : un appui l'ouvre (l'icône s'écrase et rebondit), un appui long déplie un petit menu pour la retirer de l'accueil. */
@Composable
private fun SiteCell(graph: AppGraph, site: SiteTile) {
    val c = graph.controller
    val cs = MaterialTheme.colorScheme
    val motion = LocalMotion.current
    val haptics = rememberHaptics()
    var menu by remember { mutableStateOf(false) }
    val src = remember { MutableInteractionSource() }
    val fx = rememberPressFx(src)
    Box {
        Column(
            Modifier.fillMaxWidth()
                .combinedClickable(interactionSource = src, indication = null, onClick = { c.load(site.url) }, onLongClick = { haptics.long(); menu = true }, onLongClickLabel = "Retirer de l'accueil")
                .padding(vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            SiteIcon(graph, site, 54.dp, Modifier.pressTransform(fx, PressStyle.TILE, motion))
            Text(site.name, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                if (site.works > 0) "${site.works} œuvre${if (site.works > 1) "s" else ""}" else if (site.pinned) "Épinglé" else "Favori",
                style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant, maxLines = 1,
            )
        }
        MochiMenu(expanded = menu, onDismissRequest = { menu = false }, alignEnd = false) {
            MochiMenuItem("Ouvrir", { menu = false; c.load(site.url) })
            MochiMenuItem("Retirer de l'accueil", { menu = false; c.hideSite(site.key) }, destructive = true)
        }
    }
}

/** Dernière tuile : un creux dans la pâte, avec un « + » qui tourne sous le doigt ; ouvre la barre d'adresse et le site saisi est épinglé. */
@Composable
private fun AddSiteCell(graph: AppGraph) {
    val cs = MaterialTheme.colorScheme
    val m = LocalMatter.current
    val motion = LocalMotion.current
    val src = remember { MutableInteractionSource() }
    val fx = rememberPressFx(src)
    Column(
        Modifier.fillMaxWidth().combinedClickable(interactionSource = src, indication = null, role = Role.Button) { graph.controller.requestAddress(pin = true) }.padding(vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        val shape = Squircle(54.dp * 0.32f)
        Box(
            Modifier.size(54.dp).pressTransform(fx, PressStyle.TILE, motion).well(m, shape, cs.primary.copy(alpha = 0.45f))
                .drawWithCache {
                    val outline = shape.createOutline(size, layoutDirection, this)
                    onDrawBehind { val p = fx.amount.value; if (p > 0.01f) drawOutline(outline, cs.primary.copy(alpha = 0.16f * p.coerceIn(0f, 1f))) }
                },
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Filled.Add, "Ajouter un site", tint = cs.primary, modifier = Modifier.graphicsLayer { rotationZ = 90f * fx.amount.value })
        }
        Text("Ajouter", style = MaterialTheme.typography.labelLarge, maxLines = 1)
        Text("un site", style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant, maxLines = 1)
    }
}
