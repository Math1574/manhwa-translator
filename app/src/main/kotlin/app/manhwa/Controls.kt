@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)

package app.manhwa

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

// =====================================================================================================================================================================
// COMMANDES — les éléments qu'on touche, tous faits de la même matière (voir Matter.kt) : boutons, cartes, pastilles, interrupteurs, curseurs, choix, jauges.
// =====================================================================================================================================================================

// ---------- boutons ----------

private enum class ButtonKind { PRIMARY, SOFT }

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun MochiButton(
    kind: ButtonKind, text: String, onClick: () -> Unit, modifier: Modifier, enabled: Boolean, icon: ImageVector?, compact: Boolean, onLongClick: (() -> Unit)? = null,
) {
    val cs = MaterialTheme.colorScheme
    val m = LocalMatter.current
    val motion = LocalMotion.current
    val src = remember { MutableInteractionSource() }
    val fx = rememberPressFx(src)
    // passage actif ↔ inactif : la couleur se pose ou se retire en fondu (la forme, elle, ne change pas)
    val on = remember { Animatable(if (enabled) 1f else 0f) }
    LaunchedEffect(enabled) { on.animateTo(if (enabled) 1f else 0f, motion.fade(200)) }
    val shape = CircleShape
    val content = if (kind == ButtonKind.PRIMARY) lerp(cs.onSurfaceVariant, cs.onPrimary, on.value) else lerp(cs.onSurfaceVariant, cs.primary, on.value)
    Row(
        modifier
            .pressTransform(fx, PressStyle.SQUASH, motion)
            .graphicsLayer {
                if (kind == ButtonKind.PRIMARY) {
                    shadowElevation = 7.dp.toPx() * on.value; this.shape = shape; clip = false
                    spotShadowColor = m.glow; ambientShadowColor = Color.Black
                }
            }
            .drawWithCache {
                val outline = shape.createOutline(size, layoutDirection, this)
                val accent = Brush.verticalGradient(0f to m.accentTop, 0.55f to lerp(m.accentTop, m.accentBottom, 0.6f), 1f to m.accentBottom, startY = 0f, endY = size.height)
                val accentRim = Brush.verticalGradient(0f to Color.White.copy(alpha = 0.55f), 0.6f to Color.White.copy(alpha = 0f), startY = 0f, endY = size.height)
                val soft = Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.10f), Color.White.copy(alpha = 0.04f)), 0f, size.height)
                val softRim = Brush.verticalGradient(listOf(cs.primary.copy(alpha = 0.70f), cs.primary.copy(alpha = 0.28f)), 0f, size.height)
                val off = Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.07f), Color.White.copy(alpha = 0.04f)), 0f, size.height)
                val stroke = Stroke(1.dp.toPx())
                onDrawBehind {
                    val a = on.value
                    if (a < 0.999f) { drawOutline(outline, off, alpha = 1f - a); drawOutline(outline, Color.White.copy(alpha = 0.10f), style = stroke, alpha = 1f - a) }
                    if (a > 0.001f) {
                        if (kind == ButtonKind.PRIMARY) { drawOutline(outline, accent, alpha = a); drawOutline(outline, accentRim, style = stroke, alpha = a) }
                        else { drawOutline(outline, soft, alpha = a); drawOutline(outline, softRim, style = stroke, alpha = a) }
                    }
                    // l'appui éclaire un peu la pâte
                    val p = fx.amount.value
                    if (p > 0.01f) drawOutline(outline, Color.White.copy(alpha = 0.10f * min(1f, p)))
                }
            }
            .combinedClickable(interactionSource = src, indication = null, enabled = enabled, role = Role.Button, onLongClick = onLongClick, onClick = onClick)
            .defaultMinSize(minHeight = if (compact) 40.dp else 48.dp)
            .padding(horizontal = if (compact) 16.dp else 22.dp, vertical = if (compact) 9.dp else 12.dp),
        horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) { Icon(icon, null, Modifier.size(20.dp), tint = content); Spacer(Modifier.width(8.dp)) }
        Text(text, color = content, style = MaterialTheme.typography.labelLarge, maxLines = 2, textAlign = TextAlign.Center)
    }
}

/** Bouton principal : une pâte à la couleur d'accent, éclairée d'en haut, qui s'écrase sous le doigt. */
@Composable
fun PrimaryButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, icon: ImageVector? = null, compact: Boolean = false) =
    MochiButton(ButtonKind.PRIMARY, text, onClick, modifier, enabled, icon, compact)

/** Bouton secondaire : pâte claire et liseré d'accent. */
@Composable
fun SoftButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, icon: ImageVector? = null, compact: Boolean = false) =
    MochiButton(ButtonKind.SOFT, text, onClick, modifier, enabled, icon, compact)

/** Action discrète (lien d'une ligne, bouton de fenêtre) : du texte d'accent qui se tasse et s'éclaire sous le doigt. */
@Composable
fun TextAction(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, color: Color = Color.Unspecified, icon: ImageVector? = null) {
    val cs = MaterialTheme.colorScheme
    val motion = LocalMotion.current
    val src = remember { MutableInteractionSource() }
    val fx = rememberPressFx(src)
    val tint = (if (color == Color.Unspecified) cs.primary else color).let { if (enabled) it else cs.onSurfaceVariant.copy(alpha = 0.55f) }
    Row(
        modifier
            .pressTransform(fx, PressStyle.TILE, motion)
            .drawBehind {
                val p = fx.amount.value
                if (p > 0.01f) drawRoundRect(tint.copy(alpha = 0.14f * min(1f, p)), cornerRadius = CornerRadius(size.height / 2f))
            }
            .combinedClickable(interactionSource = src, indication = null, enabled = enabled, role = Role.Button, onClick = onClick)
            .defaultMinSize(minHeight = 40.dp)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) { Icon(icon, null, Modifier.size(18.dp), tint = tint); Spacer(Modifier.width(6.dp)) }
        Text(text, color = tint, style = MaterialTheme.typography.labelLarge)
    }
}

/** Bouton-icône : se tasse franchement sous le doigt, avec un halo rond. La description est celle de l'icône (lue par l'accessibilité et les tests). */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun MochiIconButton(
    icon: ImageVector, contentDescription: String?, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, tint: Color = Color.Unspecified,
    size: Dp = 44.dp, iconSize: Dp = 24.dp, onLongClick: (() -> Unit)? = null,
) {
    val cs = MaterialTheme.colorScheme
    val motion = LocalMotion.current
    val src = remember { MutableInteractionSource() }
    val fx = rememberPressFx(src)
    val c = (if (tint == Color.Unspecified) cs.onSurface else tint).let { if (enabled) it else it.copy(alpha = 0.35f) }
    Box(
        modifier
            .size(size)
            .pressTransform(fx, PressStyle.ICON, motion)
            .drawBehind {
                val p = fx.amount.value
                if (p > 0.01f) drawCircle(Color.White.copy(alpha = 0.12f * min(1f, p)), radius = this.size.minDimension / 2f)
            }
            .combinedClickable(interactionSource = src, indication = null, enabled = enabled, role = Role.Button, onLongClick = onLongClick, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, contentDescription, Modifier.size(iconSize), tint = c) }
}

// ---------- cartes ----------

/**
 * Carte de pâte. Touchable ([onClick]) : elle se creuse un peu, penche vers le doigt (et le suit tant qu'il reste posé), prend un reflet là où l'on appuie, puis revient
 * avec un petit rebond. [tint] : lueur de couleur venue du coin haut gauche (la couleur d'une œuvre).
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun MochiCard(
    modifier: Modifier = Modifier, onClick: (() -> Unit)? = null, onLongClick: (() -> Unit)? = null, contentPadding: Dp = 16.dp,
    shape: Shape = Forms.card, level: Pate = if (onClick != null) Pate.RAISED else Pate.FLAT, tint: Color = Color.Unspecified,
    style: PressStyle = PressStyle.CARD, content: @Composable ColumnScope.() -> Unit,
) {
    val m = LocalMatter.current
    val motion = LocalMotion.current
    var mod = modifier
    if (onClick != null) {
        val src = remember { MutableInteractionSource() }
        val fx = rememberPressFx(src)
        // l'ombre reste posée sous la carte ; seule la carte penche (dessinée à plat puis inclinée d'un bloc pendant l'appui, voir pressTransform)
        if (level == Pate.RAISED) mod = mod.pateShadow(m, shape)
        mod = mod.pressTransform(fx, style, motion, ownLayer = level != Pate.FLOATING).pate(m, shape, level, tint, shadow = false)
        mod = mod.pressLight(fx, shape, if (style == PressStyle.ROW) 0.09f else 0.11f).followFinger(fx)
            .combinedClickable(interactionSource = src, indication = null, onLongClick = onLongClick, onClick = onClick)
    } else {
        mod = mod.pate(m, shape, level, tint)
    }
    Column(mod.padding(contentPadding), content = content)
}

// ---------- indicateur qui glisse d'un choix à l'autre ----------

/**
 * Indicateur de sélection partagé par un groupe de choix (onglets, segments, pastilles, liste) : une goutte qui part du choix précédent vers le nouveau. Le bord
 * qui mène part vite, celui qui suit traîne : la goutte s'étire pendant le trajet puis se reforme à l'arrivée (et s'aplatit un peu en s'étirant, comme la pâte).
 * Les positions des choix sont relevées à la mise en page ([place]) ; le dessin les lit (aucune recomposition pendant le trajet).
 */
@Stable
class SlideSelection(n: Int) {
    val bounds: Array<Rect?> = arrayOfNulls(n)
    internal var container: LayoutCoordinates? = null
    internal var target by mutableIntStateOf(-1)
    internal val lead = Animatable(1f)
    internal val trail = Animatable(1f)
    internal var fromL = 0f; internal var fromT = 0f; internal var fromR = 0f; internal var fromB = 0f
    internal var hasFrom = false
    internal var drawnL = 0f; internal var drawnT = 0f; internal var drawnR = 0f; internal var drawnB = 0f
    internal var drawn = false
    /** Version des positions relevées : change quand un choix bouge ou change de taille (le dessin se refait). */
    internal var layoutTick by mutableIntStateOf(0)

    /** Relève la position du choix [i] dans le conteneur. */
    fun place(i: Int, c: LayoutCoordinates) {
        val box = container ?: return
        if (!box.isAttached || !c.isAttached || i !in bounds.indices) return
        val r = box.localBoundingBoxOf(c, false)
        if (bounds[i] != r) { bounds[i] = r; layoutTick++ }
    }

    internal suspend fun select(i: Int, motion: Motion) {
        if (target < 0 || !drawn || motion.none) {
            target = i; hasFrom = false; lead.snapTo(1f); trail.snapTo(1f); return
        }
        if (i == target) return
        fromL = drawnL; fromT = drawnT; fromR = drawnR; fromB = drawnB; hasFrom = true
        target = i
        lead.snapTo(0f); trail.snapTo(0f)
        kotlinx.coroutines.coroutineScope {
            launch { lead.animateTo(1f, motion.selectLead()) }
            launch { trail.animateTo(1f, motion.selectTrail()) }
        }
    }

    /** Rectangle à dessiner maintenant (calculé dans [out] : gauche, haut, droite, bas, étirement 0..1) ; faux s'il n'y a rien à dessiner. */
    internal fun frame(out: FloatArray): Boolean {
        layoutTick
        val t = target
        val to = bounds.getOrNull(t) ?: return false
        val pl = lead.value; val pt = trail.value
        var l = to.left; var tp = to.top; var r = to.right; var b = to.bottom
        if (hasFrom) {
            val right = to.center.x >= (fromL + fromR) / 2f
            val down = to.center.y >= (fromT + fromB) / 2f
            l = fromL + (to.left - fromL) * (if (right) pt else pl)
            r = fromR + (to.right - fromR) * (if (right) pl else pt)
            tp = fromT + (to.top - fromT) * (if (down) pt else pl)
            b = fromB + (to.bottom - fromB) * (if (down) pl else pt)
        }
        drawnL = l; drawnT = tp; drawnR = r; drawnB = b; drawn = true
        val natW = to.width.coerceAtLeast(1f)
        val stretch = ((r - l) / natW - 1f).coerceIn(0f, 1f)
        out[0] = l; out[1] = tp; out[2] = r; out[3] = b; out[4] = stretch
        return true
    }
}

@Composable
fun rememberSlideSelection(n: Int, selected: Int): SlideSelection {
    val s = remember(n) { SlideSelection(n) }
    val motion = LocalMotion.current
    LaunchedEffect(s, selected) { s.select(selected, motion) }
    return s
}

/** Le conteneur du groupe : relève ses propres coordonnées (les positions des choix lui sont relatives). */
fun Modifier.slideContainer(s: SlideSelection): Modifier = this.onPlaced { s.container = it }

/** Un choix du groupe : relève sa position. */
fun Modifier.slideItem(s: SlideSelection, i: Int): Modifier = this.onPlaced { s.place(i, it) }

/**
 * Dessine l'indicateur sous le contenu du conteneur : une pâte de sélection (pastille si [pill], sinon coins continus de rayon [radius]) qui s'aplatit en s'étirant.
 * Le chemin et les dégradés sont réutilisés d'une image à l'autre.
 */
fun Modifier.slideIndicator(s: SlideSelection, matter: Matter, pill: Boolean = true, radius: Dp = 16.dp, accent: Boolean = false, inset: Dp = 0.dp): Modifier = this.drawWithCache {
    val path = Path()
    val box = FloatArray(5)
    val top = if (accent) matter.accentTop else matter.selectTop
    val bottom = if (accent) matter.accentBottom else matter.selectBottom
    val fill = Brush.verticalGradient(listOf(top, bottom), 0f, size.height)
    val rim = Brush.verticalGradient(0f to Color.White.copy(alpha = if (accent) 0.55f else 0.36f), 0.7f to Color.White.copy(alpha = 0f), startY = 0f, endY = size.height)
    val stroke = Stroke(1.dp.toPx())
    val rad = radius.toPx(); val ins = inset.toPx()
    onDrawBehind {
        if (!s.frame(box)) return@onDrawBehind
        val st = box[4]
        val l = box[0] + ins; val r = box[2] - ins
        val h0 = box[3] - box[1] - 2 * ins
        // s'étire en largeur, s'aplatit un peu en hauteur (le volume se garde)
        val h = h0 * (1f - 0.16f * st)
        val tp = box[1] + ins + (h0 - h) / 2f
        squirclePath(path, l, tp, r - l, h, if (pill) h / 2f else rad, if (pill) 0f else 0.6f)
        drawPath(path, fill)
        drawPath(path, rim, style = stroke)
    }
}

// ---------- segments (deux ou trois choix exclusifs sur une ligne) ----------

/**
 * Choix exclusif sur une ligne (Original | Traduit, En cours | Terminée, mouvement…) : une goutte de sélection glisse d'un segment à l'autre. Les libellés sont
 * de vrais textes (accessibilité, tests). [dark] : version posée sur la page (plein écran). [onLongPress] / [onPress] : appui long et doigt posé sur un segment.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun Segmented(
    options: List<String>, selected: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier, dark: Boolean = false, fill: Boolean = false,
    onLongPress: (() -> Unit)? = null, onPress: ((Boolean) -> Unit)? = null, compact: Boolean = false,
) {
    val cs = MaterialTheme.colorScheme
    val m = LocalMatter.current
    val motion = LocalMotion.current
    val haptics = rememberHaptics()
    val sel = rememberSlideSelection(options.size, selected)
    val shape = CircleShape
    Row(
        modifier
            .then(if (dark) Modifier.drawBehind { drawRoundRect(Color(0xF0161020), cornerRadius = CornerRadius(size.height / 2f)); drawRoundRect(Color.White.copy(alpha = 0.14f), cornerRadius = CornerRadius(size.height / 2f), style = Stroke(1.dp.toPx())) }
            else Modifier.well(m, shape))
            .slideContainer(sel)
            .slideIndicator(sel, m, pill = true, inset = 0.dp)
            .padding(3.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        options.forEachIndexed { i, label ->
            val isSel = i == selected
            val src = remember { MutableInteractionSource() }
            val fx = rememberPressFx(src)
            if (onPress != null) {
                val pressed by src.collectIsPressedAsState()
                LaunchedEffect(pressed) { onPress(pressed) }
            }
            val color by animateColorAsState(if (isSel) cs.onPrimaryContainer else if (dark) Color.White.copy(alpha = 0.78f) else cs.onSurfaceVariant, motion.fade(160), label = "seg")
            Box(
                (if (fill) Modifier.weight(1f) else Modifier)
                    .slideItem(sel, i)
                    .pressTransform(fx, PressStyle.TILE, motion)
                    .clip(shape)
                    .combinedClickable(
                        interactionSource = src, indication = null, role = Role.Tab,
                        onLongClickLabel = if (onLongPress != null) "Réglages rapides" else null, onLongClick = onLongPress,
                    ) { if (!isSel) { haptics.tick(); onSelect(i) } }
                    .padding(horizontal = if (compact) 12.dp else 16.dp, vertical = if (compact) 7.dp else 9.dp),
                contentAlignment = Alignment.Center,
            ) { Text(label, color = color, style = MaterialTheme.typography.labelLarge, maxLines = 1, textAlign = TextAlign.Center) }
        }
    }
}

// ---------- pastilles ----------

/** Pastille seule (sans groupe) : choisie, elle prend la pâte de sélection. */
@Composable
fun MochiChip(label: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, leading: ImageVector? = null, action: Boolean = false) {
    val cs = MaterialTheme.colorScheme
    val m = LocalMatter.current
    val motion = LocalMotion.current
    val src = remember { MutableInteractionSource() }
    val fx = rememberPressFx(src)
    val on = remember { Animatable(if (selected) 1f else 0f) }
    LaunchedEffect(selected) { on.animateTo(if (selected) 1f else 0f, motion.fade(170)) }
    val shape = CircleShape
    val text = if (!enabled) cs.onSurfaceVariant.copy(alpha = 0.45f) else lerp(cs.onSurfaceVariant, cs.onPrimaryContainer, on.value)
    Row(
        modifier
            .pressTransform(fx, PressStyle.TILE, motion)
            .drawWithCache {
                val outline = shape.createOutline(size, layoutDirection, this)
                val selFill = Brush.verticalGradient(listOf(m.selectTop, m.selectBottom), 0f, size.height)
                val selRim = Brush.verticalGradient(0f to Color.White.copy(alpha = 0.36f), 1f to cs.primary.copy(alpha = 0.30f), startY = 0f, endY = size.height)
                val stroke = Stroke(1.dp.toPx())
                onDrawBehind {
                    val a = on.value
                    if (a < 0.999f) { drawOutline(outline, Color.White.copy(alpha = 0.06f), alpha = 1f - a); drawOutline(outline, Color.White.copy(alpha = 0.13f), style = stroke, alpha = 1f - a) }
                    if (a > 0.001f) { drawOutline(outline, selFill, alpha = a); drawOutline(outline, selRim, style = stroke, alpha = a) }
                    val p = fx.amount.value
                    if (p > 0.01f) drawOutline(outline, Color.White.copy(alpha = 0.08f * min(1f, p)))
                }
            }
            .then(
                // pastille d'action (ouvrir un favori, reprendre un mot) : un simple bouton ; sinon un choix coché ou non
                if (action) Modifier.combinedClickable(interactionSource = src, indication = null, enabled = enabled, role = Role.Button, onClick = onClick)
                else Modifier.selectable(selected = selected, enabled = enabled, interactionSource = src, indication = null, role = Role.Checkbox, onClick = onClick),
            )
            .defaultMinSize(minHeight = 38.dp)
            .padding(horizontal = 15.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (leading != null) { Icon(leading, null, Modifier.size(16.dp), tint = text); Spacer(Modifier.width(6.dp)) }
        Text(label, color = text, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/**
 * Rangée de pastilles exclusives (filtres de la bibliothèque, portée du glossaire, onglets de l'éditeur) : la goutte de sélection glisse de l'une à l'autre.
 * Les pastilles non choisies gardent leur contour ; les libellés sont des textes exacts.
 */
@Composable
fun ChipRow(labels: List<String>, selected: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier, enabled: (Int) -> Boolean = { true }) {
    val cs = MaterialTheme.colorScheme
    val m = LocalMatter.current
    val motion = LocalMotion.current
    val haptics = rememberHaptics()
    val sel = rememberSlideSelection(labels.size, selected)
    Row(
        modifier.slideContainer(sel).slideIndicator(sel, m, pill = true),
        horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        labels.forEachIndexed { i, label ->
            val isSel = i == selected
            val en = enabled(i)
            val src = remember { MutableInteractionSource() }
            val fx = rememberPressFx(src)
            val color by animateColorAsState(
                when { !en -> cs.onSurfaceVariant.copy(alpha = 0.45f); isSel -> cs.onPrimaryContainer; else -> cs.onSurfaceVariant }, motion.fade(170), label = "chip",
            )
            Box(
                Modifier
                    .slideItem(sel, i)
                    .pressTransform(fx, PressStyle.TILE, motion)
                    .drawBehind {
                        val r = CornerRadius(size.height / 2f)
                        if (!isSel) {
                            drawRoundRect(Color.White.copy(alpha = 0.055f), cornerRadius = r)
                            drawRoundRect(Color.White.copy(alpha = 0.13f), cornerRadius = r, style = Stroke(1.dp.toPx()))
                        }
                        val p = fx.amount.value
                        if (p > 0.01f) drawRoundRect(Color.White.copy(alpha = 0.08f * min(1f, p)), cornerRadius = r)
                    }
                    .selectable(selected = isSel, enabled = en, interactionSource = src, indication = null, role = Role.Tab) { if (!isSel) { haptics.tick(); onSelect(i) } }
                    .defaultMinSize(minHeight = 38.dp)
                    .padding(horizontal = 15.dp, vertical = 8.dp),
                contentAlignment = Alignment.Center,
            ) { Text(label, color = color, style = MaterialTheme.typography.labelLarge, maxLines = 1) }
        }
    }
}

/**
 * Choix parmi quelques valeurs courtes, sur [columns] colonnes (langues) : la goutte de sélection traverse la grille d'une case à l'autre. [compact] resserre les cases.
 */
@Composable
fun <T> ChipGrid(options: List<Pair<T, String>>, selected: T, columns: Int = 2, compact: Boolean = false, onSelect: (T) -> Unit) {
    val cs = MaterialTheme.colorScheme
    val m = LocalMatter.current
    val motion = LocalMotion.current
    val haptics = rememberHaptics()
    val selIndex = options.indexOfFirst { it.first == selected }
    val sel = rememberSlideSelection(options.size, selIndex)
    Column(Modifier.slideContainer(sel).slideIndicator(sel, m, pill = true), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        options.chunked(columns).forEachIndexed { row, rowItems ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                rowItems.forEachIndexed { col, (value, label) ->
                    val i = row * columns + col
                    val isSel = i == selIndex
                    val src = remember { MutableInteractionSource() }
                    val fx = rememberPressFx(src)
                    val color by animateColorAsState(if (isSel) cs.onPrimaryContainer else cs.onSurface, motion.fade(170), label = "cell")
                    Box(
                        Modifier.weight(1f)
                            .slideItem(sel, i)
                            .pressTransform(fx, PressStyle.TILE, motion)
                            .drawBehind {
                                val r = CornerRadius(size.height / 2f)
                                if (!isSel) {
                                    drawRoundRect(Color.White.copy(alpha = 0.05f), cornerRadius = r)
                                    drawRoundRect(Color.White.copy(alpha = 0.15f), cornerRadius = r, style = Stroke(1.dp.toPx()))
                                }
                                val p = fx.amount.value
                                if (p > 0.01f) drawRoundRect(Color.White.copy(alpha = 0.08f * min(1f, p)), cornerRadius = r)
                            }
                            .selectable(selected = isSel, interactionSource = src, indication = null, role = Role.RadioButton) { if (!isSel) { haptics.tick(); onSelect(value) } }
                            .padding(horizontal = if (compact) 4.dp else 10.dp, vertical = 11.dp),
                        contentAlignment = Alignment.Center,
                    ) { Text(label, style = MaterialTheme.typography.labelLarge, color = color, textAlign = TextAlign.Center, maxLines = 2) }
                }
                repeat(columns - rowItems.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

// ---------- liste de choix (remplace les boutons radio) ----------

class ChoiceItem(val label: String, val hint: String? = null, val enabled: Boolean = true)

/**
 * Choix exclusif dans une liste (moteur de traduction…) : une pâte de sélection glisse de ligne en ligne, la pastille ronde de la ligne choisie se remplit d'un bond.
 */
@Composable
fun ChoiceList(items: List<ChoiceItem>, selected: Int, onSelect: (Int) -> Unit) {
    val cs = MaterialTheme.colorScheme
    val m = LocalMatter.current
    val motion = LocalMotion.current
    val haptics = rememberHaptics()
    val sel = rememberSlideSelection(items.size, selected)
    Column(Modifier.fillMaxWidth().slideContainer(sel).slideIndicator(sel, m, pill = false, radius = 16.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        items.forEachIndexed { i, it ->
            val isSel = i == selected
            val src = remember { MutableInteractionSource() }
            val fx = rememberPressFx(src)
            val dot = remember { Animatable(if (isSel) 1f else 0f) }
            LaunchedEffect(isSel) { dot.animateTo(if (isSel) 1f else 0f, if (isSel) motion.pop() else motion.exit()) }
            val title = when { !it.enabled -> cs.onSurfaceVariant.copy(alpha = 0.6f); isSel -> cs.onPrimaryContainer; else -> cs.onSurface }
            Row(
                Modifier.fillMaxWidth()
                    .slideItem(sel, i)
                    .pressTransform(fx, PressStyle.TILE, motion)
                    .selectable(selected = isSel, enabled = it.enabled, interactionSource = src, indication = null, role = Role.RadioButton) { if (!isSel) { haptics.tick(); onSelect(i) } }
                    .padding(horizontal = 10.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    Modifier.size(22.dp).drawBehind {
                        val r = size.minDimension / 2f
                        drawCircle(Color.Black.copy(alpha = 0.28f), r)
                        drawCircle(Color.White.copy(alpha = if (it.enabled) 0.30f else 0.14f), r - 0.5.dp.toPx(), style = Stroke(1.2.dp.toPx()))
                        val d = dot.value
                        if (d > 0.01f) {
                            drawCircle(m.accentBottom, r * 0.62f * d)
                            drawCircle(m.accentTop, r * 0.62f * d * 0.72f, center = Offset(center.x - r * 0.08f, center.y - r * 0.1f))
                        }
                    },
                )
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(it.label, color = title, style = MaterialTheme.typography.bodyLarge)
                    if (it.hint != null) Text(it.hint, style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
                }
            }
        }
    }
}

// ---------- interrupteur ----------

/**
 * Interrupteur : une petite boule de riz blanche roule dans un creux qui se remplit de la couleur d'accent. Elle s'étire dans le sens de sa course puis se reforme
 * à l'arrivée. Sans [onCheckedChange], il ne fait qu'afficher (la ligne qui le porte est touchable en entier).
 */
@Composable
fun MochiSwitch(checked: Boolean, onCheckedChange: ((Boolean) -> Unit)?, modifier: Modifier = Modifier, enabled: Boolean = true) {
    val m = LocalMatter.current
    val motion = LocalMotion.current
    val haptics = rememberHaptics()
    val pos = remember { Animatable(if (checked) 1f else 0f) }
    LaunchedEffect(checked) { pos.animateTo(if (checked) 1f else 0f, motion.select()) }
    val en by rememberUpdatedState(enabled)
    val toggle = if (onCheckedChange != null) Modifier.toggleable(value = checked, enabled = enabled, role = Role.Switch, interactionSource = remember { MutableInteractionSource() }, indication = null) {
        haptics.toggle(it); onCheckedChange(it)
    } else Modifier
    Box(
        modifier.then(toggle).size(width = 52.dp, height = 32.dp).drawWithCache {
            val w = size.width; val h = size.height
            val well = Brush.verticalGradient(listOf(m.wellTop, m.wellBottom), 0f, h)
            val accent = Brush.verticalGradient(listOf(lerp(m.accentTop, m.accentBottom, 0.25f), lerp(m.accentBottom, m.selectBottom, 0.35f)), 0f, h)
            val knobR = 12.dp.toPx()
            val knobFill = Brush.radialGradient(listOf(m.knob, m.knob, lerp(m.knob, m.knobShade, 0.75f)), center = Offset(-knobR * 0.35f, -knobR * 0.45f), radius = knobR * 1.7f)
            val shadow = Brush.radialGradient(listOf(Color.Black.copy(alpha = 0.42f), Color.Black.copy(alpha = 0f)), center = Offset.Zero, radius = knobR * 1.35f)
            val rimOff = Color.White.copy(alpha = 0.12f)
            val stroke = Stroke(1.dp.toPx())
            val cr = CornerRadius(h / 2f)
            onDrawBehind {
                val p = pos.value
                val a = p.coerceIn(0f, 1f)
                val alpha = if (en) 1f else 0.45f
                drawRoundRect(well, cornerRadius = cr, alpha = alpha)
                if (a > 0.001f) drawRoundRect(accent, cornerRadius = cr, alpha = a * alpha)
                drawRoundRect(rimOff, cornerRadius = cr, style = stroke, alpha = (1f - a) * alpha)
                // la boule : un peu plus petite éteinte, étirée par sa vitesse
                val r = knobR * (0.9f + 0.1f * a)
                val pad = h / 2f
                val cx = pad + (w - 2 * pad) * p
                val v = if (motion.lively) abs(pos.velocity) else 0f
                val st = (v * 0.045f).coerceAtMost(0.45f)
                val kw = r * (1f + st); val kh = r * (1f - st * 0.25f)
                translate(cx, h / 2f) {
                    translate(0f, 1.6.dp.toPx()) { drawOval(shadow, topLeft = Offset(-kw * 1.05f, -kh * 1.05f), size = Size(kw * 2.1f, kh * 2.1f), alpha = alpha) }
                    drawOval(knobFill, topLeft = Offset(-kw, -kh), size = Size(kw * 2, kh * 2), alpha = if (en) 1f else 0.7f)
                    drawOval(Color.White.copy(alpha = 0.85f), topLeft = Offset(-kw * 0.55f, -kh * 0.74f), size = Size(kw * 0.55f, kh * 0.34f), alpha = if (en) 1f else 0.6f)
                }
            }
        },
    )
}

// ---------- curseur ----------

/**
 * Curseur : une piste creusée qui se remplit d'accent jusqu'à une boule de riz. Sous le doigt la boule grossit, s'étire dans le sens du geste et affiche sa valeur
 * dans une bulle ([label]) ; avec des paliers ([steps]), elle est attirée par le plus proche (aimantation) et une petite vibration marque chaque palier.
 */
@Composable
fun MochiSlider(
    value: Float, onValueChange: (Float) -> Unit, modifier: Modifier = Modifier, valueRange: ClosedFloatingPointRange<Float> = 0f..1f, steps: Int = 0,
    enabled: Boolean = true, label: ((Float) -> String)? = null, onValueChangeFinished: (() -> Unit)? = null,
) {
    val m = LocalMatter.current
    val cs = MaterialTheme.colorScheme
    val motion = LocalMotion.current
    val haptics = rememberHaptics()
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val lo = valueRange.start; val hi = valueRange.endInclusive
    fun frac(v: Float) = if (hi > lo) ((v - lo) / (hi - lo)).coerceIn(0f, 1f) else 0f
    fun snapFrac(f: Float): Float = if (steps > 0) { val n = steps + 1; (f * n).roundToInt().toFloat() / n } else f
    val knob = remember { Animatable(frac(value)) }
    val grab = remember { Animatable(0f) }
    var dragging by remember { mutableStateOf(false) }
    var raw by remember { mutableFloatStateOf(frac(value)) }
    var widthPx by remember { mutableFloatStateOf(1f) }
    val cb by rememberUpdatedState(onValueChange)
    LaunchedEffect(value, dragging) { if (!dragging) knob.animateTo(frac(value), motion.select()) }
    val measurer = rememberTextMeasurer()
    val labelStyle = MaterialTheme.typography.labelLarge.copy(color = cs.onPrimary)
    val padPx = with(density) { 14.dp.toPx() }
    fun fracAt(x: Float) = ((x - padPx) / (widthPx - 2 * padPx).coerceAtLeast(1f)).coerceIn(0f, 1f)
    fun emit(f: Float) {
        val s = snapFrac(f)
        val v = lo + (hi - lo) * s
        if (steps > 0 && abs(v - value) > 1e-4f) haptics.step()
        if (abs(v - value) > 1e-6f) cb(v)
    }
    Box(
        modifier
            .fillMaxWidth()
            .height(44.dp)
            .onPlaced { widthPx = it.size.width.toFloat() }
            .semantics {
                progressBarRangeInfo = ProgressBarRangeInfo(value, valueRange, steps)
                if (enabled) setProgress { t -> cb(t.coerceIn(lo, hi)); true }
            }
            .then(if (!enabled) Modifier else Modifier
                .pointerInput(steps, lo, hi) { detectTapGestures(onTap = { o -> val f = fracAt(o.x); scope.launch { knob.animateTo(snapFrac(f), motion.select()) }; emit(f); onValueChangeFinished?.invoke() }) }
                .draggable(
                    orientation = Orientation.Horizontal,
                    state = rememberDraggableState { d ->
                        raw = (raw + d / (widthPx - 2 * padPx).coerceAtLeast(1f)).coerceIn(0f, 1f)
                        // aimantation : la boule suit le doigt mais se laisse attirer par le palier le plus proche
                        val shown = if (steps > 0) raw + (snapFrac(raw) - raw) * 0.55f else raw
                        scope.launch { knob.snapTo(shown) }
                        emit(raw)
                    },
                    onDragStarted = { o -> dragging = true; raw = fracAt(o.x); knob.snapTo(raw); emit(raw); scope.launch { grab.animateTo(1f, motion.pop()) } },
                    onDragStopped = { _ ->
                        dragging = false
                        scope.launch { grab.animateTo(0f, motion.release()) }
                        scope.launch { knob.animateTo(snapFrac(raw), motion.select()) }
                        onValueChangeFinished?.invoke()
                    },
                ))
            .drawWithCache {
                val w = size.width; val h = size.height
                val trackH = 8.dp.toPx(); val ty = h / 2f
                val well = Brush.verticalGradient(listOf(m.wellTop, m.wellBottom), ty - trackH / 2f, ty + trackH / 2f)
                val accent = Brush.horizontalGradient(listOf(lerp(m.accentBottom, m.selectBottom, 0.45f), m.accentTop), padPx, w - padPx)
                val knobR = 11.dp.toPx()
                val knobFill = Brush.radialGradient(listOf(m.knob, m.knob, lerp(m.knob, m.knobShade, 0.75f)), center = Offset(-knobR * 0.35f, -knobR * 0.45f), radius = knobR * 1.7f)
                val shadow = Brush.radialGradient(listOf(Color.Black.copy(alpha = 0.45f), Color.Black.copy(alpha = 0f)), center = Offset.Zero, radius = knobR * 1.4f)
                val cr = CornerRadius(trackH / 2f)
                val stepDot = Color.White.copy(alpha = 0.22f)
                val bubbleR = 13.dp.toPx()
                val alpha = if (enabled) 1f else 0.45f
                onDrawBehind {
                    val f = knob.value
                    val x = padPx + (w - 2 * padPx) * f
                    drawRoundRect(well, topLeft = Offset(padPx - trackH / 2f, ty - trackH / 2f), size = Size(w - 2 * padPx + trackH, trackH), cornerRadius = cr, alpha = alpha)
                    if (steps in 1..20) for (i in 0..steps + 1) {
                        val sx = padPx + (w - 2 * padPx) * i / (steps + 1)
                        drawCircle(stepDot, 1.6.dp.toPx(), Offset(sx, ty), alpha = alpha)
                    }
                    drawRoundRect(accent, topLeft = Offset(padPx - trackH / 2f, ty - trackH / 2f), size = Size((x - padPx) + trackH, trackH), cornerRadius = cr, alpha = alpha)
                    val g = grab.value
                    val v = if (motion.lively) abs(knob.velocity) else 0f
                    val st = (v * 0.05f).coerceAtMost(0.4f)
                    val r = knobR * (1f + 0.22f * g)
                    val kw = r * (1f + st); val kh = r * (1f - st * 0.25f)
                    translate(x, ty) {
                        translate(0f, 1.8.dp.toPx()) { drawOval(shadow, topLeft = Offset(-kw * 1.05f, -kh * 1.05f), size = Size(kw * 2.1f, kh * 2.1f), alpha = alpha) }
                        drawOval(knobFill, topLeft = Offset(-kw, -kh), size = Size(kw * 2, kh * 2))
                        drawOval(Color.White.copy(alpha = 0.85f), topLeft = Offset(-kw * 0.55f, -kh * 0.74f), size = Size(kw * 0.55f, kh * 0.34f))
                    }
                    // bulle de valeur pendant le geste
                    if (label != null && g > 0.02f) {
                        val txt = label(lo + (hi - lo) * snapFrac(f))
                        val lay = measurer.measure(txt, labelStyle)
                        val bw = max(lay.size.width + 18.dp.toPx(), bubbleR * 2); val bh = lay.size.height + 8.dp.toPx()
                        val by = ty - knobR * 1.4f - bh - 6.dp.toPx() * g
                        val sc = g.coerceIn(0f, 1.2f)
                        translate(x, by + bh) {
                            scaleAbout(sc) {
                                drawRoundRect(m.accentBottom, topLeft = Offset(-bw / 2f, -bh), size = Size(bw, bh), cornerRadius = CornerRadius(bh / 2f))
                                drawText(lay, topLeft = Offset(-lay.size.width / 2f, -bh + 4.dp.toPx()))
                            }
                        }
                    }
                }
            },
    )
}

/** Mise à l'échelle autour de l'origine courante (petite aide de dessin). */
private inline fun DrawScope.scaleAbout(s: Float, block: DrawScope.() -> Unit) {
    drawContext.transform.scale(s, s, Offset.Zero)
    block()
    drawContext.transform.scale(1f / s.coerceAtLeast(1e-3f), 1f / s.coerceAtLeast(1e-3f), Offset.Zero)
}

// ---------- jauges ----------

/**
 * Jauge d'avancement : un creux qui se remplit comme un liquide épais, avec une perle à l'avant qui s'allonge quand elle avance vite. La première fois qu'elle
 * apparaît ([grow]), elle se remplit depuis zéro ; ensuite elle suit la valeur. [seen] : clés déjà montrées (une jauge revue en défilant ne se rejoue pas).
 */
@Composable
fun MochiProgress(
    progress: Float, modifier: Modifier = Modifier, color: Color = Color.Unspecified, height: Dp = 6.dp, track: Boolean = true,
    grow: Boolean = true, key: Any? = null, seen: MutableSet<Any>? = null,
) {
    val cs = MaterialTheme.colorScheme
    val m = LocalMatter.current
    val motion = LocalMotion.current
    val c = if (color == Color.Unspecified) cs.primary else color
    val first = grow && (key == null || seen == null || key !in seen)
    val v = remember { Animatable(if (first) 0f else progress.coerceIn(0f, 1f)) }
    LaunchedEffect(progress) {
        if (key != null && seen != null) seen.add(key)
        v.animateTo(progress.coerceIn(0f, 1f), motion.fill())
    }
    Box(
        modifier.height(height).drawWithCache {
            val w = size.width; val h = size.height
            val well = Brush.verticalGradient(listOf(m.wellTop, m.wellBottom), 0f, h)
            val fill = Brush.horizontalGradient(listOf(lerp(c, Color.Black, 0.28f), c), 0f, w)
            val cr = CornerRadius(h / 2f)
            onDrawBehind {
                if (track) drawRoundRect(well, cornerRadius = cr)
                val p = v.value.coerceIn(0f, 1.02f)
                if (p <= 0.001f) return@onDrawBehind
                val fw = max(h, w * p)
                drawRoundRect(fill, size = Size(fw, h), cornerRadius = cr)
                // perle de tête : plus claire, étirée par la vitesse
                val sp = if (motion.lively) abs(v.velocity) else 0f
                val len = h * (1f + (sp * 1.6f).coerceAtMost(2.2f))
                drawRoundRect(lerp(c, Color.White, 0.35f), topLeft = Offset(fw - len, 0f), size = Size(len, h), cornerRadius = cr, alpha = 0.55f)
                drawCircle(Color.White.copy(alpha = 0.7f), h * 0.18f, Offset(fw - h * 0.55f, h * 0.36f))
            }
        },
    )
}

/** Attente sans durée connue : trois petites boules qui sautent l'une après l'autre (immobiles si le mouvement est coupé). */
@Composable
fun MochiLoader(modifier: Modifier = Modifier, color: Color = Color.Unspecified, size: Dp = 22.dp) {
    val cs = MaterialTheme.colorScheme
    val motion = LocalMotion.current
    val c = if (color == Color.Unspecified) cs.primary else color
    val t = if (motion.none) null else rememberInfiniteTransition(label = "loader").animateFloat(0f, 1f, infiniteRepeatable(tween(900, easing = LinearEasing), RepeatMode.Restart), label = "t")
    Box(
        modifier.size(width = size * 1.6f, height = size).drawBehind {
            val r = this.size.height * 0.16f
            val ph = t?.value ?: 0f
            for (i in 0..2) {
                val x = this.size.width * (0.2f + 0.3f * i)
                val local = ((ph - i * 0.14f) % 1f + 1f) % 1f
                val jump = if (local < 0.5f) sin(local * 2f * Math.PI.toFloat()) else 0f
                val squash = if (local in 0.5f..0.62f) 1f - (0.62f - local) * 2f else 1f
                val y = this.size.height * 0.68f - jump * this.size.height * 0.36f
                val rx = r * (if (jump < 0.05f && t != null) 1.18f else 1f) * (2f - squash).coerceIn(1f, 1.15f)
                val ry = r * (if (jump < 0.05f && t != null) 0.82f else 1f)
                drawOval(c.copy(alpha = 0.55f + 0.45f * jump), topLeft = Offset(x - rx, y - ry), size = Size(rx * 2, ry * 2))
            }
        },
    )
}

// ---------- bascules qui jaillissent (favori, chapitre lu) ----------

/**
 * Bouton-icône à deux états avec une réaction quand il s'allume : l'icône jaillit (gonfle puis se pose) et une couronne de petites gouttes s'envole autour,
 * avec une vibration de réussite. [description] décrit l'action (accessibilité, tests).
 */
@Composable
fun PopToggle(
    on: Boolean, iconOn: ImageVector, iconOff: ImageVector, description: String, onToggle: () -> Unit, modifier: Modifier = Modifier,
    colorOn: Color = Color.Unspecified, colorOff: Color = Color.Unspecified, size: Dp = 44.dp, enabled: Boolean = true,
) {
    val cs = MaterialTheme.colorScheme
    val motion = LocalMotion.current
    val haptics = rememberHaptics()
    val src = remember { MutableInteractionSource() }
    val fx = rememberPressFx(src)
    val burst = remember { Animatable(1f) }
    val bump = remember { Animatable(1f) }
    val scope = rememberCoroutineScope()
    val cOn = if (colorOn == Color.Unspecified) cs.secondary else colorOn
    val cOff = if (colorOff == Color.Unspecified) cs.onSurfaceVariant else colorOff
    Box(
        modifier
            .size(size)
            .pressTransform(fx, PressStyle.ICON, motion)
            .drawBehind {
                val b = burst.value
                if (b < 1f && b > 0f) {
                    val r0 = this.size.minDimension * 0.28f; val r1 = this.size.minDimension * 0.62f
                    for (k in 0 until 8) {
                        val ang = (k / 8f) * 2f * Math.PI.toFloat() + 0.3f
                        val d = r0 + (r1 - r0) * b
                        val dotR = 2.4.dp.toPx() * (1f - b * 0.7f)
                        drawCircle(if (k % 2 == 0) cOn else cs.tertiary, dotR, Offset(center.x + cos(ang) * d, center.y + sin(ang) * d), alpha = (1f - b))
                    }
                }
                val p = fx.amount.value
                if (p > 0.01f) drawCircle(Color.White.copy(alpha = 0.12f * min(1f, p)), radius = this.size.minDimension / 2f)
            }
            .combinedClickable(interactionSource = src, indication = null, enabled = enabled, role = Role.Button) {
                if (!on) {
                    haptics.confirm()
                    if (!motion.none) scope.launch { burst.snapTo(0f); burst.animateTo(1f, tween(if (motion.lively) 520 else 300)) }
                    scope.launch { bump.snapTo(if (motion.lively) 0.55f else 0.85f); bump.animateTo(1f, motion.pop()) }
                } else scope.launch { bump.snapTo(0.85f); bump.animateTo(1f, motion.release()) }
                onToggle()
            },
        contentAlignment = Alignment.Center,
    ) {
        val tint by animateColorAsState(if (on) cOn else cOff, motion.fade(160), label = "pop")
        Icon(if (on) iconOn else iconOff, description, Modifier.size(24.dp).graphicsLayer { val s = bump.value; scaleX = s; scaleY = s }, tint = if (enabled) tint else cOff.copy(alpha = 0.35f))
    }
}

// ---------- champs de saisie ----------

/**
 * Champ de saisie creusé dans la pâte : un liseré d'accent s'allume quand il a le focus. [placeholder] s'affiche tant qu'il est vide ; [leading] / [trailing] : icônes.
 */
@Composable
fun MochiField(
    value: String, onValueChange: (String) -> Unit, modifier: Modifier = Modifier, placeholder: String = "", leading: ImageVector? = null,
    trailing: (@Composable () -> Unit)? = null, singleLine: Boolean = true, imeAction: ImeAction = ImeAction.Done, onImeAction: (() -> Unit)? = null,
    pill: Boolean = true, minHeight: Dp = 50.dp,
) {
    val cs = MaterialTheme.colorScheme
    val m = LocalMatter.current
    val motion = LocalMotion.current
    val focus = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val shape: Shape = if (pill) CircleShape else Forms.field
    Row(
        modifier
            .defaultMinSize(minHeight = minHeight)
            .drawWithCache {
                val outline = shape.createOutline(size, layoutDirection, this)
                val fill = Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.22f), Color.White.copy(alpha = 0.06f)), 0f, size.height)
                val stroke = Stroke(1.dp.toPx()); val ring = Stroke(1.6.dp.toPx())
                onDrawBehind {
                    drawOutline(outline, fill)
                    drawOutline(outline, Color.White.copy(alpha = 0.14f), style = stroke)
                    val f = focus.value
                    if (f > 0.01f) drawOutline(outline, cs.primary.copy(alpha = 0.85f * f), style = ring)
                }
            }
            .padding(start = if (leading != null) 14.dp else 18.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (leading != null) { Icon(leading, null, Modifier.size(22.dp), tint = cs.onSurfaceVariant); Spacer(Modifier.width(10.dp)) }
        Box(Modifier.weight(1f).padding(vertical = 12.dp), contentAlignment = Alignment.CenterStart) {
            if (value.isEmpty()) Text(placeholder, style = MaterialTheme.typography.bodyLarge, color = cs.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            BasicTextField(
                value = value, onValueChange = onValueChange, singleLine = singleLine,
                textStyle = MaterialTheme.typography.bodyLarge.copy(color = cs.onSurface),
                cursorBrush = SolidColor(cs.primary),
                keyboardOptions = KeyboardOptions(imeAction = imeAction),
                keyboardActions = KeyboardActions(onAny = { onImeAction?.invoke() }),
                modifier = Modifier.fillMaxWidth().onFocusChanged { st -> scope.launch { focus.animateTo(if (st.isFocused) 1f else 0f, motion.fade(160)) } },
            )
        }
        if (trailing != null) trailing() else Spacer(Modifier.width(12.dp))
    }
}

// ---------- titres ----------

/** Petit titre de section : capitales espacées, couleur d'accent, avec un trait de lumière qui s'efface vers la droite. */
@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier, trailing: (@Composable RowScope.() -> Unit)? = null) {
    val cs = MaterialTheme.colorScheme
    Row(modifier.fillMaxWidth().padding(start = 4.dp, top = 14.dp, bottom = 2.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(text.uppercase(), style = MaterialTheme.typography.labelMedium.copy(letterSpacing = 1.4.sp), color = cs.primary)
        Box(
            Modifier.weight(1f).padding(start = 10.dp, end = 8.dp).height(1.dp).drawBehind {
                drawRect(Brush.horizontalGradient(listOf(cs.primary.copy(alpha = 0.35f), Color.Transparent)))
            },
        )
        if (trailing != null) trailing()
    }
}

/** Ligne de réglage touchable en entier (lien vers une autre page, action) : s'éclaire et se tasse légèrement sous le doigt. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun PressRow(onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, role: Role = Role.Button, content: @Composable RowScope.() -> Unit) {
    val motion = LocalMotion.current
    val src = remember { MutableInteractionSource() }
    val fx = rememberPressFx(src)
    Row(
        modifier
            .pressTransform(fx, PressStyle.TILE, motion)
            .drawBehind {
                val p = fx.amount.value
                if (p > 0.01f) drawRoundRect(Color.White.copy(alpha = 0.07f * min(1f, p)), topLeft = Offset(-8.dp.toPx(), -6.dp.toPx()), size = Size(size.width + 16.dp.toPx(), size.height + 12.dp.toPx()), cornerRadius = CornerRadius(14.dp.toPx()))
            }
            .combinedClickable(interactionSource = src, indication = null, enabled = enabled, role = role, onClick = onClick),
        verticalAlignment = Alignment.CenterVertically, content = content,
    )
}

/** Pastille d'état (« Terminée », « Lu », « Traduit à 60 % ») : un petit galet teinté. */
@Composable
fun StatusPill(text: String, color: Color, modifier: Modifier = Modifier) {
    Text(
        text, style = MaterialTheme.typography.labelMedium, color = color, maxLines = 1,
        modifier = modifier.drawBehind {
            drawRoundRect(color.copy(alpha = 0.15f), cornerRadius = CornerRadius(size.height / 2f))
            drawRoundRect(color.copy(alpha = 0.22f), cornerRadius = CornerRadius(size.height / 2f), style = Stroke(1.dp.toPx()))
        }.padding(horizontal = 9.dp, vertical = 2.dp),
    )
}

/** Pastille ronde d'icône (en-tête de carte de réglage, ligne de lien) : une petite pâte d'accent. */
@Composable
fun IconBlob(icon: ImageVector, modifier: Modifier = Modifier, size: Dp = 42.dp) {
    val cs = MaterialTheme.colorScheme
    val m = LocalMatter.current
    Box(modifier.size(size).accentFill(m, Squircle(size * 0.36f), top = m.selectTop, bottom = m.selectBottom, glow = false), contentAlignment = Alignment.Center) {
        Icon(icon, null, Modifier.size(size * 0.52f), tint = cs.onPrimaryContainer)
    }
}

/** Filet de séparation doux : une ligne de lumière qui s'efface vers les bords (à la place des séparateurs nets). */
@Composable
fun SoftDivider(modifier: Modifier = Modifier) {
    Box(
        modifier.fillMaxWidth().height(1.dp).drawBehind {
            drawRect(Brush.horizontalGradient(0f to Color.White.copy(alpha = 0f), 0.15f to Color.White.copy(alpha = 0.09f), 0.85f to Color.White.copy(alpha = 0.09f), 1f to Color.White.copy(alpha = 0f)))
        },
    )
}

/** Petit choix rond (liste de polices…) : un creux qui se remplit d'une goutte d'accent d'un bond. */
@Composable
fun MochiRadio(selected: Boolean, modifier: Modifier = Modifier) {
    val m = LocalMatter.current
    val motion = LocalMotion.current
    val dot = remember { Animatable(if (selected) 1f else 0f) }
    LaunchedEffect(selected) { dot.animateTo(if (selected) 1f else 0f, if (selected) motion.pop() else motion.exit()) }
    Box(
        modifier.padding(12.dp).size(22.dp).drawBehind {
            val r = size.minDimension / 2f
            drawCircle(Color.Black.copy(alpha = 0.28f), r)
            drawCircle(Color.White.copy(alpha = 0.30f), r - 0.5.dp.toPx(), style = Stroke(1.2.dp.toPx()))
            val d = dot.value
            if (d > 0.01f) {
                drawCircle(m.accentBottom, r * 0.62f * d)
                drawCircle(m.accentTop, r * 0.62f * d * 0.72f, center = Offset(center.x - r * 0.08f, center.y - r * 0.1f))
            }
        },
    )
}

/** Champ de saisie avec son intitulé au-dessus (l'intitulé reste visible pendant la saisie, l'exemple s'efface). */
@Composable
fun LabeledField(label: String, value: String, onValueChange: (String) -> Unit, modifier: Modifier = Modifier, singleLine: Boolean = true, placeholder: String = "") {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(start = 6.dp))
        MochiField(value, onValueChange, Modifier.fillMaxWidth(), placeholder = placeholder, singleLine = singleLine, pill = singleLine, minHeight = if (singleLine) 48.dp else 64.dp)
    }
}
