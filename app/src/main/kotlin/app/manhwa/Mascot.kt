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
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

/*
 * La mascotte de Manhwa Translator : un petit « mochi », créature toute ronde et moelleuse dessinée en vecteurs (aucune image) pour que tout son corps se déforme.
 * Deux formes au choix : Mochi (dôme plein, assise large) et Gelée (goutte translucide et brillante, avec des bulles). Yeux perles, joues roses, petite bouche.
 *
 * Sa couleur dit l'état de la page : blanche comme un mochi de riz pour l'original, elle prend la couleur d'accent quand la page est traduite (fondu de couleur).
 * Pendant le travail, elle se concentre et lit en saccades ; à la fin du premier passage d'une page, un petit saut et quelques étincelles. On peut l'attraper,
 * la tirer, la lancer : elle rebondit sur les bords en s'écrasant, ralentit, puis revient se poser au centre de son nid de la barre d'onglets avec une légère oscillation.
 * Pendant la lecture (barre rangée), elle flotte à sa place, plus petite et presque immobile ; sans rien faire, elle s'endort.
 */

/** Formes de la mascotte (identifiants des réglages : « mochi », « gelee » ; toute autre valeur, dont les anciennes mascottes, donne le mochi). */
enum class MascotKind {
    MOCHI, GELEE;

    companion object {
        fun of(id: String?): MascotKind = if (id == "gelee") GELEE else MOCHI
    }
}

/** Couleurs d'une mascotte : blanche (page originale) ou à la couleur d'accent (page traduite). */
class MascotPalette(val light: Color, val base: Color, val deep: Color, val glow: Color, val eye: Color, val blush: Color, val shade: Color, val mouth: Color)

private fun hsv(h: Float, s: Float, v: Float, a: Float = 1f): Color =
    Color.hsv(((h % 360f) + 360f) % 360f, s.coerceIn(0f, 1f), v.coerceIn(0f, 1f), a.coerceIn(0f, 1f))

fun mascotPalette(hue: Float, lit: Boolean): MascotPalette =
    if (lit) MascotPalette(
        light = hsv(hue + 6, .10f, 1f), base = hsv(hue, .34f, .97f), deep = hsv(hue + 12, .58f, .74f), glow = hsv(hue - 18, .30f, 1f),
        eye = hsv(hue + 22, .55f, .12f), blush = hsv(338f, .50f, 1f), shade = hsv(hue + 20, .70f, .30f), mouth = hsv(340f, .45f, .55f),
    ) else MascotPalette(
        light = hsv(40f, .02f, 1f), base = hsv(35f, .06f, .97f), deep = hsv(hue + 10, .16f, .80f), glow = hsv(30f, .05f, 1f),
        eye = hsv(hue + 22, .45f, .14f), blush = hsv(345f, .40f, 1f), shade = hsv(hue + 20, .40f, .35f), mouth = hsv(345f, .40f, .55f),
    )

/** Expressions du visage. */
enum class MascotMood { NEUTRAL, HAPPY, SQUINT, WIDE, DIZZY, SLEEP, FOCUS }

/** Pose d'une image : tout ce qui varie d'une image à l'autre (rien n'est alloué pendant l'animation). */
class MascotPose {
    /** Horloge des petits mouvements (spirales du tournis, « z » du sommeil) : arrêtée quand la mascotte se tient tranquille. */
    var t = 0f
    var breath = 0f
    var stretch = 0f; var stretchAngle = 0f
    var jelly = 0f; var jellyAngle = 90f
    /** Balancement du corps (degrés, inertie : il penche dans les virages et ballotte) et affaissement (sommeil, lecture ; négatif : elle se grandit, contente). */
    var swing = 0f; var droop = 0f
    var lookX = 0f; var lookY = 0f
    var blink = 0f
    var mood = MascotMood.NEUTRAL
    var mouth = 0f
    /** Couleur : 0 = blanche (page originale), 1 = couleur d'accent (page traduite). */
    var lit = 0f
    /** Étincelles de fin de traduction (0 → 1 ; −1 : aucune). */
    var sparkle = -1f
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
        h = h * 31 + mood.ordinal; h = h * 31 + q(mouth); h = h * 31 + q(lit, 256f); h = h * 31 + q(sparkle, 128f)
        h = h * 31 + q(lift); h = h * 31 + q(scale); h = h * 31 + q(zs)
        if (mood == MascotMood.DIZZY || zs > 0.01f) h = h * 31 + q(t, 30f)
        return h
    }

    private fun q(v: Float, k: Float = 512f): Int = (v * k).roundToInt()
}

private val White = Color.White
private const val TAU = (2 * PI).toFloat()

/** Les couleurs d'une peau (blanche ou colorée) en dégradés prêts à peindre, recréés seulement quand la taille, la forme ou la teinte changent. */
private class MascotSkin(val pal: MascotPalette, R: Float, top: Float, bottom: Float, translucent: Boolean) {
    private val a = if (translucent) 0.86f else 1f
    /** volume : lumière en haut à gauche, couleur, puis plus sombre vers le bas à droite */
    val body = Brush.radialGradient(0f to pal.light.copy(alpha = a), 0.45f to pal.base.copy(alpha = a), 1f to pal.deep.copy(alpha = a), center = Offset(-R * 0.34f, top + R * 0.44f), radius = R * 1.75f)
    /** le bas du corps, dans son ombre */
    val bottomShade = Brush.verticalGradient(listOf(pal.deep.copy(alpha = 0f), pal.deep.copy(alpha = 0.30f)), startY = bottom - R * 0.75f, endY = bottom)
    /** lumière qui traverse le bas (matière tendre, un peu translucide) */
    val glow = spot(pal.glow, if (translucent) 0.55f else 0.38f, R * 0.85f)
    val litSide = spot(pal.light, 0.22f, R * 0.75f)
    val shadeSide = spot(pal.deep, 0.22f, R * 0.55f)
    val core = spot(pal.light, 0.35f, R * 0.55f)
    val blush = spot(pal.blush, 0.95f, R * 0.15f)
    val blushHappy = spot(pal.blush, 1f, R * 0.18f)
    val shadow = spot(pal.shade, if (translucent) 0.36f else 0.42f, R * 0.95f)
}

/** Tache douce : dégradé radial (opaque au centre, transparent au bord), aplati et tourné au dessin. */
private fun spot(color: Color, alpha: Float, r: Float): Brush =
    Brush.radialGradient(0f to color.copy(alpha = alpha), 0.45f to color.copy(alpha = alpha * 0.55f), 1f to color.copy(alpha = 0f), center = Offset.Zero, radius = r)

/**
 * Dessine une mascotte. Chemin du corps et dégradés préparés une fois pour une taille, une forme et une teinte : rien n'est alloué d'une image à l'autre.
 * Tout est dessiné dans le repère du corps (origine au milieu, entre son sommet et son assise), auquel s'appliquent les déformations : étirement selon la vitesse,
 * gelée au choc ou à l'appui, respiration et balancement depuis l'assise.
 */
class MascotPainter {
    private val body = Path(); private val tmp = Path()
    private val pts = FloatArray(128)
    private var cacheR = -1f; private var cacheKind: MascotKind? = null; private var cacheHue = Float.NaN
    private var top = 0f; private var bottom = 0f; private var faceY = 0f
    private lateinit var white: MascotSkin; private lateinit var colored: MascotSkin
    private lateinit var gloss: Brush; private lateinit var streak: Brush
    private var eyeStroke = Stroke(1f); private var thinStroke = Stroke(1f); private var mouthStroke = Stroke(1f); private var zStroke = Stroke(1f); private var bubbleStroke = Stroke(1f)

    private fun prepare(R: Float, kind: MascotKind, hue: Float) {
        if (R == cacheR && kind == cacheKind && hue == cacheHue) return
        cacheR = R; cacheKind = kind; cacheHue = hue
        buildBody(R, kind)
        val translucent = kind == MascotKind.GELEE
        white = MascotSkin(mascotPalette(hue, false), R, top, bottom, translucent)
        colored = MascotSkin(mascotPalette(hue, true), R, top, bottom, translucent)
        gloss = spot(White, if (translucent) 0.95f else 0.70f, R * 0.36f)
        streak = spot(White, 0.55f, R * 0.10f)
        eyeStroke = Stroke(R * 0.055f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        thinStroke = Stroke(R * 0.045f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        mouthStroke = Stroke(R * 0.042f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        zStroke = Stroke(R * 0.035f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        bubbleStroke = Stroke(max(1f, R * 0.025f))
    }

    /**
     * Contour : superellipse à deux moitiés (haut plus rond, bas plus carré : l'assise d'un mochi), lissée en courbes par les milieux.
     * Le corps est recentré entre son sommet et son assise : posée au centre de son nid, la mascotte y est vraiment au milieu.
     */
    private fun buildBody(R: Float, kind: MascotKind) {
        val n = 64
        val gel = kind == MascotKind.GELEE
        val w = if (gel) 1.04f else 1.08f
        val ht = if (gel) 1.00f else 0.94f; val hb = if (gel) 0.80f else 0.78f
        val nt = if (gel) 2.0f else 2.15f; val nb = if (gel) 2.7f else 2.9f
        var minY = 0f; var maxY = 0f
        for (i in 0 until n) {
            val a = i * TAU / n
            val ca = cos(a); val sa = sin(a)
            val e = 2f / (if (sa < 0f) nt else nb)
            val x = w * abs(ca).pow(e) * (if (ca < 0f) -1f else 1f)
            var y = (if (sa < 0f) ht else hb) * abs(sa).pow(e) * (if (sa < 0f) -1f else 1f)
            if (gel && sa < 0f) y += 0.07f * sin(2f * a + 0.6f) * abs(sa)      // sommet de gelée qui penche un peu
            pts[i * 2] = x * R; pts[i * 2 + 1] = y * R
            minY = min(minY, y * R); maxY = max(maxY, y * R)
        }
        val off = -(minY + maxY) / 2f
        for (i in 0 until n) pts[i * 2 + 1] += off
        top = minY + off; bottom = maxY + off
        faceY = R * (if (gel) -0.02f else 0.02f) + off
        body.reset()
        body.moveTo((pts[(n - 1) * 2] + pts[0]) / 2f, (pts[(n - 1) * 2 + 1] + pts[1]) / 2f)
        for (i in 0 until n) {
            val j = (i + 1) % n
            body.quadraticTo(pts[i * 2], pts[i * 2 + 1], (pts[i * 2] + pts[j * 2]) / 2f, (pts[i * 2 + 1] + pts[j * 2 + 1]) / 2f)
        }
        body.close()
    }

    /** Tache douce centrée en ([cx], [cy]), de demi-axes [rx] × [ry], tournée de [rot] degrés ([brush] : tache de rayon [rx]). */
    private fun DrawScope.drawSpot(brush: Brush, cx: Float, cy: Float, rx: Float, ry: Float, rot: Float = 0f, alpha: Float = 1f) {
        val cv = drawContext.canvas
        cv.save(); cv.translate(cx, cy)
        if (rot != 0f) cv.rotate(rot)
        cv.scale(1f, ry / rx)
        drawCircle(brush, radius = rx, center = Offset.Zero, alpha = alpha)
        cv.restore()
    }

    /** Une peau : corps, ombre du bas, lumière qui le traverse, côté éclairé et côté à l'ombre (dans le contour). */
    private fun DrawScope.drawSkin(s: MascotSkin, R: Float, alpha: Float, translucent: Boolean) {
        drawPath(body, s.body, alpha = alpha)
        val cv = drawContext.canvas
        cv.save()
        cv.clipPath(body, ClipOp.Intersect)
        drawRect(s.bottomShade, topLeft = Offset(-R * 1.3f, bottom - R * 0.8f), size = Size(R * 2.6f, R * 0.9f), alpha = alpha)
        drawSpot(s.glow, 0f, bottom + R * 0.05f, R * 0.85f, R * 0.42f, alpha = alpha)
        if (translucent) drawSpot(s.core, R * 0.05f, faceY + R * 0.10f, R * 0.55f, R * 0.55f, alpha = alpha)
        drawSpot(s.litSide, -R * 0.55f, top + R * 0.60f, R * 0.75f, R * 0.65f, alpha = alpha)
        drawSpot(s.shadeSide, R * 0.85f, faceY + R * 0.25f, R * 0.55f, R * 0.80f, alpha = alpha)
        cv.restore()
    }

    fun paint(ds: DrawScope, center: Offset, R: Float, kind: MascotKind, hue: Float, p: MascotPose) = with(ds) {
        if (R <= 1f || p.scale <= 0.01f) return@with
        prepare(R, kind, hue)
        val translucent = kind == MascotKind.GELEE
        val lit = p.lit.coerceIn(0f, 1f)
        val skin = if (lit >= 0.5f) colored else white
        val cv = drawContext.canvas
        cv.save()
        cv.translate(center.x, center.y)
        if (p.scale != 1f) cv.scale(p.scale, p.scale)
        // ombre posée (non déformée) : plus petite et plus pâle quand la mascotte est en l'air
        val sy = bottom + R * (0.06f + p.lift * 0.25f)
        drawSpot(skin.shadow, 0f, sy, R * 0.95f * (1f - p.lift * 0.25f), R * 0.17f, alpha = 1f - p.lift * 0.55f)
        // déformations : étirement le long de la vitesse, gelée le long d'un choc ou de l'appui ; puis, depuis l'assise : balancement, affaissement, respiration
        if (p.stretch > 0.001f) { cv.rotate(p.stretchAngle); cv.scale(1f + p.stretch, 1f / (1f + p.stretch)); cv.rotate(-p.stretchAngle) }
        if (abs(p.jelly) > 0.001f) { val j = p.jelly.coerceIn(-0.42f, 0.55f); cv.rotate(p.jellyAngle); cv.scale(1f + j, 1f / (1f + j)); cv.rotate(-p.jellyAngle) }
        cv.translate(0f, bottom)
        if (p.swing != 0f) cv.rotate((p.swing * 0.35f).coerceIn(-12f, 12f))
        val sag = p.droop * 0.004f
        if (sag != 0f || p.breath != 0f) cv.scale(1f + sag - 0.012f * p.breath, 1f - sag + 0.024f * p.breath)
        cv.translate(0f, -bottom)

        // corps : peau blanche, puis peau colorée par-dessus pendant le fondu (et seule une fois la page traduite)
        if (lit < 0.999f) drawSkin(white, R, 1f, translucent)
        if (lit > 0.001f) drawSkin(colored, R, lit, translucent)
        if (translucent) {
            // bulles prises dans la gelée
            cv.save(); cv.clipPath(body, ClipOp.Intersect)
            bubble(R, -0.55f, 0.35f, 0.13f); bubble(R, 0.62f, 0.22f, 0.09f); bubble(R, 0.30f, 0.60f, 0.06f); bubble(R, -0.20f, -0.62f, 0.05f); bubble(R, 0.72f, -0.30f, 0.04f)
            cv.restore()
        }
        // reflets : grande tache douce en haut à gauche, petit éclat net ; la gelée a en plus un reflet le long du flanc
        drawSpot(gloss, -R * 0.42f, top * 0.62f, R * 0.36f, R * 0.20f, rot = -28f)
        drawOval(White.copy(alpha = 0.85f), topLeft = Offset(-R * 0.64f, top * 0.50f - R * 0.045f), size = Size(R * 0.12f, R * 0.09f))
        if (translucent) drawSpot(streak, R * 0.55f, top * 0.30f, R * 0.10f, R * 0.30f, rot = 20f)

        drawFace(this, R, kind, skin, p)
        if (p.sparkle in 0f..1f) drawSparkles(this, R, p.sparkle)
        if (p.zs > 0.01f) drawZ(this, R, p.t, p.zs)
        cv.restore()
    }

    private fun DrawScope.bubble(R: Float, bx: Float, by: Float, br: Float) {
        val cx = R * bx; val cy = R * by + (faceY - R * -0.02f)
        drawCircle(White.copy(alpha = 0.55f), radius = R * br, center = Offset(cx, cy), style = bubbleStroke)
        drawCircle(White.copy(alpha = 0.80f), radius = R * br * 0.28f, center = Offset(cx - R * br * 0.35f, cy - R * br * 0.35f))
    }

    private fun drawFace(ds: DrawScope, R: Float, kind: MascotKind, s: MascotSkin, p: MascotPose) = with(ds) {
        val ex = R * (if (kind == MascotKind.GELEE) 0.34f else 0.36f)
        val fy = faceY
        val happy = p.mood == MascotMood.HAPPY
        // joues
        val bx = ex + R * 0.17f; val by = fy + R * 0.20f
        drawSpot(if (happy) s.blushHappy else s.blush, -bx, by, R * (if (happy) 0.18f else 0.15f), R * (if (happy) 0.11f else 0.095f))
        drawSpot(if (happy) s.blushHappy else s.blush, bx, by, R * (if (happy) 0.18f else 0.15f), R * (if (happy) 0.11f else 0.095f))
        drawEye(this, -ex, fy, R, s.pal, p, -1f)
        drawEye(this, ex, fy, R, s.pal, p, 1f)
        // bouche
        val my = fy + R * 0.12f
        when {
            p.mouth > 0.05f -> {   // surprise : petite bouche ronde
                val h = R * (0.05f + 0.07f * p.mouth.coerceAtMost(1f))
                drawOval(s.pal.mouth, topLeft = Offset(-R * 0.055f, my - R * 0.01f), size = Size(R * 0.11f, h))
            }
            happy -> {             // rire : bouche ouverte
                tmp.reset(); tmp.moveTo(-R * 0.12f, my - R * 0.01f); tmp.quadraticTo(0f, my + R * 0.22f, R * 0.12f, my - R * 0.01f); tmp.close()
                drawPath(tmp, s.pal.mouth)
            }
            p.mood == MascotMood.SLEEP -> drawLine(s.pal.eye, Offset(-R * 0.04f, my + R * 0.02f), Offset(R * 0.04f, my + R * 0.02f), strokeWidth = R * 0.035f, cap = StrokeCap.Round)
            else -> {
                val w = R * (if (p.mood == MascotMood.FOCUS) 0.06f else 0.09f)
                tmp.reset(); tmp.moveTo(-w, my); tmp.quadraticTo(0f, my + R * (if (p.mood == MascotMood.FOCUS) 0.04f else 0.10f), w, my)
                drawPath(tmp, s.pal.eye, style = mouthStroke)
            }
        }
    }

    private fun drawEye(ds: DrawScope, x: Float, y: Float, R: Float, pal: MascotPalette, p: MascotPose, side: Float) = with(ds) {
        val ex = x + p.lookX * R * 0.05f; val ey = y + p.lookY * R * 0.04f
        val er = R * 0.105f
        when {
            p.mood == MascotMood.HAPPY -> {          // yeux rieurs ^ ^
                tmp.reset(); tmp.moveTo(ex - er, ey + er * 0.3f); tmp.quadraticTo(ex, ey - er * 1.1f, ex + er, ey + er * 0.3f)
                drawPath(tmp, pal.eye, style = eyeStroke)
            }
            p.mood == MascotMood.SLEEP || p.blink > 0.85f -> {   // fermés en arc
                tmp.reset(); tmp.moveTo(ex - er, ey); tmp.quadraticTo(ex, ey + er * 0.9f, ex + er, ey)
                drawPath(tmp, pal.eye, style = thinStroke)
            }
            p.mood == MascotMood.SQUINT -> {          // « > < »
                val d = -side
                tmp.reset(); tmp.moveTo(ex - d * er * 0.85f, ey - er * 0.75f); tmp.lineTo(ex + d * er * 0.65f, ey); tmp.lineTo(ex - d * er * 0.85f, ey + er * 0.75f)
                drawPath(tmp, pal.eye, style = eyeStroke)
            }
            p.mood == MascotMood.DIZZY -> {           // spirales
                tmp.reset()
                val n = 36
                for (i in 0..n) {
                    val k = i / n.toFloat(); val a = k * 2.2f * TAU + p.t * 6f * -side; val r = er * 1.15f * k
                    val px = ex + cos(a) * r; val py = ey + sin(a) * r
                    if (i == 0) tmp.moveTo(px, py) else tmp.lineTo(px, py)
                }
                drawPath(tmp, pal.eye, style = thinStroke)
            }
            else -> {                                  // yeux perles, avec leurs reflets
                var rx = er; var ry = er * 1.12f
                if (p.mood == MascotMood.WIDE) { rx = er * 1.25f; ry = er * 1.45f }
                if (p.mood == MascotMood.FOCUS) ry *= 0.82f
                ry *= (1f - p.blink).coerceIn(0.08f, 1f)
                drawOval(pal.eye, topLeft = Offset(ex - rx, ey - ry), size = Size(rx * 2f, ry * 2f))
                val k = (ry / (er * 1.12f)).coerceAtMost(1f)
                drawCircle(White.copy(alpha = 0.95f), radius = rx * 0.36f * min(1f, k + 0.2f), center = Offset(ex - rx * 0.32f + p.lookX * R * 0.01f, ey - ry * 0.38f))
                drawCircle(White.copy(alpha = 0.75f), radius = rx * 0.14f * min(1f, k + 0.2f), center = Offset(ex + rx * 0.34f, ey + ry * 0.36f))
            }
        }
    }

    /** Étincelles de la page traduite : trois petites étoiles qui éclosent l'une après l'autre autour du corps. */
    private fun drawSparkles(ds: DrawScope, R: Float, k: Float) = with(ds) {
        for (i in 0..2) {
            val local = ((k - i * 0.15f) / 0.7f).coerceIn(0f, 1f)
            if (local <= 0f || local >= 1f) continue
            val s = sin(PI.toFloat() * local)
            val x = R * (if (i == 0) 0.95f else if (i == 1) -1.05f else 0.70f)
            val y = top * (if (i == 0) 0.85f else if (i == 1) 0.55f else 1.15f)
            val r = R * (if (i == 0) 0.13f else if (i == 1) 0.09f else 0.07f) * s
            tmp.reset(); tmp.moveTo(x, y - r); tmp.quadraticTo(x, y, x + r, y); tmp.quadraticTo(x, y, x, y + r); tmp.quadraticTo(x, y, x - r, y); tmp.quadraticTo(x, y, x, y - r); tmp.close()
            drawPath(tmp, hsvSparkle.copy(alpha = 0.95f * s))
        }
    }

    private fun drawZ(ds: DrawScope, R: Float, t: Float, alpha: Float) = with(ds) {
        for (k in 0..1) {
            val dx = if (k == 0) 0.62f else 0.86f; val dy = if (k == 0) -0.05f else -0.32f; val sz = if (k == 0) 0.13f else 0.09f
            val zr = (t * 0.35f + k * 0.5f) % 1f
            val al = sin(PI.toFloat() * zr) * 0.8f * alpha
            val x = R * dx; val y = top + R * (dy - zr * 0.25f); val s2 = R * sz
            tmp.reset(); tmp.moveTo(x - s2, y - s2); tmp.lineTo(x + s2, y - s2); tmp.lineTo(x - s2, y + s2); tmp.lineTo(x + s2, y + s2)
            drawPath(tmp, White.copy(alpha = al), style = zStroke)
        }
    }

    private companion object {
        val hsvSparkle = Color(0xFFFFF8E8)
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
    /** Coup d'œil demandé par l'interface (un onglet choisi dans la barre) : vers la gauche ([glanceX] négatif) ou la droite, compté par [glances]. */
    @Volatile var glances = 0
        private set
    @Volatile var glanceX = 0f
        private set
    fun measured(c: Offset) { if (barShown) center = c }
    fun poke() { pokes++ }
    /** La mascotte jette un coup d'œil vers [dx] (−1 tout à gauche … 1 tout à droite) et frémit un peu : elle suit ce qu'on choisit dans la barre. */
    fun glance(dx: Float) { glanceX = dx.coerceIn(-1f, 1f); glances++ }
}

/** Ce que la mascotte observe de l'application, lu à chaque image (aucune recomposition). */
interface MascotFeed {
    /** À l'écran : pas en plein écran, ni sous un panneau qui la recouvrirait. */
    val visible: Boolean
    val barShown: Boolean
    /** La page est traduite (ou en cours de traduction) : la mascotte prend sa couleur. */
    val active: Boolean
    val running: Boolean
    /** Page ouverte (la grande réaction de fin n'est jouée qu'une fois par page). */
    val pageKey: Int
    /** Énergie gardée à chaque rebond (0..1), réglable. */
    val bounce: Float
    val pokes: Int
    /** Coups d'œil demandés par l'interface (compteur) et leur direction. */
    val glances: Int get() = 0
    val glanceX: Float get() = 0f
}

/**
 * Simulation de la mascotte : position et vitesse (px), vol libre avec rebonds, retour au nid, ressorts de déformation (gelée, étirement), balancement du corps,
 * couleur (page traduite), regard, clignements, humeur, sommeil. Pas de temps découpé (au plus 1/120 s) : stable même si une image tarde. Que des nombres : aucune allocation par image.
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
    /** Sens de la courbe du retour (−1, 1 ; 0 : à choisir) : la mascotte revient en arc, pas en ligne droite. */
    private var swoop = 0f
    // déformations et mouvements secondaires
    private var jelly = 0f; private var jellyV = 0f; private var jellyTarget = 0f; private var jellyAngle = 90f
    private var stX = 0f; private var stY = 0f
    private var swing = 0f; private var swingV = 0f; private var prevVx = Float.NaN; private var accX = 0f
    private var droop = 0f
    private var lookX = 0f; private var lookY = 0f; private var lookTX = 0f; private var lookTY = 0f; private var glanceT = 3f; private var glancing = false
    private var blinkT = 2.5f; private var blink = -1f
    private var breathPhase = 0f; private var breathAmp = 0f; private var clock = 0f; private var animClock = 0f
    // humeur passagère et états
    private var mood = MascotMood.NEUTRAL; private var moodT = 0f
    private var idle = 0f
    var asleep = false; private set
    private var shakeDir = 0f; private var shakes = 0; private var shakeT = 0f
    /** Couleur (0 : blanche, page originale ; 1 : couleur d'accent, page traduite) et étincelles de fin de traduction. */
    private var lit = 0f; private var sparkle = -1f
    private var lift = 0f
    var presence = 0f; private set
    private var presenceV = 0f
    private var wasRunning = false; private var wasActive = false; private var wasBar = true; private var started = false
    private var startedKey = 0; private var celebratedKey = 0; private var hasCelebrated = false
    private var seenPokes = 0
    private var seenGlances = 0
    /** Retours haptiques demandés par la simulation, joués par l'écran. */
    var hapticBounce = false
    var hapticDock = false
    /** Quelque chose bouge : images à pleine cadence. Sinon, l'écran espace les images (respiration lente, clignements). */
    var busy = true; private set
    /** Pendant la lecture (barre rangée), la mascotte se fait discrète : plus petite, presque immobile. */
    var calm = false; private set
    /**
     * Une traduction est en cours : la mascotte se concentre (ni respiration, ni balancement) et lit en saccades, des sauts d'yeux nets d'une image chacun ;
     * l'écran ne la redessine qu'à ces sauts et aux clignements, pour laisser le processeur et la carte graphique à la traduction.
     */
    var working = false; private set
    /** Mascotte décorative au calme (en-têtes, accueil) : ni respiration, ni balancement, clignements nets, et pas de sommeil ; elle regarde encore autour d'elle. */
    var quiet = false
    /**
     * Au repos : quelques secondes de respiration continue après qu'on l'a touchée (ou à son arrivée), puis seulement de temps en temps une grande inspiration
     * qui la fait ballotter un peu ; entre deux, seuls les yeux bougent (clignements, coups d'œil) et l'écran n'a rien à redessiner.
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

    /** Mascotte déjà à l'écran (mascottes décoratives) : pas de bulle qui gonfle à la première image. */
    fun snapShown() { presence = 1f; presenceV = 0f }

    /** La mascotte est loin de son nid ou file : un appui court la rattrape au lieu de déclencher la traduction. */
    val inFlight: Boolean get() = free || away

    /** Le doigt se pose sur la mascotte ([px], [py] : doigt, coordonnées de la couche). */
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
        // secouer de gauche à droite : au bout de six allers-retours rapprochés, la mascotte a le tournis
        val dir = if (px > fingerX + 2f) 1f else if (px < fingerX - 2f) -1f else shakeDir
        if (dir != 0f && dir != shakeDir) { if (shakeDir != 0f) shakes++; shakeDir = dir; shakeT = 0f }
        fingerX = px; fingerY = py
    }

    /** Le doigt se lève : lancer à la vitesse du geste (px/s), ou simple relâche. */
    fun release(velX: Float, velY: Float, throwIt: Boolean) {
        if (!held) return
        held = false; dragging = false; jellyTarget = 0f
        if (throwIt) {
            val sp = hypot(velX, velY); val cap = 450f * unit /* lancer très fort permis (×4 depuis le build 326) */; val k = if (sp > cap) cap / sp else 1f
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

    /** Appui long : la mascotte se tasse un peu plus, contente (les réglages rapides s'ouvrent). */
    fun longPressed() { jellyV -= 1.5f; jellyAngle = 90f; mood = MascotMood.HAPPY; moodT = 0.5f }

    private fun wake(startle: Boolean) {
        idle = 0f
        if (!asleep) return
        asleep = false
        if (startle) { jellyV += 2.4f; jellyAngle = 90f; mood = MascotMood.WIDE; moodT = 0.6f } else { jellyV += 1.0f; jellyAngle = 90f }
    }

    /**
     * Une image : [dtIn] en secondes (vrai temps écoulé, borné), nid ([tx], [ty]), limites de la couche (centre de la mascotte), et ce que la mascotte observe.
     */
    fun step(dtIn: Float, tx: Float, ty: Float, minX: Float, minY: Float, maxX: Float, maxY: Float, f: MascotFeed) =
        step(dtIn, tx, ty, minX, minY, maxX, maxY, f.visible, f.barShown, f.active, f.running, f.pageKey, f.pokes, f.glances, f.glanceX)

    fun step(
        dtIn: Float, tx: Float, ty: Float, minX: Float, minY: Float, maxX: Float, maxY: Float,
        visible: Boolean, barShown: Boolean, active: Boolean, running: Boolean, pageKey: Int, pokes: Int, glances: Int = 0, glanceX: Float = 0f,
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
        // un onglet choisi dans la barre : elle y jette un coup d'œil (saut net du regard) et frémit, puis revient à ses affaires
        if (glances != seenGlances) {
            seenGlances = glances
            if (visible && !held && !free && !asleep && !reduced) {
                lookTX = glanceX; lookTY = 0.3f; lookX = lookTX; lookY = lookTY
                glancing = true; glanceT = 1.1f
                jellyV += 0.9f; jellyAngle = 90f
            }
            wake(false)
        }

        // la barre se range : la mascotte décolle doucement et flotte ; elle revient sous elle : la mascotte s'y pose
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
                // premier passage de la page terminé : petit saut, yeux rieurs, étincelles
                hasCelebrated = true; celebratedKey = pageKey
                mood = MascotMood.HAPPY; moodT = 1.5f
                if (!held && !free && !reduced) vy -= (if (calm) 6f else 10f) * u
                if (!calm && !reduced) sparkle = 0f
                jellyV += if (reduced) 1f else 2.2f; jellyAngle = 90f
            } else { mood = MascotMood.HAPPY; moodT = 0.7f }   // pages suivantes de la même lecture : un sourire, sans sauter
            wake(false)
        }
        // la couleur arrive (page traduite) ou s'en va (retour à l'original) : petit frémissement de la gelée
        if (active != wasActive && visible && !held && !free) { jellyV += if (active) -1.4f else 1.0f; jellyAngle = 90f }
        wasRunning = running; wasActive = active

        // au repos depuis un moment (ni toucher, ni travail, ni lecture, ni sommeil) : une grande inspiration de temps en temps, qui la fait ballotter un peu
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
                swingV += if (sin(clock * 5.3f) > 0f) 90f else -90f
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
                    if (speed() < 10f * u || flightT > 2.4f) { free = false; homing = 0f }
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
                            // l'arc se creuse vers le milieu de l'écran (jamais contre un bord) ; à défaut, dans le sens où la mascotte tournait déjà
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

        // loin du nid, puis arrivée : la mascotte s'y tasse un peu (gelée le long de son mouvement) et l'écran donne un petit retour haptique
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

        // balancement du corps : il penche contre l'accélération, puis ballotte ; il s'affaisse quand la mascotte dort ou se fait discrète, se grandit quand elle est contente
        if (prevVx.isNaN()) prevVx = vx
        accX += (((vx - prevVx) / dt.coerceAtLeast(1e-3f)) - accX) * min(1f, dt * 12f); prevVx = vx
        val sway = if (reduced || calm || working || quiet || !breathing) 0f else sin(clock * 2.3f) * (if (asleep) 5f else 3f)
        val swT = (-accX / u * 0.25f).coerceIn(-28f, 28f) + sway
        val sdt = dt.coerceAtMost(1f / 30f)
        val sw = 14f; val sz = if (reduced) 1f else 0.30f
        swingV += ((swT - swing) * sw * sw - swingV * 2f * sz * sw) * sdt
        swing += swingV * sdt
        // les petits restes d'un mouvement se posent net : une mascotte immobile l'est vraiment (rien à redessiner)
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

        // discrète (lecture), au travail, au calme ou animations réduites : clignements nets, en une image, au lieu d'une petite animation
        val snap = (calm || working || reduced || quiet || !breathing) && !held && !free
        snapBlink = snap
        // clignements (pas en dormant)
        if (asleep) blink = -1f
        else if (blink >= 0f) { blink += dt / 0.16f; if (blink >= 1f) blink = -1f }
        else { blinkT -= dt; if (blinkT <= 0f) { blink = 0f; blinkT = (2.4f + (sin(clock * 2.1f) + 1f) * 1.8f) * (if (calm || working) 1.6f else 1f) } }

        // couleur : blanche pour l'original, couleur d'accent pour la page traduite (fondu d'une demi-seconde)
        val litT = if (active) 1f else 0f
        lit += (litT - lit) * min(1f, dt * 7f)
        if (abs(lit - litT) < 0.004f) lit = litT
        if (sparkle > -1f) { sparkle += dt / 0.9f; if (sparkle > 1f) sparkle = -1f }
        val liftT = if (held) 0.6f else if (free) 0.45f else if (calm) 0.3f else 0f
        lift += (liftT - lift) * min(1f, dt * 8f)
        if (abs(lift - liftT) < 0.004f) lift = liftT

        // respiration (lente et profonde en dormant ; arrêtée pendant la lecture et pendant le travail, où elle se concentre)
        val still = (calm || reduced || quiet || !breathing || (working && sp <= 0.6f * u && !held)) && shown != MascotMood.DIZZY && !asleep   // spirales et « z » tournent
        val bT = if (reduced || calm || working || quiet || bursts) 0f else if (asleep) 1.3f else 0.8f
        // au travail ou entre deux inspirations isolées : souffle coupé net (il repasse alors par le repos) ; ailleurs il s'installe ou s'éteint en douceur
        breathAmp = if ((working || bursts) && bT == 0f) 0f else breathAmp + (bT - breathAmp) * min(1f, dt * 2f)
        if (abs(breathAmp - bT) < 0.01f) breathAmp = bT
        breathPhase += dt * (if (asleep) 0.55f else 1f) * TAU / 3.4f
        if (!still) animClock += dt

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
        p.lit = lit; p.sparkle = sparkle
        p.lift = lift
        p.scale = presence
        p.zs = if (asleep && !calm && !reduced) 1f else 0f

        // pleine cadence seulement pour ce qui bouge vite et peu de temps (lancer, rebond, saut, couleur qui arrive, étincelles, clignement doux…) ; les mouvements
        // lents (respiration qui reprend, affaissement) se contentent de la cadence de repos, et rien ne dure pendant une traduction, où l'écran n'est redessiné qu'aux
        // sauts d'yeux
        busy = held || free || sp > 0.6f * u || abs(jellyV) > 0.05f || abs(jelly - jellyTarget) > 0.004f || stretch > 0.004f ||
            abs(swing - swT) > 1f || abs(presenceV) > 0.02f || abs(presence - pT) > 0.005f || (blink >= 0f && !snap) || lit != litT || sparkle > -1f ||
            lookX != lookTX || lookY != lookTY || lift != liftT || shown == MascotMood.DIZZY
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
        /** Secondes sans rien (ni toucher, ni traduction) avant que la mascotte s'endorme. */
        const val SLEEP_AFTER = 45f
        /** Secondes de respiration continue après un toucher de la mascotte (ou à son arrivée à l'écran). */
        const val LIVELY_S = 6f
        /** Durée d'une inspiration isolée (mascotte au repos depuis un moment). */
        const val BREATH_S = 2.6f
    }
}

// ---------------------------------------------------------------------------------------------------------------------------------------------------------------------------
// Écrans

/** Boîte de toucher de la mascotte de la barre d'onglets (le corps, rayon [MASCOT_BODY] de la boîte, y tient avec une petite marge). */
val MASCOT_SIZE: Dp = 58.dp
/** Rayon du corps de la mascotte de la barre, en fraction de [MASCOT_SIZE] : assez petite pour qu'on voie le bord de son nid tout autour. */
private const val MASCOT_BODY = 0.355f

/** Relevés pour les tests automatiques (écrits dans l'état par TestHooks) : la mascotte a-t-elle été saisie, glissée, lancée, touchée, et jusqu'où est-elle allée. */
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

/** Mascottes décoratives : durée (ns) pendant laquelle elles respirent après un appui, avant de se tenir de nouveau tranquilles. */
private const val FIGURE_LIVELY_NS = 8_000_000_000L

/**
 * Attente (ms) jusqu'au prochain multiple de [periodMs] de l'horloge des images : les mascottes à l'écran (barre et en-tête) se redessinent dans les mêmes images
 * au lieu d'en ajouter chacune à son rythme.
 */
private fun alignedPause(frameNanos: Long, periodMs: Long): Long = periodMs - (frameNanos / 1_000_000L) % periodMs

/**
 * La mascotte de la barre d'onglets, au-dessus de toute l'application : posée dans son nid, flottante quand la barre se range, cachée en plein écran et sous les panneaux.
 * Un appui court : [onTap] (Original | Traduit) ; un glissement la déplace ou la lance et ne déclenche jamais rien ; un appui long (0,3 s de plus que celui du système) :
 * [onLongPress] (vrai s'il a servi). Un appui court sur une mascotte en plein vol la rattrape sans rien déclencher. Seule la mascotte reçoit le toucher : le reste de la couche
 * laisse tout passer à la page. La position est appliquée par la couche graphique (ni recomposition ni nouvelle mise en page à chaque image).
 * [suspended] : clavier ouvert. La fenêtre de dessin est alors retirée sur-le-champ : insensible au toucher, elle se placerait au-dessus du clavier, et Android
 * refuse les appuis qui traversent la fenêtre d'une autre application pour l'atteindre (on ne pourrait plus taper).
 */
@Composable
@OptIn(ExperimentalComposeUiApi::class)
fun MascotLayer(
    dock: MascotDock, feed: MascotFeed, kind: MascotKind, hue: Float, reduced: Boolean, secure: Boolean, description: String, suspended: Boolean = false,
    onTap: () -> Unit, onLongPress: () -> Boolean,
) {
    val density = LocalDensity.current
    val view = LocalView.current
    val sim = remember { MascotSim() }
    val painter = remember { MascotPainter() }
    val tick = remember { mutableLongStateOf(0L) }
    val layerX = remember { mutableFloatStateOf(0f) }; val layerY = remember { mutableFloatStateOf(0f) }
    var shown by remember { mutableStateOf(false) }
    val geo = remember { FloatArray(4) }     // origine de la couche dans la racine (x, y), largeur, hauteur
    val boxW = remember { mutableIntStateOf(0) }; val boxH = remember { mutableIntStateOf(0) }
    val sizePx = with(density) { MASCOT_SIZE.toPx() }
    val marginPx = with(density) { 14.dp.toPx() }
    val R = sizePx * MASCOT_BODY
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
            // le corps est dessiné centré sur sa position : posée, la mascotte est au milieu exact de son nid
            val ty = if (d != null) d.y - geo[1] else h - marginPx - sizePx / 2f
            val m = R * 1.12f
            sim.step(dt, tx, ty, m, m, max(m, w - m), max(m, h - m), feed)
            val away = hypot(sim.x - tx, sim.y - ty).toInt()
            if (away > MascotProbe.maxAway) MascotProbe.maxAway = away
            if (sim.hapticBounce) { sim.hapticBounce = false; view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK) }
            if (sim.hapticDock) { sim.hapticDock = false; view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK) }
            val nowShown = sim.presence > 0.02f
            if (nowShown != shown) shown = nowShown
            if (!nowShown) { delay(150); continue }
            // position de la boîte de toucher (lue par sa couche) : écrite seulement si elle change, et pas du tout pendant qu'on tient la mascotte (le geste reste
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
        // [suspended] (clavier ouvert) : ni fenêtre de dessin ni boîte de toucher, tout de suite (sans attendre que la mascotte ait fini de s'effacer)
        if (shown && !suspended && boxW.intValue > 0 && boxH.intValue > 0) {
            // Le dessin vit dans une fenêtre à part, transparente et insensible au toucher, posée sur l'application : quand la mascotte respire, cligne ou lit,
            // seule cette fenêtre (vide hormis la mascotte) est redessinée, jamais la page web ni le reste de l'écran. Recréée si le mode Ninja change (protection des captures).
            key(secure) {
                Popup(popupPositionProvider = MascotPopupPosition, properties = MASCOT_POPUP) {
                    Canvas(Modifier.size(with(density) { boxW.intValue.toDp() }, with(density) { boxH.intValue.toDp() })) {
                        tick.longValue
                        if (!sim.x.isNaN()) painter.paint(this, Offset(sim.x, sim.y), R, kind, hue, sim.pose)
                    }
                }
            }
            // toucher et accessibilité : une boîte invisible qui suit la mascotte (elle ne bouge, et ne fait redessiner l'application, que quand la mascotte se déplace)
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
                            // une mascotte qui file ou revient de loin est rattrapée : l'appui court ne déclenche alors rien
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

/** La fenêtre de dessin de la mascotte couvre exactement la couche de l'application (même coin). */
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

/** Le nid de la barre d'onglets : un creux doux où la mascotte se pose ; il s'éclaire quand la page est traduite et mesure son centre pour la mascotte. */
@Composable
fun MascotNest(dock: MascotDock, lit: Boolean, modifier: Modifier = Modifier) {
    val cs = MaterialTheme.colorScheme
    val glow by animateFloatAsState(if (lit) 1f else 0f, tween(420), label = "nestGlow")
    Canvas(modifier.fillMaxSize().onGloballyPositioned { c -> val p = c.positionInRoot(); dock.measured(Offset(p.x + c.size.width / 2f, p.y + c.size.height / 2f)) }) {
        val r = size.minDimension / 2f
        if (r < 1f) return@Canvas
        // un creux dans la pâte de la barre : sombre vers le haut, un liseré de lumière en bas (comme le creux d'un interrupteur)
        drawCircle(Brush.radialGradient(listOf(Color.Black.copy(alpha = 0.34f), Color.Black.copy(alpha = 0.14f), Color.Transparent), center = Offset(center.x, center.y - r * 0.12f), radius = r), radius = r)
        drawArc(Color.White.copy(alpha = 0.10f), startAngle = 25f, sweepAngle = 130f, useCenter = false, topLeft = Offset(center.x - r * 0.93f, center.y - r * 0.93f), size = androidx.compose.ui.geometry.Size(r * 1.86f, r * 1.86f), style = Stroke(r * 0.05f, cap = StrokeCap.Round))
        drawArc(Color.Black.copy(alpha = 0.22f), startAngle = 205f, sweepAngle = 130f, useCenter = false, topLeft = Offset(center.x - r * 0.93f, center.y - r * 0.93f), size = androidx.compose.ui.geometry.Size(r * 1.86f, r * 1.86f), style = Stroke(r * 0.05f, cap = StrokeCap.Round))
        if (glow > 0.01f) {
            drawCircle(cs.primary.copy(alpha = 0.45f * glow), radius = r * 0.93f, style = Stroke(r * 0.07f))
            drawCircle(Brush.radialGradient(listOf(cs.primary.copy(alpha = 0.22f * glow), Color.Transparent), center = center, radius = r), radius = r)
        }
    }
}

/**
 * Mascotte décorative (accueil, en-têtes, bibliothèque vide, choix de la mascotte) : elle respire, cligne des yeux et regarde autour d'elle ; un appui la fait rire (petit secret).
 * [animated] faux : immobile (aperçus des réglages).
 */
@Composable
fun MascotFigure(size: Dp, kind: MascotKind, hue: Float, modifier: Modifier = Modifier, animated: Boolean = true, reduced: Boolean = false) {
    val painter = remember { MascotPainter() }
    val density = LocalDensity.current
    val px = with(density) { size.toPx() }
    // le corps occupe les deux tiers de la boîte : de la place autour pour l'ombre, les sauts et les étincelles ; décorative, elle est toujours en couleur
    val R = px * 0.31f
    if (!animated) {
        val pose = remember { MascotPose().apply { lit = 1f } }
        Canvas(modifier.size(size)) { painter.paint(this, Offset(this.size.width / 2f, this.size.height * 0.48f), R, kind, hue, pose) }
        return
    }
    val sim = remember { MascotSim().apply { snapShown() } }
    val tick = remember { mutableLongStateOf(0L) }
    val red by rememberUpdatedState(reduced)
    val cx = remember { mutableFloatStateOf(0f) }; val cy = remember { mutableFloatStateOf(0f) }
    // dernier appui (horloge des images) : la mascotte se tient tranquille (clignements, coups d'œil) et ne respire que quelques secondes après un appui,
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
            sim.step(dt, w, h, -1e6f, -1e6f, 1e6f, 1e6f, true, true, false, false, 0, 0)
            sim.pose.lit = 1f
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
            .onPlaced { cx.floatValue = it.size.width / 2f; cy.floatValue = it.size.height * 0.48f }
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
        if (!sim.x.isNaN()) painter.paint(this, Offset(sim.x, sim.y), R, kind, hue, sim.pose)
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
