package app.manhwa

import android.os.Build
import android.os.Debug
import android.os.Handler
import android.os.HandlerThread
import android.os.Looper
import android.os.SystemClock
import android.view.FrameMetrics
import android.view.Window
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.roundToInt

/** Génération du modèle de traduction en cours (toutes origines : pages, synopsis, relecture d'image) : pour la mesure de fluidité. */
object LlmActivity {
    private val depth = AtomicInteger()
    @Volatile var since: Long = 0L
        private set
    val busy: Boolean get() = since != 0L
    fun begin() { if (depth.incrementAndGet() == 1) since = SystemClock.uptimeMillis() }
    fun end() { if (depth.decrementAndGet() <= 0) { depth.set(0); since = 0L } }
}

/** Compteurs de travail pour la mesure de fluidité. */
object WorkCounters {
    /** Envois de traductions à la page web (morceaux de script). */
    val overlays = AtomicInteger()
}

/**
 * Fluidité de l'écran pendant le travail, notée au journal (« fluidite », une ligne par tranche de 5 s tant qu'une traduction tourne et 15 s après) : de quoi dire,
 * sur le téléphone, ce qui fait saccader.
 *
 * - Images de l'écran (FrameMetrics, celles que l'application dessine : page web, mascotte, boutons) : nombre, en retard sur leur échéance, lentes (> 50 ms), figées
 *   (> 250 ms), et le détail de la pire (attente avant de commencer, gestes, animations, mise en page, dessin, synchronisation, envoi au GPU, échange, temps du GPU) ;
 *   les mêmes comptes pendant que le modèle génère, pour comparer.
 * - Fil principal : une demande lui est postée toutes les 50 ms ; s'il ne l'a pas servie après 120 ms, sa pile est relevée, et le blocage noté s'il dépasse 150 ms
 *   (au plus les 3 plus longs par tranche). Une pile dans nSyncAndDrawFrame veut dire que l'écran attend le GPU ; ailleurs, que le fil principal est occupé.
 * - Travail en cours pendant la tranche (ms) : modèle, lecture du texte, traduction (attente du modèle comprise), dessin des pages ; envois à la page web ;
 *   ramasse-miettes (nombre, temps bloquant) ; priorité du modèle sur le GPU.
 *
 * Coût : un message toutes les 50 ms au fil principal et un relevé par image, seulement pendant le travail (sinon un coup d'œil par seconde).
 */
class SmoothnessMonitor(
    private val journal: TranslationJournal,
    /** Nombre de pages en lecture du texte, en traduction, en dessin. */
    private val stages: () -> IntArray,
    /** Une traduction est-elle en cours ? */
    private val working: () -> Boolean,
) {
    private val thread = HandlerThread("mt-fluidite").apply { start() }
    private val h = Handler(thread.looper)
    private val main = Handler(Looper.getMainLooper())
    @Volatile private var window: Window? = null
    @Volatile private var watchingNow = false
    private val listener = Window.OnFrameMetricsAvailableListener { _, fm, dropped -> onFrame(fm, dropped) }

    // tranche en cours (fil mt-fluidite seulement)
    private var winStart = 0L
    private var frames = 0; private var late = 0; private var slow = 0; private var frozen = 0; private var gpuLong = 0; private var lost = 0
    private var framesLlm = 0; private var lateLlm = 0
    private var worst = 0.0; private var worstDetail = ""
    private var msWatched = 0L; private var msLlm = 0L; private var msReading = 0L; private var msTranslating = 0L; private var msDrawing = 0L
    private var overlays0 = 0; private var gc0 = 0L; private var gcBlock0 = 0L
    private val blocks = ArrayList<Pair<Long, String>>()
    private var lastTick = 0L; private var lastWork = 0L
    // fil principal
    @Volatile private var pingAt = 0L
    @Volatile private var pongAt = 0L
    private var pendingStack: String? = null
    private val pong = Runnable { pongAt = SystemClock.uptimeMillis() }

    /** Fenêtre de l'activité au premier plan (onResume) ; [detach] à onPause. Fil principal. */
    fun attach(w: Window) {
        if (window === w) return
        window?.let { detach(it) }
        try { w.addOnFrameMetricsAvailableListener(listener, h); window = w } catch (_: Throwable) {}
    }

    fun detach(w: Window) {
        if (window !== w) return
        window = null
        try { w.removeOnFrameMetricsAvailableListener(listener) } catch (_: Throwable) {}
    }

    private val tick: Runnable = object : Runnable {
        override fun run() {
            val now = SystemClock.uptimeMillis()
            val dt = if (lastTick == 0L) 0L else minOf(now - lastTick, 200L)
            lastTick = now
            val work = try { working() } catch (_: Throwable) { false } || LlmActivity.busy
            if (work) lastWork = now
            val watching = window != null && lastWork != 0L && now - lastWork < 15_000L
            watchingNow = watching
            if (watching) {
                msWatched += dt
                if (LlmActivity.busy) msLlm += dt
                val st = try { stages() } catch (_: Throwable) { IntArray(3) }
                if (st.getOrElse(0) { 0 } > 0) msReading += dt
                if (st.getOrElse(1) { 0 } > 0) msTranslating += dt
                if (st.getOrElse(2) { 0 } > 0) msDrawing += dt
                watchMain(now)
            } else { pingAt = 0L; pendingStack = null }
            if (winStart == 0L) startWindow(now)
            else if (now - winStart >= 5_000L) { flush(now); startWindow(now) }
            h.postDelayed(this, if (watching) 50L else 1_000L)
        }
    }

    init { h.post(tick) }

    private fun watchMain(now: Long) {
        val at = pingAt
        if (at != 0L && pongAt < at) {
            // demande pas encore servie : pile relevée une fois, pendant le blocage
            if (now - at >= 120L && pendingStack == null) pendingStack = mainStack()
            return
        }
        if (at != 0L) {
            val d = pongAt - at
            if (d >= 150L) addBlock(d, pendingStack ?: "")
        }
        pendingStack = null
        pingAt = now
        main.post(pong)
    }

    private fun mainStack(): String = try {
        Looper.getMainLooper().thread.stackTrace.take(14).joinToString(" < ") { "${it.className.substringAfterLast('.')}.${it.methodName}:${it.lineNumber}" }
    } catch (_: Throwable) { "" }

    private fun addBlock(ms: Long, stack: String) {
        blocks.add(ms to stack)
        if (blocks.size > 3) blocks.remove(blocks.minByOrNull { it.first })
    }

    private fun onFrame(fm: FrameMetrics, dropped: Int) {
        if (!watchingNow) return
        try {
            if (fm.getMetric(FrameMetrics.FIRST_DRAW_FRAME) == 1L) return
            val total = fm.getMetric(FrameMetrics.TOTAL_DURATION) / 1e6
            val deadline = (if (Build.VERSION.SDK_INT >= 31) fm.getMetric(FrameMetrics.DEADLINE) / 1e6 else 0.0).let { if (it > 1.0) it else 16.7 }
            val gpu = if (Build.VERSION.SDK_INT >= 31) fm.getMetric(FrameMetrics.GPU_DURATION) / 1e6 else 0.0
            val llm = LlmActivity.busy
            frames++; lost += dropped
            if (llm) framesLlm++
            if (total > deadline + 1.0) { late++; if (llm) lateLlm++ }
            if (total > 50.0) slow++
            if (total > 250.0) frozen++
            if (gpu > 2 * deadline) gpuLong++
            if (total > worst) { worst = total; worstDetail = detail(fm, gpu) }
        } catch (_: Throwable) {}
    }

    private fun detail(fm: FrameMetrics, gpu: Double): String {
        fun ms(id: Int) = (fm.getMetric(id) / 1e6).roundToInt()
        return "attente ${ms(FrameMetrics.UNKNOWN_DELAY_DURATION)} · gestes ${ms(FrameMetrics.INPUT_HANDLING_DURATION)} · animations ${ms(FrameMetrics.ANIMATION_DURATION)}" +
            " · mise en page ${ms(FrameMetrics.LAYOUT_MEASURE_DURATION)} · dessin ${ms(FrameMetrics.DRAW_DURATION)} · synchro ${ms(FrameMetrics.SYNC_DURATION)}" +
            " · envoi ${ms(FrameMetrics.COMMAND_ISSUE_DURATION)} · échange ${ms(FrameMetrics.SWAP_BUFFERS_DURATION)} · GPU ${gpu.roundToInt()}"
    }

    private fun rt(name: String): Long = try { Debug.getRuntimeStat(name)?.toLongOrNull() ?: 0L } catch (_: Throwable) { 0L }

    private fun startWindow(now: Long) {
        winStart = now
        frames = 0; late = 0; slow = 0; frozen = 0; gpuLong = 0; lost = 0; framesLlm = 0; lateLlm = 0; worst = 0.0; worstDetail = ""
        msWatched = 0L; msLlm = 0L; msReading = 0L; msTranslating = 0L; msDrawing = 0L
        overlays0 = WorkCounters.overlays.get(); gc0 = rt("art.gc.gc-count"); gcBlock0 = rt("art.gc.blocking-gc-time")
        blocks.clear()
    }

    private fun flush(now: Long) {
        if (msWatched <= 0L || (frames == 0 && blocks.isEmpty())) return
        try {
            val o = JSONObject().put("t", System.currentTimeMillis()).put("type", "fluidite").put("s", now - winStart).put("suivi", msWatched)
                .put("img", frames).put("retard", late).put("lent", slow).put("gel", frozen).put("gpuLong", gpuLong)
                .put("pire", worst.roundToInt()).put("pireDetail", worstDetail)
                .put("imgModele", framesLlm).put("retardModele", lateLlm)
                .put("modele", msLlm).put("lecture", msReading).put("traduction", msTranslating).put("dessin", msDrawing)
                .put("calques", WorkCounters.overlays.get() - overlays0)
                .put("gc", rt("art.gc.gc-count") - gc0).put("gcBloquant", rt("art.gc.blocking-gc-time") - gcBlock0)
                .put("gpuPrio", if (GpuPriority.active) (if (GpuPriority.wantLow) "basse" else "normale") else "non")
            if (lost > 0) o.put("perdues", lost)
            if (blocks.isNotEmpty()) o.put("fil", JSONArray(blocks.sortedByDescending { it.first }.map { JSONObject().put("ms", it.first).put("pile", it.second) }))
            journal.add(o)
        } catch (_: Throwable) {}
    }
}
