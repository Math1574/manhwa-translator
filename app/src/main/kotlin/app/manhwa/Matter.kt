package app.manhwa

import android.graphics.RadialGradient
import android.os.Build
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import kotlin.math.max
import kotlin.math.min

// =====================================================================================================================================================================
// MATIÈRE — le langage visuel et tactile de l'application, tiré de la mascotte : une pâte de riz douce (mochi) posée dans un crépuscule violet.
//
//  • Forme : des coins « continus » (superellipse), la même courbe que le corps de la mascotte, au lieu des arcs de cercle des interfaces habituelles.
//  • Surfaces : une pâte un peu translucide, éclairée d'en haut (reflet), plus sombre en bas (volume), cernée d'un liseré de lumière ; les éléments qui flottent
//    (barre d'onglets, panneaux, menus) portent en plus une ombre douce teintée.
//  • Toucher : ce qu'on presse s'écrase comme une pâte (plus ou moins selon son importance), les cartes penchent sous le doigt et prennent un reflet là où on appuie ;
//    au relâchement, un ressort peu amorti rend la forme avec un petit rebond de gelée.
//  • Mouvement : des ressorts nommés par usage (pression, retour, sélection, arrivée, panneau, remplissage), réglés une fois ici. Trois niveaux : vivant, sobre
//    (sans rebond, sans déformation ni inclinaison, plus court), aucun (tout est immédiat). Le réglage « Supprimer les animations » d'Android coupe aussi tout.
//  • Coût : tout ce qui bouge passe par la couche graphique ou le dessin (ni recomposition ni nouvelle mise en page à chaque image), sans allocation par image ;
//    rien ne s'anime en continu : seulement en réponse à un geste ou à un changement d'état.
// =====================================================================================================================================================================

// ---------- forme : rectangle à coins continus ----------

/**
 * Trace un rectangle à coins continus (superellipse approchée) : chaque coin commence plus loin sur le bord qu'un arc de cercle ([smoothing] en fraction du rayon)
 * et se resserre vers la pointe, comme le corps de la mascotte. Une cubique par coin ; le chemin est réutilisé (aucune allocation).
 */
fun squirclePath(path: Path, x: Float, y: Float, w: Float, h: Float, radius: Float, smoothing: Float = 0.6f) {
    path.rewind()
    if (w <= 0f || h <= 0f) return
    val r = min(radius, min(w, h) / 2f)
    val p = min(r * (1f + smoothing), min(w, h) / 2f)
    // milieu de la courbe à 0,27 r de la pointe (0,293 r pour un arc de cercle) : un coin plus franc au milieu, plus doux à ses deux départs
    val a = ((4f * p - 8f * 0.27f * r) / 3f).coerceIn(0f, p)
    val x1 = x + w; val y1 = y + h
    path.moveTo(x + p, y)
    path.lineTo(x1 - p, y)
    path.cubicTo(x1 - p + a, y, x1, y + p - a, x1, y + p)
    path.lineTo(x1, y1 - p)
    path.cubicTo(x1, y1 - p + a, x1 - p + a, y1, x1 - p, y1)
    path.lineTo(x + p, y1)
    path.cubicTo(x + p - a, y1, x, y1 - p + a, x, y1 - p)
    path.lineTo(x, y + p)
    path.cubicTo(x, y + p - a, x + p - a, y, x + p, y)
    path.close()
}

/** Forme à coins continus de rayon [radius] : celle des cartes, panneaux, tuiles et couvertures. */
@Immutable
class Squircle(val radius: Dp, val smoothing: Float = 0.6f) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val path = Path()
        squirclePath(path, 0f, 0f, size.width, size.height, with(density) { radius.toPx() }, smoothing)
        return Outline.Generic(path)
    }
    override fun equals(other: Any?) = other is Squircle && other.radius == radius && other.smoothing == smoothing
    override fun hashCode() = radius.hashCode() * 31 + smoothing.hashCode()
}

/**
 * Les formes de l'application, de la plus petite à la plus grande. Les coins continus servent à DESSINER les surfaces (remplissage, liseré, ombre) ; on ne s'en
 * sert jamais pour DÉCOUPER un contenu : un découpage selon un chemin quelconque oblige le moteur de dessin à calculer un masque (sur le processeur, puis envoyé
 * à la carte graphique) à chaque image où la forme bouge ou change d'échelle. Ce qui doit être découpé (une illustration) prend un rectangle arrondi, que la carte
 * graphique découpe directement : c'est le cas des couvertures.
 */
object Forms {
    val chip = Squircle(12.dp)
    val tile = Squircle(16.dp)
    val field = Squircle(18.dp)
    val card = Squircle(24.dp)
    val hero = Squircle(30.dp)
    val sheet = Squircle(30.dp)
    val bar = Squircle(30.dp)
    /** Couverture d'œuvre : une image découpée, donc un rectangle arrondi (découpage direct, voir plus haut). */
    val cover: Shape = RoundedCornerShape(13.dp)
}

// ---------- mouvement ----------

enum class MotionLevel { LIVELY, CALM, NONE }

/** Ressorts et durées par usage. Lus une fois par composant (rien n'est créé à chaque image). */
@Immutable
class Motion(val level: MotionLevel) {
    val lively get() = level == MotionLevel.LIVELY
    val none get() = level == MotionLevel.NONE
    /** L'élément s'enfonce sous le doigt : vite, sans rebond. */
    fun <T> press(): FiniteAnimationSpec<T> = when (level) { MotionLevel.LIVELY -> spring(0.9f, 1700f); MotionLevel.CALM -> spring(1f, 2600f); MotionLevel.NONE -> snap() }
    /** Il reprend sa forme : ressort peu amorti (un petit rebond de gelée) quand le mouvement est vivant. */
    fun <T> release(): FiniteAnimationSpec<T> = when (level) { MotionLevel.LIVELY -> spring(0.38f, 520f); MotionLevel.CALM -> spring(1f, 1400f); MotionLevel.NONE -> snap() }
    /** Un indicateur de sélection qui glisse d'un choix à l'autre (le bord qui mène et celui qui suit : voir [selectLead] / [selectTrail]). */
    fun <T> select(): FiniteAnimationSpec<T> = when (level) { MotionLevel.LIVELY -> spring(0.74f, 480f); MotionLevel.CALM -> spring(1f, 1000f); MotionLevel.NONE -> snap() }
    fun <T> selectLead(): FiniteAnimationSpec<T> = when (level) { MotionLevel.LIVELY -> spring(0.78f, 820f); MotionLevel.CALM -> spring(1f, 1000f); MotionLevel.NONE -> snap() }
    fun <T> selectTrail(): FiniteAnimationSpec<T> = when (level) { MotionLevel.LIVELY -> spring(0.70f, 300f); MotionLevel.CALM -> spring(1f, 1000f); MotionLevel.NONE -> snap() }
    /** Arrivée d'un écran, d'une carte, d'un panneau. */
    fun <T> enter(): FiniteAnimationSpec<T> = when (level) { MotionLevel.LIVELY -> spring(0.84f, 380f); MotionLevel.CALM -> tween(170); MotionLevel.NONE -> snap() }
    /** Départ : bref, il ne fait pas attendre. */
    fun <T> exit(): FiniteAnimationSpec<T> = when (level) { MotionLevel.LIVELY -> tween(150, easing = FastOutLinearInEasing); MotionLevel.CALM -> tween(110); MotionLevel.NONE -> snap() }
    /** Petite chose qui jaillit (pastille, cœur, coche, bulle de proposition). */
    fun <T> pop(): FiniteAnimationSpec<T> = when (level) { MotionLevel.LIVELY -> spring(0.45f, 650f); MotionLevel.CALM -> spring(1f, 1200f); MotionLevel.NONE -> snap() }
    /** Panneau, feuille, barre qui coulisse (ne dépasse jamais : une barre qui redimensionne la page ne doit pas osciller). */
    fun <T> sheet(): FiniteAnimationSpec<T> = when (level) { MotionLevel.LIVELY -> spring(0.86f, 420f); MotionLevel.CALM -> spring(1f, 900f); MotionLevel.NONE -> snap() }
    fun <T> glide(): FiniteAnimationSpec<T> = when (level) { MotionLevel.LIVELY -> spring(1f, 520f); MotionLevel.CALM -> spring(1f, 1100f); MotionLevel.NONE -> snap() }
    /** Une jauge qui se remplit comme un liquide épais : lente, avec un léger dépassement. */
    fun <T> fill(): FiniteAnimationSpec<T> = when (level) { MotionLevel.LIVELY -> spring(0.62f, 90f); MotionLevel.CALM -> tween(260); MotionLevel.NONE -> snap() }
    fun <T> fade(ms: Int = 180): FiniteAnimationSpec<T> = when (level) { MotionLevel.LIVELY -> tween(ms); MotionLevel.CALM -> tween(ms * 2 / 3); MotionLevel.NONE -> snap() }
    /** Échelle de départ d'une arrivée (1 : sans effet d'échelle). */
    fun startScale(lively: Float): Float = when (level) { MotionLevel.LIVELY -> lively; MotionLevel.CALM -> 1f - (1f - lively) * 0.3f; MotionLevel.NONE -> 1f }
}

val LocalMotion = staticCompositionLocalOf { Motion(MotionLevel.LIVELY) }

fun motionOf(id: String) = when (id) { "sobre" -> Motion(MotionLevel.CALM); "aucun" -> Motion(MotionLevel.NONE); else -> Motion(MotionLevel.LIVELY) }

// ---------- retours haptiques ----------

/** Vibrations brèves et rares, toujours liées à un changement qui compte (sélection, bascule, palier, action réussie). Respectent le réglage du système. */
class Haptics(private val view: View) {
    private fun play(c: Int) { view.performHapticFeedback(c) }
    /** Un choix change (onglet, segment, pastille). */
    fun tick() = play(HapticFeedbackConstants.CLOCK_TICK)
    /** Un palier franchi par un curseur. */
    fun step() = play(if (Build.VERSION.SDK_INT >= 34) HapticFeedbackConstants.SEGMENT_FREQUENT_TICK else HapticFeedbackConstants.CLOCK_TICK)
    /** Un interrupteur bascule. */
    fun toggle(on: Boolean) = play(if (Build.VERSION.SDK_INT >= 34) (if (on) HapticFeedbackConstants.TOGGLE_ON else HapticFeedbackConstants.TOGGLE_OFF) else HapticFeedbackConstants.CLOCK_TICK)
    /** Une action réussie (favori, chapitre lu, enregistrement). */
    fun confirm() = play(if (Build.VERSION.SDK_INT >= 30) HapticFeedbackConstants.CONFIRM else HapticFeedbackConstants.VIRTUAL_KEY)
    /** Un geste franchit son seuil (panneau qu'on tire assez loin pour qu'il se ferme). */
    fun threshold() = play(if (Build.VERSION.SDK_INT >= 34) HapticFeedbackConstants.GESTURE_THRESHOLD_ACTIVATE else HapticFeedbackConstants.CLOCK_TICK)
    fun long() = play(HapticFeedbackConstants.LONG_PRESS)
}

@Composable
fun rememberHaptics(): Haptics {
    val v = LocalView.current
    return remember(v) { Haptics(v) }
}

// ---------- couleurs de la matière ----------

/** Couleurs de la pâte, dérivées de la teinte d'accent et du fond choisi. */
@Immutable
class Matter(
    val hue: Float,
    /** Cartes, groupes de réglages. */
    val pate: Color,
    /** Barre d'onglets, panneaux, menus, fenêtres : plus claire en haut, opaque. */
    val floatTop: Color, val floatBottom: Color,
    /** Reflet du haut et ombre interne du bas. */
    val sheen: Color, val shade: Color,
    /** Liseré : lumineux en haut, presque éteint en bas. */
    val rimTop: Color, val rimBottom: Color,
    /** Creux (piste d'un interrupteur ou d'un curseur, champ de saisie). */
    val wellTop: Color, val wellBottom: Color,
    /** Couleur des ombres teintées. */
    val glow: Color,
    /** Remplissage d'accent (bouton principal, piste allumée) : haut et bas. */
    val accentTop: Color, val accentBottom: Color,
    /** Remplissage de sélection (onglet, pastille choisie). */
    val selectTop: Color, val selectBottom: Color,
    /** Le blanc doux des boutons ronds (« mochi »), et son ombre propre. */
    val knob: Color, val knobShade: Color,
    val noir: Boolean,
)

fun matterFor(hue: Float, background: String, primary: Color, container: Color): Matter {
    val noir = background == "noir"
    val nuit = background == "nuit"
    return Matter(
        hue = hue,
        pate = when { noir -> Color.hsv(hue, 0.30f, 0.105f); nuit -> Color.hsv(hue, 0.48f, 0.175f, 0.94f); else -> Color.hsv(hue, 0.50f, 0.205f, 0.86f) },
        // opaque : un menu ou une fenêtre posés sur une liste ne doivent laisser transparaître aucun texte (même 3 % se lisent en fantôme sur un fond sombre)
        floatTop = if (noir) Color.hsv(hue, 0.30f, 0.16f) else Color.hsv(hue, 0.40f, 0.27f),
        floatBottom = if (noir) Color.hsv(hue, 0.30f, 0.085f) else Color.hsv(hue, 0.48f, 0.165f),
        sheen = Color.White.copy(alpha = if (noir) 0.06f else 0.085f),
        shade = Color.Black.copy(alpha = 0.17f),
        rimTop = Color.White.copy(alpha = if (noir) 0.16f else 0.20f),
        rimBottom = Color.White.copy(alpha = 0.03f),
        wellTop = Color.Black.copy(alpha = 0.32f),
        wellBottom = Color.White.copy(alpha = 0.075f),
        glow = Color.hsv(hue, 0.80f, 0.62f),
        accentTop = lerp(primary, Color.White, 0.22f),
        accentBottom = lerp(primary, Color.Black, 0.10f),
        selectTop = lerp(container, Color.White, 0.13f),
        selectBottom = container,
        knob = Color(0xFFFFFBF7),
        knobShade = Color.hsv(hue, 0.22f, 0.80f),
        noir = noir,
    )
}

val LocalMatter = staticCompositionLocalOf { matterFor(262f, "crepuscule", Color(0xFFB69CFF), Color(0xFF4A2CA6)) }

// ---------- surfaces ----------

enum class Pate {
    /** Panneau posé (groupe de réglages, encart) : pâte, reflet, liseré, sans ombre. */
    FLAT,
    /** Carte qu'on touche : comme FLAT, avec une ombre douce. */
    RAISED,
    /** Ce qui flotte au-dessus du reste (barre d'onglets, panneau, menu, fenêtre) : plus clair, opaque, ombre teintée. */
    FLOATING,
}

/**
 * Ombre douce dessinée (et non calculée par le système) : quelques couches de la forme, élargies et décalées vers le bas, de plus en plus transparentes. Elle est
 * enregistrée une fois avec le dessin : faire défiler une liste de cartes ne la recalcule pas (les ombres du système, elles, se recalculent à chaque image
 * pour chaque carte qui bouge). Pour ce qui défile ; ce qui flotte garde l'ombre du système.
 */
fun Modifier.softShadow(shape: Shape, color: Color = Color.Black, alpha: Float = 0.30f, spread: Dp = 7.dp, offsetY: Dp = 4.dp, layers: Int = 4): Modifier = this.drawWithCache {
    val sp = spread.toPx(); val oy = offsetY.toPx()
    val outlines = Array(layers) { i ->
        val g = sp * (i + 1) / layers
        val path = Path()
        // même rayon que la forme, élargi de g : une forme à coins continus garde son allure
        val o = shape.createOutline(Size(size.width + 2 * g, size.height + 2 * g), layoutDirection, this)
        when (o) {
            is Outline.Generic -> path.addPath(o.path)
            is Outline.Rounded -> path.addRoundRect(o.roundRect)
            is Outline.Rectangle -> path.addRect(o.rect)
        }
        path.translate(Offset(-g, -g + oy))
        path
    }
    onDrawBehind {
        for (i in layers - 1 downTo 0) drawPath(outlines[i], color, alpha = alpha * (layers - i) / (layers * 2.2f))
    }
}

/**
 * Dessine la pâte sous le contenu, dans la forme [shape] : remplissage, teinte facultative ([tint], une lueur venue du coin haut gauche, par exemple la couleur d'une
 * œuvre), reflet et ombre interne, liseré. Tout est préparé une fois par taille (dessin mis en cache). Une carte (RAISED) porte une ombre douce dessinée ; ce qui
 * flotte (FLOATING) porte l'ombre teintée du système.
 */
fun Modifier.pate(matter: Matter, shape: Shape, level: Pate = Pate.FLAT, tint: Color = Color.Unspecified, rim: Boolean = true, shadow: Boolean = true): Modifier {
    val base = when (level) {
        Pate.FLAT -> this
        Pate.RAISED -> if (shadow) this.pateShadow(matter, shape) else this
        Pate.FLOATING -> this.shadow(18.dp, shape, clip = false, ambientColor = Color.Black.copy(alpha = 0.55f), spotColor = matter.glow.copy(alpha = 0.55f))
    }
    return base.drawWithCache {
        val outline = shape.createOutline(size, layoutDirection, this)
        val fill: Brush = if (level == Pate.FLOATING) Brush.verticalGradient(listOf(matter.floatTop, matter.floatBottom), 0f, size.height)
        else Brush.verticalGradient(listOf(matter.pate, matter.pate), 0f, size.height)
        val glowBrush = if (tint != Color.Unspecified) Brush.radialGradient(
            listOf(tint.copy(alpha = 0.34f), tint.copy(alpha = 0f)), center = Offset(size.width * 0.12f, size.height * 0.08f), radius = max(size.width, size.height) * 0.95f,
        ) else null
        val light = Brush.verticalGradient(0f to matter.sheen, 0.45f to Color.Transparent, 0.62f to Color.Transparent, 1f to matter.shade, startY = 0f, endY = size.height)
        val rimBrush = Brush.verticalGradient(0f to matter.rimTop, 0.45f to matter.rimBottom.copy(alpha = matter.rimBottom.alpha * 1.6f), 1f to matter.rimBottom, startY = 0f, endY = size.height)
        val stroke = Stroke(1.dp.toPx())
        onDrawBehind {
            drawOutline(outline, fill)
            if (glowBrush != null) drawOutline(outline, glowBrush)
            drawOutline(outline, light)
            if (rim) drawOutline(outline, rimBrush, style = stroke)
        }
    }
}

/** L'ombre douce d'une carte (RAISED), seule : posée sous une carte qui penche, elle reste sur la table pendant que la carte s'enfonce. */
fun Modifier.pateShadow(matter: Matter, shape: Shape): Modifier = if (matter.noir) this else this.softShadow(shape, alpha = 0.34f)

/** Remplissage d'accent : couleur d'accent éclairée d'en haut, liseré de lumière (bouton principal, piste allumée). */
fun Modifier.accentFill(matter: Matter, shape: Shape, top: Color = matter.accentTop, bottom: Color = matter.accentBottom, glow: Boolean = true): Modifier {
    val base = if (glow) this.shadow(8.dp, shape, clip = false, ambientColor = Color.Black.copy(alpha = 0.35f), spotColor = matter.glow.copy(alpha = 0.75f)) else this
    return base.drawWithCache {
        val outline = shape.createOutline(size, layoutDirection, this)
        val fill = Brush.verticalGradient(0f to top, 0.55f to lerp(top, bottom, 0.6f), 1f to bottom, startY = 0f, endY = size.height)
        val rimBrush = Brush.verticalGradient(0f to Color.White.copy(alpha = 0.55f), 0.6f to Color.White.copy(alpha = 0f), startY = 0f, endY = size.height)
        val stroke = Stroke(1.dp.toPx())
        onDrawBehind {
            drawOutline(outline, fill)
            drawOutline(outline, rimBrush, style = stroke)
        }
    }
}

/** Un creux dans la pâte (piste, champ) : plus sombre en haut, un peu de lumière en bas. */
fun Modifier.well(matter: Matter, shape: Shape, rim: Color = Color.White.copy(alpha = 0.10f)): Modifier = this.drawWithCache {
    val outline = shape.createOutline(size, layoutDirection, this)
    val fill = Brush.verticalGradient(listOf(matter.wellTop, matter.wellBottom), 0f, size.height)
    val stroke = Stroke(1.dp.toPx())
    onDrawBehind {
        drawOutline(outline, fill)
        drawOutline(outline, rim, style = stroke)
    }
}

// ---------- pression : la pâte qui s'écrase ----------

/** Comment un élément réagit sous le doigt, selon son importance et sa taille. */
enum class PressStyle {
    /** Bouton : s'écrase vers le bas (posé sur la table) et s'élargit un peu, comme une boule de riz. */
    SQUASH,
    /** Tuile, pastille : se tasse sur place. */
    TILE,
    /** Bouton-icône : se tasse franchement (petit, il faut voir qu'il a été touché). */
    ICON,
    /** Carte : se creuse un peu et penche sous le doigt (et le suit tant qu'il reste posé). */
    CARD,
    /** Couverture d'œuvre : penche davantage (un objet qu'on tient). */
    COVER,
    /** Ligne de liste : s'éclaire seulement (rien ne bouge). */
    ROW,
}

/** État de la pression d'un élément : enfoncement (0 relâché, 1 enfoncé ; négatif pendant le rebond) et position du doigt (px, dans l'élément). */
@Stable
class PressFx {
    val amount = Animatable(0f)
    var x by mutableFloatStateOf(Float.NaN)
    var y by mutableFloatStateOf(Float.NaN)
}

/** Suit [source] (appuis du clickable de l'élément) et anime l'enfoncement : un appui très bref est tout de même marqué, puis la pâte revient avec un rebond. */
@Composable
fun rememberPressFx(source: InteractionSource): PressFx {
    val fx = remember { PressFx() }
    val motion = LocalMotion.current
    LaunchedEffect(source, motion) {
        source.interactions.collect { i ->
            when (i) {
                is PressInteraction.Press -> {
                    fx.x = i.pressPosition.x; fx.y = i.pressPosition.y
                    launch { fx.amount.animateTo(1f, motion.press()) }
                }
                is PressInteraction.Release, is PressInteraction.Cancel -> launch {
                    // appui bref (relâché avant d'être enfoncé) : on le marque quand même, sinon il ne se verrait pas
                    if (i is PressInteraction.Release && fx.amount.value < 0.6f && !motion.none) fx.amount.animateTo(0.85f, spring(1f, 3800f))
                    fx.amount.animateTo(0f, motion.release())
                }
            }
        }
    }
    return fx
}

/** Le doigt reste posé et glisse : la carte suit (inclinaison et reflet), sans rien intercepter. */
fun Modifier.followFinger(fx: PressFx): Modifier = this.pointerInput(fx) {
    awaitPointerEventScope {
        while (true) {
            val e = awaitPointerEvent(PointerEventPass.Initial)
            val ch = e.changes.firstOrNull() ?: continue
            if (ch.pressed) { fx.x = ch.position.x; fx.y = ch.position.y }
        }
    }
}

/**
 * Applique l'enfoncement par la couche graphique (aucune recomposition, aucune mise en page).
 *
 * Inclinaison (cartes, couvertures) : une rotation en perspective empêche la carte graphique de dessiner directement les formes à coins continus ; elle les
 * ferait calculer sur le processeur à chaque image tant que la carte penche. Pendant l'appui seulement, l'élément est donc dessiné à plat dans une image à part
 * (une fois), puis c'est cette image qui penche. [ownLayer] : false si l'élément porte lui-même une ombre qui déborde de ses bords (elle serait coupée) ;
 * les ombres des cartes sont posées en dehors de la partie qui penche (voir MochiCard).
 */
fun Modifier.pressTransform(fx: PressFx, style: PressStyle, motion: Motion, ownLayer: Boolean = true): Modifier = this.graphicsLayer {
    val a = fx.amount.value
    if (motion.none) { alpha = if (a > 0.5f) 0.8f else 1f; return@graphicsLayer }
    compositingStrategy = CompositingStrategy.Auto
    if (a == 0f) return@graphicsLayer
    val calm = !motion.lively
    when (style) {
        PressStyle.SQUASH -> {
            if (calm) { scaleX = 1f - 0.03f * a; scaleY = scaleX } else {
                scaleX = 1f + 0.035f * a; scaleY = 1f - 0.075f * a
                transformOrigin = TransformOrigin(0.5f, 0.95f)
            }
        }
        PressStyle.TILE -> { scaleX = 1f - (if (calm) 0.03f else 0.045f) * a; scaleY = 1f - (if (calm) 0.03f else 0.075f) * a }
        PressStyle.ICON -> { val s = 1f - (if (calm) 0.08f else 0.16f) * a; scaleX = s; scaleY = s }
        PressStyle.CARD, PressStyle.COVER -> {
            val k = if (style == PressStyle.COVER) 0.035f else 0.018f
            scaleX = 1f - k * a; scaleY = 1f - k * a
            if (!calm && !fx.x.isNaN() && size.width > 0f && size.height > 0f) {
                val tx = ((fx.x / size.width) * 2f - 1f).coerceIn(-1f, 1f)
                val ty = ((fx.y / size.height) * 2f - 1f).coerceIn(-1f, 1f)
                val deg = if (style == PressStyle.COVER) 8f else 3.2f
                // le côté pressé s'enfonce : l'élément penche vers le doigt
                rotationY = deg * a * tx
                rotationX = -deg * a * ty
                cameraDistance = 14f * density
                if (ownLayer) compositingStrategy = CompositingStrategy.Offscreen
            }
        }
        PressStyle.ROW -> {}
    }
}

/**
 * Reflet du doigt : une tache de lumière douce là où l'on appuie (cartes, couvertures, lignes), qui suit le doigt, contenue dans la forme [shape]. Dessinée par-dessus
 * le contenu : c'est la forme elle-même qui est remplie d'un dégradé rond centré sous le doigt (aucun découpage, donc aucun masque à calculer) ; le dégradé est
 * préparé une fois et seulement déplacé. [strength] : opacité au plus fort.
 */
fun Modifier.pressLight(fx: PressFx, shape: Shape, strength: Float = 0.12f): Modifier = this.drawWithCache {
    val r = max(size.width, size.height) * 0.75f
    val shader = RadialGradient(0f, 0f, r.coerceAtLeast(1f), intArrayOf(0xFFFFFFFF.toInt(), 0x00FFFFFF), null, android.graphics.Shader.TileMode.CLAMP)
    val brush = ShaderBrush(shader)
    val at = android.graphics.Matrix()
    val outline = shape.createOutline(size, layoutDirection, this)
    onDrawWithContent {
        drawContent()
        val a = fx.amount.value
        if (a > 0.01f) {
            val px = if (fx.x.isNaN()) size.width / 2f else fx.x
            val py = if (fx.y.isNaN()) size.height / 2f else fx.y
            at.setTranslate(px, py); shader.setLocalMatrix(at)
            drawOutline(outline, brush, alpha = strength * min(1f, a))
        }
    }
}

// ---------- mesure de la réactivité (tests) ----------

/**
 * Temps entre l'appui qui ouvre un écran et le premier dessin de cet écran (relevé par les tests de bout en bout, dans l'état de l'application). Une simple heure
 * notée à l'appui et lue au dessin : rien d'autre n'est fait, rien n'est alloué.
 */
object UiProbe {
    const val LIBRARY = 1
    const val SERIES = 2
    @Volatile private var tapNs = 0L
    @Volatile private var pending = 0
    @Volatile var libraryMs = -1L; private set
    @Volatile var seriesMs = -1L; private set
    fun tap(what: Int) { tapNs = System.nanoTime(); pending = what }
    fun drawn(what: Int) {
        if (pending != what) return
        pending = 0
        val ms = (System.nanoTime() - tapNs) / 1_000_000L
        if (what == LIBRARY) libraryMs = ms else seriesMs = ms
    }
}

/** Note le premier dessin de l'écran [what] après l'appui qui l'a ouvert (voir [UiProbe]). */
fun Modifier.probeDrawn(what: Int): Modifier = this.drawWithContent { drawContent(); UiProbe.drawn(what) }
