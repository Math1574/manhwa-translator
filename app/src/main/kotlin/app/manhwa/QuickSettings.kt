package app.manhwa

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import app.manhwa.core.SourceLang
import app.manhwa.core.TargetLang
import kotlinx.coroutines.launch
import java.util.Locale

/**
 * Réglages rapides de la lecture, ouverts par un appui long sur la mascotte (ou sur Original | Traduit en plein écran) : langue, taille du texte traduit, onomatopées et « Retraduire la page » ; en dessous, les outils de lecture (gomme, textes écartés).
 * Rien ne se lance tout seul : changer un réglage ne traduit rien ; seul « Retraduire la page » relance le travail sur la page ouverte.
 * Le panneau sort du nid de la mascotte (elle s'efface pendant qu'il est ouvert) et y retourne en se fermant. Un appui à côté, la croix, le retour, ou le panneau tiré vers le
 * bas (assez loin, ou d'un geste vif) le referment.
 */
@Composable
fun BoxScope.QuickSettings(graph: AppGraph, onClose: () -> Unit) {
    val c = graph.controller
    val store = graph.settingsStore
    val s = store.settings
    val cs = MaterialTheme.colorScheme
    val m = LocalMatter.current
    val motion = LocalMotion.current
    val haptics = rememberHaptics()
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val scrimSource = remember { MutableInteractionSource() }
    val maxHeight = (LocalConfiguration.current.screenHeightDp * 0.74f).dp
    val shape = Forms.sheet
    val appear = remember { Animatable(0f) }
    val drag = remember { Animatable(0f) }
    var sheetH by remember { mutableFloatStateOf(1f) }
    var closing by remember { mutableStateOf(false) }
    var armed by remember { mutableStateOf(false) }
    // origine : le nid de la mascotte (en bas à droite) ; en plein écran, l'interrupteur Original | Traduit (en bas au milieu)
    val origin = if (c.fullscreen) TransformOrigin(0.5f, 1f) else TransformOrigin(0.9f, 1f)
    fun close(velocity: Float = 0f) {
        if (closing) return
        closing = true
        scope.launch {
            // tiré vers le bas : il continue sa course en s'effaçant ; sinon il rentre dans le nid
            if (velocity > 0f || drag.value > 0f) launch { drag.animateTo(sheetH, motion.exit(), velocity) }
            appear.animateTo(0f, motion.exit())
            onClose()
        }
    }
    LaunchedEffect(Unit) { appear.animateTo(1f, motion.sheet()) }
    BackHandler(enabled = !closing) { close() }
    // voile sur la page : un appui à côté du panneau le referme
    Box(
        Modifier.fillMaxSize()
            .drawBehind {
                val pull = (drag.value / sheetH.coerceAtLeast(1f)).coerceIn(0f, 1f)
                drawRect(Color.Black.copy(alpha = 0.5f * appear.value.coerceIn(0f, 1f) * (1f - pull)))
            }
            .clickable(interactionSource = scrimSource, indication = null) { close() },
    )
    // pâte opaque (la page de lecture ne transparaît pas) ; le panneau garde ses appuis : ils n'atteignent pas le voile
    Box(
        Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(horizontal = 10.dp, vertical = 12.dp)
            .onPlaced { sheetH = it.size.height.toFloat() }
            .graphicsLayer {
                val a = appear.value
                alpha = a.coerceIn(0f, 1f)
                val from = motion.startScale(0.5f)
                val sc = from + (1f - from) * a
                scaleX = sc; scaleY = sc
                transformOrigin = origin
                translationY = drag.value
            }
            .pate(m, shape, Pate.FLOATING)
            // fond assombri dessiné dans la forme (pas de découpage selon les coins continus : il serait recalculé à chaque image de l'ouverture)
            .drawWithCache {
                val outline = shape.createOutline(size, layoutDirection, this)
                val veil = cs.background.copy(alpha = 0.55f)
                onDrawBehind { drawOutline(outline, veil) }
            }
            .pointerInput(Unit) { detectTapGestures { } },
    ) {
        // le contenu qui défile est découpé par un rectangle arrondi (découpage direct par la carte graphique), juste à l'intérieur des coins du panneau
        Column(Modifier.clip(RoundedCornerShape(26.dp)).heightIn(max = maxHeight).verticalScroll(rememberScrollState()).padding(start = 14.dp, end = 14.dp, bottom = 14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            // poignée et titre : on tire vers le bas pour fermer (le panneau suit le doigt ; vers le haut il résiste)
            Column(
                Modifier.fillMaxWidth().draggable(
                    orientation = Orientation.Vertical,
                    state = rememberDraggableState { d ->
                        val next = drag.value + d
                        val v = if (next < 0f) drag.value + d * 0.25f else next
                        scope.launch { drag.snapTo(v.coerceAtLeast(-with(density) { 28.dp.toPx() })) }
                        val past = v > sheetH * 0.28f
                        if (past != armed) { armed = past; if (past) haptics.threshold() }
                    },
                    onDragStopped = { v ->
                        if (drag.value > sheetH * 0.28f || v > 1400f) close(v.coerceAtLeast(0f))
                        else { armed = false; drag.animateTo(0f, motion.release()) }
                    },
                ),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(
                    Modifier.padding(top = 9.dp, bottom = 2.dp).width(38.dp).height(5.dp).drawBehind {
                        drawRoundRect(Color.White.copy(alpha = if (armed) 0.55f else 0.25f), cornerRadius = CornerRadius(size.height / 2f))
                    },
                )
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("Réglages rapides", Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
                    MochiIconButton(Icons.Filled.Close, "Fermer les réglages rapides", { close() }, tint = cs.onSurfaceVariant)
                }
            }
            SubTitle("Langue du texte à traduire")
            ChipGrid(SourceLang.values().map { it to sourceNames.getValue(it) }, s.source) { l -> store.update { it.copy(source = l) } }
            SubTitle("Traduire vers")
            ChipGrid(TargetLang.values().map { it to targetNames.getValue(it) }, s.target, columns = TargetLang.values().size, compact = true) { l -> store.update { it.copy(target = l) } }
            SliderHeader("Taille du texte traduit", "${String.format(Locale.FRANCE, "%.1f", s.textScale)}×")
            MochiSlider(s.textScale, { v -> store.update { it.copy(textScale = v) } }, valueRange = 0.5f..2f, label = { String.format(Locale.FRANCE, "%.1f×", it) })
            SwitchRow("Traduire les onomatopées", "Désactivé : CRACK, BOOM… restent tels quels.", s.translateSfx) { v -> store.update { it.copy(translateSfx = v) } }
            val canRetranslate = c.translateOn && c.active
            PrimaryButton("Retraduire la page", { c.start(force = true); close() }, Modifier.fillMaxWidth(), enabled = canRetranslate)
            Hint(if (canRetranslate) "« Retraduire la page » applique ces choix à la page ouverte." else "Touchez d'abord la mascotte pour traduire la page.")
            SectionLabel("Outils de lecture")
            SwitchRow("Gomme à traductions", "Un appui sur une traduction la supprime (« Annuler » reste proposé 3 secondes). Se coupe en changeant de page.", c.eraser, enabled = canRetranslate || c.eraser) { v -> c.switchEraser(v); if (v) close() }
            SoftDivider()
            SwitchRow("Textes écartés", "Entoure ce que l'application a laissé de côté : un appui sur un cadre le traduit. Se coupe en changeant de page.", c.discardMode, enabled = canRetranslate || c.discardMode) { v -> c.switchDiscard(v); if (v) close() }
        }
    }
}
