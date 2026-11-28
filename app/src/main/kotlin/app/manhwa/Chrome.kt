package app.manhwa

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp

class NavTab(val label: String, val icon: ImageVector, val badge: Boolean = false)

/**
 * Barre d'onglets flottante : une pastille de verre arrondie ; l'onglet choisi s'élargit en douceur (ressort) et affiche son nom sur une pastille à dégradé d'accent.
 * Petit retour haptique au changement d'onglet. Un nouvel appui sur l'onglet déjà ouvert appelle [onReselect] : l'onglet revient à sa page de base.
 * [nest] : le nid de la mascotte, posé au bout de la barre.
 */
@Composable
fun GlowNavBar(tabs: List<NavTab>, selected: Int, onReselect: (Int) -> Unit = {}, nest: (@Composable () -> Unit)? = null, onSelect: (Int) -> Unit) {
    val haptic = LocalHapticFeedback.current
    val cs = MaterialTheme.colorScheme
    val look = LocalLook.current
    val shape = RoundedCornerShape(34.dp)
    Box(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 20.dp, vertical = 10.dp)) {
        Row(
            Modifier.fillMaxWidth().shadow(16.dp, shape, clip = false, ambientColor = Color.Black, spotColor = cs.primary)
                .clip(shape)
                .background(Brush.verticalGradient(listOf(cs.surfaceVariant.copy(alpha = 0.96f), cs.surface.copy(alpha = 0.98f))))
                .border(1.dp, Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.20f), Color.White.copy(alpha = 0.05f))), shape)
                .padding(6.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            tabs.forEachIndexed { i, t ->
                val sel = i == selected
                val src = remember { MutableInteractionSource() }
                val pressed by src.collectIsPressedAsState()
                val weight by animateFloatAsState(if (sel) 1.75f else 1f, if (look.reducedMotion) spring(stiffness = 3000f) else spring(dampingRatio = 0.78f, stiffness = 380f), label = "tabWeight")
                val scale by animateFloatAsState(if (pressed) 0.93f else 1f, spring(dampingRatio = 0.55f, stiffness = 650f), label = "tabScale")
                Row(
                    Modifier.weight(weight).height(50.dp).graphicsLayer { scaleX = scale; scaleY = scale }.clip(CircleShape)
                        .background(if (sel) Brush.horizontalGradient(listOf(cs.primaryContainer, cs.secondaryContainer)) else SolidColor(Color.Transparent))
                        .clickable(interactionSource = src, indication = null) { haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove); if (!sel) onSelect(i) else onReselect(i) },
                    horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box {
                        Icon(t.icon, t.label, tint = if (sel) cs.onPrimaryContainer else cs.onSurfaceVariant, modifier = Modifier.size(24.dp))
                        // pastille : quelque chose attend (par exemple une mise à jour de l'application)
                        if (t.badge) Box(Modifier.align(Alignment.TopEnd).offset(x = 3.dp, y = (-2).dp).size(10.dp).clip(CircleShape).background(cs.tertiary).border(1.5.dp, cs.surface, CircleShape))
                    }
                    AnimatedVisibility(visible = sel, enter = fadeIn() + expandHorizontally(), exit = fadeOut() + shrinkHorizontally()) {
                        Row { Spacer(Modifier.width(8.dp)); Text(t.label, style = MaterialTheme.typography.labelLarge, color = cs.onPrimaryContainer, maxLines = 1) }
                    }
                }
            }
            // nid de la mascotte, au bout de la barre (la mascotte elle-même est dessinée au-dessus de l'application, voir MascotLayer)
            if (nest != null) Box(Modifier.width(54.dp).height(50.dp), contentAlignment = Alignment.Center) { nest() }
        }
    }
}
