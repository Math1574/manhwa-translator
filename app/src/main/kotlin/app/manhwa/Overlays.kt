@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)

package app.manhwa

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import kotlinx.coroutines.launch
import kotlin.math.min

// =====================================================================================================================================================================
// CE QUI S'OUVRE PAR-DESSUS — menus, fenêtres, bulles : chaque apparition part de son origine (le bouton qui ouvre un menu, le bas pour une bulle, le centre
// pour une fenêtre) et chaque fermeture se joue avant que l'élément disparaisse.
// =====================================================================================================================================================================

// ---------- bulles qui jaillissent ----------

/**
 * Élément qui apparaît comme une bulle : il gonfle depuis [origin] (par défaut son bas) avec un petit rebond, et la place qu'il prend s'ouvre en douceur ;
 * il se dégonfle en partant. Rien ne bouge si le mouvement est coupé.
 */
@Composable
fun PopIn(visible: Boolean, modifier: Modifier = Modifier, origin: TransformOrigin = TransformOrigin(0.5f, 1f), grow: Boolean = true, content: @Composable () -> Unit) {
    val motion = LocalMotion.current
    val enter = if (motion.none) EnterTransition.None else (scaleIn(motion.pop(), initialScale = motion.startScale(0.55f), transformOrigin = origin) + fadeIn(motion.fade(110))).let {
        if (grow) it + expandVertically(motion.glide(), expandFrom = Alignment.Bottom) else it
    }
    val exit = if (motion.none) ExitTransition.None else (scaleOut(motion.exit(), targetScale = 0.8f, transformOrigin = origin) + fadeOut(motion.exit())).let {
        if (grow) it + shrinkVertically(motion.exit(), shrinkTowards = Alignment.Bottom) else it
    }
    AnimatedVisibility(visible, modifier, enter = enter, exit = exit) { content() }
}

/** Garde la dernière valeur non nulle : un élément qui part peut encore se montrer pendant son animation de sortie. */
@Composable
fun <T : Any> rememberLast(value: T?): T? {
    val holder = remember { arrayOfNulls<Any>(1) }
    if (value != null) holder[0] = value
    @Suppress("UNCHECKED_CAST")
    return holder[0] as T?
}

// ---------- menus ----------

/** Place le menu sous son bouton (ou au-dessus s'il manque de place), aligné sur son bord droit (ou gauche), et dit d'où il doit se déplier. */
private class MenuPosition(private val density: Density, private val alignEnd: Boolean, private val onOrigin: (TransformOrigin) -> Unit) : PopupPositionProvider {
    override fun calculatePosition(anchorBounds: IntRect, windowSize: IntSize, layoutDirection: LayoutDirection, popupContentSize: IntSize): IntOffset {
        val shadowPad = with(density) { MENU_PAD.roundToPx() }
        val gap = with(density) { 4.dp.roundToPx() }
        val margin = with(density) { 8.dp.roundToPx() }
        val w = popupContentSize.width; val h = popupContentSize.height
        var x = if (alignEnd) anchorBounds.right - w + shadowPad else anchorBounds.left - shadowPad
        x = x.coerceIn(margin - shadowPad, (windowSize.width - w - margin + shadowPad).coerceAtLeast(margin - shadowPad))
        val below = anchorBounds.bottom + gap - shadowPad
        val above = anchorBounds.top - gap - h + shadowPad
        val fitsBelow = below + h - shadowPad <= windowSize.height - margin
        val y = if (fitsBelow || above < margin - shadowPad) below.coerceAtMost((windowSize.height - h).coerceAtLeast(0)) else above
        // origine du dépliement : le coin du menu le plus proche du bouton
        val ox = (((anchorBounds.left + anchorBounds.right) / 2f - x) / w.coerceAtLeast(1)).coerceIn(0f, 1f)
        onOrigin(TransformOrigin(ox, if (y == above && !fitsBelow) 1f else 0f))
        return IntOffset(x, y)
    }
}

private val MENU_PAD = 12.dp

/**
 * Menu qui se déplie depuis le bouton qui l'ouvre (il gonfle depuis le coin le plus proche, avec un léger rebond) et se replie vers lui en se fermant. Fenêtre à part,
 * qui prend le focus : un appui à côté ou « retour » le referme. Le contenu est une suite de [MochiMenuItem].
 */
@Composable
fun MochiMenu(expanded: Boolean, onDismissRequest: () -> Unit, alignEnd: Boolean = true, content: @Composable ColumnScope.() -> Unit) {
    val state = remember { MutableTransitionState(false) }
    state.targetState = expanded
    if (!state.currentState && !state.targetState) return
    val density = LocalDensity.current
    val motion = LocalMotion.current
    val m = LocalMatter.current
    var origin by remember { mutableStateOf(TransformOrigin(if (alignEnd) 1f else 0f, 0f)) }
    val provider = remember(density, alignEnd) { MenuPosition(density, alignEnd) { origin = it } }
    Popup(popupPositionProvider = provider, onDismissRequest = onDismissRequest, properties = PopupProperties(focusable = true)) {
        AnimatedVisibility(
            visibleState = state,
            enter = if (motion.none) EnterTransition.None else scaleIn(motion.pop(), initialScale = motion.startScale(0.5f), transformOrigin = origin) + fadeIn(motion.fade(100)),
            exit = if (motion.none) ExitTransition.None else scaleOut(motion.exit(), targetScale = 0.85f, transformOrigin = origin) + fadeOut(motion.exit()),
        ) {
            Box(Modifier.padding(MENU_PAD)) {
                Column(
                    Modifier.widthIn(min = 200.dp, max = 320.dp)
                        .pate(m, Squircle(20.dp), Pate.FLOATING)
                        .heightIn(max = 520.dp)
                        .verticalScroll(rememberScrollState())
                        .padding(vertical = 6.dp),
                    content = content,
                )
            }
        }
    }
}

/** Entrée de menu : s'éclaire sous le doigt ; [checked] : une coche (choix en cours) ; [leading] : icône. */
@Composable
fun MochiMenuItem(text: String, onClick: () -> Unit, enabled: Boolean = true, checked: Boolean = false, leading: ImageVector? = null, destructive: Boolean = false) {
    val cs = MaterialTheme.colorScheme
    val src = remember { MutableInteractionSource() }
    val fx = rememberPressFx(src)
    val color = when { !enabled -> cs.onSurfaceVariant.copy(alpha = 0.45f); destructive -> cs.error; checked -> cs.primary; else -> cs.onSurface }
    Row(
        Modifier.fillMaxWidth()
            .drawBehind {
                val p = fx.amount.value
                if (p > 0.01f) drawRoundRect(Color.White.copy(alpha = 0.09f * min(1f, p)), topLeft = Offset(6.dp.toPx(), 0f), size = Size(size.width - 12.dp.toPx(), size.height), cornerRadius = CornerRadius(12.dp.toPx()))
            }
            .combinedClickable(interactionSource = src, indication = null, enabled = enabled, role = Role.Button, onClick = onClick)
            .defaultMinSize(minHeight = 46.dp)
            .padding(horizontal = 18.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (leading != null) { Icon(leading, null, Modifier.size(20.dp), tint = color); Spacer(Modifier.width(12.dp)) }
        Text(text, Modifier.weight(1f, fill = false), style = MaterialTheme.typography.bodyLarge, color = color)
        if (checked) { Spacer(Modifier.width(12.dp)); Icon(Icons.Filled.Check, null, Modifier.size(18.dp).graphicsLayer { val s = 1f - 0.1f * fx.amount.value; scaleX = s; scaleY = s }, tint = cs.primary) }
    }
}

// ---------- fenêtres ----------

/** Ferme la fenêtre avec son animation, puis exécute l'action (un bouton de fenêtre l'appelle : « c.close { … } »). */
class DialogCloser internal constructor(private val run: (() -> Unit) -> Unit) {
    fun close(then: () -> Unit) = run(then)
}

/**
 * Fenêtre : un voile se pose sur l'application et une carte de pâte monte du bas en se posant (léger rebond) ; elle redescend en se fermant (appui à côté, « retour »,
 * ou un bouton qui appelle [DialogCloser.close]). [title] en tête, [content] défile si besoin, [buttons] alignés à droite.
 */
@Composable
fun MochiDialog(
    onDismissRequest: () -> Unit, title: String? = null, buttons: (@Composable RowScope.(DialogCloser) -> Unit)? = null,
    content: @Composable ColumnScope.(DialogCloser) -> Unit,
) {
    val motion = LocalMotion.current
    val m = LocalMatter.current
    val appear = remember { Animatable(0f) }
    var closing by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val closer = remember(motion) {
        DialogCloser { then ->
            if (!closing) {
                closing = true
                scope.launch { appear.animateTo(0f, motion.exit()); then() }
            }
        }
    }
    LaunchedEffect(Unit) { appear.animateTo(1f, motion.enter()) }
    Dialog(onDismissRequest = { closer.close(onDismissRequest) }, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        // le voile est dessiné ici (il suit l'animation) : celui de la fenêtre du système et son animation sont coupés
        val view = LocalView.current
        SideEffect { (view.parent as? DialogWindowProvider)?.window?.let { w -> w.setDimAmount(0f); w.setWindowAnimations(0) } }
        val scrimSrc = remember { MutableInteractionSource() }
        Box(
            Modifier.fillMaxSize()
                .drawBehind { drawRect(Color.Black.copy(alpha = 0.55f * appear.value.coerceIn(0f, 1f))) }
                .clickable(interactionSource = scrimSrc, indication = null) { closer.close(onDismissRequest) },
            contentAlignment = Alignment.Center,
        ) {
            Column(
                Modifier.systemBarsPadding().padding(horizontal = 22.dp, vertical = 28.dp)
                    .widthIn(max = 460.dp)
                    .fillMaxWidth()
                    .graphicsLayer {
                        val a = appear.value
                        alpha = a.coerceIn(0f, 1f)
                        val s = 0.9f + 0.1f * a
                        scaleX = s; scaleY = s
                        translationY = (1f - a) * 28.dp.toPx()
                        transformOrigin = TransformOrigin(0.5f, 1f)
                    }
                    .pate(m, Forms.sheet, Pate.FLOATING)
                    .pointerInput(Unit) { detectTapGestures { } }
                    .padding(start = 22.dp, end = 22.dp, top = 22.dp, bottom = if (buttons != null) 14.dp else 22.dp),
            ) {
                if (title != null) {
                    Text(title, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface)
                    Spacer(Modifier.size(10.dp))
                }
                Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) { content(closer) }
                if (buttons != null) {
                    Row(Modifier.fillMaxWidth().padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.End), verticalAlignment = Alignment.CenterVertically) { buttons(closer) }
                }
            }
        }
    }
}
