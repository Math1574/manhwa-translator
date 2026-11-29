package app.manhwa

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

class NavTab(val label: String, val icon: ImageVector, val badge: Boolean = false)

/**
 * Barre d'onglets : une pâte qui flotte au bas de l'écran, avec le nid de la mascotte à son bout. Une goutte de sélection glisse d'un onglet à l'autre (elle s'étire
 * pendant le trajet et s'aplatit un peu, puis se reforme à l'arrivée) ; l'icône de l'onglet choisi fait un petit saut. Les libellés restent toujours lisibles.
 * Un nouvel appui sur l'onglet ouvert appelle [onReselect] (retour à sa page de base). [nest] : le nid de la mascotte.
 */
@Composable
fun MochiNavBar(tabs: List<NavTab>, selected: Int, onReselect: (Int) -> Unit = {}, nest: (@Composable () -> Unit)? = null, onSelect: (Int) -> Unit) {
    val cs = MaterialTheme.colorScheme
    val m = LocalMatter.current
    val motion = LocalMotion.current
    val haptics = rememberHaptics()
    val sel = rememberSlideSelection(tabs.size, selected)
    Box(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 14.dp, vertical = 8.dp)) {
        Row(
            Modifier.fillMaxWidth().height(66.dp)
                .pate(m, Forms.bar, Pate.FLOATING)
                .slideContainer(sel)
                .slideIndicator(sel, m, pill = false, radius = 24.dp)
                .padding(5.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            tabs.forEachIndexed { i, t ->
                val isSel = i == selected
                val src = remember { MutableInteractionSource() }
                val fx = rememberPressFx(src)
                val content by animateColorAsState(if (isSel) cs.onPrimaryContainer else cs.onSurfaceVariant, motion.fade(180), label = "tab")
                // l'onglet choisi : son icône saute un peu (et s'écrase en retombant)
                val hop = remember { Animatable(0f) }
                LaunchedEffect(isSel) { if (isSel && motion.lively) { hop.snapTo(1f); hop.animateTo(0f, spring(0.32f, 420f)) } }
                Column(
                    Modifier.weight(1f).fillMaxHeight()
                        .slideItem(sel, i)
                        .pressTransform(fx, PressStyle.TILE, motion)
                        .selectable(selected = isSel, interactionSource = src, indication = null, role = Role.Tab) {
                            haptics.tick()
                            if (!isSel) onSelect(i) else onReselect(i)
                        },
                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
                ) {
                    Box {
                        Icon(
                            t.icon, null,
                            Modifier.size(24.dp).graphicsLayer {
                                val h = hop.value
                                translationY = -h.coerceAtLeast(0f) * 6.dp.toPx()
                                // en retombant (valeur négative du rebond), l'icône s'écrase sur sa base
                                val n = h.coerceAtMost(0f)
                                scaleY = 1f + 0.5f * n
                                scaleX = 1f - 0.3f * n
                                transformOrigin = TransformOrigin(0.5f, 1f)
                            },
                            tint = content,
                        )
                        // pastille : quelque chose attend (par exemple une mise à jour de l'application)
                        if (t.badge) Box(
                            Modifier.align(Alignment.TopEnd).offset(x = 4.dp, y = (-3).dp).size(10.dp).drawBehind {
                                drawCircle(cs.tertiary)
                                drawCircle(m.floatTop, style = Stroke(1.5.dp.toPx()))
                            },
                        )
                    }
                    Spacer(Modifier.height(3.dp))
                    Text(t.label, style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.5.sp), color = content, maxLines = 1)
                }
            }
            // nid de la mascotte, au bout de la barre (la mascotte elle-même est dessinée au-dessus de l'application, voir MascotLayer)
            if (nest != null) Box(Modifier.width(58.dp).fillMaxHeight(), contentAlignment = Alignment.Center) { nest() }
        }
    }
}
