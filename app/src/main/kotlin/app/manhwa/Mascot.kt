package app.manhwa

import android.os.SystemClock
import android.view.HapticFeedbackConstants
import android.view.WindowManager
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/*
 * La mascotte de Manhwa Translator : une « pelote », petite boule de duvet ronde et moelleuse, dessinée en vecteurs (aucune image) pour que tout son corps se déforme :
 * contour festonné en touffes sur deux couches de duvet, ventre plus clair, joues, grands yeux brillants ; selon la variante choisie dans les réglages, deux pousses de
 * feuille, des oreilles de chat, des aigrettes de hibou, des cornes et une queue de petit dragon, ou un dos de nuage. Sa couleur suit la teinte d'accent.
 *
 * Elle lit pour vous : lunettes sur les yeux quand la page est traduite, sur le front quand la traduction est activée mais que la page ne l'est pas, pas de lunettes pour
 * l'original. Pendant le travail, ses yeux suivent des lignes et son ventre se remplit de lumière avec l'avancement ; à la fin du premier passage d'une page, un petit saut
 * et un reflet sur les verres. On peut l'attraper, la tirer, la lancer : elle rebondit sur les bords en s'écrasant, ralentit, puis revient se poser dans son nid de la barre
 * d'onglets avec une légère oscillation. Pendant la lecture (barre rangée), elle flotte à sa place, plus petite et presque immobile ; sans rien faire, elle s'endort.
 */

/** Variantes de la pelote (identifiants des réglages : « feuille », « chat », « hibou », « dragon », « nuage »). */
enum class MascotKind {
    FEUILLE, CHAT, HIBOU, DRAGON, NUAGE;

    companion object {
        fun of(id: String?): MascotKind = when (id) { "chat" -> CHAT; "hibou" -> HIBOU; "dragon" -> DRAGON; "nuage" -> NUAGE; else -> FEUILLE }
    }
}

/** Couleurs d'une pelote, tirées de la teinte d'accent (la pelote change de couleur avec le thème). */
class MascotPalette(
    val light: Color, val base: Color, val deep: Color, val belly: Color, val tuft: Color, val tip: Color, val eye: Color, val cheek: Color,
)

private fun hsv(h: Float, s: Float, v: Float, a: Float = 1f): Color =
    Color.hsv(((h % 360f) + 360f) % 360f, s.coerceIn(0f, 1f), v.coerceIn(0f, 1f), a.coerceIn(0f, 1f))

fun mascotPalette(kind: MascotKind, hue: Float): MascotPalette = when (kind) {
    MascotKind.FEUILLE -> MascotPalette(hsv(hue + 8, .16f, 1f), hsv(hue, .40f, .93f), hsv(hue + 14, .62f, .60f), hsv(hue - 8, .08f, 1f), hsv(152f, .42f, .80f), hsv(140f, .25f, 1f), hsv(hue + 18, .70f, .17f), hsv(332f, .42f, 1f))
    MascotKind.CHAT -> MascotPalette(hsv(hue - 10, .12f, .98f), hsv(hue - 12, .26f, .80f), hsv(hue - 8, .45f, .48f), hsv(hue - 10, .06f, 1f), hsv(hue - 12, .30f, .74f), hsv(335f, .35f, 1f), hsv(hue + 10, .70f, .15f), hsv(335f, .40f, 1f))
    MascotKind.HIBOU -> MascotPalette(hsv(hue - 22, .20f, 1f), hsv(hue - 26, .46f, .82f), hsv(hue - 20, .66f, .50f), hsv(hue - 30, .10f, 1f), hsv(hue - 24, .55f, .62f), hsv(hue - 30, .25f, .95f), hsv(hue - 10, .70f, .15f), hsv(320f, .35f, 1f))
    MascotKind.DRAGON -> MascotPalette(hsv(hue + 30, .18f, 1f), hsv(hue + 28, .42f, .90f), hsv(hue + 36, .64f, .58f), hsv(hue + 20, .12f, 1f), hsv(hue + 15, .14f, 1f), hsv(45f, .30f, 1f), hsv(hue + 30, .70f, .16f), hsv(340f, .45f, 1f))
    MascotKind.NUAGE -> MascotPalette(hsv(hue, .03f, 1f), hsv(hue, .14f, .99f), hsv(hue + 6, .38f, .80f), hsv(hue, .02f, 1f), hsv(hue, .10f, 1f), hsv(hue, .05f, 1f), hsv(hue + 15, .62f, .22f), hsv(335f, .38f, 1f))
}

/** Expressions du visage. */
enum class MascotMood { NEUTRAL, HAPPY, SQUINT, WIDE, DIZZY, SLEEP, FOCUS }

/** Pose d'une image : tout ce qui varie d'une image à l'autre (rien n'est alloué pendant l'animation). */
class MascotPose {
    /** Horloge des petits mouvements (vagues du ventre, spirales, « z ») : arrêtée quand la pelote se fait discrète. */
    var t = 0f
    var breath = 0f
    var stretch = 0f; var stretchAngle = 0f
    var jelly = 0f; var jellyAngle = 90f
    /** Balancement des touffes (degrés, inertie) et affaissement (degrés, vers l'extérieur : sommeil, lecture). */
    var swing = 0f; var droop = 0f
    var lookX = 0f; var lookY = 0f
    var blink = 0f
    var mood = MascotMood.NEUTRAL
    var mouth = 0f
    var glasses = 0f; var glassesAlpha = 0f; var glint = -1f
    var belly = 0f; var bellyAlpha = 0f
    var fur = 0f
    var lift = 0f
    var scale = 1f
    /** Opacité des « z » du sommeil (cachés pendant la lecture). */
    var zs = 0f

    /** Empreinte de la pose (et de la position) : une image identique à la précédente n'est pas redessinée. */
    fun signature(x: Float, y: Float): Long {
        var h = 1125899906842597L
        h = h * 31 + q(x, 4f); h = h * 31 + q(y, 4f)
        h = h * 31 + q(breath); h = h * 31 + q(stretch); h = h * 31 + q(stretchAngle, 4f); h = h * 31 + q(jelly); h = h * 31 + q(jellyAngle, 4f)
        h = h * 31 + q(swing, 16f); h = h * 31 + q(droop, 16f); h = h * 31 + q(lookX); h = h * 31 + q(lookY); h = h * 31 + q(blink)
        h = h * 31 + mood.ordinal; h = h * 31 + q(mouth); h = h * 31 + q(glasses); h = h * 31 + q(glassesAlpha); h = h * 31 + q(glint)
        h = h * 31 + q(belly); h = h * 31 + q(bellyAlpha); h = h * 31 + q(fur); h = h * 31 + q(lift); h = h * 31 + q(scale); h = h * 31 + q(zs)
        if (mood == MascotMood.DIZZY || zs > 0.01f || bellyAlpha > 0.01f) h = h * 31 + q(t, 30f)
        return h
    }

    private fun q(v: Float, k: Float = 512f): Int = (v * k).roundToInt()
}

private val White = Color.White
private const val TAU = (2 * PI).toFloat()
private const val BEZ_K = 0.5523f   // tangentes d'un quart de cercle en courbe de Bézier

/** Ellipse en quatre courbes, sur un chemin réutilisé (sans objet intermédiaire). */
private fun ellipse(path: Path, cx: Float, cy: Float, rx: Float, ry: Float) {
    path.reset()
    path.moveTo(cx + rx, cy)
    path.cubicTo(cx + rx, cy + ry * BEZ_K, cx + rx * BEZ_K, cy + ry, cx, cy + ry)
    path.cubicTo(cx - rx * BEZ_K, cy + ry, cx - rx, cy + ry * BEZ_K, cx - rx, cy)
    path.cubicTo(cx - rx, cy - ry * BEZ_K, cx - rx * BEZ_K, cy - ry, cx, cy - ry)
    path.cubicTo(cx + rx * BEZ_K, cy - ry, cx + rx, cy - ry * BEZ_K, cx + rx, cy)
    path.close()
}

/**
 * Dessine une pelote. Chemins réutilisés d'une image à l'autre, dégradés et traits recréés seulement si la taille ou les couleurs changent : rien n'est alloué en continu.
 * Tout est dessiné dans le repère du corps (origine au centre), auquel s'appliquent les déformations : étirement selon la vitesse, gelée au choc ou à l'appui, respiration.
 */
class MascotPainter {
    private val body = Path(); private val inner = Path(); private val tmp = Path(); private val clip = Path(); private val bellyClip = Path()
    private val pts = FloatArray(72)
    private var cacheR = -1f; private var cachePal: MascotPalette? = null
    private lateinit var bodyBrush: Brush; private lateinit var innerBrush: Brush; private lateinit var occBrush: Brush; private lateinit var bellyBrush: Brush
    private lateinit var glowBrush: Brush; private lateinit var highlight: Brush; private lateinit var shadow: Brush; private lateinit var tuftBrush: Brush
    private lateinit var earBrush: Brush; private lateinit var tailBrush: Brush
    private lateinit var cheekL: Brush; private lateinit var cheekR: Brush; private lateinit var cheekHappyL: Brush; private lateinit var cheekHappyR: Brush
    private var eyeStroke = Stroke(1f); private var thinStroke = Stroke(1f); private var mouthStroke = Stroke(1f); private var rimStroke = Stroke(1f)
    private var bridgeStroke = Stroke(1f); private var zStroke = Stroke(1f); private var veinStroke = Stroke(1f)
    private var rimEdgeStroke = Stroke(1f); private var bridgeEdgeStroke = Stroke(1f)

    private fun prepare(R: Float, pal: MascotPalette) {
        if (R == cacheR && pal === cachePal) return
        cacheR = R; cachePal = pal
        bodyBrush = Brush.radialGradient(0f to pal.light, 0.42f to pal.base, 1f to pal.deep, center = Offset(-R * 0.38f, -R * 0.52f), radius = R * 1.85f)
        innerBrush = Brush.radialGradient(0f to pal.light.copy(alpha = 0.85f), 0.6f to pal.base.copy(alpha = 0.55f), 1f to pal.base.copy(alpha = 0f), center = Offset(-R * 0.30f, -R * 0.45f), radius = R * 1.40f)
        occBrush = Brush.verticalGradient(listOf(pal.deep.copy(alpha = 0f), pal.deep.copy(alpha = 0.45f)), startY = R * 0.15f, endY = R * 1.05f)
        bellyBrush = Brush.radialGradient(0f to pal.belly.copy(alpha = 0.80f), 0.55f to pal.belly.copy(alpha = 0.55f), 1f to pal.belly.copy(alpha = 0f), center = Offset(0f, R * 0.36f), radius = R * 0.62f)
        glowBrush = Brush.verticalGradient(listOf(hsv(50f, .22f, 1f, .35f), hsv(40f, .45f, 1f, .62f)), startY = -R * 0.10f, endY = R * 0.82f)
        highlight = Brush.radialGradient(listOf(White.copy(alpha = 0.30f), White.copy(alpha = 0f)), center = Offset(-R * 0.30f, -R * 0.50f), radius = R * 0.42f)
        shadow = Brush.radialGradient(listOf(Color.Black.copy(alpha = 0.30f), Color.Black.copy(alpha = 0f)), center = Offset.Zero, radius = R * 0.9f)
        tuftBrush = Brush.verticalGradient(listOf(pal.tuft, pal.tip), startY = 0f, endY = -R * 0.78f)
        earBrush = Brush.verticalGradient(listOf(pal.base, pal.light), startY = R * 0.10f, endY = -R * 0.62f)
        tailBrush = Brush.linearGradient(listOf(pal.deep, pal.base), start = Offset(R * 0.5f, R * 0.7f), end = Offset(R * 1.1f, R * 0.1f))
        cheekL = Brush.radialGradient(listOf(pal.cheek.copy(alpha = 0.38f), pal.cheek.copy(alpha = 0f)), center = Offset(-R * 0.54f, R * 0.15f), radius = R * 0.15f)
        cheekR = Brush.radialGradient(listOf(pal.cheek.copy(alpha = 0.38f), pal.cheek.copy(alpha = 0f)), center = Offset(R * 0.54f, R * 0.15f), radius = R * 0.15f)
        cheekHappyL = Brush.radialGradient(listOf(pal.cheek.copy(alpha = 0.60f), pal.cheek.copy(alpha = 0f)), center = Offset(-R * 0.54f, R * 0.15f), radius = R * 0.17f)
        cheekHappyR = Brush.radialGradient(listOf(pal.cheek.copy(alpha = 0.60f), pal.cheek.copy(alpha = 0f)), center = Offset(R * 0.54f, R * 0.15f), radius = R * 0.17f)
        eyeStroke = Stroke(R * 0.055f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        thinStroke = Stroke(R * 0.040f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        mouthStroke = Stroke(R * 0.035f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        rimStroke = Stroke(R * 0.062f, cap = StrokeCap.Round)
        bridgeStroke = Stroke(R * 0.055f, cap = StrokeCap.Round)
        rimEdgeStroke = Stroke(R * 0.105f, cap = StrokeCap.Round)
        bridgeEdgeStroke = Stroke(R * 0.095f, cap = StrokeCap.Round)
        zStroke = Stroke(R * 0.035f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        veinStroke = Stroke(R * 0.030f, cap = StrokeCap.Round)
        ellipse(bellyClip, 0f, R * 0.36f, R * 0.5f, R * 0.46f)
    }

    /**
     * Contour festonné : touffes de duvet régulières qui ondulent doucement avec [phase] ; un peu plus large en bas (la pelote est assise).
     * Courbe fermée lisse : chaque touffe est un point de contrôle, la courbe passe par les milieux.
     */
    private fun bodyPath(path: Path, R: Float, phase: Float, fur: Float) {
        val n = 36
        for (i in 0 until n) {
            val a = i * TAU / n
            val clump = if (i % 2 == 0) fur * (1f + 0.35f * sin(i * 2.3f)) else -fur * 0.15f
            val wob = sin(phase + i * 1.9f) * 0.008f + sin(phase * 0.7f + i * 0.63f) * 0.006f
            val r = R * (1f + clump + wob) * (1f + 0.05f * sin(a))
            pts[i * 2] = cos(a) * r; pts[i * 2 + 1] = sin(a) * r * 0.97f
        }
        path.reset()
        path.moveTo((pts[(n - 1) * 2] + pts[0]) / 2f, (pts[(n - 1) * 2 + 1] + pts[1]) / 2f)
        for (i in 0 until n) {
            val j = (i + 1) % n
            path.quadraticBezierTo(pts[i * 2], pts[i * 2 + 1], (pts[i * 2] + pts[j * 2]) / 2f, (pts[i * 2 + 1] + pts[j * 2 + 1]) / 2f)
        }
        path.close()
    }

    private fun furOf(kind: MascotKind) = when (kind) { MascotKind.FEUILLE -> 0.060f; MascotKind.CHAT -> 0.042f; MascotKind.HIBOU -> 0.055f; MascotKind.DRAGON -> 0.050f; MascotKind.NUAGE -> 0.070f }

    fun paint(ds: DrawScope, center: Offset, R: Float, kind: MascotKind, pal: MascotPalette, p: MascotPose) = with(ds) {
        if (R <= 1f || p.scale <= 0.01f) return@with
        prepare(R, pal)
        val cv = drawContext.canvas
        cv.save()
        cv.translate(center.x, center.y)
        if (p.scale != 1f) cv.scale(p.scale, p.scale)
        // ombre posée (non déformée) : plus petite et plus pâle quand la pelote est en l'air
        cv.save()
        cv.translate(0f, R * (1.02f + p.lift * 0.25f))
        cv.scale(1f - p.lift * 0.25f, 0.22f)
        drawCircle(shadow, radius = R * 0.9f, center = Offset.Zero, alpha = 1f - p.lift * 0.55f)
        cv.restore()
        // déformations : étirement le long de la vitesse, gelée le long d'un choc ou de l'appui, respiration depuis l'assise
        if (p.stretch > 0.001f) { cv.rotate(p.stretchAngle); cv.scale(1f + p.stretch, 1f / (1f + p.stretch)); cv.rotate(-p.stretchAngle) }
        if (abs(p.jelly) > 0.001f) { val j = p.jelly.coerceIn(-0.42f, 0.55f); cv.rotate(p.jellyAngle); cv.scale(1f + j, 1f / (1f + j)); cv.rotate(-p.jellyAngle) }
        if (p.breath != 0f) { cv.translate(0f, R); cv.scale(1f - 0.012f * p.breath, 1f + 0.024f * p.breath); cv.translate(0f, -R) }

        drawTail(this, R, kind, pal, p)
        drawTufts(this, R, kind, pal, p)
        val fur = furOf(kind)
        bodyPath(body, R, p.fur, fur)
        if (kind == MascotKind.NUAGE) {
            drawCircle(bodyBrush, radius = R * 0.42f, center = Offset(-R * 0.44f, -R * 0.60f))
            drawCircle(bodyBrush, radius = R * 0.44f, center = Offset(R * 0.02f, -R * 0.82f))
            drawCircle(bodyBrush, radius = R * 0.40f, center = Offset(R * 0.48f, -R * 0.58f))
        }
        drawPath(body, bodyBrush)
        cv.save()
        cv.clipPath(body, ClipOp.Intersect)
        drawRect(occBrush, topLeft = Offset(-R * 1.3f, -R * 1.3f), size = Size(R * 2.6f, R * 2.6f))
        // ventre plus clair ; pendant la traduction, il se remplit de lumière (avancement)
        drawOval(bellyBrush, topLeft = Offset(-R * 0.62f, -R * 0.26f), size = Size(R * 1.24f, R * 1.24f))
        if (p.bellyAlpha > 0.01f) {
            cv.save()
            cv.clipPath(bellyClip, ClipOp.Intersect)
            val top = R * 0.82f - p.belly.coerceIn(0f, 1f) * R * 0.92f
            tmp.reset(); tmp.moveTo(-R * 0.6f, R)
            for (i in 0..12) tmp.lineTo(-R * 0.6f + i * (R * 1.2f / 12f), top + sin(p.t * 3f + i * 0.9f) * R * 0.025f)
            tmp.lineTo(R * 0.6f, R); tmp.close()
            drawPath(tmp, glowBrush, alpha = p.bellyAlpha.coerceIn(0f, 1f))
            cv.restore()
        }
        // deuxième couche de duvet, plus claire : le pourtour garde une couronne de touffes plus sombres
        cv.save(); cv.translate(-R * 0.02f, -R * 0.05f)
        bodyPath(inner, R * 0.86f, p.fur + 1.7f, fur * 1.1f)
        drawPath(inner, innerBrush)
        cv.restore()
        drawCircle(highlight, radius = R * 0.42f, center = Offset(-R * 0.30f, -R * 0.50f))
        cv.restore()

        if (kind == MascotKind.HIBOU) {
            drawCircle(pal.belly.copy(alpha = 0.42f), radius = R * 0.29f, center = Offset(-R * 0.34f, -R * 0.06f))
            drawCircle(pal.belly.copy(alpha = 0.42f), radius = R * 0.29f, center = Offset(R * 0.34f, -R * 0.06f))
        }
        val happy = p.mood == MascotMood.HAPPY
        drawOval(if (happy) cheekHappyL else cheekL, topLeft = Offset(-R * 0.71f, R * 0.04f), size = Size(R * 0.34f, R * 0.22f))
        drawOval(if (happy) cheekHappyR else cheekR, topLeft = Offset(R * 0.37f, R * 0.04f), size = Size(R * 0.34f, R * 0.22f))
        drawEye(this, -R * 0.34f, -R * 0.06f, R, pal, p, -1f)
        drawEye(this, R * 0.34f, -R * 0.06f, R, pal, p, 1f)
        drawMouth(this, R, kind, pal, p)
        drawGlasses(this, R, pal, p)
        if (p.zs > 0.01f) drawZ(this, R, p.t, p.zs)
        cv.restore()
    }

    private fun leaf(path: Path, L: Float, W: Float) {
        path.reset(); path.moveTo(0f, 0f); path.quadraticBezierTo(W, -L * 0.45f, 0f, -L); path.quadraticBezierTo(-W, -L * 0.45f, 0f, 0f); path.close()
    }

    private fun drawTufts(ds: DrawScope, R: Float, kind: MascotKind, pal: MascotPalette, p: MascotPose) = with(ds) {
        if (kind == MascotKind.NUAGE) return@with
        val cv = drawContext.canvas
        repeat(2) { k ->
            val sf = if (k == 0) -1f else 1f
            cv.save()
            when (kind) {
                MascotKind.FEUILLE -> {
                    val ang = (-90f + sf * 26f) * PI.toFloat() / 180f
                    cv.translate(cos(ang) * R * 0.80f, sin(ang) * R * 0.80f); cv.rotate(sf * (30f + p.droop) + p.swing)
                    val L = R * 0.78f; val W = R * 0.34f
                    leaf(tmp, L, W)
                    drawPath(tmp, tuftBrush)
                    tmp.reset(); tmp.moveTo(0f, -L * 0.08f); tmp.quadraticBezierTo(W * 0.15f, -L * 0.5f, 0f, -L * 0.86f)
                    drawPath(tmp, pal.tip.copy(alpha = 0.7f), style = veinStroke)
                }
                MascotKind.CHAT -> {
                    val ang = (-90f + sf * 40f) * PI.toFloat() / 180f
                    cv.translate(cos(ang) * R * 0.78f, sin(ang) * R * 0.78f); cv.rotate(sf * (22f + p.droop) + p.swing)
                    val H = R * 0.62f; val B = R * 0.36f
                    tmp.reset(); tmp.moveTo(-B, R * 0.12f); tmp.quadraticBezierTo(-B * 0.55f, -H * 0.55f, -B * 0.05f, -H); tmp.quadraticBezierTo(B * 0.25f, -H * 0.98f, B * 0.40f, -H * 0.80f)
                    tmp.quadraticBezierTo(B * 0.9f, -H * 0.3f, B, R * 0.12f); tmp.close()
                    drawPath(tmp, earBrush)
                    tmp.reset(); tmp.moveTo(-B * 0.5f, R * 0.05f); tmp.quadraticBezierTo(-B * 0.3f, -H * 0.45f, -B * 0.02f, -H * 0.74f); tmp.quadraticBezierTo(B * 0.35f, -H * 0.35f, B * 0.5f, R * 0.05f); tmp.close()
                    drawPath(tmp, pal.tip.copy(alpha = 0.75f))
                }
                MascotKind.HIBOU -> {
                    val ang = (-90f + sf * 34f) * PI.toFloat() / 180f
                    cv.translate(cos(ang) * R * 0.82f, sin(ang) * R * 0.82f); cv.rotate(sf * (38f + p.droop) + p.swing)
                    for (f in 0..1) {
                        val L = if (f == 0) R * 0.60f else R * 0.46f; val W = if (f == 0) R * 0.16f else R * 0.13f
                        cv.save(); if (f == 1) cv.translate(R * 0.12f * -sf, 0f)
                        tmp.reset(); tmp.moveTo(-W, 0f); tmp.quadraticBezierTo(-W * 0.6f, -L * 0.6f, W * 0.25f * sf, -L); tmp.quadraticBezierTo(W * 0.9f, -L * 0.5f, W, 0f); tmp.close()
                        drawPath(tmp, tuftBrush)
                        cv.restore()
                    }
                }
                MascotKind.DRAGON -> {
                    val ang = (-90f + sf * 30f) * PI.toFloat() / 180f
                    cv.translate(cos(ang) * R * 0.84f, sin(ang) * R * 0.84f); cv.rotate(sf * (18f + p.droop * 0.5f) + p.swing * 0.5f)
                    val H = R * 0.40f; val B = R * 0.15f
                    tmp.reset(); tmp.moveTo(-B, R * 0.05f); tmp.quadraticBezierTo(-B * 0.8f, -H * 0.7f, B * 0.6f * sf, -H); tmp.quadraticBezierTo(B * 0.9f, -H * 0.6f, B, R * 0.05f); tmp.close()
                    drawPath(tmp, tuftBrush)
                }
                MascotKind.NUAGE -> {}
            }
            cv.restore()
        }
    }

    private fun drawTail(ds: DrawScope, R: Float, kind: MascotKind, pal: MascotPalette, p: MascotPose) = with(ds) {
        if (kind != MascotKind.DRAGON) return@with
        val sw = sin(p.t * 1.6f) * 0.05f + p.swing * 0.004f
        tmp.reset()
        tmp.moveTo(R * 0.50f, R * 0.70f)
        tmp.cubicTo(R * 1.05f, R * (0.80f + sw), R * 1.25f, R * (0.35f + sw), R * 1.02f, R * (0.12f + sw))
        tmp.cubicTo(R * 1.02f, R * (0.30f + sw), R * 0.92f, R * (0.46f + sw), R * 0.62f, R * 0.44f)
        tmp.close()
        drawPath(tmp, tailBrush)
        val x = R * 1.03f; val y = R * (0.10f + sw)
        tmp.reset(); tmp.moveTo(x, y + R * 0.06f); tmp.quadraticBezierTo(x - R * 0.16f, y - R * 0.02f, x - R * 0.02f, y - R * 0.16f)
        tmp.quadraticBezierTo(x + R * 0.04f, y - R * 0.04f, x + R * 0.14f, y - R * 0.10f); tmp.quadraticBezierTo(x + R * 0.10f, y + R * 0.04f, x, y + R * 0.06f); tmp.close()
        drawPath(tmp, pal.tip)
    }

    private fun drawEye(ds: DrawScope, x: Float, y: Float, R: Float, pal: MascotPalette, p: MascotPose, side: Float) = with(ds) {
        val ex = x + p.lookX * R * 0.07f; val ey = y + p.lookY * R * 0.05f
        when {
            p.mood == MascotMood.HAPPY -> {
                tmp.reset(); tmp.moveTo(ex - R * 0.11f, ey + R * 0.03f); tmp.quadraticBezierTo(ex, ey - R * 0.13f, ex + R * 0.11f, ey + R * 0.03f)
                drawPath(tmp, pal.eye, style = eyeStroke)
            }
            p.mood == MascotMood.SLEEP || p.blink > 0.85f -> {
                tmp.reset(); tmp.moveTo(ex - R * 0.10f, ey); tmp.quadraticBezierTo(ex, ey + R * 0.07f, ex + R * 0.10f, ey)
                drawPath(tmp, pal.eye, style = thinStroke)
            }
            p.mood == MascotMood.SQUINT -> {
                val d = -side   // chevrons tournés vers le nez : « > < »
                tmp.reset(); tmp.moveTo(ex - d * R * 0.09f, ey - R * 0.08f); tmp.lineTo(ex + d * R * 0.07f, ey); tmp.lineTo(ex - d * R * 0.09f, ey + R * 0.08f)
                drawPath(tmp, pal.eye, style = eyeStroke)
            }
            p.mood == MascotMood.DIZZY -> {
                tmp.reset()
                val n = 36
                for (i in 0..n) {
                    val k = i / n.toFloat(); val a = k * 2.2f * TAU + p.t * 6f * -side; val r = R * 0.12f * k
                    val px = ex + cos(a) * r; val py = ey + sin(a) * r
                    if (i == 0) tmp.moveTo(px, py) else tmp.lineTo(px, py)
                }
                drawPath(tmp, pal.eye, style = thinStroke)
            }
            else -> {
                var rx = R * 0.135f; var ry = R * 0.170f
                if (p.mood == MascotMood.WIDE) { rx = R * 0.15f; ry = R * 0.18f }
                if (p.mood == MascotMood.FOCUS) ry *= 0.80f
                ry *= (1f - p.blink).coerceIn(0.05f, 1f)
                drawOval(pal.eye, topLeft = Offset(ex - rx, ey - ry), size = Size(rx * 2f, ry * 2f))
                val k = ry / (R * 0.17f)
                val big = if (p.mood == MascotMood.WIDE) R * 0.046f else R * 0.055f
                drawCircle(White, radius = big * min(1f, k + 0.2f), center = Offset(ex - R * 0.045f + p.lookX * R * 0.015f, ey - R * 0.065f * k))
                drawCircle(White.copy(alpha = 0.85f), radius = R * 0.022f * min(1f, k + 0.2f), center = Offset(ex + R * 0.045f, ey + R * 0.055f * k))
            }
        }
    }

    private fun drawMouth(ds: DrawScope, R: Float, kind: MascotKind, pal: MascotPalette, p: MascotPose) = with(ds) {
        val my = R * 0.17f
        when {
            p.mouth > 0.05f -> drawOval(pal.eye, topLeft = Offset(-R * 0.06f, my - R * 0.02f), size = Size(R * 0.12f, R * 0.04f + R * 0.10f * p.mouth.coerceAtMost(1f)))
            p.mood == MascotMood.SLEEP -> drawLine(pal.eye, Offset(-R * 0.04f, my + R * 0.02f), Offset(R * 0.04f, my + R * 0.02f), strokeWidth = R * 0.03f, cap = StrokeCap.Round)
            else -> {
                val happy = p.mood == MascotMood.HAPPY
                val w = R * (if (happy) 0.09f else 0.065f)
                tmp.reset()
                if (kind == MascotKind.CHAT) {
                    tmp.moveTo(-w, my); tmp.quadraticBezierTo(-w / 2f, my + R * 0.06f, 0f, my); tmp.quadraticBezierTo(w / 2f, my + R * 0.06f, w, my)
                } else {
                    tmp.moveTo(-w, my); tmp.quadraticBezierTo(0f, my + R * (if (happy) 0.09f else 0.055f), w, my)
                }
                drawPath(tmp, pal.eye, style = mouthStroke)
            }
        }
    }

    /**
     * Lunettes de lecture : sur le front (0), sur les yeux (1) ; un reflet traverse les verres quand une page vient d'être traduite ([MascotPose.glint] de 0 à 1).
     * Monture dorée cernée de sombre : l'état Original | Traduit se lit d'un coup d'œil sur toutes les pelotes, même la blanche.
     */
    private fun drawGlasses(ds: DrawScope, R: Float, pal: MascotPalette, p: MascotPose) = with(ds) {
        val ga = p.glassesAlpha.coerceIn(0f, 1f)
        if (ga < 0.01f) return@with
        val g = p.glasses
        val gy = (-R * 0.68f) * (1f - g) + (-R * 0.06f) * g
        val gx = R * (0.25f * (1f - g) + 0.34f * g)
        val rr = R * 0.215f * (0.78f * (1f - g) + g)
        val rim = hsv(40f, .62f, 1f, ga)
        val edge = pal.eye.copy(alpha = 0.55f * ga)
        val cv = drawContext.canvas
        tmp.reset(); tmp.moveTo(-gx + rr, gy - rr * 0.15f); tmp.quadraticBezierTo(0f, gy - rr * 0.55f, gx - rr, gy - rr * 0.15f)
        repeat(2) { k ->
            val cx = if (k == 0) -gx else gx
            drawCircle(White.copy(alpha = 0.16f * ga), radius = rr, center = Offset(cx, gy))
            drawCircle(edge, radius = rr, center = Offset(cx, gy), style = rimEdgeStroke)
        }
        drawPath(tmp, edge, style = bridgeEdgeStroke)
        repeat(2) { k ->
            val cx = if (k == 0) -gx else gx
            drawCircle(rim, radius = rr, center = Offset(cx, gy), style = rimStroke)
            if (p.glint in 0f..1f) {
                cv.save()
                ellipse(clip, cx, gy, rr * 0.92f, rr * 0.92f)
                cv.clipPath(clip, ClipOp.Intersect)
                val x = cx - rr + 2f * rr * p.glint
                drawLine(White.copy(alpha = sin(PI.toFloat() * p.glint) * 0.9f * ga), Offset(x - rr * 0.3f, gy + rr), Offset(x + rr * 0.3f, gy - rr), strokeWidth = rr * 0.22f, cap = StrokeCap.Round)
                cv.restore()
            }
        }
        drawPath(tmp, rim, style = bridgeStroke)
    }

    private fun drawZ(ds: DrawScope, R: Float, t: Float, alpha: Float) = with(ds) {
        for (k in 0..1) {
            val dx = if (k == 0) 0.62f else 0.86f; val dy = if (k == 0) -0.95f else -1.22f; val sz = if (k == 0) 0.13f else 0.09f
            val zr = (t * 0.35f + k * 0.5f) % 1f
            val al = sin(PI.toFloat() * zr) * 0.8f * alpha
            val x = R * dx; val y = R * (dy - zr * 0.25f); val s2 = R * sz
            tmp.reset(); tmp.moveTo(x - s2, y - s2); tmp.lineTo(x + s2, y - s2); tmp.lineTo(x - s2, y + s2); tmp.lineTo(x + s2, y + s2)
            drawPath(tmp, White.copy(alpha = al), style = zStroke)
        }
    }
}

// ---------------------------------------------------------------------------------------------------------------------------------------------------------------------------
// Physique et comportement

/**
 * Lien entre la barre d'onglets, l'écran et la mascotte : centre du nid (coordonnées de la racine) mesuré par la barre, barre affichée ou rangée, et touchers de l'écran.
 * Tant que la barre est rangée (lecture), la dernière position mesurée barre visible est gardée : la mascotte reste à sa place, flottante.
 */
class MascotDock {
    @Volatile var center: Offset? = null
    @Volatile var barShown = true
    /** Nombre de touchers de l'écran : un toucher n'importe où réveille la mascotte endormie (l'application n'est plus inactive). */
    @Volatile var pokes = 0
        private set
    fun measured(c: Offset) { if (barShown) center = c }
    fun poke() { pokes++ }
}

/** Ce que la mascotte observe de l'application, lu à chaque image (aucune recomposition). */
interface MascotFeed {
    /** À l'écran : pas en plein écran, ni sous un panneau qui la recouvrirait. */
    val visible: Boolean
    val barShown: Boolean
    val translateOn: Boolean
    /** La page est traduite (ou en cours de traduction). */
    val active: Boolean
    val running: Boolean
    val progress: Float
    /** Page ouverte (la grande réaction de fin n'est jouée qu'une fois par page). */
    val pageKey: Int
    /** Énergie gardée à chaque rebond (0..1), réglable. */
    val bounce: Float
    val pokes: Int
}

/**
 * Simulation de la pelote : position et vitesse (px), vol libre avec rebonds, retour au nid, ressorts de déformation (gelée, étirement), mouvements secondaires (touffes),
 * regard, clignements, humeur, sommeil. Pas de temps découpé (au plus 1/120 s) : stable même si une image tarde. Que des nombres : aucune allocation par image.
 * Les vitesses et les sauts sont exprimés en rayons du corps ([unit], en pixels) : même ressenti quelle que soit la densité de l'écran.
 */
class MascotSim {
    val pose = MascotPose()
    var x = Float.NaN; var y = Float.NaN
    private var vx = 0f; private var vy = 0f
    /** Rayon du corps (px). */
    var unit = 64f
    /** Énergie gardée à chaque rebond (0..1). */
    var restitution = 0.62f
    /** Animations réduites : pas de respiration, de coups d'œil ni d'oscillations ; ressorts amortis. */
    var reduced = false

    // doigt
    var held = false; private set
    private var dragging = false
    private var fingerX = 0f; private var fingerY = 0f; private var grabDx = 0f; private var grabDy = 0f
    // vol libre après un lancer, puis retour au nid
    private var free = false; private var flightT = 0f; private var homing = 1f
    private var bounces = 0
    private var away = false
    /** Sens de la courbe du retour (−1, 1 ; 0 : à choisir) : la pelote revient en arc, pas en ligne droite. */
    private var swoop = 0f
    // déformations et mouvements secondaires
    private var jelly = 0f; private var jellyV = 0f; private var jellyTarget = 0f; private var jellyAngle = 90f
    private var stX = 0f; private var stY = 0f
    private var swing = 0f; private var swingV = 0f; private var prevVx = Float.NaN; private var accX = 0f
    private var droop = 0f
    private var lookX = 0f; private var lookY = 0f; private var lookTX = 0f; private var lookTY = 0f; private var glanceT = 3f; private var glancing = false
    private var blinkT = 2.5f; private var blink = -1f
    private var breathPhase = 0f; private var breathAmp = 0f; private var furPhase = 0f; private var clock = 0f; private var animClock = 0f
    // humeur passagère et états
    private var mood = MascotMood.NEUTRAL; private var moodT = 0f
    private var idle = 0f
    var asleep = false; private set
    private var shakeDir = 0f; private var shakes = 0; private var shakeT = 0f
    private var glasses = 0f; private var glassesV = 0f; private var glassesAlpha = 0f
    private var glint = -1f
    private var bellyLevel = 0f; private var bellyAlpha = 0f
    private var lift = 0f
    var presence = 0f; private set
    private var presenceV = 0f
    private var wasRunning = false; private var wasActive = false; private var wasBar = true; private var started = false
    private var startedKey = 0; private var celebratedKey = 0; private var hasCelebrated = false
    private var seenPokes = 0
    /** Retours haptiques demandés par la simulation, joués par l'écran. */
    var hapticBounce = false
    var hapticDock = false
    /** Quelque chose bouge : images à pleine cadence. Sinon, l'écran espace les images (respiration lente, clignements). */
    var busy = true; private set
    /** Pendant la lecture (barre rangée), la pelote se fait discrète : plus petite, presque immobile. */
    var calm = false; private set
    /**
     * Une traduction est en cours : la pelote se concentre (ni respiration, ni duvet qui ondule, ni balancement) et lit en saccades, des sauts d'yeux nets d'une image chacun ;
     * l'écran ne la redessine qu'à ces sauts, aux clignements et quand son ventre se remplit, pour laisser le processeur et la carte graphique à la traduction.
     */
    var working = false; private set
    /** Pelote décorative au calme (en-têtes, accueil) : ni respiration, ni duvet, ni balancement, clignements nets, et pas de sommeil ; elle regarde encore autour d'elle. */
    var quiet = false
    /**
     * Au repos : quelques secondes de respiration continue après qu'on l'a touchée (ou à son arrivée), puis seulement de temps en temps une grande inspiration
     * avec un frémissement des touffes ; entre deux, seuls les yeux bougent (clignements, coups d'œil) et l'écran n'a rien à redessiner.
     */
    private var lively = LIVELY_S; private var breathWin = 0f; private var breathWait = 2f; private var breathing = true
    /** Lecture en saccades : temps avant le prochain saut d'yeux, et position dans les trois lignes de quatre arrêts. */
    private var readT = 0f; private var readIdx = -1; private var sweeping = false
    /** Secondes avant le prochain changement visible quand rien d'autre ne bouge : clignement, ou saut d'yeux pendant la lecture (pour espacer les images). */
    val nextBlinkIn: Float get() = when {
        blink >= 0f -> if (snapBlink) (1f - blink) * 0.16f else 0f
        sweeping -> min(blinkT, readT)
        idleStill -> min(blinkT, min(glanceT, breathWait))
        else -> blinkT
    }
    /** Au repos entre deux inspirations, toute immobile : l'écran attend le prochain clignement, coup d'œil ou inspiration. */
    val idleStill: Boolean get() = !breathing
    private var snapBlink = false

    private fun speed() = hypot(vx, vy)

    /** Pelote déjà à l'écran (pelotes décoratives) : pas de bulle qui gonfle à la première image. */
    fun snapShown() { presence = 1f; presenceV = 0f }

    /** La pelote est loin de son nid ou file : un appui court la rattrape au lieu de déclencher la traduction. */
    val inFlight: Boolean get() = free || away

    /** Le doigt se pose sur la pelote ([px], [py] : doigt, coordonnées de la couche). */
    fun grab(px: Float, py: Float) {
        held = true; dragging = false; free = false; lively = LIVELY_S
        fingerX = px; fingerY = py; grabDx = px - x; grabDy = py - y
        jellyTarget = -0.10f; jellyAngle = 90f
        mood = MascotMood.SQUINT; moodT = 0.18f
        shakes = 0; shakeDir = 0f; shakeT = 0f
        wake(true)
    }

    fun dragTo(px: Float, py: Float) {
        if (!held) return
        if (!dragging) { dragging = true; jellyTarget = 0f }
        // secouer de gauche à droite : au bout de six allers-retours rapprochés, la pelote a le tournis
        val dir = if (px > fingerX + 2f) 1f else if (px < fingerX - 2f) -1f else shakeDir
        if (dir != 0f && dir != shakeDir) { if (shakeDir != 0f) shakes++; shakeDir = dir; shakeT = 0f }
        fingerX = px; fingerY = py
    }

    /** Le doigt se lève : lancer à la vitesse du geste (px/s), ou simple relâche. */
    fun release(velX: Float, velY: Float, throwIt: Boolean) {
        if (!held) return
        held = false; dragging = false; jellyTarget = 0f
        if (throwIt) {
            val sp = hypot(velX, velY); val cap = 110f * unit; val k = if (sp > cap) cap / sp else 1f
            vx = velX * k; vy = velY * k
            free = sp > 4f * unit; flightT = 0f; homing = 0f; bounces = 0
        }
        if (shakes >= 6) { mood = MascotMood.DIZZY; moodT = 2.2f }
        shakes = 0; shakeDir = 0f
    }

    /** Appui court : écrasement puis petit saut (l'action elle-même est jouée par l'écran). */
    fun tapBounce() {
        if (held) release(0f, 0f, false)
        lively = LIVELY_S
        jellyV += if (reduced) 1.2f else 3.2f; jellyAngle = 90f
        if (!free && !reduced) vy -= 6.5f * unit
        mood = MascotMood.HAPPY; moodT = 0.55f
        wake(false)
    }

    /** Appui long : la pelote se tasse un peu plus, contente (les réglages rapides s'ouvrent). */
    fun longPressed() { jellyV -= 1.5f; jellyAngle = 90f; mood = MascotMood.HAPPY; moodT = 0.5f }

    private fun wake(startle: Boolean) {
        idle = 0f
        if (!asleep) return
        asleep = false
        if (startle) { jellyV += 2.4f; jellyAngle = 90f; mood = MascotMood.WIDE; moodT = 0.6f } else { jellyV += 1.0f; jellyAngle = 90f }
    }

    /**
     * Une image : [dtIn] en secondes (vrai temps écoulé, borné), nid ([tx], [ty]), limites de la couche (centre de la pelote), et ce que la mascotte observe.
     */
    fun step(dtIn: Float, tx: Float, ty: Float, minX: Float, minY: Float, maxX: Float, maxY: Float, f: MascotFeed) =
        step(dtIn, tx, ty, minX, minY, maxX, maxY, f.visible, f.barShown, f.translateOn, f.active, f.running, f.progress, f.pageKey, f.pokes)

    fun step(
        dtIn: Float, tx: Float, ty: Float, minX: Float, minY: Float, maxX: Float, maxY: Float,
        visible: Boolean, barShown: Boolean, translateOn: Boolean, active: Boolean, running: Boolean, progress: Float, pageKey: Int, pokes: Int,
    ) {
        val dt = dtIn.coerceIn(0f, 0.25f)
        val u = unit
        clock += dt
        if (x.isNaN() || y.isNaN()) { x = tx; y = ty }
        calm = visible && !barShown
        working = running

        // apparition et disparition (plein écran, panneaux) : petite bulle qui gonfle ; plus petite pendant la lecture
        val pT = if (!visible) 0f else if (calm) 0.88f else 1f
        val pw = 12.6f; val pz = if (reduced) 1f else 0.62f
        presenceV += ((pT - presence) * pw * pw - presenceV * 2f * pz * pw) * dt.coerceAtMost(1f / 30f)
        presence = (presence + presenceV * dt.coerceAtMost(1f / 30f)).coerceIn(0f, 1.15f)
        if (abs(presence - pT) < 0.002f && abs(presenceV) < 0.01f) { presence = pT; presenceV = 0f }
        if (!visible && presence < 0.02f) {
            // cachée : elle attend dans son nid, immobile
            presence = 0f; presenceV = 0f; x = tx; y = ty; vx = 0f; vy = 0f; free = false; away = false; held = false; dragging = false
        }

        // toucher n'importe où : l'application n'est plus inactive
        if (pokes != seenPokes) { seenPokes = pokes; wake(false) }

        // la barre se range : la pelote décolle doucement et flotte ; elle revient sous elle : la pelote s'y pose
        if (barShown != wasBar) {
            wasBar = barShown
            if (visible && !held && !free && !reduced) {
                if (!barShown) vy -= 3.5f * u else { jellyV -= 1.2f; jellyAngle = 90f }
            }
        }

        // événements de traduction
        if (running && !wasRunning) {
            if (pageKey != startedKey || !started) { started = true; startedKey = pageKey; jellyV -= 1.8f; jellyAngle = 90f }   // elle se met au travail
            wake(false)
        }
        if (!running && wasRunning && active) {
            if (pageKey != celebratedKey || !hasCelebrated) {
                // premier passage de la page terminé : petit saut, yeux rieurs, reflet sur les verres
                hasCelebrated = true; celebratedKey = pageKey
                mood = MascotMood.HAPPY; moodT = 1.5f
                if (!held && !free && !reduced) vy -= (if (calm) 6f else 10f) * u
                glint = 0f; jellyV += if (reduced) 1f else 2.2f; jellyAngle = 90f
            } else { mood = MascotMood.HAPPY; moodT = 0.7f }   // pages suivantes de la même lecture : un sourire, sans sauter
            wake(false)
        }
        if (active && !wasActive) glint = -0.6f   // le reflet passe juste après la descente des lunettes
        wasRunning = running; wasActive = active

        // au repos depuis un moment (ni toucher, ni travail, ni lecture, ni sommeil) : une grande inspiration de temps en temps, avec un frémissement des touffes
        val restful = !calm && !working && !reduced && !quiet && !asleep && !held && !free && !away
        if (!restful) breathWin = 0f
        else if (lively > 0f) {
            lively -= dt
            // la respiration continue s'arrête quand le souffle repasse par le repos (pas de saut)
            if (lively <= 0f && abs(sin(breathPhase)) * breathAmp > 0.06f) lively = 0.001f
        }
        else if (breathWin > 0f) breathWin = max(0f, breathWin - dt)
        else {
            breathWait -= dt
            if (breathWait <= 0f) {
                breathWin = BREATH_S
                breathWait = 5f + (sin(clock * 1.7f) + 1f) * 2f
                swingV += if (sin(clock * 5.3f) > 0f) 70f else -70f
            }
        }
        breathing = !restful || lively > 0f || breathWin > 0f
        val bursts = restful && lively <= 0f

        // physique, en petits pas
        var rest = dt
        while (rest > 1e-5f) {
            val h = min(rest, 1f / 120f); rest -= h
            if (held) {
                // le corps suit le doigt avec un léger retard élastique
                val gx = (fingerX - grabDx).coerceIn(minX, maxX); val gy = (fingerY - grabDy).coerceIn(minY, maxY)
                val w = 38f; val c = 2f * 0.85f * w
                vx += ((gx - x) * w * w - vx * c) * h; vy += ((gy - y) * w * w - vy * c) * h
            } else {
                if (free) {
                    // vol libre : seul le frottement de l'air la ralentit
                    flightT += h
                    val d = exp(-1.25f * h); vx *= d; vy *= d
                    if (speed() < 10f * u || flightT > 1.2f) { free = false; homing = 0f }
                }
                if (!free) {
                    homing = min(1f, homing + h / 0.3f)
                    val dx = tx - x; val dy = ty - y; val dist = hypot(dx, dy)
                    // loin du nid : elle y retourne à une allure qui décroît en approchant (trajectoire courbe si elle a encore de l'élan) ;
                    // près du nid : ressort souple, qui la fait osciller doucement avant de se poser
                    val near = (1f - (dist - 2f * u) / (2f * u)).coerceIn(0f, 1f)
                    var ax = 0f; var ay = 0f
                    if (near < 1f && dist > 1e-3f) {
                        if (swoop == 0f) {
                            // l'arc se creuse vers le milieu de l'écran (jamais contre un bord) ; à défaut, dans le sens où la pelote tournait déjà
                            val toC = (-dy) * ((minX + maxX) / 2f - x) + dx * ((minY + maxY) / 2f - y)
                            val cr = dx * vy - dy * vx
                            swoop = if (abs(toC) > dist * u * 0.5f) (if (toC > 0f) 1f else -1f) else if (cr >= 0f) 1f else -1f
                        }
                        val th = swoop * 0.5f * min(1f, dist / (10f * u))
                        val cs = cos(th); val sn = sin(th)
                        val ux = (dx * cs - dy * sn) / dist; val uy = (dx * sn + dy * cs) / dist
                        val want = min(18f * u, dist * 3f)
                        ax += (1f - near) * (ux * want - vx) * 3.4f
                        ay += (1f - near) * (uy * want - vy) * 3.4f
                    }
                    if (near > 0f) {
                        val w = 13f; val z = if (reduced) 1f else 0.58f
                        ax += near * (dx * w * w - vx * 2f * z * w)
                        ay += near * (dy * w * w - vy * 2f * z * w)
                    }
                    vx += homing * ax * h; vy += homing * ay * h
                }
            }
            x += vx * h; y += vy * h
            // bords : rebond avec perte d'énergie, frottement le long du bord et écrasement le long du choc
            val e = restitution.coerceIn(0.05f, 0.95f)
            if (x < minX) { x = minX; if (vx < 0f) { impact(-vx, 0f); vx = -vx * e; vy *= 0.92f } }
            if (x > maxX) { x = maxX; if (vx > 0f) { impact(vx, 0f); vx = -vx * e; vy *= 0.92f } }
            if (y < minY) { y = minY; if (vy < 0f) { impact(-vy, 90f); vy = -vy * e; vx *= 0.92f } }
            if (y > maxY) { y = maxY; if (vy > 0f) { impact(vy, 90f); vy = -vy * e; vx *= 0.92f } }
            // gelée : ressort peu amorti (amorti si les animations sont réduites)
            val jw = 30f; val jz = if (reduced) 1f else 0.22f
            jellyV += (-(jelly - jellyTarget) * jw * jw - jellyV * 2f * jz * jw) * h
            jelly += jellyV * h
        }
        // posée : les restes du ressort d'arrivée et de la gelée s'arrondissent au repos
        if (!held && !free && abs(tx - x) + abs(ty - y) < 0.4f && abs(vx) + abs(vy) < 2f) { x = tx; y = ty; vx = 0f; vy = 0f }
        if (abs(jelly - jellyTarget) < 0.003f && abs(jellyV) < 0.04f) { jelly = jellyTarget; jellyV = 0f }
        val sp = speed()

        // loin du nid, puis arrivée : la pelote s'y tasse un peu (gelée le long de son mouvement) et l'écran donne un petit retour haptique
        val dist = hypot(tx - x, ty - y)
        if (held || free) swoop = 0f
        if (held || free || dist > 1.5f * u) away = true
        else if (away && dist < 0.25f * u) {
            away = false; swoop = 0f
            if (sp > 0.5f * u) { jellyV -= min(0.16f, sp / (90f * u)) * 30f; jellyAngle = Math.toDegrees(atan2(vy, vx).toDouble()).toFloat() }
            hapticDock = true
        }

        // étirement le long de la vitesse : vecteur à angle double, lissé (l'ellipse passe par le rond au lieu de pivoter d'un coup quand la vitesse se retourne)
        val mag = min(0.2f, sp / (200f * u)) * (if (reduced) 0.5f else 1f)
        val a2 = 2f * atan2(vy, vx)
        val sm = min(1f, dt * 16f)
        stX += (mag * cos(a2) - stX) * sm; stY += (mag * sin(a2) - stY) * sm
        if (mag == 0f && abs(stX) + abs(stY) < 0.004f) { stX = 0f; stY = 0f }
        val stretch = hypot(stX, stY)

        // touffes : elles traînent derrière l'accélération, puis se balancent ; elles s'affaissent quand la pelote dort ou se fait discrète
        if (prevVx.isNaN()) prevVx = vx
        accX += (((vx - prevVx) / dt.coerceAtLeast(1e-3f)) - accX) * min(1f, dt * 12f); prevVx = vx
        val sway = if (reduced || calm || working || quiet || !breathing) 0f else sin(clock * 2.3f) * (if (asleep) 5f else 3f)
        val swT = (-accX / u * 0.25f).coerceIn(-28f, 28f) + sway
        val sdt = dt.coerceAtMost(1f / 30f)
        val sw = 14f; val sz = if (reduced) 1f else 0.30f
        swingV += ((swT - swing) * sw * sw - swingV * 2f * sz * sw) * sdt
        swing += swingV * sdt
        // les petits restes d'un mouvement se posent net : une pelote immobile l'est vraiment (rien à redessiner)
        if (abs(swing - swT) < 0.3f && abs(swingV) < 3f) { swing = swT; swingV = 0f }
        val shownMoodBase = if (moodT > 0f) mood else MascotMood.NEUTRAL
        val droopT = when { asleep -> 16f; calm -> 5f; shownMoodBase == MascotMood.HAPPY || shownMoodBase == MascotMood.WIDE -> -6f; else -> 0f }
        droop += (droopT - droop) * min(1f, dt * 4f)
        if (abs(droop - droopT) < 0.05f) droop = droopT

        // sommeil : rien ne bouge, rien ne se traduit, personne ne touche l'écran depuis un moment
        if (held || free || running || !visible || sp > u) idle = 0f else idle += dt
        if (!asleep && idle > SLEEP_AFTER && !quiet) asleep = true
        if (asleep && (held || running)) wake(false)

        // humeur
        if (moodT > 0f) moodT -= dt
        if (shakeT < 2f) shakeT += dt
        if (shakeT > 1.5f) { shakes = 0; shakeDir = 0f }
        val shown = when {
            moodT > 0f -> mood
            held && sp > 22f * u -> MascotMood.WIDE
            held -> MascotMood.HAPPY
            free && sp > 14f * u -> MascotMood.WIDE
            asleep -> MascotMood.SLEEP
            running -> MascotMood.FOCUS
            else -> MascotMood.NEUTRAL
        }

        // regard : là où elle file, les lignes qu'elle lit pendant le travail, un coup d'œil de temps en temps
        sweeping = shown == MascotMood.FOCUS && !calm && !reduced && sp <= 5f * u
        if (!sweeping) readIdx = -1
        when {
            sp > 5f * u -> { lookTX = (vx / sp) * 0.9f; lookTY = (vy / sp) * 0.9f }
            sweeping -> {
                // lecture en saccades, comme un vrai lecteur : quatre arrêts par ligne, puis retour au début de la ligne suivante ; chaque saut est net (une seule image)
                readT -= dt
                if (readT <= 0f || readIdx < 0) {
                    readIdx = (readIdx + 1) % 12
                    val col = readIdx % 4; val line = readIdx / 4
                    lookTX = -0.75f + col * 0.5f; lookTY = -0.1f + line * 0.35f
                    lookX = lookTX; lookY = lookTY
                    readT = 0.6f + (sin(clock * 3.1f) + 1f) * 0.1f + (if (col == 3) 0.4f else 0f)
                }
            }
            shown == MascotMood.FOCUS -> { lookTX = -0.2f; lookTY = 0.5f }
            asleep || calm || reduced -> { lookTX = 0f; lookTY = 0f }
            else -> {
                glanceT -= dt
                if (glanceT <= 0f) {
                    glancing = !glancing
                    if (glancing) { lookTX = sin(clock * 7.31f) * 0.8f; lookTY = sin(clock * 3.7f) * 0.5f; glanceT = 1.3f }
                    else { lookTX = 0f; lookTY = 0f; glanceT = 3f + (sin(clock * 1.3f) + 1f) * 2.5f }
                    // un coup d'œil est un saut net, comme un vrai regard (une seule image)
                    lookX = lookTX; lookY = lookTY
                }
            }
        }
        val lk = min(1f, dt * 10f)
        lookX += (lookTX - lookX) * lk; lookY += (lookTY - lookY) * lk
        if (abs(lookTX - lookX) < 0.004f) lookX = lookTX
        if (abs(lookTY - lookY) < 0.004f) lookY = lookTY

        // discrète (lecture), au travail ou animations réduites : changements nets, en une image (clignement, ventre qui monte d'un cran) au lieu de petites animations
        val snap = (calm || working || reduced || quiet || !breathing) && !held && !free
        snapBlink = snap
        // clignements (pas en dormant)
        if (asleep) blink = -1f
        else if (blink >= 0f) { blink += dt / 0.16f; if (blink >= 1f) blink = -1f }
        else { blinkT -= dt; if (blinkT <= 0f) { blink = 0f; blinkT = (2.4f + (sin(clock * 2.1f) + 1f) * 1.8f) * (if (calm || working) 1.6f else 1f) } }

        // lunettes : sur les yeux si la page est traduite, sur le front si la traduction est seulement activée ; petit rebond en se posant
        val gT = if (active) 1f else 0f
        val gw = 16f; val gz = if (reduced) 1f else 0.5f
        glassesV += ((gT - glasses) * gw * gw - glassesV * 2f * gz * gw) * sdt
        glasses = (glasses + glassesV * sdt).coerceIn(-0.1f, 1.12f)
        if (abs(glasses - gT) < 0.002f && abs(glassesV) < 0.01f) { glasses = gT; glassesV = 0f }
        val gaT = if (translateOn) 1f else 0f
        glassesAlpha += (gaT - glassesAlpha) * min(1f, dt * 8f)
        if (abs(glassesAlpha - gaT) < 0.005f) glassesAlpha = gaT
        if (glint > -1f) { glint += dt / 0.55f; if (glint > 1f) glint = -1f }

        // ventre lumineux : avancement du travail
        val baT = if (running) 1f else 0f
        bellyAlpha += (baT - bellyAlpha) * min(1f, dt * 6f)
        if (abs(bellyAlpha - baT) < 0.005f) bellyAlpha = baT
        val pr = progress.coerceIn(0f, 1f)
        bellyLevel = if (snap) pr else bellyLevel + (pr - bellyLevel) * min(1f, dt * 5f)
        if (abs(bellyLevel - pr) < 0.002f) bellyLevel = pr
        val liftT = if (held) 0.6f else if (free) 0.45f else if (calm) 0.3f else 0f
        lift += (liftT - lift) * min(1f, dt * 8f)
        if (abs(lift - liftT) < 0.004f) lift = liftT

        // respiration (lente et profonde en dormant ; arrêtée pendant la lecture et pendant le travail, où elle se concentre), duvet qui ondule (plus vite en mouvement)
        val still = (calm || reduced || quiet || !breathing || (working && sp <= 0.6f * u && !held)) && shown != MascotMood.DIZZY   // le tournis garde ses spirales qui tournent
        val bT = if (reduced || calm || working || quiet || bursts) 0f else if (asleep) 1.3f else 0.8f
        // au travail ou entre deux inspirations isolées : souffle coupé net (il repasse alors par le repos) ; ailleurs il s'installe ou s'éteint en douceur
        breathAmp = if ((working || bursts) && bT == 0f) 0f else breathAmp + (bT - breathAmp) * min(1f, dt * 2f)
        if (abs(breathAmp - bT) < 0.01f) breathAmp = bT
        breathPhase += dt * (if (asleep) 0.55f else 1f) * TAU / 3.4f
        if (!still) { furPhase += dt * (0.5f + sp / (24f * u)); animClock += dt }

        val p = pose
        p.t = animClock
        // inspiration isolée : une seule montée et descente, qui part du repos et y revient
        p.breath = if (bursts) (if (breathWin > 0f) sin(PI.toFloat() * (1f - breathWin / BREATH_S)) * 0.9f else 0f) else sin(breathPhase) * breathAmp
        p.stretch = stretch; p.stretchAngle = Math.toDegrees(atan2(stY, stX).toDouble()).toFloat() / 2f
        p.jelly = jelly; p.jellyAngle = jellyAngle
        p.swing = swing; p.droop = droop
        p.lookX = lookX; p.lookY = lookY
        p.blink = if (blink < 0f) 0f else if (snap) 1f else sin(PI.toFloat() * blink)
        p.mood = shown
        p.mouth = if (shown == MascotMood.WIDE) (sp / (40f * u)).coerceIn(0.35f, 1f) else 0f
        p.glasses = glasses; p.glassesAlpha = glassesAlpha; p.glint = glint
        p.belly = bellyLevel; p.bellyAlpha = bellyAlpha
        p.fur = furPhase
        p.lift = lift
        p.scale = presence
        p.zs = if (asleep && !calm && !reduced) 1f else 0f

        // pleine cadence seulement pour ce qui bouge vite et peu de temps (lancer, rebond, saut, lunettes, clignement doux…) ; les mouvements lents (respiration qui
        // reprend, touffes qui s'affaissent) se contentent de la cadence de repos, et rien ne dure pendant une traduction, où l'écran n'est redessiné qu'aux sauts d'yeux :
        // chaque image de la pelote fait redessiner toute la fenêtre, page web comprise
        busy = held || free || sp > 0.6f * u || abs(jellyV) > 0.05f || abs(jelly - jellyTarget) > 0.004f || stretch > 0.004f ||
            abs(swing - swT) > 1f || abs(presenceV) > 0.02f || abs(presence - pT) > 0.005f || (blink >= 0f && !snap) || glint > -1f || glasses != gT || glassesAlpha != gaT ||
            lookX != lookTX || lookY != lookTY || bellyAlpha != baT || bellyLevel != pr || lift != liftT || shown == MascotMood.DIZZY
    }

    private fun impact(speedN: Float, axis: Float) {
        val u = unit
        if (speedN < 2f * u) return
        jellyV -= min(0.30f, speedN / (125f * u)) * (if (reduced) 12f else 30f)
        jellyAngle = axis
        if (free) bounces++
        if (free && bounces >= 4 && !reduced) { mood = MascotMood.DIZZY; moodT = 2.0f; bounces = 0 } else { mood = MascotMood.SQUINT; moodT = 0.22f }
        if (speedN > 14f * u) hapticBounce = true
    }

    companion object {
        /** Secondes sans rien (ni toucher, ni traduction) avant que la pelote s'endorme. */
        const val SLEEP_AFTER = 45f
        /** Secondes de respiration continue après un toucher de la pelote (ou à son arrivée à l'écran). */
        const val LIVELY_S = 6f
        /** Durée d'une inspiration isolée (pelote au repos depuis un moment). */
        const val BREATH_S = 2.6f
    }
}

// ---------------------------------------------------------------------------------------------------------------------------------------------------------------------------
// Écrans

/** Boîte de toucher de la pelote de la barre d'onglets (le corps y occupe 80 %, les touffes dépassent). */
val MASCOT_SIZE: Dp = 58.dp
/** De combien la pelote est posée au-dessus du centre de son nid (assise dedans, pas enfoncée). */
val MASCOT_PERCH: Dp = 5.dp

/** Relevés pour les tests automatiques (écrits dans l'état par TestHooks) : la pelote a-t-elle été saisie, glissée, lancée, touchée, et jusqu'où est-elle allée. */
object MascotProbe {
    @Volatile var grabs = 0
    @Volatile var drags = 0
    @Volatile var throws = 0
    @Volatile var taps = 0
    /** Vitesse du dernier lancer (px/s). */
    @Volatile var lastSpeed = 0
    /** Plus grande distance au nid (px) depuis le dernier relevé. */
    @Volatile var maxAway = 0
    /** Dernier geste : nombre de points donnés au suivi de vitesse, et écart (ms) entre les deux derniers. */
    @Volatile var samples = 0
    @Volatile var lastGapMs = 0L
}

/** Pelotes décoratives : durée (ns) pendant laquelle elles respirent après un appui, avant de se tenir de nouveau tranquilles. */
private const val FIGURE_LIVELY_NS = 8_000_000_000L

/**
 * Attente (ms) jusqu'au prochain multiple de [periodMs] de l'horloge des images : les pelotes à l'écran (barre et en-tête) se redessinent dans les mêmes images
 * au lieu d'en ajouter chacune à son rythme.
 */
private fun alignedPause(frameNanos: Long, periodMs: Long): Long = periodMs - (frameNanos / 1_000_000L) % periodMs

/**
 * La pelote de la barre d'onglets, au-dessus de toute l'application : posée dans son nid, flottante quand la barre se range, cachée en plein écran et sous les panneaux.
 * Un appui court : [onTap] (Original | Traduit) ; un glissement la déplace ou la lance et ne déclenche jamais rien ; un appui long (0,3 s de plus que celui du système) :
 * [onLongPress] (vrai s'il a servi). Un appui court sur une pelote en plein vol la rattrape sans rien déclencher. Seule la pelote reçoit le toucher : le reste de la couche
 * laisse tout passer à la page. La position est appliquée par la couche graphique (ni recomposition ni nouvelle mise en page à chaque image).
 */
@Composable
@OptIn(ExperimentalComposeUiApi::class)
fun MascotLayer(dock: MascotDock, feed: MascotFeed, kind: MascotKind, hue: Float, reduced: Boolean, secure: Boolean, description: String, onTap: () -> Unit, onLongPress: () -> Boolean) {
    val density = LocalDensity.current
    val view = LocalView.current
    val sim = remember { MascotSim() }
    val painter = remember { MascotPainter() }
    val pal = remember(kind, hue) { mascotPalette(kind, hue) }
    val tick = remember { mutableLongStateOf(0L) }
    val layerX = remember { mutableFloatStateOf(0f) }; val layerY = remember { mutableFloatStateOf(0f) }
    var shown by remember { mutableStateOf(false) }
    val geo = remember { FloatArray(4) }     // origine de la couche dans la racine (x, y), largeur, hauteur
    val boxW = remember { mutableIntStateOf(0) }; val boxH = remember { mutableIntStateOf(0) }
    val sizePx = with(density) { MASCOT_SIZE.toPx() }
    val perchPx = with(density) { MASCOT_PERCH.toPx() }
    val marginPx = with(density) { 14.dp.toPx() }
    val R = sizePx * 0.40f
    val red by rememberUpdatedState(reduced)
    val tap by rememberUpdatedState(onTap); val longPress by rememberUpdatedState(onLongPress)

    LaunchedEffect(sim) {
        var last = 0L
        var lastSig = 0L
        while (isActive) {
            val now = withFrameNanos { it }
            val dt = if (last == 0L) 1f / 60f else (now - last) / 1e9f
            last = now
            val w = geo[2]; val h = geo[3]
            if (w <= 0f || h <= 0f) continue
            sim.unit = R; sim.reduced = red; sim.restitution = feed.bounce
            val d = dock.center
            val tx = if (d != null) d.x - geo[0] else w - marginPx - sizePx / 2f
            val ty = if (d != null) d.y - geo[1] - perchPx else h - marginPx - sizePx / 2f
            val m = R * 1.05f
            sim.step(dt, tx, ty, m, m, max(m, w - m), max(m, h - m), feed)
            val away = hypot(sim.x - tx, sim.y - ty).toInt()
            if (away > MascotProbe.maxAway) MascotProbe.maxAway = away
            if (sim.hapticBounce) { sim.hapticBounce = false; view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK) }
            if (sim.hapticDock) { sim.hapticDock = false; view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK) }
            val nowShown = sim.presence > 0.02f
            if (nowShown != shown) shown = nowShown
            if (!nowShown) { delay(150); continue }
            // position de la boîte de toucher (lue par sa couche) : écrite seulement si elle change, et pas du tout pendant qu'on tient la pelote (le geste reste
            // attaché à la boîte où il a commencé) : la suivre ferait redessiner toute l'application à chaque image du glissement. L'accessibilité (qui suit
            // les déplacements des éléments) n'est prévenue que lorsqu'elle bouge vraiment.
            if (!sim.held) { layerX.floatValue = sim.x - sizePx / 2f; layerY.floatValue = sim.y - sizePx / 2f }
            val sig = sim.pose.signature(sim.x, sim.y)
            if (sig != lastSig) { lastSig = sig; tick.longValue = now }
            // cadence : pleine quand quelque chose bouge vite ; sinon une douzaine d'images par seconde (respiration, duvet : moins d'un demi-pixel d'une image à l'autre) ;
            // pendant la lecture (barre rangée) et pendant une traduction, seulement aux clignements et aux sauts d'yeux
            val pause = when {
                sim.busy -> 0L
                sim.calm || red || sim.working || sim.idleStill -> (sim.nextBlinkIn * 1000f).toLong().coerceIn(16L, 250L)
                sim.asleep -> alignedPause(now, 120L)
                else -> alignedPause(now, 80L)
            }
            if (pause > 0L) delay(pause)
        }
    }

    Box(Modifier.fillMaxSize().onGloballyPositioned {
        val o = it.positionInRoot(); geo[0] = o.x; geo[1] = o.y; geo[2] = it.size.width.toFloat(); geo[3] = it.size.height.toFloat()
        if (boxW.intValue != it.size.width) boxW.intValue = it.size.width
        if (boxH.intValue != it.size.height) boxH.intValue = it.size.height
    }) {
        if (shown && boxW.intValue > 0 && boxH.intValue > 0) {
            // Le dessin vit dans une fenêtre à part, transparente et insensible au toucher, posée sur l'application : quand la pelote respire, cligne ou lit,
            // seule cette fenêtre (vide hormis la pelote) est redessinée, jamais la page web ni le reste de l'écran. Recréée si le mode Ninja change (protection des captures).
            key(secure) {
                Popup(popupPositionProvider = MascotPopupPosition, properties = MASCOT_POPUP) {
                    Canvas(Modifier.size(with(density) { boxW.intValue.toDp() }, with(density) { boxH.intValue.toDp() })) {
                        tick.longValue
                        if (!sim.x.isNaN()) painter.paint(this, Offset(sim.x, sim.y), R, kind, pal, sim.pose)
                    }
                }
            }
            // toucher et accessibilité : une boîte invisible qui suit la pelote (elle ne bouge, et ne fait redessiner l'application, que quand la pelote se déplace)
            val coords = remember { arrayOfNulls<LayoutCoordinates>(1) }
            Box(
                Modifier
                    .graphicsLayer { translationX = layerX.floatValue; translationY = layerY.floatValue }
                    .size(MASCOT_SIZE)
                    .onPlaced { coords[0] = it }
                    .semantics {
                        contentDescription = description
                        role = Role.Button
                        onClick(label = "Original ou traduit") { tap(); true }
                        onLongClick(label = "Réglages rapides") { longPress() }
                    }
                    .pointerInput(sim) {
                        val slop = viewConfiguration.touchSlop
                        val longMs = viewConfiguration.longPressTimeoutMillis + PANEL_LONG_PRESS_EXTRA_MS
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            down.consume()
                            fun layerPos(p: Offset): Offset {
                                val c = coords[0]
                                return if (c != null && c.isAttached) c.localToRoot(p) - Offset(geo[0], geo[1]) else Offset(layerX.floatValue + p.x, layerY.floatValue + p.y)
                            }
                            val start = layerPos(down.position)
                            // une pelote qui file ou revient de loin est rattrapée : l'appui court ne déclenche alors rien
                            val catching = sim.inFlight
                            sim.grab(start.x, start.y)
                            MascotProbe.grabs++
                            val tracker = VelocityTracker()
                            tracker.addPosition(down.uptimeMillis, start)
                            var nSamples = 1; var prevT = down.uptimeMillis; var gap = 0L
                            val deadline = down.uptimeMillis + longMs
                            var dragging = false; var longDone = false
                            try {
                                while (true) {
                                    val ev = if (dragging || longDone || catching) awaitPointerEvent()
                                    else withTimeoutOrNull((deadline - SystemClock.uptimeMillis()).coerceAtLeast(1L)) { awaitPointerEvent() }
                                    if (ev == null) {
                                        // appui long sans bouger : réglages rapides
                                        longDone = true
                                        if (longPress()) { sim.longPressed(); view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS) }
                                        continue
                                    }
                                    val ch = ev.changes.firstOrNull { it.id == down.id } ?: break
                                    // points intermédiaires d'un lot de mouvements (application occupée) : sans eux, la vitesse d'un lancer rapide serait lue comme nulle
                                    val hs = ch.historical
                                    for (i in hs.indices) { tracker.addPosition(hs[i].uptimeMillis, layerPos(hs[i].position)); nSamples++; gap = hs[i].uptimeMillis - prevT; prevT = hs[i].uptimeMillis }
                                    val pos = layerPos(ch.position)
                                    tracker.addPosition(ch.uptimeMillis, pos); nSamples++; gap = ch.uptimeMillis - prevT; prevT = ch.uptimeMillis
                                    if (!dragging && !longDone && (pos - start).getDistance() > slop) {
                                        dragging = true
                                        MascotProbe.drags++
                                        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                    }
                                    if (dragging || catching) sim.dragTo(pos.x, pos.y)
                                    ch.consume()
                                    if (!ch.pressed) {
                                        when {
                                            dragging || catching -> {
                                                val v = tracker.calculateVelocity(); sim.release(v.x, v.y, true)
                                                MascotProbe.throws++; MascotProbe.lastSpeed = hypot(v.x, v.y).toInt(); MascotProbe.samples = nSamples; MascotProbe.lastGapMs = gap
                                            }
                                            longDone -> sim.release(0f, 0f, false)
                                            else -> { MascotProbe.taps++; sim.tapBounce(); view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP); tap() }
                                        }
                                        break
                                    }
                                }
                            } finally {
                                if (sim.held) sim.release(0f, 0f, false)
                            }
                        }
                    },
            )
        }
    }
}

/** La fenêtre de dessin de la pelote couvre exactement la couche de l'application (même coin). */
private object MascotPopupPosition : PopupPositionProvider {
    override fun calculatePosition(anchorBounds: IntRect, windowSize: IntSize, layoutDirection: LayoutDirection, popupContentSize: IntSize): IntOffset =
        IntOffset(anchorBounds.left, anchorBounds.top)
}

/**
 * Fenêtre de dessin : ne prend ni le toucher (tout passe à l'application dessous) ni le focus, ne change rien aux gestes du système (retour par le bord),
 * ne se ferme ni par « retour » ni par un appui ailleurs ; protégée des captures comme l'application (mode Ninja).
 */
private val MASCOT_POPUP = PopupProperties(
    flags = WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
    inheritSecurePolicy = true,
    dismissOnBackPress = false,
    dismissOnClickOutside = false,
    excludeFromSystemGesture = false,
    usePlatformDefaultWidth = false,
)

/** Le nid de la barre d'onglets : un creux doux où la pelote se pose ; il s'éclaire quand la page est traduite et mesure son centre pour la pelote. */
@Composable
fun MascotNest(dock: MascotDock, lit: Boolean, modifier: Modifier = Modifier) {
    val cs = MaterialTheme.colorScheme
    val glow by animateFloatAsState(if (lit) 1f else 0f, tween(420), label = "nestGlow")
    Canvas(modifier.fillMaxSize().onGloballyPositioned { c -> val p = c.positionInRoot(); dock.measured(Offset(p.x + c.size.width / 2f, p.y + c.size.height / 2f)) }) {
        val r = size.minDimension / 2f
        if (r < 1f) return@Canvas
        drawCircle(Brush.radialGradient(listOf(Color.Black.copy(alpha = 0.30f), Color.Black.copy(alpha = 0.12f), Color.Transparent), center = center, radius = r), radius = r)
        drawCircle(Color.White.copy(alpha = 0.07f), radius = r * 0.93f, style = Stroke(r * 0.05f))
        if (glow > 0.01f) {
            drawCircle(cs.primary.copy(alpha = 0.45f * glow), radius = r * 0.93f, style = Stroke(r * 0.07f))
            drawCircle(Brush.radialGradient(listOf(cs.primary.copy(alpha = 0.22f * glow), Color.Transparent), center = center, radius = r), radius = r)
        }
    }
}

/**
 * Pelote décorative (accueil, en-têtes, bibliothèque vide, choix de la mascotte) : elle respire, cligne des yeux et regarde autour d'elle ; un appui la fait rire (petit secret).
 * [animated] faux : immobile (aperçus des réglages).
 */
@Composable
fun MascotFigure(size: Dp, kind: MascotKind, hue: Float, modifier: Modifier = Modifier, animated: Boolean = true, reduced: Boolean = false) {
    val painter = remember { MascotPainter() }
    val pal = remember(kind, hue) { mascotPalette(kind, hue) }
    val density = LocalDensity.current
    val px = with(density) { size.toPx() }
    // le dessin déborde un peu du corps (touffes, ombre) : le corps occupe 62 % de la boîte
    val R = px * 0.31f
    if (!animated) {
        val pose = remember { MascotPose() }
        Canvas(modifier.size(size)) { painter.paint(this, Offset(this.size.width / 2f, this.size.height * 0.53f), R, kind, pal, pose) }
        return
    }
    val sim = remember { MascotSim().apply { snapShown() } }
    val tick = remember { mutableLongStateOf(0L) }
    val red by rememberUpdatedState(reduced)
    val cx = remember { mutableFloatStateOf(0f) }; val cy = remember { mutableFloatStateOf(0f) }
    // dernier appui (horloge des images) : la pelote se tient tranquille (clignements, coups d'œil) et ne respire que quelques secondes après un appui,
    // pour ne pas faire redessiner l'écran en continu (elle est dessinée avec lui)
    val touchedAt = remember { longArrayOf(Long.MIN_VALUE / 4) }
    LaunchedEffect(sim) {
        var last = 0L
        var lastSig = 0L
        while (isActive) {
            val now = withFrameNanos { it }
            val dt = if (last == 0L) 1f / 30f else (now - last) / 1e9f
            last = now
            if (touchedAt[0] == 0L) touchedAt[0] = now
            val w = cx.floatValue; val h = cy.floatValue
            if (w <= 0f) { delay(50); continue }
            sim.unit = R; sim.reduced = red
            sim.quiet = now - touchedAt[0] > FIGURE_LIVELY_NS
            sim.step(dt, w, h, -1e6f, -1e6f, 1e6f, 1e6f, true, true, false, false, false, 0f, 0, 0)
            val sig = sim.pose.signature(sim.x, sim.y)
            if (sig != lastSig) { lastSig = sig; tick.longValue = now }
            val pause = when {
                sim.busy -> 0L
                red || sim.quiet -> (sim.nextBlinkIn * 1000f).toLong().coerceIn(16L, 250L)
                sim.asleep -> alignedPause(now, 120L)
                else -> alignedPause(now, 80L)
            }
            if (pause > 0L) delay(pause)
        }
    }
    Canvas(
        modifier.size(size)
            .onPlaced { cx.floatValue = it.size.width / 2f; cy.floatValue = it.size.height * 0.53f }
            .pointerInput(sim) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    touchedAt[0] = 0L      // l'horloge des images la remet à l'heure à l'image suivante
                    sim.tapBounce()
                    do { val e = awaitPointerEvent() } while (e.changes.any { it.pressed })
                }
            },
    ) {
        tick.longValue
        if (!sim.x.isNaN()) painter.paint(this, Offset(sim.x, sim.y), R, kind, pal, sim.pose)
    }
}

/**
 * La mascotte choisie dans les réglages, en illustration (immobile si les animations sont réduites ou si [animated] est faux ; absente si la mascotte des en-têtes est masquée).
 * [name] et [always] servent à l'aperçu des choix dans les réglages, qui montre chaque mascotte même masquée.
 */
@Composable
fun MascotPortrait(size: Dp, modifier: Modifier = Modifier, name: String? = null, always: Boolean = false, animated: Boolean = true) {
    val look = LocalLook.current
    if (!look.mascot && !always) return
    MascotFigure(size, MascotKind.of(name ?: look.mascotName), look.hue, modifier, animated = animated, reduced = look.reducedMotion)
}
