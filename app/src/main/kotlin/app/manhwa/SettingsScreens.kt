@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)

package app.manhwa

import android.graphics.BitmapFactory
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.manhwa.core.ReadingPart
import app.manhwa.core.IgnoredText
import app.manhwa.core.LlmModels
import app.manhwa.core.SearchEntry
import app.manhwa.core.SettingsSearch
import app.manhwa.core.SourceLang
import app.manhwa.core.TargetLang
import app.manhwa.core.ThemeChoices
import app.manhwa.core.TranslationEngineChoice
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale
import kotlin.math.min
import kotlin.math.roundToInt

private enum class SettingsPage { HOME, TRANSLATION, READING, APPEARANCE, OCR, BROWSING, DATA, ADVANCED, MODELS, GLOSSARY, IGNORED, CORRECTIONS, CLEAR_READING }

/** Où mène un résultat de recherche : une page et, dans cette page, le groupe à montrer (null : le haut de la page). */
private class Target(val page: SettingsPage, val anchor: String?)

/**
 * Tout ce que la recherche des réglages sait trouver. Les groupes (« anchor ») sont ceux des pages ci-dessous : la page s'ouvre déjà défilée sur le groupe, qui s'illumine un instant.
 * Les mots supplémentaires sont des synonymes ou des noms de valeurs, pour qu'on trouve un réglage sans connaître son titre exact.
 */
private val searchIndex: List<Pair<SearchEntry, Target>> = listOf(
    SearchEntry("src", "Langue du texte à traduire", "Traduction › Langues", "source japonais coréen chinois simplifié traditionnel anglais automatique") to Target(SettingsPage.TRANSLATION, "langues"),
    SearchEntry("dst", "Traduire vers", "Traduction › Langues", "langue cible français anglais espagnol allemand") to Target(SettingsPage.TRANSLATION, "langues"),
    SearchEntry("engine", "Moteur de traduction", "Traduction › Moteur", "ML Kit Gemma E2B E4B qualité contexte rapide") to Target(SettingsPage.TRANSLATION, "moteur"),
    SearchEntry("sfx", "Traduire les onomatopées", "Traduction › Options", "bruitages sfx crack boom effets sonores") to Target(SettingsPage.TRANSLATION, "options"),
    SearchEntry("orb", "Mascotte : Original | Traduit", "Lecture › Mascotte", "bouton rond traduire original couleur blanche barre onglets lancer glisser") to Target(SettingsPage.READING, "mascotte"),
    SearchEntry("bounce", "Rebond de la mascotte", "Lecture › Mascotte", "lancer bords élastique souple restitution énergie physique") to Target(SettingsPage.READING, "mascotte"),
    SearchEntry("quick", "Réglages rapides de lecture", "Lecture › Mascotte", "appui long panneau langue taille onomatopées retraduire page") to Target(SettingsPage.READING, "mascotte"),
    SearchEntry("bars", "Masquer les barres en lisant", "Lecture › Affichage", "barre adresse onglets plein écran défilement") to Target(SettingsPage.READING, "affichage"),
    SearchEntry("size", "Taille du texte traduit", "Lecture › Affichage", "police agrandir réduire échelle") to Target(SettingsPage.READING, "affichage"),
    SearchEntry("prefetch", "Pages préparées en avance", "Lecture › Préparation en avance", "préchargement avance chauffe batterie anticiper") to Target(SettingsPage.READING, "avance"),
    SearchEntry("mascot", "Mascotte", "Apparence › Mascotte", "mochi gelée personnage créature forme") to Target(SettingsPage.APPEARANCE, "mascotte"),
    SearchEntry("showmascot", "Mascotte dans les en-têtes", "Apparence › Mascotte", "afficher masquer cacher illustration") to Target(SettingsPage.APPEARANCE, "mascotte"),
    SearchEntry("accent", "Couleur d'accent", "Apparence › Couleurs", "violet indigo rose émeraude ambre thème teinte ube myrtille sakura matcha kinako parfum") to Target(SettingsPage.APPEARANCE, "couleurs"),
    SearchEntry("bg", "Fond", "Apparence › Couleurs", "crépuscule nuit noir pur oled") to Target(SettingsPage.APPEARANCE, "couleurs"),
    SearchEntry("motion", "Mouvement de l'interface", "Apparence › Mouvement", "animations réduites désactiver couper rebond élasticité sobre aucun vivant économie batterie") to Target(SettingsPage.APPEARANCE, "mouvement"),
    SearchEntry("enhanced", "Lecture renforcée du texte", "Reconnaissance du texte › Lecture", "paddleocr ocr second moteur lettrage stylisé hors bulle") to Target(SettingsPage.OCR, "lecture"),
    SearchEntry("reread", "Relecture des textes difficiles (Gemma)", "Reconnaissance du texte › Relecture", "gemma vision relire tester manuscrit incliné") to Target(SettingsPage.OCR, "relecture"),
    SearchEntry("ads", "Bloquer les publicités", "Navigation › Publicités", "pub adblock pop-up redirections liens invisibles") to Target(SettingsPage.BROWSING, "pubs"),
    SearchEntry("sites", "Sites sans bloqueur", "Navigation › Sites sans bloqueur", "exceptions rétablir autorisés destination") to Target(SettingsPage.BROWSING, "sites"),
    SearchEntry("covers", "Illustrations des œuvres", "Données › Illustrations", "images couvertures bibliothèque anilist annuaire pastille chercher manquantes titre en ligne synopsis résumé") to Target(SettingsPage.DATA, "illustrations"),
    SearchEntry("cache", "Cache de traductions", "Données › Stockage", "vider effacer espace disque taille modèles gemma stockés") to Target(SettingsPage.DATA, "stockage"),
    SearchEntry("readinghistory", "Effacer l'historique de lecture", "Données › Bibliothèque", "bibliothèque remettre à zéro œuvres chapitres avancement pourcentage lus traduits oublier") to Target(SettingsPage.CLEAR_READING, null),
    SearchEntry("gpu", "Accélération GPU (expérimental)", "Avancé › Performance", "processeur cpu tester gemma vitesse") to Target(SettingsPage.ADVANCED, "performance"),
    SearchEntry("diag", "Diagnostic de la détection", "Avancé › Diagnostic", "cadres vert rouge ocr rejeté signaler problème") to Target(SettingsPage.ADVANCED, "diagnostic"),
    SearchEntry("journal", "Journal de traduction", "Avancé › Diagnostic", "exporter effacer erreurs signaler partager") to Target(SettingsPage.ADVANCED, "diagnostic"),
    SearchEntry("bugjournal", "Journal de bug", "Avancé › Diagnostic", "bug problème navigateur site bloqué page figée flou clavier barres signaler exporter collecte erreurs console") to Target(SettingsPage.ADVANCED, "diagnostic"),
    SearchEntry("filters", "Listes de filtres", "Avancé › Bloqueur de publicités", "ublock easylist hagezi mise à jour règles") to Target(SettingsPage.ADVANCED, "bloqueur"),
    SearchEntry("blocklog", "Journal du bloqueur", "Avancé › Bloqueur de publicités", "règles bloquées image n'apparaît pas pop-up") to Target(SettingsPage.ADVANCED, "bloqueur"),
    SearchEntry("models", "Modèles de traduction", "Traduction › Modèles", "télécharger supprimer gemma ml kit langues japonais vertical manga-ocr module") to Target(SettingsPage.MODELS, null),
    SearchEntry("aierase", "Effacement par IA (dessin sous le texte)", "Traduction › Modèles", "effacement ia lama dessin sous le texte gommer retouche nettoyage propre flou tache module") to Target(SettingsPage.MODELS, null),
    SearchEntry("glossary", "Glossaire", "Traduction › Glossaire", "noms personnages termes œuvre remplacer") to Target(SettingsPage.GLOSSARY, null),
    SearchEntry("ignored", "Textes et images ignorés", "Texte et modèles › Textes et images ignorés", "ignorer bandeau filigrane crédit scan publicité ne pas traduire laisser tel quel retirer rétablir règle") to Target(SettingsPage.IGNORED, null),
    SearchEntry("corrections", "Centre de corrections", "Texte et modèles › Centre de corrections", "défaire annuler retirer rétablir corrections ignorés glossaire termes chapitre traductions écrites supprimées") to Target(SettingsPage.CORRECTIONS, null),
    SearchEntry("update", "Mise à jour de l'application", "Application", "version nouveautés télécharger installer build") to Target(SettingsPage.HOME, null),
)
private val searchEntries: List<SearchEntry> = searchIndex.map { it.first }
private val searchTargets: Map<String, Target> = searchIndex.associate { it.first.id to it.second }

/** Tuiles déjà apparues (pendant la session) : revenir aux réglages ne rejoue pas leur arrivée. */
private val settingsSeen = HashSet<Any>()

/**
 * Onglet Réglages : l'accueil range les pages en tuiles (les trois essentielles en grand) et propose une recherche ; chaque page range ses options en groupes titrés.
 * Ouvrir une page s'y enfonce (elle arrive de plus près, l'accueil recule) ; revenir fait l'inverse.
 */
@Composable
fun SettingsRoot(graph: AppGraph) {
    var page by remember { mutableStateOf(SettingsPage.HOME) }
    var focus by remember { mutableStateOf<String?>(null) }
    var query by remember { mutableStateOf("") }
    // la page d'effacement de la lecture s'ouvre depuis Données : le retour y ramène
    val back = { if (page == SettingsPage.CLEAR_READING) { page = SettingsPage.DATA; focus = "bibliotheque" } else { page = SettingsPage.HOME; focus = null } }
    val go = { p: SettingsPage, f: String? -> focus = f; page = p }
    val seen = settingsSeen
    BackHandler(enabled = page != SettingsPage.HOME) { back() }
    BackHandler(enabled = page == SettingsPage.HOME && query.isNotEmpty()) { query = "" }
    val motion = LocalMotion.current
    AnimatedContent(
        targetState = page, label = "réglages",
        transitionSpec = {
            if (motion.none) EnterTransition.None togetherWith ExitTransition.None
            else if (targetState != SettingsPage.HOME) {
                (fadeIn(motion.fade(160), initialAlpha = 0.3f) + scaleIn(motion.enter(), initialScale = motion.startScale(0.96f)) + slideInVertically(motion.enter()) { it / 32 }) togetherWith
                    (fadeOut(motion.exit()) + scaleOut(motion.exit(), targetScale = motion.startScale(1.03f)))
            } else {
                (fadeIn(motion.fade(160), initialAlpha = 0.3f) + scaleIn(motion.enter(), initialScale = motion.startScale(1.03f))) togetherWith
                    (fadeOut(motion.exit()) + scaleOut(motion.exit(), targetScale = motion.startScale(0.96f)))
            }
        },
    ) { p ->
        when (p) {
            SettingsPage.HOME -> SettingsHome(graph, query, { query = it }, go, seen)
            SettingsPage.TRANSLATION -> SubPageBody("Traduction", back) { TranslationSettings(graph, focus, go) }
            SettingsPage.READING -> SubPageBody("Lecture", back) { ReadingSettings(graph, focus) }
            SettingsPage.APPEARANCE -> SubPageBody("Apparence", back) { AppearanceSettings(graph, focus) }
            SettingsPage.OCR -> SubPageBody("Reconnaissance du texte", back) { OcrSettings(graph, focus) }
            SettingsPage.BROWSING -> SubPageBody("Navigation", back) { BrowsingSettings(graph, focus) }
            SettingsPage.DATA -> SubPageBody("Données", back) { DataSettings(graph, focus) { go(SettingsPage.CLEAR_READING, null) } }
            SettingsPage.CLEAR_READING -> SubPageBody("Effacer l'historique de lecture", back) { ClearReadingSettings(graph, back) }
            SettingsPage.ADVANCED -> SubPageBody("Avancé", back) { AdvancedSettings(graph, focus) }
            SettingsPage.MODELS -> SubPageBody("Modèles de traduction", back) { ModelsScreen(graph) }
            SettingsPage.GLOSSARY -> SubPageBody("Glossaire", back) { GlossaryScreen(graph) }
            SettingsPage.IGNORED -> SubPageBody("Textes et images ignorés", back) { IgnoredSettings(graph, focus) }
            SettingsPage.CORRECTIONS -> SubPageBody("Centre de corrections", back) { CorrectionsSettings(graph, focus) { go(SettingsPage.GLOSSARY, null) } }
        }
    }
}

/** Page de second niveau : un retour qui s'écrase sous le doigt, le titre, puis le contenu. */
@Composable
internal fun SubPageBody(title: String, onBack: () -> Unit, content: @Composable () -> Unit) {
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            MochiIconButton(Icons.AutoMirrored.Filled.ArrowBack, "Retour", onBack)
            Text(title, style = MaterialTheme.typography.headlineSmall, modifier = Modifier.padding(start = 4.dp), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Box(Modifier.weight(1f).fillMaxWidth()) { content() }
    }
}

// ---------- éléments communs ----------

/** Positions des groupes d'une page, relevées à la mise en page : c'est ce qui permet à la recherche d'ouvrir la page déjà défilée au bon endroit. */
private class PageCtx {
    var focus: String? = null
    val anchors = HashMap<String, Int>()
}

private val LocalPage = compositionLocalOf<PageCtx?> { null }

/** Page de réglages : défile, et si [focus] désigne un groupe (venant de la recherche), s'y rend une fois mise en page. */
@Composable
internal fun PageScroll(focus: String?, content: @Composable () -> Unit) {
    val scroll = rememberScrollState()
    val ctx = remember { PageCtx() }
    ctx.focus = focus
    val gap = with(LocalDensity.current) { 8.dp.roundToPx() }
    LaunchedEffect(focus) {
        if (focus != null) {
            repeat(3) { withFrameNanos { } }
            ctx.anchors[focus]?.let { y -> scroll.animateScrollTo((y - gap).coerceAtLeast(0)) }
        }
    }
    CompositionLocalProvider(LocalPage provides ctx) {
        Column(Modifier.fillMaxSize().verticalScroll(scroll).padding(horizontal = 16.dp, vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            content()
            Spacer(Modifier.height(24.dp))
        }
    }
}

/**
 * Groupe de réglages : un petit titre dans la couleur d'accent, puis une seule pâte dont les lignes sont séparées par des filets de lumière. Quand la recherche y mène,
 * un halo d'accent l'entoure et pulse deux fois avant de s'éteindre.
 */
@Composable
internal fun SettingsGroup(title: String?, anchor: String? = null, content: @Composable ColumnScope.() -> Unit) {
    val ctx = LocalPage.current
    val cs = MaterialTheme.colorScheme
    val m = LocalMatter.current
    val flash = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        if (anchor != null && ctx != null && ctx.focus == anchor) {
            flash.snapTo(1f); delay(350); flash.animateTo(0.35f, tween(300)); flash.animateTo(1f, tween(300)); delay(300); flash.animateTo(0f, tween(1100))
        }
    }
    val place = if (anchor != null && ctx != null) Modifier.onGloballyPositioned { c -> ctx.anchors[anchor] = c.positionInParent().y.roundToInt() } else Modifier
    Column(Modifier.fillMaxWidth().then(place)) {
        if (title != null) SectionLabel(title)
        val shape = Forms.card
        Column(
            Modifier.fillMaxWidth()
                // le halo est fait de deux formes pleines un peu plus grandes que le groupe, posées dessous (une lueur large et un liseré net qui dépasse de 2 dp) :
                // un trait épais tracé le long des coins continus est bien plus lourd à dessiner (et faisait tomber l'émulateur de test)
                .drawWithCache {
                    val g = 7.dp.toPx(); val r = 2.dp.toPx()
                    val glow = shape.createOutline(Size(size.width + 2 * g, size.height + 2 * g), layoutDirection, this)
                    val ring = shape.createOutline(Size(size.width + 2 * r, size.height + 2 * r), layoutDirection, this)
                    onDrawBehind {
                        val f = flash.value
                        if (f > 0.01f) {
                            translate(-g, -g) { drawOutline(glow, cs.primary.copy(alpha = 0.22f * f)) }
                            translate(-r, -r) { drawOutline(ring, cs.primary.copy(alpha = f)) }
                        }
                    }
                }
                .pate(m, shape, Pate.FLAT)
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp), content = content,
        )
    }
}

@Composable
internal fun SubTitle(text: String) {
    Text(text, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
internal fun Hint(text: String, color: Color = MaterialTheme.colorScheme.onSurfaceVariant) {
    Text(text, style = MaterialTheme.typography.bodySmall, color = color)
}

/** Ligne avec un interrupteur : toute la ligne se touche (elle s'éclaire sous le doigt) et la petite boule roule dans son creux. */
@Composable
internal fun SwitchRow(title: String, desc: String?, checked: Boolean, enabled: Boolean = true, onChange: (Boolean) -> Unit) {
    val cs = MaterialTheme.colorScheme
    val motion = LocalMotion.current
    val haptics = rememberHaptics()
    val src = remember { MutableInteractionSource() }
    val fx = rememberPressFx(src)
    Row(
        Modifier.fillMaxWidth()
            .drawBehind {
                val p = fx.amount.value
                if (p > 0.01f) drawRoundRect(Color.White.copy(alpha = 0.06f * min(1f, p)), topLeft = Offset(-8.dp.toPx(), -6.dp.toPx()), size = Size(size.width + 16.dp.toPx(), size.height + 12.dp.toPx()), cornerRadius = CornerRadius(14.dp.toPx()))
            }
            .toggleable(value = checked, enabled = enabled, role = Role.Switch, interactionSource = src, indication = null) { haptics.toggle(it); onChange(it) },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = if (enabled) cs.onSurface else cs.onSurfaceVariant)
            if (desc != null) Text(desc, style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
        }
        MochiSwitch(checked, null, Modifier.pressTransform(fx, PressStyle.TILE, motion), enabled = enabled)
    }
}

/** Ligne qui mène à une autre page. */
@Composable
internal fun LinkRow(title: String, desc: String, onClick: () -> Unit) {
    PressRow(onClick, Modifier.fillMaxWidth()) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(desc, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** Titre d'un curseur avec sa valeur, à droite, dans un petit galet d'accent. */
@Composable
internal fun SliderHeader(title: String, value: String) {
    val cs = MaterialTheme.colorScheme
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
        Text(
            value, style = MaterialTheme.typography.labelLarge, color = cs.onPrimaryContainer,
            modifier = Modifier.drawBehind { drawRoundRect(cs.primaryContainer, cornerRadius = CornerRadius(size.height / 2f)) }.padding(horizontal = 10.dp, vertical = 3.dp),
        )
    }
}

internal val sourceNames = mapOf(
    SourceLang.AUTO to "Automatique", SourceLang.JA to "Japonais", SourceLang.KO to "Coréen",
    SourceLang.ZH_HANS to "Chinois simplifié", SourceLang.ZH_HANT to "Chinois traditionnel", SourceLang.EN to "Anglais",
)
internal val targetNames = mapOf(TargetLang.FR to "Français", TargetLang.EN to "Anglais", TargetLang.ES to "Espagnol", TargetLang.DE to "Allemand")

// ---------- accueil ----------

@Composable
private fun SettingsHome(graph: AppGraph, query: String, onQuery: (String) -> Unit, open: (SettingsPage, String?) -> Unit, seen: MutableSet<Any>) {
    val s = graph.settingsStore.settings
    val engine = when (s.engine) { TranslationEngineChoice.MLKIT -> "ML Kit"; TranslationEngineChoice.GEMMA_E2B -> "Gemma 4 E2B"; TranslationEngineChoice.GEMMA_E4B -> "Gemma 4 E4B" }
    val readyModels = listOf(LlmModels.E2B, LlmModels.E4B).count { graph.llm.ready[it.id] == true }
    val focusManager = LocalFocusManager.current
    // résumé de la tuile « Données » : la taille du cache et des modèles se lit sur le disque, en tâche de fond (l'accueil des réglages s'affiche sans attendre)
    val dataSummary by produceState<String?>(null) {
        value = withContext(Dispatchers.IO) {
            "Cache ${String.format(Locale.FRANCE, "%.0f", (graph.cache.diskBytes() + graph.renderCache.diskBytes()) / 1_048_576.0)} Mo · modèles ${String.format(Locale.FRANCE, "%.1f", graph.llm.usedBytes() / 1_000_000_000.0)} Go"
        }
    }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        ScreenHeader("Réglages", "Traduction, lecture et apparence")
        SearchField(query, onQuery)
        if (query.isNotBlank()) {
            SearchResults(query) { t ->
                focusManager.clearFocus()
                if (t.page == SettingsPage.HOME) onQuery("") else open(t.page, t.anchor)
            }
        } else {
            UpdateCard(graph)
            Entrance("t-tr", 0, seen) {
                CategoryTile(AppIcons.Translate, "Traduction", "${sourceNames.getValue(s.source)} → ${targetNames.getValue(s.target)} · $engine", wide = true) { open(SettingsPage.TRANSLATION, null) }
            }
            Entrance("t-rd", 1, seen) {
                TileRow {
                    CategoryTile(AppIcons.Eye, "Lecture", "Texte ×${String.format(Locale.FRANCE, "%.1f", s.textScale)} · ${s.maxPrefetchPages} page(s) en avance" + if (s.hideBarsWhileReading) " · barres masquées" else "", Modifier.weight(1f)) { open(SettingsPage.READING, null) }
                    CategoryTile(
                        AppIcons.Palette, "Apparence",
                        "${mascotName(s.themeMascot)} · accent ${accentName(s.themeAccent)} · fond ${backgroundName(s.themeBackground)}" + when (s.motion) { "sobre" -> " · mouvement sobre"; "aucun" -> " · sans animation"; else -> "" },
                        Modifier.weight(1f), mascot = true,
                    ) { open(SettingsPage.APPEARANCE, null) }
                }
            }
            SectionLabel("Texte et modèles")
            Entrance("t-ocr", 2, seen) {
                TileRow {
                    CategoryTile(Icons.Filled.Search, "Reconnaissance du texte", (if (s.enhancedOcr && graph.paddleModels.available) "Lecture renforcée" else "Lecture standard") + (if (s.autoReread) " · relecture Gemma" else ""), Modifier.weight(1f)) { open(SettingsPage.OCR, null) }
                    CategoryTile(AppIcons.Undo, "Centre de corrections", correctionsSummary(graph), Modifier.weight(1f)) { open(SettingsPage.CORRECTIONS, null) }
                }
            }
            Entrance("t-gl", 3, seen) {
                TileRow {
                    CategoryTile(AppIcons.Bookmark, "Glossaire", "${graph.glossary.terms.size + graph.glossary.seriesTerms.size} terme(s)", Modifier.weight(1f)) { open(SettingsPage.GLOSSARY, null) }
                    CategoryTile(AppIcons.Block, "Textes et images ignorés", if (graph.ignored.texts.isEmpty() && graph.ignored.images.isEmpty()) "Rien d'ignoré pour l'instant" else "${graph.ignored.texts.size} texte(s) · ${graph.ignored.images.size} image(s)", Modifier.weight(1f)) { open(SettingsPage.IGNORED, null) }
                }
            }
            Entrance("t-md", 4, seen) {
                CategoryTile(AppIcons.CloudDownload, "Modèles de traduction", if (readyModels > 0) "$readyModels modèle(s) Gemma prêt(s)" else "Aucun modèle Gemma téléchargé", wide = true) { open(SettingsPage.MODELS, null) }
            }
            SectionLabel("Application")
            Entrance("t-nav", 5, seen) {
                TileRow {
                    CategoryTile(AppIcons.Globe, "Navigation", if (s.blockAds) "Publicités bloquées" else "Publicités autorisées", Modifier.weight(1f)) { open(SettingsPage.BROWSING, null) }
                    CategoryTile(AppIcons.Storage, "Données", dataSummary ?: "Cache, modèles et illustrations", Modifier.weight(1f)) { open(SettingsPage.DATA, null) }
                }
            }
            Entrance("t-adv", 6, seen) {
                CategoryTile(AppIcons.Tune, "Avancé", "GPU, filtres, diagnostic et journaux", wide = true) { open(SettingsPage.ADVANCED, null) }
            }
        }
        Spacer(Modifier.height(16.dp))
    }
}

/** Deux tuiles côte à côte, de même hauteur. */
@Composable
private fun TileRow(content: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit) {
    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(10.dp), content = content)
}

/**
 * Tuile d'une page de réglages : une pâte qui se creuse et penche sous le doigt, avec sa pastille d'icône (la mascotte pour l'apparence), son titre et un résumé de ce
 * qui est réglé. [wide] : toute la largeur, en ligne.
 */
@Composable
private fun CategoryTile(icon: ImageVector, title: String, summary: String, modifier: Modifier = Modifier, wide: Boolean = false, mascot: Boolean = false, onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    MochiCard(if (wide) modifier.fillMaxWidth() else modifier.fillMaxHeight(), onClick = onClick, contentPadding = 14.dp) {
        val blob: @Composable () -> Unit = {
            if (mascot) Box(Modifier.size(42.dp), contentAlignment = Alignment.Center) { MascotPortrait(42.dp, always = true, animated = false) }
            else IconBlob(icon, size = 42.dp)
        }
        if (wide) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                blob()
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(title, style = MaterialTheme.typography.titleMedium)
                    Text(summary, style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = cs.onSurfaceVariant)
            }
        } else {
            Row(verticalAlignment = Alignment.CenterVertically) {
                blob()
                Spacer(Modifier.weight(1f))
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, Modifier.size(20.dp), tint = cs.onSurfaceVariant)
            }
            Spacer(Modifier.height(10.dp))
            Text(title, style = MaterialTheme.typography.titleMedium, maxLines = 2)
            Spacer(Modifier.height(2.dp))
            Text(summary, style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant, maxLines = 3, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** Champ de recherche creusé dans la pâte, avec une croix (qui jaillit dès qu'il y a du texte) pour l'effacer. */
@Composable
internal fun SearchField(query: String, onQuery: (String) -> Unit, hint: String = "Rechercher un réglage") {
    val cs = MaterialTheme.colorScheme
    val focusManager = LocalFocusManager.current
    MochiField(
        query, onQuery, Modifier.fillMaxWidth(), placeholder = hint, leading = Icons.Filled.Search,
        imeAction = ImeAction.Search, onImeAction = { focusManager.clearFocus() },
        trailing = {
            PopIn(query.isNotEmpty(), grow = false, origin = androidx.compose.ui.graphics.TransformOrigin.Center) {
                MochiIconButton(Icons.Filled.Close, "Effacer la recherche", { onQuery("") }, size = 42.dp, iconSize = 20.dp, tint = cs.onSurfaceVariant)
            }
        },
    )
}

/** Réglages qui correspondent à la recherche, sur une seule carte ; un appui ouvre la page au bon endroit. */
@Composable
private fun SearchResults(query: String, onPick: (Target) -> Unit) {
    val cs = MaterialTheme.colorScheme
    val hits = remember(query) { SettingsSearch.find(query, searchEntries) }
    if (hits.isEmpty()) {
        Text("Aucun réglage ne correspond à « ${query.trim()} ».", Modifier.padding(horizontal = 6.dp, vertical = 10.dp), style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant)
        return
    }
    MochiCard(Modifier.fillMaxWidth(), contentPadding = 14.dp) {
        hits.forEachIndexed { i, h ->
            if (i > 0) SoftDivider(Modifier.padding(vertical = 10.dp))
            PressRow({ searchTargets[h.id]?.let(onPick) }, Modifier.fillMaxWidth()) {
                Column(Modifier.weight(1f).padding(end = 8.dp)) {
                    Text(h.title, style = MaterialTheme.typography.titleMedium)
                    Text(h.path, style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
                }
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = cs.onSurfaceVariant)
            }
        }
    }
}

private fun mascotName(m: String) = when (m) { "gelee" -> "Gelée"; else -> "Mochi" }
private fun mascotBlurb(m: String) = when (m) {
    "gelee" -> "Gelée : translucide et brillante, avec des bulles ; blanche sur une page originale, elle prend la couleur d'accent quand la page est traduite."
    else -> "Mochi : une petite boule de riz toute ronde et moelleuse ; blanche sur une page originale, elle prend la couleur d'accent quand la page est traduite."
}

private fun accentName(a: String) = when (a) { "indigo" -> "indigo"; "rose" -> "rose"; "emeraude" -> "émeraude"; "ambre" -> "ambre"; else -> "violet" }
private fun backgroundName(b: String) = when (b) { "nuit" -> "nuit"; "noir" -> "noir pur"; else -> "crépuscule" }

// ---------- pages ----------

@Composable
private fun TranslationSettings(graph: AppGraph, focus: String?, open: (SettingsPage, String?) -> Unit) {
    val store = graph.settingsStore
    val s = store.settings
    PageScroll(focus) {
        SettingsGroup("Langues", "langues") {
            SubTitle("Langue du texte à traduire")
            ChipGrid(SourceLang.values().map { it to sourceNames.getValue(it) }, s.source) { l -> store.update { it.copy(source = l) } }
            SoftDivider()
            SubTitle("Traduire vers")
            ChipGrid(TargetLang.values().map { it to targetNames.getValue(it) }, s.target) { l -> store.update { it.copy(target = l) } }
        }
        SettingsGroup("Moteur", "moteur") {
            val engineNames = mapOf(
                TranslationEngineChoice.MLKIT to "ML Kit : léger, bulle par bulle, sans contexte",
                TranslationEngineChoice.GEMMA_E2B to "Gemma 4 E2B : avec contexte (${gb(LlmModels.E2B.sizeBytes)} Go)",
                TranslationEngineChoice.GEMMA_E4B to "Gemma 4 E4B : meilleure qualité, plus lent (${gb(LlmModels.E4B.sizeBytes)} Go)",
            )
            val engines = TranslationEngineChoice.values().toList()
            ChoiceList(
                engines.map { c ->
                    val spec = LlmModels.specFor(c)
                    val available = spec == null || graph.llm.ready[spec.id] == true
                    ChoiceItem(engineNames.getValue(c), if (!available) "À télécharger dans Modèles de traduction" else null, available)
                },
                engines.indexOf(s.engine),
            ) { i -> store.update { it.copy(engine = engines[i]) } }
            SoftDivider()
            LinkRow("Modèles de traduction", "Gemma 4 et langues ML Kit") { open(SettingsPage.MODELS, null) }
        }
        SettingsGroup("Options", "options") {
            SwitchRow("Traduire les onomatopées", "Désactivé (recommandé) : les bruitages (CRACK, BOOM…) restent tels quels.", s.translateSfx) { v -> store.update { it.copy(translateSfx = v) } }
            SoftDivider()
            LinkRow("Glossaire", "Noms et termes à traduire toujours pareil") { open(SettingsPage.GLOSSARY, null) }
        }
    }
}

@Composable
private fun AppearanceSettings(graph: AppGraph, focus: String?) {
    val store = graph.settingsStore
    val s = store.settings
    val cs = MaterialTheme.colorScheme
    val m = LocalMatter.current
    val motion = LocalMotion.current
    val haptics = rememberHaptics()
    PageScroll(focus) {
        SettingsGroup("Mascotte", "mascotte") {
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                ThemeChoices.mascots.forEach { id ->
                    val sel = s.themeMascot == id
                    val src = remember { MutableInteractionSource() }
                    val fx = rememberPressFx(src)
                    val lift = remember { Animatable(if (sel) 1f else 0f) }
                    LaunchedEffect(sel) { lift.animateTo(if (sel) 1f else 0f, if (sel) motion.pop() else motion.exit()) }
                    val shape = Forms.tile
                    Column(
                        Modifier.width(104.dp)
                            .pressTransform(fx, PressStyle.TILE, motion)
                            .graphicsLayer { val k = 1f + 0.04f * lift.value; scaleX = k; scaleY = k }
                            .pate(m, shape, if (sel) Pate.RAISED else Pate.FLAT)
                            .drawWithCache {
                                val outline = shape.createOutline(size, layoutDirection, this)
                                val ring = Stroke(2.5.dp.toPx())
                                onDrawWithContent { drawContent(); val l = lift.value.coerceIn(0f, 1f); if (l > 0.01f) drawOutline(outline, cs.primary.copy(alpha = l), style = ring) }
                            }
                            .selectable(selected = sel, interactionSource = src, indication = null, role = Role.RadioButton) { if (!sel) haptics.tick(); store.update { it.copy(themeMascot = id, showMascot = true) } }
                            .padding(8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        // la mascotte choisie s'anime, les autres attendent
                        MascotPortrait(72.dp, name = id, always = true, animated = sel)
                        Text(mascotName(id), style = MaterialTheme.typography.labelLarge, color = if (sel) cs.primary else cs.onSurfaceVariant, textAlign = TextAlign.Center, maxLines = 2, modifier = Modifier.padding(top = 4.dp))
                    }
                }
            }
            Hint(mascotBlurb(s.themeMascot))
            Hint("Elle vit dans la barre d'onglets et traduit d'un appui (Lecture › Mascotte). On peut la lancer : elle rebondit puis revient à sa place.")
            SoftDivider()
            SwitchRow("Mascotte dans les en-têtes", "Celle de la barre d'onglets reste : c'est elle qui traduit.", s.showMascot) { v -> store.update { it.copy(showMascot = v) } }
        }
        SettingsGroup("Couleurs", "couleurs") {
            SubTitle("Couleur d'accent")
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                ThemeChoices.accents.forEach { name -> AccentSwatch(name, s.themeAccent == name) { store.update { it.copy(themeAccent = name) } } }
            }
            SoftDivider()
            SubTitle("Fond")
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                listOf("crepuscule" to "Crépuscule", "nuit" to "Nuit", "noir" to "Noir pur").forEach { (id, label) ->
                    BackgroundChoice(id, label, s.themeBackground == id, accentHueOf(s.themeAccent), Modifier.weight(1f)) { store.update { it.copy(themeBackground = id) } }
                }
            }
        }
        SettingsGroup("Mouvement", "mouvement") {
            val ids = ThemeChoices.motions
            Segmented(listOf("Vivant", "Sobre", "Aucun"), ids.indexOf(s.motion).coerceAtLeast(0), { i -> store.update { it.copy(motion = ids[i]) } }, Modifier.fillMaxWidth(), fill = true)
            Hint(
                when (s.motion) {
                    "sobre" -> "Sobre : fondus courts, sans rebond, sans déformation ni inclinaison ; la mascotte se tient calme."
                    "aucun" -> "Aucun : rien ne s'anime, tout change d'un coup. La mascotte reste calme mais se laisse toujours lancer."
                    else -> "Vivant : ce qu'on touche s'écrase et rebondit comme une pâte, les cartes penchent sous le doigt, les choix glissent d'une place à l'autre."
                },
            )
            Hint("Le réglage « Supprimer les animations » d'Android coupe aussi tout mouvement.")
        }
    }
}

/** Pastille d'accent : une petite boule de pâte éclairée, sa couleur et son parfum de mochi ; choisie, un anneau l'entoure et une coche jaillit. */
@Composable
private fun AccentSwatch(name: String, sel: Boolean, onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val motion = LocalMotion.current
    val haptics = rememberHaptics()
    val (c1, c2) = accentSwatch(name)
    val src = remember { MutableInteractionSource() }
    val fx = rememberPressFx(src)
    val ring = remember { Animatable(if (sel) 1f else 0f) }
    LaunchedEffect(sel) { ring.animateTo(if (sel) 1f else 0f, if (sel) motion.pop() else motion.exit()) }
    Column(
        Modifier.selectable(selected = sel, interactionSource = src, indication = null, role = Role.RadioButton) { if (!sel) haptics.tick(); onClick() },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier.size(50.dp).pressTransform(fx, PressStyle.ICON, motion).drawBehind {
                val r = size.minDimension / 2f
                val k = ring.value
                // anneau de sélection (il gonfle avec un rebond)
                if (k > 0.01f) drawCircle(Color.White.copy(alpha = 0.9f * k.coerceIn(0f, 1f)), r * (0.86f + 0.14f * k), style = Stroke(2.5.dp.toPx()))
                val br = r * 0.74f
                drawCircle(Color.Black.copy(alpha = 0.35f), br, Offset(center.x, center.y + 2.dp.toPx()))
                drawCircle(Brush.radialGradient(listOf(lerp(c1, Color.White, 0.35f), c1, lerp(c2, Color.Black, 0.25f)), center = Offset(center.x - br * 0.35f, center.y - br * 0.4f), radius = br * 1.6f), br)
                drawOval(Color.White.copy(alpha = 0.75f), topLeft = Offset(center.x - br * 0.55f, center.y - br * 0.72f), size = Size(br * 0.55f, br * 0.32f))
            },
            contentAlignment = Alignment.Center,
        ) {
            if (ring.value > 0.05f) Icon(Icons.Filled.Check, null, tint = Color.White, modifier = Modifier.size(20.dp).graphicsLayer { val k = ring.value; scaleX = k; scaleY = k })
        }
        Text(accentName(name).replaceFirstChar { it.uppercase() }, style = MaterialTheme.typography.labelMedium, color = if (sel) cs.primary else cs.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp))
        Text(accentFlavor(name), style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant.copy(alpha = 0.7f))
    }
}

/** Aperçu d'un fond : une petite fenêtre de pâte qui montre le fond (avec sa lune pour le crépuscule) ; choisie, un anneau d'accent et une coche. */
@Composable
private fun BackgroundChoice(id: String, label: String, sel: Boolean, h: Float, modifier: Modifier, onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val motion = LocalMotion.current
    val haptics = rememberHaptics()
    val src = remember { MutableInteractionSource() }
    val fx = rememberPressFx(src)
    val ring = remember { Animatable(if (sel) 1f else 0f) }
    LaunchedEffect(sel) { ring.animateTo(if (sel) 1f else 0f, if (sel) motion.pop() else motion.exit()) }
    val shape = Forms.tile
    Column(modifier.selectable(selected = sel, interactionSource = src, indication = null, role = Role.RadioButton) { if (!sel) haptics.tick(); onClick() }, horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier.fillMaxWidth().height(66.dp).pressTransform(fx, PressStyle.TILE, motion).drawWithCache {
                val outline = shape.createOutline(size, layoutDirection, this)
                val fill = when (id) {
                    "noir" -> Brush.verticalGradient(listOf(Color.Black, Color.Black))
                    "nuit" -> Brush.verticalGradient(listOf(Color.hsv(h, 0.62f, 0.095f), Color.hsv(h, 0.62f, 0.095f)))
                    else -> Brush.verticalGradient(listOf(Color.hsv(h, 0.78f, 0.075f), Color.hsv((h + 8f) % 360f, 0.66f, 0.22f)))
                }
                val moon = Brush.radialGradient(listOf(Color.hsv((h + 12f) % 360f, 0.40f, 1f).copy(alpha = 0.28f), Color.Transparent), center = Offset(size.width * 0.82f, size.height * 0.1f), radius = size.width * 0.7f)
                val rim = Stroke(1.dp.toPx()); val ringStroke = Stroke(2.5.dp.toPx())
                onDrawBehind {
                    drawOutline(outline, fill)
                    if (id == "crepuscule") drawOutline(outline, moon)
                    drawOutline(outline, Color.White.copy(alpha = 0.16f), style = rim)
                    val k = ring.value.coerceIn(0f, 1f)
                    if (k > 0.01f) drawOutline(outline, cs.primary.copy(alpha = k), style = ringStroke)
                }
            },
            contentAlignment = Alignment.Center,
        ) {
            if (ring.value > 0.05f) Icon(Icons.Filled.Check, null, tint = cs.primary, modifier = Modifier.graphicsLayer { val k = ring.value; scaleX = k; scaleY = k })
        }
        Text(label, style = MaterialTheme.typography.labelMedium, color = if (sel) cs.primary else cs.onSurfaceVariant, modifier = Modifier.padding(top = 5.dp))
    }
}

@Composable
private fun ReadingSettings(graph: AppGraph, focus: String?) {
    val store = graph.settingsStore
    val s = store.settings
    PageScroll(focus) {
        SettingsGroup("Mascotte", "mascotte") {
            Hint("Un appui sur la mascotte de la barre d'onglets traduit la page, un second revient à l'original. Blanche : page originale ; en couleur : page traduite. Un appui long ouvre les réglages rapides (langue, taille du texte, onomatopées, « Retraduire la page »).")
            Hint("Glissez-la pour la déplacer ou la lancer : elle rebondit sur les bords puis revient à sa place. Un glissement ne déclenche jamais la traduction.")
            SoftDivider()
            fun bounceName(v: Float) = when { v < 0.42f -> "souple"; v < 0.74f -> "moyen"; else -> "élastique" }
            SliderHeader("Rebond contre les bords", bounceName(s.mascotBounce))
            MochiSlider(s.mascotBounce, { v -> store.update { it.copy(mascotBounce = v) } }, valueRange = 0.2f..0.9f, label = { bounceName(it) })
        }
        SettingsGroup("Affichage", "affichage") {
            SwitchRow("Masquer les barres en lisant", "Les barres se rangent quand vous descendez dans la page.", s.hideBarsWhileReading) { v -> store.update { it.copy(hideBarsWhileReading = v) } }
            SoftDivider()
            Text("Taille du texte traduit : ${String.format(Locale.FRANCE, "%.1f", s.textScale)}×", style = MaterialTheme.typography.titleMedium)
            MochiSlider(s.textScale, { v -> store.update { it.copy(textScale = v) } }, valueRange = 0.5f..2f, label = { String.format(Locale.FRANCE, "%.1f×", it) })
            Hint("Pour l'appliquer à la page ouverte : « Retraduire la page » dans le menu ⋮ de la barre d'adresse.")
        }
        SettingsGroup("Préparation en avance", "avance") {
            Text("Pages préparées en avance : ${s.maxPrefetchPages}", style = MaterialTheme.typography.titleMedium)
            MochiSlider(s.maxPrefetchPages.toFloat(), { v -> store.update { it.copy(maxPrefetchPages = v.roundToInt()) } }, valueRange = 0f..10f, steps = 9, label = { "${it.roundToInt()}" })
            Hint("Moins de pages, moins de chauffe. La préparation se suspend toute seule si le téléphone chauffe.")
            if (graph.controller.thermalHot) Hint("Le téléphone est chaud : préparation suspendue pour l'instant.", MaterialTheme.colorScheme.secondary)
        }
    }
}

@Composable
private fun OcrSettings(graph: AppGraph, focus: String?) {
    val store = graph.settingsStore
    val s = store.settings
    PageScroll(focus) {
        SettingsGroup("Lecture du texte", "lecture") {
            SwitchRow(
                "Lecture renforcée du texte",
                if (graph.paddleModels.available) "PaddleOCR en plus de ML Kit : lettrages stylisés et texte hors des bulles. Un peu plus lent."
                else "Indisponible : les modèles ne sont pas inclus dans cette version.",
                s.enhancedOcr && graph.paddleModels.available, graph.paddleModels.available,
            ) { v -> store.update { it.copy(enhancedOcr = v) } }
        }
        SettingsGroup("Relecture par Gemma", "relecture") {
            SwitchRow("Relecture des textes difficiles (Gemma)", "Gemma relit sur l'image les lectures douteuses (manuscrit, incliné…) avant de traduire. Appuyez une fois sur « Tester » ; ensuite c'est automatique.", s.autoReread) { v -> store.update { it.copy(autoReread = v) } }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                SoftButton("Tester la relecture", { graph.visionTest.run() }, enabled = !graph.visionTest.running, compact = true)
                if (graph.visionTest.running) MochiLoader()
            }
            if (graph.visionTest.summary.isNotEmpty()) Hint(graph.visionTest.summary)
        }
    }
}

@Composable
private fun BrowsingSettings(graph: AppGraph, focus: String?) {
    val store = graph.settingsStore
    val s = store.settings
    PageScroll(focus) {
        SettingsGroup("Publicités", "pubs") {
            SwitchRow("Bloquer les publicités", "Régies, pop-ups, redirections et liens invisibles. Désactivable site par site depuis le menu ⋮ du navigateur.", s.blockAds) { v -> store.update { it.copy(blockAds = v) } }
        }
        SettingsGroup("Sites sans bloqueur", "sites") {
            val sites = s.adAllowSiteSet.sorted()
            if (sites.isEmpty()) Hint("Aucun. Éteignez le bloqueur d'un site depuis le menu ⋮ du navigateur.")
            for (site in sites) Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(site, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                TextAction("Rétablir", { store.update { st -> st.copy(adAllowSites = (st.adAllowSiteSet - site).joinToString(",")) } })
            }
            val targets = s.adAllowTargetSet.sorted()
            if (targets.isNotEmpty()) {
                SoftDivider()
                SubTitle("Sites autorisés comme destination")
                Hint("Autorisés avec « Ouvrir » : les pages de lecture ne peuvent pas vous y envoyer d'elles-mêmes.")
                for (site in targets) Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(site, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                    TextAction("Retirer", { store.update { st -> st.copy(adAllowTargets = (st.adAllowTargetSet - site).joinToString(",")) } })
                }
            }
        }
    }
}

/** Libellé de la portée d'une règle de texte : toutes les œuvres, ou une œuvre (clé « site|titre en minuscules »). */
internal fun ignoredScopeLabel(scope: String): String {
    if (scope == IgnoredText.EVERYWHERE) return "Toutes les œuvres"
    val title = scope.substringAfter('|').split(' ').filter { it.isNotBlank() }.joinToString(" ") { w -> w.replaceFirstChar { it.uppercase() } }
    val host = if ('|' in scope) scope.substringBefore('|') else ""
    return "Cette œuvre : " + title.ifBlank { scope } + (if (host.isNotBlank()) " ($host)" else "")
}

/** Vignette d'une image ignorée (petit fichier gardé à côté de la règle), lue en tâche de fond ; une case vide si elle manque ou pendant sa lecture. */
@Composable
internal fun IgnoredThumb(file: java.io.File) {
    val bmp by produceState<androidx.compose.ui.graphics.ImageBitmap?>(null, file.path) {
        value = withContext(Dispatchers.IO) { try { BitmapFactory.decodeFile(file.path)?.asImageBitmap() } catch (_: Throwable) { null } }
    }
    val b = bmp
    Box(Modifier.size(width = 72.dp, height = 54.dp).clip(RoundedCornerShape(10.dp)).drawBehind { drawRect(Color.White.copy(alpha = 0.06f)) }, contentAlignment = Alignment.Center) {
        if (b != null) Image(b, null, Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
    }
}

/** Textes et images laissés tels quels (règles posées par un appui long sur une traduction ou sur une image) : la liste, avec de quoi retirer chaque règle. */
@Composable
private fun IgnoredSettings(graph: AppGraph, focus: String?) {
    PageScroll(focus) {
        SettingsGroup("Textes", "textes") { IgnoredTextRows(graph) }
        SettingsGroup("Images", "images") { IgnoredImageRows(graph) }
    }
}

/** Les textes ignorés, un par ligne, avec « Retirer » (la page ouverte est redessinée). */
@Composable
internal fun ColumnScope.IgnoredTextRows(graph: AppGraph) {
    val store = graph.ignored
    val c = graph.controller
    val ctx = LocalContext.current
    val cs = MaterialTheme.colorScheme
    Hint("Ces textes restent tels quels sur les pages : ils ne sont pas traduits. Pour en ajouter, appui long sur une traduction puis « Ignorer ce texte… ».")
    if (store.texts.isEmpty()) Text("Aucun texte ignoré.", style = MaterialTheme.typography.bodyMedium)
    store.texts.toList().forEachIndexed { i, r ->
        if (i > 0) SoftDivider()
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).padding(end = 8.dp)) {
                Text(r.text.replace('\n', ' '), style = MaterialTheme.typography.bodyMedium, maxLines = 3, overflow = TextOverflow.Ellipsis)
                Text(ignoredScopeLabel(r.scope), style = MaterialTheme.typography.labelSmall, color = cs.primary)
            }
            TextAction("Retirer", {
                store.removeText(r.scope, r.text); c.reprocessForText(r.text)
                Toast.makeText(ctx, "Texte rétabli", Toast.LENGTH_SHORT).show()
            })
        }
    }
}

/** Les images ignorées (bandeaux), une par ligne avec sa vignette et « Retirer » (la page ouverte est redessinée). */
@Composable
internal fun ColumnScope.IgnoredImageRows(graph: AppGraph) {
    val store = graph.ignored
    val c = graph.controller
    val ctx = LocalContext.current
    val cs = MaterialTheme.colorScheme
    val dateFormat = remember { java.text.SimpleDateFormat("d MMM yyyy", Locale.FRANCE) }
    Hint("Bandeaux de début ou de fin de chapitre : l'image n'est ni lue ni traduite. Pour en ajouter, appui long sur l'image puis « Ne jamais traduire cette image ».")
    if (store.images.isEmpty()) Text("Aucune image ignorée.", style = MaterialTheme.typography.bodyMedium)
    store.images.toList().forEachIndexed { i, r ->
        if (i > 0) SoftDivider()
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            IgnoredThumb(store.thumbFile(r.id))
            Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                Text("${r.width} × ${r.height}", style = MaterialTheme.typography.bodyMedium)
                Text(
                    (if (r.bits.isNotEmpty()) "Reconnue même légèrement modifiée" else "Reconnue seulement si elle est identique") + (if (r.addedAt > 0) " · ${dateFormat.format(java.util.Date(r.addedAt))}" else ""),
                    style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant,
                )
            }
            TextAction("Retirer", {
                store.removeImage(r.id); c.reprocessForImages()
                Toast.makeText(ctx, "Image rétablie", Toast.LENGTH_SHORT).show()
            })
        }
    }
}

/** Cache de traductions (textes et dessins des pages), ensemble des fichiers de l'application, modèles Gemma (octets). Lit le disque : jamais sur le fil principal. */
private fun storageSizes(graph: AppGraph, ctx: android.content.Context): LongArray =
    longArrayOf(graph.cache.diskBytes() + graph.renderCache.diskBytes(), ctx.filesDir.walkTopDown().sumOf { if (it.isFile) it.length() else 0L }, graph.llm.usedBytes())

@Composable
private fun DataSettings(graph: AppGraph, focus: String?, onClearReading: () -> Unit) {
    val ctx = LocalContext.current
    // tailles mesurées en tâche de fond (parcours des fichiers de l'application) : la page s'ouvre sans attendre, la barre se remplit quand elles arrivent
    var measure by remember { mutableIntStateOf(0) }
    val scope = rememberCoroutineScope()
    val sizes by produceState<LongArray?>(null, measure) { value = withContext(Dispatchers.IO) { storageSizes(graph, ctx) } }
    val cacheBytes = sizes?.get(0) ?: 0L; val appBytes = sizes?.get(1) ?: 0L; val modelBytes = sizes?.get(2) ?: 0L
    val store = graph.settingsStore
    val s = store.settings
    PageScroll(focus) {
        SettingsGroup("Illustrations", "illustrations") {
            SwitchRow(
                "Compléter avec l'annuaire AniList",
                "Les illustrations et les synopsis de la bibliothèque viennent d'abord de la page de l'œuvre sur le site lu. Quand elle n'en donne pas, ils sont cherchés sur AniList (annuaire public d'œuvres) : seul le titre de l'œuvre lui est envoyé, et le résultat n'est gardé que si le titre est exactement le même.",
                s.coversOnline,
            ) { v -> store.update { it.copy(coversOnline = v) } }
            SoftDivider()
            SwitchRow(
                "Synopsis en français",
                "Le résumé d'une œuvre est traduit en français sur le téléphone, avec le moteur de traduction choisi pour la lecture : une seule fois par œuvre, à l'ouverture de sa fiche, et seulement quand aucun chapitre ne se traduit. L'original reste lisible d'un appui (« Voir l'original »).",
                s.synopsisFr,
            ) { v -> store.update { it.copy(synopsisFr = v) } }
            SoftButton("Chercher les illustrations et synopsis manquants", {
                graph.coverFetcher.retry(graph.library.library.series())
                Toast.makeText(ctx, "Recherche lancée : les images arrivent une à une dans la bibliothèque", Toast.LENGTH_LONG).show()
            }, compact = true)
            Hint("Chaque essai, réussi ou non, est noté dans le journal (Avancé › Diagnostic) avec sa raison.")
        }
        SettingsGroup("Stockage", "stockage") {
            StorageBar(cacheBytes, appBytes, modelBytes)
            if (sizes == null) Hint("Mesure du stockage…")
            else {
                Text("Cache de traductions : ${String.format(Locale.FRANCE, "%.1f", cacheBytes / 1_048_576.0)} Mo", style = MaterialTheme.typography.bodyMedium)
                Text("Stockage de l'application : ${String.format(Locale.FRANCE, "%.1f", appBytes / 1_048_576.0)} Mo", style = MaterialTheme.typography.bodyMedium)
                Text("Modèles Gemma stockés : ${String.format(Locale.FRANCE, "%.2f", modelBytes / 1_000_000_000.0)} Go", style = MaterialTheme.typography.bodyMedium)
            }
            SoftButton("Vider le cache", {
                // traductions et dessins des pages : des centaines de fichiers, effacés en tâche de fond (l'écran ne se fige pas) ; la mesure est refaite ensuite
                graph.controller.clearOverlays()
                scope.launch {
                    // noté au journal : une retraduction qui suit s'explique alors (voir « dejaTraduite » dans les pages du journal)
                    withContext(Dispatchers.IO) {
                        val pages = try { graph.cache.diskBytes() } catch (_: Throwable) { 0L }
                        graph.cache.clear(); graph.renderCache.clear()
                        graph.journal.add(org.json.JSONObject().put("t", System.currentTimeMillis()).put("type", "cache").put("action", "vidé").put("octets", pages))
                    }
                    // plus rien n'est traduit : la bibliothèque n'affiche plus de « Traduit à N % »
                    graph.library.clearTranslations()
                    measure++
                    Toast.makeText(ctx, "Cache vidé", Toast.LENGTH_SHORT).show()
                }
            }, compact = true)
            Hint("Les traductions déjà faites sont effacées : les chapitres de la bibliothèque ne sont plus marqués « Traduit », et seront retraduits à la prochaine lecture.")
        }
        SettingsGroup("Bibliothèque", "bibliotheque") {
            val lib = graph.library.library
            val works = remember(lib) { lib.series().size }
            Text(
                if (lib.history.isEmpty()) "Aucune lecture enregistrée."
                else "$works œuvre${if (works > 1) "s" else ""} · ${lib.history.size} page${if (lib.history.size > 1) "s" else ""} dans l'historique" +
                    (if (lib.catalog.isNotEmpty()) " · ${lib.catalog.size} chapitre${if (lib.catalog.size > 1) "s" else ""} ajouté${if (lib.catalog.size > 1) "s" else ""} depuis les sites" else ""),
                style = MaterialTheme.typography.bodyMedium,
            )
            SoftButton("Effacer l'historique de lecture…", onClearReading, compact = true)
            Hint("Choisissez ce qui part (œuvres et chapitres, avancement, « Traduit », chapitres ajoutés, favoris…) et sur quelle période.")
        }
    }
}

/** Libellés des parties de la lecture qu'on peut effacer, dans l'ordre de la page. */
private val readingParts = listOf(
    ReadingPart.HISTORY to "Œuvres et chapitres ouverts",
    ReadingPart.PROGRESS to "Avancement de lecture",
    ReadingPart.TRANSLATIONS to "Chapitres marqués « Traduit »",
    ReadingPart.CATALOG to "Chapitres ajoutés depuis les sites",
    ReadingPart.SERIES_FAVORITES to "Œuvres favorites",
    ReadingPart.FINISHED to "Œuvres marquées « Terminée »",
    ReadingPart.LINKS to "Regroupements faits à la main",
    ReadingPart.SAVED_PAGES to "Pages enregistrées",
)

private fun partDetail(part: ReadingPart, n: Int): String {
    val s = if (n > 1) "s" else ""
    return when (part) {
        ReadingPart.HISTORY -> "$n page$s de l'historique : ces œuvres et chapitres quittent la bibliothèque"
        ReadingPart.PROGRESS -> "$n chapitre$s : pourcentage lu, « Lu »"
        ReadingPart.TRANSLATIONS -> "$n chapitre$s « Traduit à N % » (les traductions restent en cache)"
        ReadingPart.CATALOG -> "$n chapitre$s « Non lu » ajouté$s depuis la liste d'un site"
        ReadingPart.SERIES_FAVORITES -> "$n œuvre$s en favori"
        ReadingPart.FINISHED -> "$n œuvre$s"
        ReadingPart.LINKS -> "$n choix (« Regrouper avec… », « Séparer les sites »)"
        ReadingPart.SAVED_PAGES -> "$n page$s enregistrée$s"
    }
}

/**
 * « Effacer l'historique de lecture » : on choisit la période (dernière heure… depuis toujours) et ce qui part, partie par partie, avec ce que chacune retirerait ;
 * les choix « site en VF » faits à la main se remettent à zéro à part (ils ne sont pas datés). Le glossaire, la mémoire des œuvres et le cache des traductions ne
 * sont jamais touchés ici.
 */
@Composable
private fun ClearReadingSettings(graph: AppGraph, onDone: () -> Unit) {
    val ctx = LocalContext.current
    val lib = graph.library.library
    val st = graph.settingsStore.settings
    val periods = listOf("Dernière heure" to 3_600_000L, "Dernières 24 h" to 86_400_000L, "7 derniers jours" to 7 * 86_400_000L, "4 dernières semaines" to 28 * 86_400_000L, "Depuis toujours" to 0L)
    var period by remember { mutableIntStateOf(periods.size - 1) }
    val since = remember(period) { periods[period].second.let { if (it == 0L) Long.MIN_VALUE else System.currentTimeMillis() - it } }
    var parts by remember { mutableStateOf(setOf(ReadingPart.HISTORY, ReadingPart.PROGRESS, ReadingPart.TRANSLATIONS, ReadingPart.CATALOG)) }
    val vfCount = st.vfSiteSet.size + st.notVfSiteSet.size
    var vfReset by remember { mutableStateOf(false) }
    val counts = remember(lib, since) { lib.countParts(since) }
    val total = parts.sumOf { counts[it] ?: 0 } + (if (vfReset) vfCount else 0)
    var confirm by remember { mutableStateOf(false) }
    if (confirm) {
        MochiDialog(
            onDismissRequest = { confirm = false }, title = "Effacer ?",
            buttons = { d ->
                TextAction("Annuler", { d.close { confirm = false } })
                PrimaryButton("Effacer", {
                    d.close {
                        confirm = false
                        graph.library.clearParts(parts, since)
                        if (vfReset) graph.settingsStore.update { it.copy(vfSites = "", notVfSites = "") }
                        graph.journal.add(
                            org.json.JSONObject().put("t", System.currentTimeMillis()).put("type", "bibliotheque").put("action", "lecture effacée")
                                .put("periode", periods[period].first).put("parties", parts.joinToString(",") { it.name.lowercase() }).put("sitesVf", vfReset),
                        )
                        Toast.makeText(ctx, "Effacé", Toast.LENGTH_SHORT).show()
                        onDone()
                    }
                }, compact = true)
            },
        ) {
            Text("Période : ${periods[period].first.lowercase()}. Cela ne peut pas être annulé.", style = MaterialTheme.typography.bodyMedium)
            readingParts.filter { it.first in parts && (counts[it.first] ?: 0) > 0 }.forEach { (p, label) ->
                Text("· $label (${counts[p]})", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (vfReset && vfCount > 0) Text("· Sites marqués à la main ($vfCount)", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
    PageScroll(null) {
        SettingsGroup("Période") {
            ChipRow(periods.map { it.first }, period, { period = it }, Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()))
            Hint("Ce qui a été ouvert, noté ou ajouté pendant cette période.")
        }
        SettingsGroup("À effacer") {
            readingParts.forEach { (p, label) ->
                SwitchRow(label, partDetail(p, counts[p] ?: 0), p in parts) { on -> parts = if (on) parts + p else parts - p }
            }
            SwitchRow(
                "Sites marqués « VF » à la main",
                if (vfCount == 0) "Aucun choix fait dans le menu du lecteur" else "$vfCount site${if (vfCount > 1) "s" else ""} (quelle que soit la période) : la langue de la page décidera de nouveau",
                vfReset, enabled = vfCount > 0,
            ) { vfReset = it }
        }
        Column(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            PrimaryButton(if (total == 0) "Rien à effacer" else "Effacer ($total)", { confirm = true }, Modifier.fillMaxWidth(), enabled = total > 0)
            Hint("Le glossaire, la mémoire des œuvres et les traductions en cache sont gardés (« Vider le cache » les efface à part).")
        }
    }
}

/** Répartition du stockage en une barre de pâte : cache, modèles, reste de l'application (les parts se remplissent en arrivant). */
@Composable
private fun StorageBar(cache: Long, app: Long, models: Long) {
    val cs = MaterialTheme.colorScheme
    val m = LocalMatter.current
    val motion = LocalMotion.current
    val total = (app + models).coerceAtLeast(1L).toFloat()
    val other = (app - cache).coerceAtLeast(0L)
    val parts = listOf(cache / total to cs.primary, models / total to cs.tertiary, other / total to cs.secondary)
    val grow = remember { Animatable(0f) }
    LaunchedEffect(Unit) { grow.animateTo(1f, motion.fill()) }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(
            Modifier.fillMaxWidth().height(12.dp).well(m, CircleShape).clip(CircleShape).drawBehind {
                var x = 0f
                val g = grow.value
                for ((f, c) in parts) {
                    val w = size.width * f * g
                    if (w > 0.5f) drawRect(Brush.verticalGradient(listOf(lerp(c, Color.White, 0.2f), c)), topLeft = Offset(x, 0f), size = Size(w, size.height))
                    x += w
                }
            },
        )
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            listOf("Cache" to cs.primary, "Modèles" to cs.tertiary, "Application" to cs.secondary).forEach { (label, c) ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(8.dp).drawBehind { drawCircle(c) })
                    Spacer(Modifier.width(5.dp))
                    Text(label, style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant)
                }
            }
        }
    }
}

/** Options techniques, rarement utiles : accélération, diagnostic, journaux, listes de filtres du bloqueur. */
@Composable
private fun AdvancedSettings(graph: AppGraph, focus: String?) {
    val store = graph.settingsStore
    val s = store.settings
    val cs = MaterialTheme.colorScheme
    val ctx = LocalContext.current
    var updateMsg by remember { mutableStateOf<String?>(null) }
    var logOpen by remember { mutableStateOf(false) }
    PageScroll(focus) {
        SettingsGroup("Performance", "performance") {
            SwitchRow("Accélération GPU (expérimental)", "Plus rapide pour Gemma, mais peut échouer selon le téléphone (repli automatique sur le processeur).", s.useGpu) { v -> store.update { it.copy(useGpu = v) } }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                SoftButton("Tester CPU / GPU", { graph.gpuTest.run() }, enabled = !graph.gpuTest.running, compact = true)
                if (graph.gpuTest.running) MochiLoader()
            }
            if (graph.gpuTest.summary.isNotEmpty()) Hint(graph.gpuTest.summary)
        }
        SettingsGroup("Diagnostic", "diagnostic") {
            var journalTick by remember { mutableIntStateOf(0) }
            val entries = remember(journalTick) { graph.journal.entries() }
            val kb = remember(journalTick) { graph.journal.sizeBytes() / 1024 }
            SwitchRow("Diagnostic de la détection", "Encadre le texte repéré (vert : utilisé, rouge : rejeté, avec la confiance). Désactive le cache.", s.diagnostic) { v -> store.update { it.copy(diagnostic = v) } }
            SoftDivider()
            SwitchRow(
                "Mode collecte (provisoire)",
                "Traduit les chapitres sans rien afficher ni effacer, uniquement pour remplir le journal : ouvrez un chapitre, la traduction démarre seule, une jauge montre l'avancement et le chapitre suivant s'ouvre tout seul jusqu'à « Arrêter » ou la fin de la série. Le cache est ignoré (chaque page est retraduite et notée) et le journal peut grossir jusqu'à 40 Mo. Exportez-le ensuite avec le bouton ci-dessous.",
                s.collectOnly,
            ) { v -> store.update { it.copy(collectOnly = v) }; graph.controller.resetCollect() }
            if (s.collectOnly) SwitchRow(
                "Texte anglais seulement",
                "La collecte note uniquement le texte lu sur les images, sans le traduire : bien plus rapide et sans la chauffe de la traduction. Sert à réunir des répliques pour améliorer la traduction et à vérifier la lecture du texte.",
                s.collectOcrOnly,
            ) { v -> store.update { it.copy(collectOcrOnly = v) }; graph.controller.resetCollect() }
            SoftDivider()
            Text("Journal de traduction", style = MaterialTheme.typography.titleMedium)
            Hint("$entries entrée(s), $kb Ko : texte lu, traduction et problèmes repérés, page par page. Il reste sur le téléphone ; exportez-le pour signaler des erreurs.")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PrimaryButton("Exporter", { graph.journal.share(ctx) }, enabled = entries > 0, compact = true)
                SoftButton("Effacer", { graph.journal.clear(); journalTick++ }, enabled = entries > 0, compact = true)
            }
            SoftDivider()
            var bugTick by remember { mutableIntStateOf(0) }
            val bugEntries = remember(bugTick, s.bugJournal) { graph.bugs.entries() }
            val bugKb = remember(bugTick, s.bugJournal) { graph.bugs.sizeBytes() / 1024 }
            Text("Journal de bug", style = MaterialTheme.typography.titleMedium)
            SwitchRow(
                "Collecter les informations de bug",
                "Note en détail ce qui se passe dans le navigateur : pages et erreurs des sites, éléments bloqués, appuis et ce qu'ils ont fait, barres, clavier, fenêtres des sites, " +
                    "taille de la page, mémoire. À activer le temps de reproduire un problème, puis à exporter et à couper : il ne se remplit que pendant ce temps.",
                s.bugJournal,
            ) { v ->
                if (!v) graph.bugs.add("collecte", org.json.JSONObject().put("etat", "coupée"))
                store.update { it.copy(bugJournal = v) }
                graph.controller.bugJournalChanged(v)
                bugTick++
            }
            Hint("$bugEntries entrée(s), $bugKb Ko. Il reste sur le téléphone ; rien n'est envoyé sans vous. Pendant la collecte, « Marquer ce moment » (menu de la page) note l'état exact de la page au moment du problème.")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PrimaryButton("Exporter", { graph.bugs.share(ctx) }, enabled = bugEntries > 0, compact = true)
                SoftButton("Effacer", { graph.bugs.clear(); bugTick++ }, enabled = bugEntries > 0, compact = true)
            }
        }
        SettingsGroup("Bloqueur de publicités", "bloqueur") {
            Text("Listes de filtres", style = MaterialTheme.typography.titleMedium)
            Hint(graph.adFilters.summary)
            Hint("Issues d'uBlock Origin, EasyList et HaGeZi ; mises à jour toutes seules tous les quelques jours quand l'application est ouverte.")
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                SoftButton(if (graph.adFilters.updating) "Mise à jour…" else "Mettre à jour maintenant", { graph.adFilters.updateAsync { updateMsg = it } }, enabled = !graph.adFilters.updating, compact = true)
                if (graph.adFilters.updating) MochiLoader()
            }
            updateMsg?.let { Hint(it, cs.primary) }
            SoftDivider()
            Text("Journal du bloqueur", style = MaterialTheme.typography.titleMedium)
            Hint("${graph.adFilters.log.total()} action(s) depuis le démarrage. Utile si une image n'apparaît pas : il dit quelle règle l'a bloquée.")
            SoftButton("Voir le journal", { logOpen = true }, compact = true)
        }
    }
    if (logOpen) {
        val text = graph.adFilters.log.export()
        MochiDialog(
            onDismissRequest = { logOpen = false }, title = "Journal du bloqueur",
            buttons = { d ->
                TextAction("Effacer", { d.close { graph.adFilters.log.clear(); logOpen = false } })
                TextAction("Fermer", { d.close { logOpen = false } })
                PrimaryButton("Partager", {
                    val send = android.content.Intent(android.content.Intent.ACTION_SEND).setType("text/plain").putExtra(android.content.Intent.EXTRA_TEXT, text)
                    ctx.startActivity(android.content.Intent.createChooser(send, "Partager le journal").addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
                }, compact = true)
            },
        ) { Text(text.take(12000), style = MaterialTheme.typography.bodySmall) }
    }
}
