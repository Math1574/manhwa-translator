@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)

package app.manhwa

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import app.manhwa.core.BrowsingLibrary
import app.manhwa.core.ChapterNav
import app.manhwa.core.HomeView
import app.manhwa.core.SeriesHint
import app.manhwa.core.UrlInput
import kotlinx.coroutines.delay
import kotlin.math.min

/** Adresse lisible : sans schéma, sans « www. » ni barre finale. */
private fun prettyAddress(url: String) = url.removePrefix("https://").removePrefix("http://").removePrefix("www.").trimEnd('/')

// ---------------- Navigateur ----------------

@Composable
fun BrowserScreen(graph: AppGraph, onLibrary: () -> Unit = {}) {
    val c = graph.controller
    val st = graph.settingsStore.settings
    val running = c.active && c.done + c.failed < c.total
    val cs = MaterialTheme.colorScheme
    // choix « Ignorer ce texte… » (appui long sur une traduction)
    var ignoreDialog by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxSize()) {
        // Barre d'adresse : visible à l'arrêt, se masque quand on lit en descendant et revient en remontant ou en touchant la page.
        AnimatedVisibility(visible = !c.fullscreen && !c.barsHidden, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
            Column(Modifier.fillMaxWidth().background(cs.background.copy(alpha = 0.97f))) {
                AddressBar(graph)
                // chargement de la page : un trait de lumière qui file sous la barre
                LoadLine(if (c.loading) c.progress / 100f else null)
                c.pageError?.let {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(it, color = cs.error, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                        TextAction("Réessayer", { c.reload() })
                    }
                }
                // Rien n'est affiché tant que tout va bien : seulement une fine barre sur la page.
                if (c.active && (c.failed > 0 || c.lastError != null)) {
                    Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 4.dp)) {
                        Text(
                            "Traduction : ${c.done}/${c.total}" + (if (c.failed > 0) " · ${c.failed} erreur(s)" else "") +
                                (if (c.noText > 0) " · ${c.noText} sans texte" else "") + (if (running) " …" else ""),
                            color = cs.secondary, style = MaterialTheme.typography.bodyMedium,
                        )
                        c.lastError?.let { Text(it, color = cs.error, style = MaterialTheme.typography.bodySmall) }
                    }
                }
            }
        }
        Box(Modifier.weight(1f).fillMaxWidth()) {
            // (la clé change quand le navigateur de la page a dû être remplacé : la vue est alors reconstruite)
            key(c.webViewGeneration) {
                AndroidView(
                    factory = { c.obtainWebView(it) },
                    update = { it.keepScreenOn = c.fullscreen || c.active },
                    modifier = Modifier.fillMaxSize(),
                )
            }
            // accueil : tant qu'aucune page n'est ouverte, il recouvre la page vide ; quand une page s'ouvre il se soulève et s'efface, il revient en se posant
            val motion = LocalMotion.current
            androidx.compose.animation.AnimatedVisibility(
                visible = c.currentUrl.isEmpty() && !c.fullscreen,
                enter = if (motion.none) EnterTransition.None else fadeIn(motion.fade(200)) + scaleIn(motion.enter(), initialScale = motion.startScale(0.97f)),
                exit = if (motion.none) ExitTransition.None else fadeOut(motion.exit()) + scaleOut(motion.exit(), targetScale = motion.startScale(1.04f)),
            ) { if (c.ninja) NinjaHome() else HomeScreen(graph, onLibrary) }
            // traduction en cours : un fil d'accent en haut de la page (sans animation : la page se traduit, on ne la fait pas redessiner pour rien)
            if (running && !c.fullscreen && c.total > 0) WorkLine((c.done + c.failed).toFloat() / c.total, Modifier.align(Alignment.TopCenter))
            if (!c.fullscreen && c.collectMode && (c.collectActive || c.collectNote != null)) CollectBar(c, Modifier.align(Alignment.TopCenter))
            // changement de chapitre : une bulle « Chapitre N » descend en haut de la page puis s'efface
            ChapterBubble(c, Modifier.align(Alignment.TopCenter))
            if (!c.fullscreen && c.currentUrl.isEmpty()) {
                // accueil : pas de bouton de traduction, aucune page à traduire
            } else if (!c.fullscreen && !c.collectMode) {
                // Original | Traduit : c'est la mascotte de la barre d'onglets (voir MascotLayer)
                val nextUrl = if (c.nearBottom) ChapterNav.next(c.currentUrl) else null
                val lastNext = rememberLast(nextUrl)
                PopIn(nextUrl != null, Modifier.align(Alignment.BottomCenter).padding(bottom = 20.dp), grow = false) {
                    PrimaryButton("Chapitre suivant", { lastNext?.let { c.load(it) } }, icon = Icons.AutoMirrored.Filled.ArrowForward)
                }
            } else {
                ReaderOverlay(graph, onQuickSettings = { c.quickOpen = true })
            }
            // propositions discrètes : reprendre le chapitre où l'on s'était arrêté ; corriger la traduction dont on regarde l'original
            // en bas de chapitre, le bouton « Chapitre suivant » occupe le bas de l'écran : les propositions se posent au-dessus
            val nextShown = !c.fullscreen && c.nearBottom && c.currentUrl.isNotEmpty() && ChapterNav.next(c.currentUrl) != null
            if (!(c.fullscreen && c.readerBar)) {
                // barres rangées : la mascotte flotte en bas à droite, les propositions se resserrent au milieu pour qu'elle ne les recouvre pas
                val mascotFloats = !c.fullscreen && c.barsHidden && st.hideBarsWhileReading
                Column(
                    Modifier.align(Alignment.BottomCenter).padding(bottom = if (c.fullscreen) 28.dp else if (nextShown) 84.dp else 20.dp).padding(horizontal = if (mascotFloats) 76.dp else 12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (c.resumeOffer > 0) LaunchedEffect(c.resumeOffer) { delay(9000); c.dismissResumeOffer() }
                    val resume = rememberLast(c.resumeOffer.takeIf { it > 0 })
                    PopIn(c.resumeOffer > 0) { Pill("Reprendre à ${resume ?: 0} %", onClick = { c.resumeNow() }, onClose = { c.dismissResumeOffer() }) }
                    // chapitre en VF (site de scans français) : jamais traduit ; la pastille le dit puis s'en va (le menu ⋮ permet de corriger si le site n'est pas en VF)
                    if (c.frenchPage) LaunchedEffect(c.currentUrl) { delay(6000); c.frenchPage = false }
                    PopIn(c.frenchPage) { Pill("Chapitre en VF · pas de traduction", onClick = { c.frenchPage = false }, onClose = { c.frenchPage = false }) }
                    // chapitre terminé : la traduction ne reprend plus toute seule ; des images sont apparues dessous (commentaires, bannières), ce bouton les traduit si on le veut
                    if (c.lateOffer) LaunchedEffect(c.lateImages) { delay(12000); c.dismissLate() }
                    PopIn(c.lateOffer) { Pill("${c.lateImages} image${if (c.lateImages > 1) "s" else ""} sous le chapitre · Traduire", onClick = { c.translateLate() }, onClose = { c.dismissLate() }) }
                    val peekIgnored = c.peekTarget != null && c.peekIgnored()
                    // texte laissé tel quel par une règle : on le rétablit plutôt que de le corriger
                    PopIn(peekIgnored) { Pill("Texte ignoré · Rétablir", onClick = { c.unignorePeek() }) }
                    PopIn(c.peekTarget != null && !peekIgnored) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                Pill("Corriger cette traduction", onClick = { c.openPeekEdit() })
                                // supprimer d'un geste (petits artefacts pris pour du texte) : l'original est rétabli à cet endroit
                                RoundPill(Icons.Filled.Delete, "Supprimer cette traduction") { c.deletePeek() }
                            }
                            Pill("Ignorer ce texte…", onClick = { c.holdPeek(); ignoreDialog = true })
                        }
                    }
                    // geste qui se défait : trois secondes pour l'annuler (le bandeau se referme ensuite et le geste est définitif)
                    val undo = rememberLast(c.undoBanner)
                    PopIn(c.undoBanner != null) { undo?.let { Pill("${it.message} · ${it.label}", onClick = { c.runUndo() }) } }
                    // gomme : les traductions entourées en rouge se suppriment d'un appui ; ce bouton la coupe
                    PopIn(c.eraser) { Pill("Gomme active · Terminer", onClick = { c.switchEraser(false) }) }
                    // textes écartés : les cadres orange se traduisent d'un appui ; ce bouton coupe le mode
                    PopIn(c.discardMode) { Pill("Textes écartés · Terminer", onClick = { c.switchDiscard(false) }) }
                    val empty = c.peekEmpty
                    val imageIgnored = empty != null && c.peekImageIgnored()
                    PopIn(imageIgnored) { Pill("Image ignorée · Rétablir", onClick = { c.unignorePeekImage() }, onClose = { c.peekEmpty = null }) }
                    PopIn(empty != null && !imageIgnored) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Pill("Ajouter une traduction ici", onClick = { c.openNewEdit() }, onClose = { c.peekEmpty = null })
                            // carré d'effacement : une zone entière (dessin, texte non détecté, filigrane) est remplie avec ce qui l'entoure
                            Pill("Effacer une zone ici", onClick = { c.openNewWipe() })
                            // bandeau de début ou de fin de chapitre : l'image n'est plus jamais lue ni traduite
                            Pill("Ne jamais traduire cette image", onClick = { c.ignorePeekImage() })
                        }
                    }
                    val nb = rememberLast(c.navBlocked)
                    PopIn(c.navBlocked != null) {
                        nb?.let {
                            if (it.popup) Pill(it.reason, onClick = { c.dismissNavBlocked() })
                            else Pill("Redirection bloquée vers ${android.net.Uri.parse(it.url).host ?: "un autre site"} · Ouvrir", onClick = { c.openBlockedNav() }, onClose = { c.dismissNavBlocked() })
                        }
                    }
                }
            }
            if (c.quickOpen) QuickSettings(graph) { c.quickOpen = false }
            if (ignoreDialog) {
                val target = c.peekTarget
                if (target == null) LaunchedEffect(Unit) { ignoreDialog = false }      // la proposition a disparu entre-temps (autre page) : la fenêtre se referme
                else MochiDialog(
                    onDismissRequest = { ignoreDialog = false; c.peekTarget = null }, title = "Ne plus traduire…",
                    buttons = { d -> TextAction("Annuler", { d.close { ignoreDialog = false; c.peekTarget = null } }) },
                ) { d ->
                    Text("« ${target.src.replace('\n', ' ').take(90)} »", style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
                    Spacer(Modifier.height(4.dp))
                    if (c.peekHasSeries()) SoftButton("Ce texte, dans cette œuvre", { d.close { ignoreDialog = false; c.ignorePeekText(false) } }, Modifier.fillMaxWidth())
                    SoftButton("Ce texte, dans toutes les œuvres", { d.close { ignoreDialog = false; c.ignorePeekText(true) } }, Modifier.fillMaxWidth())
                    SoftButton("Toute cette image (bandeau)", { d.close { ignoreDialog = false; c.ignorePeekImage() } }, Modifier.fillMaxWidth())
                    Spacer(Modifier.height(4.dp))
                    Text("Un texte ou une image ignorés restent tels quels. La liste se trouve dans Réglages › Textes et images ignorés.", style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
                }
            }
        }
    }
}

/** Fil de chargement sous la barre d'adresse : il file vers la droite avec une tête plus claire, et s'efface à la fin. [p] nul : rien ne charge. */
@Composable
private fun LoadLine(p: Float?) {
    val cs = MaterialTheme.colorScheme
    val motion = LocalMotion.current
    val v = remember { Animatable(0f) }
    val shown = remember { Animatable(0f) }
    LaunchedEffect(p) {
        if (p != null) { if (shown.value < 0.5f) { v.snapTo(0f) }; shown.snapTo(1f); v.animateTo(p.coerceIn(0f, 1f), if (motion.none) tween(0) else tween(220)) }
        else if (shown.value > 0f) { v.animateTo(1f, if (motion.none) tween(0) else tween(160)); shown.animateTo(0f, motion.fade(220)) }
    }
    Box(
        Modifier.fillMaxWidth().height(2.5.dp).drawWithCache {
            val line = Brush.horizontalGradient(listOf(cs.primary.copy(alpha = 0.15f), cs.primary, lerp(cs.primary, Color.White, 0.6f)))
            onDrawBehind {
                val a = shown.value
                if (a <= 0.01f) return@onDrawBehind
                val w = size.width * v.value
                if (w > 1f) {
                    drawRect(line, size = Size(w, size.height), alpha = a)
                    drawCircle(Color.White.copy(alpha = 0.8f * a), size.height * 1.1f, Offset(w, size.height / 2f))
                }
            }
        },
    )
}

/** Fil d'avancement de la traduction en haut de la page : posé net (aucune animation pendant le travail). */
@Composable
private fun WorkLine(f: Float, modifier: Modifier) {
    val cs = MaterialTheme.colorScheme
    Box(
        modifier.fillMaxWidth().height(3.dp).drawBehind {
            val w = size.width * f.coerceIn(0f, 1f)
            drawRect(Brush.horizontalGradient(listOf(cs.primary.copy(alpha = 0.35f), cs.primary), 0f, w.coerceAtLeast(1f)), size = Size(w, size.height))
            if (w > 2f) drawCircle(lerp(cs.primary, Color.White, 0.55f), size.height * 0.9f, Offset(w, size.height / 2f))
        },
    )
}

/**
 * Bulle du chapitre : quand on passe d'un chapitre à un autre de la même œuvre (suivant, précédent, reprise), « Chapitre N » descend en haut de la page,
 * reste un instant puis remonte. Elle dit où l'on est sans rien couvrir des planches longtemps.
 */
@Composable
private fun ChapterBubble(c: TranslationController, modifier: Modifier) {
    val m = LocalMatter.current
    val cs = MaterialTheme.colorScheme
    var bubble by remember { mutableStateOf<String?>(null) }
    val prev = remember { arrayOfNulls<String>(1) }
    LaunchedEffect(c.currentUrl) {
        val url = c.currentUrl
        val label = if (url.isEmpty()) null else BrowsingLibrary.chapterLabel(url, "")
        val before = prev[0]
        prev[0] = url
        if (label != null && before != null && before != url && BrowsingLibrary.chapterLabel(before, "") != null && SeriesHint.fromUrl(before) == SeriesHint.fromUrl(url)) {
            bubble = label
            delay(1700)
        }
        bubble = null
    }
    val shown = rememberLast(bubble)
    PopIn(bubble != null, modifier.padding(top = if (c.fullscreen) 22.dp else 12.dp).then(if (c.fullscreen) Modifier.displayCutoutPadding() else Modifier), origin = TransformOrigin(0.5f, 0f), grow = false) {
        Text(
            shown ?: "", style = MaterialTheme.typography.titleSmall, color = cs.onPrimaryContainer,
            modifier = Modifier.pate(m, CircleShape, Pate.FLOATING).padding(horizontal = 16.dp, vertical = 8.dp),
        )
    }
}

/** Petit bouton rond de la même pâte que [Pill] : une action d'un geste, sans texte. */
@Composable
private fun RoundPill(icon: androidx.compose.ui.graphics.vector.ImageVector, description: String, onClick: () -> Unit) {
    val m = LocalMatter.current
    val cs = MaterialTheme.colorScheme
    val motion = LocalMotion.current
    val src = remember { MutableInteractionSource() }
    val fx = rememberPressFx(src)
    Box(
        Modifier.size(46.dp).pressTransform(fx, PressStyle.ICON, motion).accentFill(m, CircleShape, top = m.selectTop, bottom = m.selectBottom)
            .combinedClickable(interactionSource = src, indication = null, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { androidx.compose.material3.Icon(icon, description, tint = cs.onPrimaryContainer) }
}

/** Proposition posée sur la page : une bulle de pâte d'accent qui jaillit, s'écrase sous le doigt ; [onClose] ajoute une petite croix. */
@Composable
private fun Pill(text: String, onClick: () -> Unit, onClose: (() -> Unit)? = null) {
    val m = LocalMatter.current
    val cs = MaterialTheme.colorScheme
    val motion = LocalMotion.current
    val src = remember { MutableInteractionSource() }
    val fx = rememberPressFx(src)
    Row(
        Modifier.pressTransform(fx, PressStyle.SQUASH, motion)
            .accentFill(m, CircleShape, top = m.selectTop, bottom = m.selectBottom)
            .drawBehind { val p = fx.amount.value; if (p > 0.01f) drawRoundRect(Color.White.copy(alpha = 0.10f * min(1f, p)), cornerRadius = CornerRadius(size.height / 2f)) }
            .combinedClickable(interactionSource = src, indication = null, role = Role.Button, onClick = onClick)
            .padding(start = 18.dp, end = if (onClose != null) 6.dp else 18.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text, color = cs.onPrimaryContainer, style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center)
        if (onClose != null) {
            Spacer(Modifier.width(6.dp))
            MochiIconButton(Icons.Filled.Close, "Fermer", onClose, size = 28.dp, iconSize = 16.dp, tint = cs.onPrimaryContainer.copy(alpha = 0.8f))
        }
    }
}

/**
 * Interrupteur à deux positions du plein écran : on voit ce qui est affiché et ce que le toucher va afficher ; la goutte de sélection glisse d'un côté à l'autre.
 * Un appui long (0,3 s de plus que l'appui long du système) ouvre les réglages rapides. [onPress] : vrai tant qu'un doigt est posé dessus (le menu de lecture
 * ne se range pas pendant l'appui, qui dure plus que ses 5 secondes de repos).
 */
@Composable
private fun TranslationToggle(translated: Boolean, modifier: Modifier = Modifier, onLongPress: () -> Unit = {}, onPress: (Boolean) -> Unit = {}, onToggle: () -> Unit) {
    WithLongPress(PANEL_LONG_PRESS_EXTRA_MS) {
        Segmented(listOf("Original", "Traduit"), if (translated) 1 else 0, { onToggle() }, modifier, dark = true, onLongPress = onLongPress, onPress = onPress)
    }
}

/** Barre d'adresse compacte : retour, adresse (touchez pour la modifier), favori, plein écran, menu. */
@Composable
private fun AddressBar(graph: AppGraph) {
    val c = graph.controller
    val ctx = LocalContext.current
    val focus = LocalFocusManager.current
    val cs = MaterialTheme.colorScheme
    val motion = LocalMotion.current
    var menu by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf(false) }
    var field by remember { mutableStateOf(TextFieldValue("")) }
    val requester = remember { FocusRequester() }
    val heart = graph.library.isHeart(c.currentUrl)
    val canHeart = c.currentUrl.startsWith("http") && !c.ninja
    val seriesUrl = BrowsingLibrary.seriesUrlOf(c.currentUrl)
    // la tuile « Ajouter » de l'accueil ouvre la saisie d'une adresse
    LaunchedEffect(c.addressTick) { if (c.addressTick > 0) { field = TextFieldValue(""); editing = true } }
    // le champ s'allume (liseré d'accent) pendant la saisie
    val glow = remember { Animatable(0f) }
    LaunchedEffect(editing) { glow.animateTo(if (editing) 1f else 0f, motion.fade(180)) }

    Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
        MochiIconButton(Icons.AutoMirrored.Filled.ArrowBack, "Retour", { c.back() }, enabled = c.canGoBack)
        val shape = CircleShape
        Box(
            Modifier.weight(1f).height(42.dp)
                .drawWithCache {
                    val outline = shape.createOutline(size, layoutDirection, this)
                    val fill = Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.22f), Color.White.copy(alpha = 0.07f)), 0f, size.height)
                    val stroke = Stroke(1.dp.toPx()); val ring = Stroke(1.6.dp.toPx())
                    val rim = if (c.ninja) Color(0xFF9B7BFF) else Color.White.copy(alpha = 0.12f)
                    onDrawBehind {
                        drawOutline(outline, fill)
                        drawOutline(outline, rim, style = stroke)
                        val g = glow.value
                        if (g > 0.01f) drawOutline(outline, cs.primary.copy(alpha = 0.85f * g), style = ring)
                    }
                }
                .padding(horizontal = 16.dp),
            contentAlignment = Alignment.CenterStart,
        ) {
            if (!editing) {
                Text(
                    (if (c.ninja) "🥷 " else "") + (if (c.currentUrl.isEmpty()) "Adresse ou recherche" else prettyAddress(c.currentUrl)),
                    modifier = Modifier.fillMaxWidth().combinedClickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
                        field = TextFieldValue(c.currentUrl, TextRange(0, c.currentUrl.length)); editing = true
                    },
                    maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 14.sp,
                    color = if (c.currentUrl.isEmpty()) cs.onSurfaceVariant else cs.onSurface,
                )
            } else {
                var hadFocus by remember { mutableStateOf(false) }
                LaunchedEffect(Unit) { requester.requestFocus() }
                Box(Modifier.fillMaxWidth()) {
                    if (field.text.isEmpty()) Text(if (c.pinOnGo) "Adresse du site à ajouter" else "Adresse ou recherche", fontSize = 14.sp, color = cs.onSurfaceVariant)
                    BasicTextField(
                        value = field, onValueChange = { field = it }, singleLine = true,
                        textStyle = TextStyle(color = cs.onSurface, fontSize = 14.sp),
                        cursorBrush = SolidColor(cs.primary),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Go),
                        keyboardActions = KeyboardActions(onGo = {
                            val typed = field.text.trim()
                            val target = UrlInput.normalize(field.text)
                            c.load(target)
                            // saisi depuis « Ajouter » de l'accueil : le site est épinglé (une adresse, pas une recherche)
                            if (c.pinOnGo && typed.isNotEmpty() && typed.none { it.isWhitespace() } && (typed.contains('.') || typed.startsWith("http"))) c.pinSite(target)
                            c.pinOnGo = false; editing = false; focus.clearFocus()
                        }),
                        modifier = Modifier.fillMaxWidth().focusRequester(requester).onFocusChanged { st ->
                            if (st.isFocused) hadFocus = true else if (hadFocus) { editing = false; c.pinOnGo = false }
                        },
                    )
                }
            }
        }
        PopToggle(
            heart, Icons.Filled.Favorite, Icons.Filled.FavoriteBorder, if (heart) "Retirer des favoris" else "Ajouter aux favoris",
            { graph.library.toggleHeart(c.currentUrl, c.pageTitle) }, enabled = canHeart, colorOn = cs.primary, colorOff = cs.onSurfaceVariant.copy(alpha = 0.8f),
        )
        MochiIconButton(AppIcons.Fullscreen, "Plein écran", { c.enterFullscreen() })
        Box {
            MochiIconButton(Icons.Filled.MoreVert, "Plus d'actions", { menu = true })
            MochiMenu(expanded = menu, onDismissRequest = { menu = false }) {
                if (c.currentUrl.isNotEmpty() && c.pageFrench != true) MochiMenuItem(if (c.translateOn && c.active) "Revenir à l'original" else "Traduire cette page", { menu = false; c.onTranslateButton() }, leading = AppIcons.Translate)
                if (c.translateOn && c.active) MochiMenuItem("Retraduire la page", { menu = false; c.start(force = true) }, leading = Icons.Filled.Refresh)
                if (c.translateOn && c.active) MochiMenuItem(if (c.eraser) "Terminer la gomme" else "Gomme : supprimer des traductions", { menu = false; c.switchEraser(!c.eraser) }, leading = Icons.Filled.Delete)
                if (c.translateOn && c.active) MochiMenuItem(if (c.discardMode) "Terminer les textes écartés" else "Textes écartés : les voir et les traduire", { menu = false; c.switchDiscard(!c.discardMode) }, leading = AppIcons.Eye)
                // site de scans en VF : jamais traduit ; reconnu tout seul, corrigeable ici dans un sens comme dans l'autre
                if (c.currentUrl.startsWith("http")) MochiMenuItem("Site en VF (jamais traduit)", { menu = false; c.setSiteVf(c.pageFrench != true) }, checked = c.pageFrench == true)
                // tous les chapitres de l'œuvre listés sur la page (page de l'œuvre, ou menu des chapitres) entrent dans la bibliothèque comme « Non lus »
                if (c.pageSeries != null) MochiMenuItem("Ajouter les chapitres de cette œuvre", {
                    menu = false
                    c.collectChapters { added, found ->
                        Toast.makeText(
                            ctx,
                            when {
                                found < 0 -> "Page illisible : réessayez une fois la page chargée"
                                found == 0 -> "Aucune liste de chapitres sur cette page : ouvrez la page de l'œuvre sur le site"
                                added == 0 -> "Les $found chapitres trouvés sont déjà dans la bibliothèque"
                                else -> "$added chapitre${if (added > 1) "s" else ""} ajouté${if (added > 1) "s" else ""} à la bibliothèque ($found trouvé${if (found > 1) "s" else ""})"
                            },
                            Toast.LENGTH_LONG,
                        ).show()
                    }
                }, leading = AppIcons.Book)
                if (c.currentUrl.isNotEmpty()) MochiMenuItem(if (c.loading) "Arrêter le chargement" else "Actualiser", { menu = false; if (c.loading) c.stopLoading() else c.reload() }, leading = if (c.loading) Icons.Filled.Close else Icons.Filled.Refresh)
                MochiMenuItem("Page suivante", { menu = false; c.forward() }, enabled = c.canGoForward, leading = Icons.AutoMirrored.Filled.ArrowForward)
                MochiMenuItem("Accueil", { menu = false; c.goHome() }, leading = Icons.Filled.Home)
                MochiMenuItem(
                    if (c.ninja) "Quitter le mode Ninja (tout effacer)" else "Mode Ninja (navigation privée)",
                    { menu = false; if (c.ninja) c.exitNinja() else c.enterNinja() },
                )
                if (c.currentUrl.startsWith("http") && !c.ninja) {
                    val st = graph.settingsStore.settings
                    val key = HomeView.siteKey(c.currentUrl)
                    if (HomeView.sites(graph.library.library, HomeView.pinned(st), HomeView.hidden(st)).none { it.key == key }) {
                        MochiMenuItem("Ajouter ce site à l'accueil", { menu = false; c.pinSite() }, leading = Icons.Filled.Add)
                    }
                }
                if (seriesUrl != null) MochiMenuItem("Page de l'œuvre", { menu = false; c.load(seriesUrl) }, leading = AppIcons.Book)
                if (c.currentUrl.startsWith("http")) {
                    val on = c.adsActiveHere()
                    MochiMenuItem(
                        if (on) "Bloqueur actif ici · ${c.adCountOnPage()} bloqué${if (c.adCountOnPage() > 1) "s" else ""} (désactiver)" else "Bloqueur désactivé ici (réactiver)",
                        { menu = false; c.toggleAdsHere() }, leading = AppIcons.Block,
                    )
                }
                // journal de bug en cours : l'état exact de la page au moment où le problème se voit
                if (graph.settingsStore.settings.bugJournal && c.currentUrl.startsWith("http")) MochiMenuItem("Journal de bug : marquer ce moment", {
                    menu = false; c.bugSnapshot("moment marqué")
                    Toast.makeText(ctx, "Moment noté au journal de bug", Toast.LENGTH_SHORT).show()
                }, leading = AppIcons.Eye)
                MochiMenuItem("Copier l'adresse", {
                    menu = false
                    val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    cm.setPrimaryClip(ClipData.newPlainText("adresse", c.currentUrl))
                    Toast.makeText(ctx, "Adresse copiée", Toast.LENGTH_SHORT).show()
                }, enabled = c.currentUrl.isNotEmpty(), leading = Icons.Filled.Share)
            }
        }
    }
}

/**
 * Plein écran : rien à l'écran que la page. Un appui sur la page ouvre ce menu (quitter, chapitres, original ou traduit) : la barre du haut descend, celle du bas
 * monte, et elles repartent par où elles sont venues ; il se referme seul.
 */
@Composable
private fun BoxScope.ReaderOverlay(graph: AppGraph, onQuickSettings: () -> Unit) {
    val c = graph.controller
    val motion = LocalMotion.current
    val prev = ChapterNav.previous(c.currentUrl)
    val next = ChapterNav.next(c.currentUrl)
    val enterTop = if (motion.none) EnterTransition.None else slideInVertically(motion.sheet()) { -it } + fadeIn(motion.fade(160))
    val exitTop = if (motion.none) ExitTransition.None else slideOutVertically(motion.exit()) { -it } + fadeOut(motion.exit())
    val enterBottom = if (motion.none) EnterTransition.None else slideInVertically(motion.sheet()) { it } + fadeIn(motion.fade(160))
    val exitBottom = if (motion.none) ExitTransition.None else slideOutVertically(motion.exit()) { it } + fadeOut(motion.exit())
    AnimatedVisibility(visible = c.readerBar, modifier = Modifier.align(Alignment.TopCenter), enter = enterTop, exit = exitTop) {
        Column(Modifier.fillMaxWidth().background(Brush.verticalGradient(listOf(Color(0xE6000000), Color(0x99000000), Color.Transparent)))) {
            Row(
                Modifier.fillMaxWidth().displayCutoutPadding().padding(start = 4.dp, end = 14.dp, top = 6.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                MochiIconButton(AppIcons.FullscreenExit, "Quitter le plein écran", { c.exitFullscreen() }, tint = Color.White)
                Text(c.pageTitle.ifEmpty { prettyAddress(c.currentUrl) }, Modifier.weight(1f).padding(start = 4.dp), color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleSmall)
                Text("${c.pageProgress} %", color = Color(0xCCFFFFFF), style = MaterialTheme.typography.labelLarge)
            }
            // avancement dans le chapitre : un fil sous la barre
            MochiProgress(c.pageProgress / 100f, Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 16.dp), height = 3.dp, grow = false)
        }
    }
    AnimatedVisibility(visible = c.readerBar, modifier = Modifier.align(Alignment.BottomCenter), enter = enterBottom, exit = exitBottom) {
        Row(
            Modifier.fillMaxWidth().background(Brush.verticalGradient(listOf(Color.Transparent, Color(0x99000000), Color(0xE6000000)))).padding(horizontal = 10.dp).padding(top = 28.dp, bottom = 18.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            TextAction("‹ Précédent", { prev?.let { c.load(it) } }, enabled = prev != null, color = Color.White)
            TranslationToggle(translated = c.translateOn && c.active, onLongPress = onQuickSettings, onPress = { c.holdReaderBar(it) }) { c.onTranslateButton(); c.showReaderBar(true) }
            TextAction("Suivant ›", { next?.let { c.load(it) } }, enabled = next != null, color = Color.White)
        }
    }
    // fin de chapitre : discret bouton centré en bas, même sans le menu
    val lastNext = rememberLast(next)
    PopIn(c.nearBottom && !c.readerBar && next != null, Modifier.align(Alignment.BottomCenter).padding(bottom = 28.dp), grow = false) {
        DarkPill("Chapitre suivant ›") { lastNext?.let { c.load(it) } }
    }
}

/** Bulle sombre posée sur la page en plein écran (elle ne détourne pas l'œil des planches). */
@Composable
private fun DarkPill(text: String, onClick: () -> Unit) {
    val motion = LocalMotion.current
    val src = remember { MutableInteractionSource() }
    val fx = rememberPressFx(src)
    Box(
        Modifier.pressTransform(fx, PressStyle.SQUASH, motion)
            .drawBehind {
                drawRoundRect(Color(0xC8120C1C), cornerRadius = CornerRadius(size.height / 2f))
                drawRoundRect(Color.White.copy(alpha = 0.16f), cornerRadius = CornerRadius(size.height / 2f), style = Stroke(1.dp.toPx()))
            }
            .combinedClickable(interactionSource = src, indication = null, role = Role.Button, onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) { Text(text, color = Color.White, style = MaterialTheme.typography.labelLarge) }
}

/** Accueil du mode Ninja : à la place des tuiles et de la reprise de lecture, qui viennent de la bibliothèque habituelle. */
@Composable
private fun NinjaHome() {
    AppBackground(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().padding(horizontal = 28.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
            Text("🥷", fontSize = 56.sp)
            Spacer(Modifier.height(12.dp))
            Text("Mode Ninja", style = MaterialTheme.typography.headlineSmall, color = Color(0xFF9B7BFF))
            Spacer(Modifier.height(10.dp))
            Text(
                "Rien n'est enregistré : ni historique, ni progression de lecture, ni bibliothèque, ni journal, ni cache de traduction. Corrections, textes écartés et réglage du bloqueur par site fonctionnent mais disparaissent à la sortie, sans toucher à vos données habituelles. Cookies, cache et données des sites sont dans un navigateur à part, effacé à la sortie. Aucune donnée n'est collectée.",
                textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(10.dp))
            Text("Saisissez une adresse en haut. Pour quitter : menu ⋮ → Quitter le mode Ninja.", textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
        }
    }
}

/** Mode collecte : jauge du chapitre en cours, chapitres déjà faits, et bouton pour arrêter l'enchaînement. */
@Composable
private fun CollectBar(c: TranslationController, modifier: Modifier = Modifier) {
    val m = LocalMatter.current
    Column(modifier.fillMaxWidth().padding(8.dp).pate(m, Forms.card, Pate.FLOATING).padding(horizontal = 14.dp, vertical = 10.dp)) {
        val note = c.collectNote
        if (!c.collectActive && note != null) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(note, Modifier.weight(1f), color = Color.White, style = MaterialTheme.typography.bodyMedium)
            }
        } else {
            val shown = c.done + c.failed
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "Collecte : page $shown / ${c.total.coerceAtLeast(shown)} · ${c.collectChapters} chapitre(s) terminé(s)",
                    Modifier.weight(1f), color = Color.White, style = MaterialTheme.typography.bodyMedium,
                )
                TextAction("Arrêter", { c.stopCollect("Collecte arrêtée : ${c.collectChapters} chapitre(s), ${c.collectPages} page(s).") })
            }
            Spacer(Modifier.height(6.dp))
            MochiProgress(if (c.total > 0) shown.toFloat() / c.total else 0f, Modifier.fillMaxWidth(), height = 6.dp, grow = false)
        }
    }
}
