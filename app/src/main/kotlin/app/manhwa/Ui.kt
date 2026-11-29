package app.manhwa

import androidx.compose.animation.core.Animatable
import kotlinx.coroutines.delay
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.platform.ViewConfiguration
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

// ---------- fond, cartes, boutons, en-têtes : le vocabulaire visuel de l'application ----------

/** Fond de l'application : dégradé « crépuscule » avec une lune diffuse en haut, ou fond uni (nuit, noir pur) selon le réglage d'apparence. */
@Composable
fun AppBackground(modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) {
    val look = LocalLook.current
    val h = look.hue
    val base = when (look.background) {
        "noir" -> Modifier.background(Color.Black)
        "nuit" -> Modifier.background(MaterialTheme.colorScheme.background)
        else -> Modifier.background(Brush.verticalGradient(listOf(Color.hsv(h, 0.78f, 0.075f), Color.hsv((h + 8f) % 360f, 0.66f, 0.18f))))
    }
    val moon = if (look.background == "crepuscule") Modifier.drawBehind {
        val c = Offset(size.width * 0.82f, size.height * 0.05f); val r = size.width * 0.95f
        drawCircle(Brush.radialGradient(listOf(Color.hsv((h + 12f) % 360f, 0.40f, 1f).copy(alpha = 0.17f), Color.Transparent), center = c, radius = r), radius = r, center = c)
    } else Modifier
    // couleur de texte et d'icônes par défaut : sans surface Material autour, elle serait noire (illisible sur ce fond sombre)
    CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onBackground) {
        Box(modifier.then(base).then(moon), content = content)
    }
}

/** En-tête d'écran : grand titre arrondi, sous-titre et mascotte (qui se laisse toucher). */
@Composable
fun ScreenHeader(title: String, subtitle: String? = null, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth().padding(top = 10.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.headlineMedium)
            if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        MascotPortrait(78.dp)
    }
}

/** Titre de section : capitales espacées dans la couleur d'accent, suivies d'un trait de lumière. */
@Composable
fun SectionLabel(text: String, modifier: Modifier = Modifier) = SectionTitle(text, modifier)

/**
 * Arrivée d'un élément de liste : il monte de quelques points en se posant (ressort), en fondu, un peu après le précédent. Une clé déjà vue n'est pas rejouée
 * quand on fait défiler la liste ; rien n'est animé quand le mouvement est sobre ou coupé.
 */
@Composable
fun Entrance(key: Any, index: Int, seen: MutableSet<Any>, content: @Composable () -> Unit) {
    val motion = LocalMotion.current
    val skip = remember { !motion.lively || key in seen || index > 7 }
    if (skip) { content(); return }
    val p = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        seen.add(key)
        delay(18L * index)
        p.animateTo(1f, motion.enter())
    }
    // chaque élément est déjà en partie visible à la première image et le décalage reste bref : la liste se pose en vague sans jamais faire attendre
    Box(Modifier.graphicsLayer {
        val a = p.value
        alpha = (0.4f + 0.6f * a).coerceIn(0f, 1f)
        translationY = (1f - a) * 14.dp.toPx()
        val s = 0.98f + 0.02f * a
        scaleX = s; scaleY = s
    }) { content() }
}

/** Délai ajouté à la durée d'appui long du système (celle d'avant) pour ouvrir les réglages rapides depuis la mascotte ou l'interrupteur Original | Traduit du plein écran : 0,3 s de plus, pour ne pas les ouvrir sans le vouloir sans casser le rythme. */
const val PANEL_LONG_PRESS_EXTRA_MS = 300L

/** Les appuis longs du contenu attendent [extraMs] millisecondes de plus que la durée du système, qui reste la base (le reste de la configuration des gestes est inchangé). */
@Composable
fun WithLongPress(extraMs: Long, content: @Composable () -> Unit) {
    val base = LocalViewConfiguration.current
    val config = remember(base, extraMs) {
        object : ViewConfiguration by base {
            override val longPressTimeoutMillis: Long get() = base.longPressTimeoutMillis + extraMs
        }
    }
    CompositionLocalProvider(LocalViewConfiguration provides config, content = content)
}
