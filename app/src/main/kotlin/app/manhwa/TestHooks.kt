package app.manhwa

import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import android.view.InputDevice
import android.view.MotionEvent
import app.manhwa.core.LlmPrompt
import app.manhwa.core.QualityMode
import app.manhwa.core.SourceLang
import app.manhwa.core.TargetLang
import app.manhwa.core.TranslationEngineChoice
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import kotlin.concurrent.thread

/**
 * Crochets de test automatique (builds debug uniquement) : un intent « am start --es mt_url … » charge une page,
 * lance la traduction, attend la fin et écrit un rapport JSON détaillé dans files/report.json.
 */
object TestHooks {
    private const val TAG = "MTTEST"
    /** Limite d'une génération pendant le banc d'essai de traduction (voir runLab). */
    private const val LAB_GENERATION_TIMEOUT_MS = 300_000L
    @Volatile private var running = false

    @Volatile private var watching = false

    /**
     * Commandes pour les scénarios d'interface (builds debug, extra « mt_watch ») : l'application lit files/cmd.txt toutes les demi-secondes, exécute la commande puis écrit l'état dans
     * files/state.json. Commandes : peek (comme un appui long sur la première traduction), window <ms> (durée du bandeau « Annuler »), setedit <texte> (traduction écrite à la main),
     * clearedits (retire les corrections), peekign (appui long sur le premier texte ignoré), peekempty (appui long sur une image ignorée), eraser [off] (active ou coupe la gomme),
     * erasetap (appui simple au centre de la première traduction visible), discard [off] (active ou coupe les textes écartés), disctap (appui simple au centre du premier cadre visible), testcache [off] (le résultat en cache est repris, pour vérifier la mise à jour ciblée à l'affichage),
     * termadd <terme>|<traduction>[|direct] (ajout d'un terme comme Réglages › Glossaire, avec aperçu ; « direct » : sans aperçu, comme « Garder tel quel »), termsave <terme>|<traduction> (comme « Enregistrer » de l'éditeur), termdel <terme>,
     * savetr <texte> (« Enregistrer » de l'éditeur avec une traduction écrite : correction rangée sous la page ouverte, traduction retenue), fixadd <texte>|<traduction> (traduction retenue sans correction),
     * libseed (trois œuvres de démonstration dans la bibliothèque : Zulu Quest, Mid Tale, Alpha Saga), libsort <recent|title|read> (tri de la bibliothèque), home (retour à l'accueil),
     evict (vide la mémoire des pages traitées), probe (relève où poser un doigt : tx, ty sur une traduction, ex, ey sur une zone sans traduction),
     edit (ouvre l'éditeur sur la première traduction), pinch <facteur> (deux doigts qui s'écartent ou se rapprochent au centre de l'image de l'éditeur : vrais événements tactiles), twopan <dx> <dy> (deux doigts qui glissent ensemble, en pixels), holdgemma <ms> (le moteur de langage reste occupé ce temps, comme une traduction en cours), goto <adresse> (ouvre la page, comme « Chapitre suivant »), gotogen <adresse> (idem, mais à l'instant où le moteur de langage se met à traduire ; relève ensuite 20 s durant le plus long retard du fil principal),
     * crashrenderer (le processus qui dessine la page disparaît, comme un manque de mémoire), coverretry (cherche de nouveau les illustrations manquantes), coversonline <on|off> (réglage « annuaire AniList »), synfr <off|fake|on> (synopsis en français : coupé, traduction fixe, moteur réel), state (écrit seulement l'état).
     */
    private fun startWatcher(ctx: Context, graph: AppGraph) {
        if (watching) return
        watching = true
        val c = graph.controller
        val main = Handler(Looper.getMainLooper())
        val cmdFile = File(ctx.filesDir, "cmd.txt")
        thread(name = "mt-watch", isDaemon = true) {
            while (true) {
                try {
                    Thread.sleep(500)
                    if (!cmdFile.exists()) continue
                    val cmd = cmdFile.readText().trim()
                    if (cmd.isEmpty()) continue      // fichier créé mais pas encore écrit : relu au tour suivant, sans le supprimer
                    cmdFile.delete()
                    val arg = cmd.substringAfter(' ', "")
                    when (cmd.substringBefore(' ')) {
                        "peek" -> main.post { c.testPeek() }
                        "window" -> c.undoWindowMs = arg.toLongOrNull() ?: TranslationController.UNDO_MS
                        "setedit" -> main.post { c.testSetTranslation(arg) }
                        "clearedits" -> main.post { c.testClearEdits() }
                        "peekign" -> main.post { c.testPeek(ignored = true) }
                        "peekempty" -> main.post { c.testPeekEmpty() }
                        "evict" -> c.testEvict()
                        "probe" -> main.post { c.testProbe() }
                        "eraser" -> main.post { c.switchEraser(arg.trim() != "off") }
                        "erasetap" -> main.post { c.testEraseTap() }
                        "discard" -> main.post { c.switchDiscard(arg.trim() != "off") }
                        "disctap" -> main.post { c.testDiscardTap() }
                        "testcache" -> c.testCache = arg.trim() != "off"
                        "termadd" -> { val p = arg.split('|'); if (p.size >= 2) main.post { c.testTermAdd(p[0].trim(), p[1].trim(), forSeries = false, preview = p.getOrNull(2)?.trim() != "direct") } }
                        "termsave" -> { val p = arg.split('|'); if (p.size >= 2) main.post { c.testSaveWithTerm(p[0].trim(), p[1].trim()) } }
                        "termdel" -> main.post { c.testTermDel(arg.trim()) }
                        "savetr" -> main.post { c.testSaveTranslation(arg) }
                        "fixadd" -> { val p = arg.split('|'); if (p.size >= 2) main.post { graph.glossary.addCorrection(p[0].trim(), p[1].trim()) } }
                        "libseed" -> main.post { graph.library.testSeed() }
                        "libsort" -> main.post { graph.settingsStore.update { it.copy(librarySort = arg.trim()) } }
                        "home" -> main.post { c.goHome() }
                        "edit" -> main.post { c.testEdit() }
                        "pinch" -> { val f = arg.trim().toFloatOrNull() ?: 2f; main.post { twoFingers(main, 240f, 240f * f, 0f, 0f) } }
                        "holdgemma" -> graph.gemma.testBusy(arg.trim().toLongOrNull() ?: 10_000L)
                        "goto" -> main.post { c.load(arg.trim()) }
                        "gotogen" -> gotoWhenGenerating(main, c, arg.trim())
                        "crashrenderer" -> main.post { c.testCrashRenderer() }
                        "coverretry" -> main.post { graph.coverFetcher.retry(graph.library.library.series()) }
                        "coversonline" -> main.post { graph.settingsStore.update { it.copy(coversOnline = arg.trim() != "off") } }
                        "synfr" -> main.post {
                            // off : synopsis laissés en anglais (les vérifications de la bibliothèque comparent le texte du site) ; fake : le moteur est remplacé par une traduction fixe ; on : moteur réel
                            val mode = arg.trim()
                            graph.settingsStore.update { it.copy(synopsisFr = mode != "off") }
                            graph.synopsisFrench.testTranslate = if (mode == "fake") { _ -> "Résumé de démonstration traduit en français pour le test automatique, avec assez de mots pour une fiche d'œuvre." } else null
                        }
                        "twopan" -> { val p = arg.trim().split(' ').mapNotNull { it.toFloatOrNull() }; if (p.size >= 2) main.post { twoFingers(main, 240f, 240f, p[0], p[1]) } }
                    }
                    Thread.sleep(300)   // laisse les gestes lancés sur le fil principal s'appliquer avant de relever l'état
                    writeState(ctx, graph)
                } catch (_: Throwable) {}
            }
        }
    }

    /**
     * Ouvre la page [url] à l'instant où le moteur de langage se met à traduire (on l'attend jusqu'à 8 minutes, sinon la page change quand même), puis relève pendant 20 s le plus long retard de réponse du fil principal :
     * un fil principal qui attendrait la fin de la traduction (le défaut corrigé : l'application se figeait puis était fermée) ferait monter ce retard jusqu'à la fin de la génération.
     */
    private fun gotoWhenGenerating(main: Handler, c: TranslationController, url: String) {
        thread(name = "mt-gotogen", isDaemon = true) {
            c.testNavGen = false; c.testNavMaxLag = -1L
            val t0 = SystemClock.uptimeMillis()
            var last = ""
            var kicked = t0
            while (SystemClock.uptimeMillis() - t0 < 8 * 60_000L && !c.testGenerating()) {
                // chaque changement d'état du traitement est noté (journal du système) : si la traduction ne vient pas, on voit où elle en est
                val st = "total=${c.total} faites=${c.done} échecs=${c.failed} chargement=${c.loading} étapes=[${c.testStages()}] erreur=${c.lastError ?: ""}"
                if (st != last) { last = st; Log.i(TAG, "gotogen : +${(SystemClock.uptimeMillis() - t0) / 1000} s : $st") }
                // au démarrage à froid, la page peut être lue avant que son affichage soit en place (ses images ont alors une taille nulle) : rien ne relance la détection tant qu'on ne fait pas défiler.
                // Comme un lecteur qui touche la page, on relance la détection des images toutes les 8 s tant qu'aucune n'est trouvée.
                if (c.total == 0 && !c.loading && SystemClock.uptimeMillis() - kicked > 8_000L) { kicked = SystemClock.uptimeMillis(); Log.i(TAG, "gotogen : aucune image trouvée, la détection est relancée"); main.post { c.start(false) } }
                Thread.sleep(20)
            }
            c.testNavGen = c.testGenerating()
            Log.i(TAG, "gotogen : la page change (pendant une traduction : ${c.testNavGen}), après ${(SystemClock.uptimeMillis() - t0) / 1000} s ; étapes=[${c.testStages()}]")
            main.post { c.load(url) }
            var worst = 0L
            val end = SystemClock.uptimeMillis() + 20_000L
            while (SystemClock.uptimeMillis() < end) {
                val t = SystemClock.uptimeMillis()
                val answered = java.util.concurrent.CountDownLatch(1)
                main.post { answered.countDown() }
                answered.await(60, java.util.concurrent.TimeUnit.SECONDS)
                worst = maxOf(worst, SystemClock.uptimeMillis() - t)
                c.testNavMaxLag = worst
                Thread.sleep(100)
            }
            Log.i(TAG, "gotogen : plus long retard du fil principal pendant les 20 s suivantes : $worst ms")
        }
    }

    /**
     * Geste à deux doigts envoyé à la vue de l'application : de vrais événements tactiles (un doigt se pose, un second le rejoint, ils bougent, puis se lèvent) au centre de l'image de
     * l'éditeur ouvert. Les doigts, écartés de [d0] pixels, finissent écartés de [d1] pixels, et leur centre a glissé de ([mx], [my]) pixels.
     */
    private fun twoFingers(main: Handler, d0: Float, d1: Float, mx: Float, my: Float) {
        val view = EditorProbe.host ?: return
        val a = EditorProbe.rootArea ?: return
        val cx = (a[0] + a[2]) / 2f; val cy = (a[1] + a[3]) / 2f
        val t0 = SystemClock.uptimeMillis()
        val steps = 14
        fun send(action: Int, count: Int, f: Float) {
            val d = d0 + (d1 - d0) * f
            val props = Array(count) { i -> MotionEvent.PointerProperties().apply { id = i; toolType = MotionEvent.TOOL_TYPE_FINGER } }
            val coords = Array(count) { i -> MotionEvent.PointerCoords().apply { x = cx + mx * f + (if (i == 0) -d / 2f else d / 2f); y = cy + my * f; pressure = 1f; size = 1f } }
            val ev = MotionEvent.obtain(t0, SystemClock.uptimeMillis(), action, count, props, coords, 0, 0, 1f, 1f, 0, 0, InputDevice.SOURCE_TOUCHSCREEN, 0)
            view.dispatchTouchEvent(ev); ev.recycle()
        }
        val second = 1 shl MotionEvent.ACTION_POINTER_INDEX_SHIFT
        send(MotionEvent.ACTION_DOWN, 1, 0f)
        main.postDelayed({ send(MotionEvent.ACTION_POINTER_DOWN or second, 2, 0f) }, 60)
        for (k in 1..steps) main.postDelayed({ send(MotionEvent.ACTION_MOVE, 2, k / steps.toFloat()) }, 120L + k * 40L)
        main.postDelayed({ send(MotionEvent.ACTION_POINTER_UP or second, 2, 1f) }, 120L + (steps + 1) * 40L)
        main.postDelayed({ send(MotionEvent.ACTION_UP, 1, 1f) }, 120L + (steps + 2) * 40L)
    }

    /** État relevé pour les scénarios d'interface : bandeau « Annuler » proposé, nombre de blocs, de blocs supprimés et de corrections, traduction de la première correction. */
    private fun writeState(ctx: Context, graph: AppGraph) {
        val c = graph.controller
        var blocks = 0; var hidden = 0; var edits = 0; var editTr = ""
        val trs = ArrayList<String>()
        val discCounts = c.testDiscardCounts()
        val ids = c.testWorkIds()
        val keys = HashSet<String>()      // deux pages aux octets identiques partagent leurs corrections : on ne les compte qu'une fois
        for (id in ids) {
            val info = c.workInfo(id) ?: continue
            blocks += info.applied.page.blocks.size
            info.applied.page.blocks.forEach { trs.add(it.translated) }
            hidden += info.applied.editByBlock.values.count { it.hidden }
            if (!keys.add(info.imageKey)) continue
            val list = graph.edits.forImage(info.imageKey)
            edits += list.size
            if (editTr.isEmpty()) editTr = list.firstNotNullOfOrNull { it.translation } ?: ""
        }
        // retard du fil principal : temps qu'une tâche posée sur lui met à s'exécuter (un fil principal figé par une attente fait attendre ici aussi, jusqu'à 30 s)
        val lagT = SystemClock.uptimeMillis()
        val lagDone = java.util.concurrent.CountDownLatch(1)
        Handler(Looper.getMainLooper()).post { lagDone.countDown() }
        lagDone.await(30, java.util.concurrent.TimeUnit.SECONDS)
        val mainLag = SystemClock.uptimeMillis() - lagT
        val o = JSONObject().put("t", System.currentTimeMillis()).put("mainLag", mainLag).put("url", c.currentUrl).put("prog", "${c.done}/${c.total}").put("epoch", c.testPageEpoch()).put("gen", c.testGenerating()).put("navGen", c.testNavGen).put("navMaxLag", c.testNavMaxLag).put("rendererLost", c.rendererLost).put("curDone", graph.library.library.progressOf(c.currentUrl)?.done ?: false)
            .put("undo", c.undoBanner != null).put("peek", c.peekTarget != null)
            .put("works", ids.size).put("libraryMs", UiProbe.libraryMs).put("seriesMs", UiProbe.seriesMs).put("blocks", blocks).put("hidden", hidden).put("edits", edits).put("editTr", editTr)
            .put("ign", graph.ignored.rules.texts.size).put("ignImg", graph.ignored.rules.images.size).put("skipped", c.testSkippedCount()).put("banner", c.undoBanner?.message ?: "").put("eraser", c.eraser)
            .put("peekE", c.peekEmpty != null).put("peekT", c.peekTarget != null).put("discMode", c.discardMode).put("disc", discCounts.first).put("discKnown", discCounts.second)
            // mascotte : gestes reçus et plus grande distance au nid depuis le relevé précédent (remise à zéro ici)
            .put("mzGrabs", MascotProbe.grabs).put("mzDrags", MascotProbe.drags).put("mzThrows", MascotProbe.throws).put("mzTaps", MascotProbe.taps)
            .put("mzSpeed", MascotProbe.lastSpeed).put("mzSamples", MascotProbe.samples).put("mzGap", MascotProbe.lastGapMs).put("mzAway", MascotProbe.maxAway).also { MascotProbe.maxAway = 0 }
            .put("coverOk", graph.covers.book.records.count { it.ok }).put("coverFail", graph.covers.book.records.count { !it.ok }).put("coverWhy", graph.coverFetcher.lastWhy).put("coverSrc", graph.coverFetcher.lastSource).put("libSeries", graph.library.library.series().size).put("libFinished", graph.library.library.series().count { it.finished }).put("libSort", graph.settingsStore.settings.librarySort)
            .put("home", c.currentUrl.isEmpty()).put("homeSites", app.manhwa.core.HomeView.sites(graph.library.library, app.manhwa.core.HomeView.pinned(graph.settingsStore.settings), app.manhwa.core.HomeView.hidden(graph.settingsStore.settings)).size)
            .put("homePinned", app.manhwa.core.HomeView.pinned(graph.settingsStore.settings).size).put("homeHidden", app.manhwa.core.HomeView.hidden(graph.settingsStore.settings).size)
            .put("corr", graph.edits.count()).put("corrOrig", graph.edits.originsSnapshot().size).put("fixes", graph.glossary.corrections.size)
            .put("terms", graph.glossary.terms.size + graph.glossary.seriesTerms.size).put("glossRev", graph.glossary.revision).put("refreshed", c.testRefreshed.get()).put("patched", c.testPatched.get())
            .put("tpv", c.termPreview?.let { if (it.computing) "computing" else "ready" } ?: "none").put("tpvRows", c.termPreview?.rows?.size ?: 0).put("tpvOthers", c.termPreview?.others ?: 0).put("trs", trs.sorted().joinToString("\u001f"))
        c.testProbeJson?.let { pr -> for (k in pr.keys()) o.put(k, pr.get(k)) }
        val ed = EditorProbe.info
        o.put("edOpen", ed != null)
        ed?.invoke()?.forEach { (k, v) -> o.put(k, v) }
        val tmp = File(ctx.filesDir, "state.json.tmp"); tmp.writeText(o.toString()); tmp.renameTo(File(ctx.filesDir, "state.json"))
    }

    fun maybeRun(ctx: Context, graph: AppGraph, intent: Intent) {
        val debuggable = (ctx.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0
        if (debuggable && intent.getStringExtra("mt_watch") == "true") startWatcher(ctx, graph)
        if (debuggable) intent.getStringExtra("mt_anilist")?.let { graph.coverFetcher.directory = it }   // faux annuaire des illustrations (serveur de test)
        if (debuggable) intent.getStringExtra("mt_undo_ms")?.toLongOrNull()?.let { graph.controller.undoWindowMs = it }   // bandeau « Annuler » plus long pour laisser le temps de lire l'écran
        if (debuggable) intent.getStringExtra("mt_spin")?.let { OrtTuning.spin = it == "true" }   // mesures comparées : attente active d'ONNX Runtime (comportement d'avant)
        if (debuggable) intent.getStringExtra("mt_prio")?.let { WorkPriority.legacy = it == "legacy" }   // mesures comparées : priorités des fils d'avant
        if (debuggable) intent.getStringExtra("mt_gpuprio")?.let { GpuPriority.wantLow = it != "normal" }   // mesures comparées : priorité du modèle sur le GPU laissée telle quelle
        // journal de bug activé (« on ») ou coupé : diagnostic sur émulateur (ci/diagflou)
        if (debuggable) intent.getStringExtra("mt_bugjournal")?.let { v ->
            Handler(Looper.getMainLooper()).post { graph.settingsStore.update { it.copy(bugJournal = v == "on") }; graph.controller.bugJournalChanged(v == "on") }
        }
        if (debuggable && intent.getStringExtra("mt_lab") != null && !running) { runLab(ctx, graph, intent); return }
        if (debuggable && intent.getStringExtra("mt_adtest") != null && !running) { runAdTest(ctx, graph, intent); return }
        val url = intent.getStringExtra("mt_url")
        if (!debuggable || url == null || running) return
        running = true
        val c = graph.controller
        val main = Handler(Looper.getMainLooper())
        fun s(name: String) = intent.getStringExtra(name)

        graph.settingsStore.update { st ->
            st.copy(
                source = SourceLang.values().firstOrNull { it.name == s("mt_source") } ?: st.source,
                target = TargetLang.values().firstOrNull { it.name == s("mt_target") } ?: st.target,
                engine = TranslationEngineChoice.values().firstOrNull { it.name == s("mt_engine") } ?: st.engine,
                useGpu = s("mt_gpu") == "true",
                diagnostic = false,
                enhancedOcr = s("mt_enhanced") != "false",
                autoTranslate = true,
                readTranslate = true,
                mode = QualityMode.FAST,
                textScale = s("mt_scale")?.toFloatOrNull() ?: st.textScale,
                // barres fixes ou rangées en lisant : les contrôles d'interface sont écrits pour des barres fixes (« mt_hidebars false »), quelle que soit la scène jouée avant
                hideBarsWhileReading = s("mt_hidebars")?.toBooleanStrictOrNull() ?: st.hideBarsWhileReading,
            )
        }
        val timeoutMs = (s("mt_timeout")?.toLongOrNull() ?: 900L) * 1000
        val models = s("mt_models")?.split(",")?.map { it.trim() }?.filter { it.isNotEmpty() } ?: emptyList()
        val reportName = s("mt_report") ?: "report.json"
        c.testNoDevTools = s("mt_nocdp") == "true"
        c.testBatch = s("mt_batch") == "true"
        c.testNoSeam = s("mt_noseam") == "true"
        val toggleMs = s("mt_toggle")?.toLongOrNull() ?: 0L   // bascule sur « Original » puis de nouveau sur « Traduit » à ce moment (ms après le chargement), comme un lecteur qui compare

        thread(name = "mt-test") {
            val t0 = System.currentTimeMillis()
            val notes = JSONArray()
            var timedOut = false
            var endOfChapter: JSONObject? = null
            try {
                // 1) modèles de traduction ML Kit demandés
                for (lang in models) {
                    val t1 = System.currentTimeMillis()
                    main.post { graph.models.download(lang) }
                    while (System.currentTimeMillis() - t1 < 600_000) {
                        Thread.sleep(1500)
                        val st = graph.models.status[lang]
                        if (st == "ready") break
                        if (st != null && st.startsWith("error:")) { notes.put("modèle $lang : $st"); break }
                    }
                    notes.put("modèle $lang : ${graph.models.status[lang]} (${System.currentTimeMillis() - t1} ms)")
                }
                graph.llm.refresh()
                notes.put("gemma prêt : E2B=${graph.llm.ready["gemma4-e2b"]} E4B=${graph.llm.ready["gemma4-e4b"]}")

                // 2) attendre que le navigateur soit créé puis charger la page de test
                var waited = 0
                while (!c.isReady() && waited < 60) { Thread.sleep(500); waited++ }
                c.testing = true
                if (s("mt_fullscreen") == "true") main.post { c.enterFullscreen() }
                val tLoad = System.currentTimeMillis()
                main.post { c.load(url) }

                // 3) attendre la fin de la traduction (compteurs stables)
                var lastSig = ""; var stableSince = System.currentTimeMillis(); var toggled = false
                while (System.currentTimeMillis() - tLoad < timeoutMs) {
                    Thread.sleep(2000)
                    if (toggleMs > 0 && !toggled && System.currentTimeMillis() - tLoad >= toggleMs && c.total > 0) {
                        toggled = true
                        val before = "${c.total}/${c.done}/${c.failed}"
                        main.post { c.setTranslate(false) }; Thread.sleep(1500); main.post { c.setTranslate(true) }
                        notes.put("bascule Original puis Traduit à ${(System.currentTimeMillis() - tLoad) / 1000} s (total/traitées/échecs avant : $before)")
                    }
                    val sig = "${c.total}/${c.done}/${c.failed}/${c.loading}"
                    val now = System.currentTimeMillis()
                    if (sig != lastSig) { lastSig = sig; stableSince = now; Log.i(TAG, "compteurs total/traitées/échecs/chargement $sig à ${(now - tLoad) / 1000} s") }
                    val finished = !c.loading && c.total > 0 && c.done + c.failed >= c.total && now - stableSince > 8000
                    val nothing = !c.loading && c.total == 0 && now - stableSince > 60_000
                    if (finished || nothing) break
                    if (now - tLoad >= timeoutMs) timedOut = true
                }
                if (System.currentTimeMillis() - tLoad >= timeoutMs) timedOut = true

                // 4) fin de chapitre (mt_bottom) : on descend en bas de la page, le chapitre doit se déclarer terminé ; une image tardive apparaît alors sous lui (fonction __lateAdd de la page de test) :
                //    elle ne doit pas être traduite toute seule, elle est proposée par le bouton « Traduire », et ce bouton la traduit
                if (s("mt_bottom") == "true" && !timedOut) {
                    val eoc = JSONObject()
                    main.post { c.evalForTest("window.scrollTo(0, document.documentElement.scrollHeight)") {} }
                    val tB = System.currentTimeMillis()
                    while (!c.chapterDone && System.currentTimeMillis() - tB < 40_000) Thread.sleep(500)
                    eoc.put("latched", c.chapterDone).put("latchedAfterMs", System.currentTimeMillis() - tB).put("totalBefore", c.total)
                    // page du chapitre chargée en retard, empilée sous la dernière : traduite toute seule, l'arrêt de fin de chapitre reste
                    val beforeStack = c.total
                    main.post { c.evalForTest("window.__stackAdd&&window.__stackAdd()") {} }
                    val tS = System.currentTimeMillis()
                    while ((c.total <= beforeStack || c.done + c.failed < c.total) && System.currentTimeMillis() - tS < 60_000) Thread.sleep(500)
                    eoc.put("totalAfterStack", c.total).put("doneAfterStack", c.done + c.failed).put("latchedAfterStack", c.chapterDone)
                    main.post { c.evalForTest("window.scrollTo(0, document.documentElement.scrollHeight)") {} }
                    Thread.sleep(1500)
                    main.post { c.evalForTest("window.__lateAdd&&window.__lateAdd()") {} }
                    Thread.sleep(9000)
                    eoc.put("totalAfterLate", c.total).put("stillLatched", c.chapterDone).put("lateImages", c.lateImages).put("offer", c.lateOffer).put("running", c.translating)
                    val totalBefore = c.total
                    main.post { c.translateLate() }
                    val tT = System.currentTimeMillis()
                    Thread.sleep(3000)
                    while (c.total <= totalBefore || c.done + c.failed < c.total) { if (System.currentTimeMillis() - tT > 150_000) break; Thread.sleep(1000) }
                    eoc.put("totalAfterButton", c.total).put("doneAfterButton", c.done + c.failed).put("buttonMs", System.currentTimeMillis() - tT)
                    notes.put("fin de chapitre : $eoc")
                    endOfChapter = eoc
                }
            } catch (e: Throwable) {
                notes.put("exception : $e")
            }
            val settings = graph.settingsStore.settings
            val report = JSONObject()
                .put("url", url).put("elapsedMs", System.currentTimeMillis() - t0).put("timeout", timedOut)
                .put("settings", JSONObject().put("source", settings.source.name).put("target", settings.target.name).put("engine", settings.engine.name).put("textScale", settings.textScale.toDouble()).put("enhancedOcr", settings.enhancedOcr && graph.paddleModels.available))
                .put("counters", JSONObject().put("total", c.total).put("done", c.done).put("failed", c.failed).put("noText", c.noText).put("lastError", c.lastError ?: ""))
                .apply { endOfChapter?.let { put("endOfChapter", it) } }
                .put("blocked", graph.adFilters.log.total()).put("finalUrl", c.currentUrl).put("backend", graph.gemma.backendLabel).put("ocrNote", OcrDebug.note)
                .put("gpuPrio", GpuPriority.install(ctx, allowed = true))   // calque de priorité du GPU : chargé et refusé proprement sur l'émulateur (pas de pilote OpenCL)
                .put("notes", notes)
                .put("images", JSONArray(c.testLog.toList()))
            val tmp = File(ctx.filesDir, "$reportName.tmp")
            tmp.writeText(report.toString())
            tmp.renameTo(File(ctx.filesDir, reportName))
            Log.i(TAG, "REPORT_READY $reportName")
            c.testing = false
            running = false
        }
    }


    /**
     * Scénario du bloqueur de publicités : une page piégée (fausses régies sur des domaines « .test » que l'application route vers le faux site local, pop-up, pop-under,
     * redirection automatique, superposition invisible, vrais liens) ; des appuis réels sont envoyés à la WebView. Écrit files/<mt_report>.
     */
    /** Résultat de evaluateJavascript pour une chaîne : un littéral JSON entre guillemets, qui contient lui-même du JSON. */
    private fun parseState(v: String): JSONObject = try { JSONObject((org.json.JSONTokener(v).nextValue() as? String) ?: v) } catch (e: Throwable) { JSONObject() }

    private fun runAdTest(ctx: Context, graph: AppGraph, intent: Intent) {
        running = true
        val c = graph.controller
        val main = Handler(Looper.getMainLooper())
        val reportName = intent.getStringExtra("mt_report") ?: "adtest.json"
        val checks = JSONArray()
        val notes = JSONArray()
        fun check(name: String, ok: Boolean, detail: String = "") { checks.put(JSONObject().put("name", name).put("ok", ok).put("detail", detail)); Log.i(TAG, "ADTEST ${if (ok) "OK" else "ÉCHEC"} $name $detail") }
        fun js(code: String): String {
            val latch = java.util.concurrent.CountDownLatch(1); var out = ""
            main.post { c.evalForTest(code) { v -> out = v ?: ""; latch.countDown() } }
            latch.await(10, java.util.concurrent.TimeUnit.SECONDS); return out
        }
        fun waitFor(timeoutMs: Long, cond: () -> Boolean): Boolean { val t0 = System.currentTimeMillis(); while (System.currentTimeMillis() - t0 < timeoutMs) { if (cond()) return true; Thread.sleep(250) }; return cond() }
        fun load(url: String) { main.post { c.load(url) }; Thread.sleep(800); waitFor(30_000) { !c.loading }; Thread.sleep(500) }
        fun tap(x: Double, y: Double) { main.post { c.tapForTest(x.toFloat(), y.toFloat()) }; Thread.sleep(1200) }
        fun center(id: String): DoubleArray {
            val r = js("(function(){var e=document.getElementById('$id');if(!e)return '';var r=e.getBoundingClientRect();return (r.left+r.width/2)+','+(r.top+r.height/2)})()").trim('"').split(',')
            return if (r.size == 2) doubleArrayOf(r[0].toDouble(), r[1].toDouble()) else doubleArrayOf(-1.0, -1.0)
        }
        fun logCount(kind: String) = graph.adFilters.log.count(kind)
        // la page d'essai écrit son état 4 s après son chargement : on l'attend (au plus [timeoutMs]) au lieu d'une durée fixe, trop courte quand l'émulateur est lent
        // (état encore vide « {} » ou celui de la page précédente)
        fun pageState(timeoutMs: Long, ready: (JSONObject) -> Boolean = { it.length() > 0 }): String {
            var st = ""
            waitFor(timeoutMs) { st = js("JSON.stringify(window.__state||{})"); ready(parseState(st)) }
            return st
        }
        val base = "http://10.0.2.2:8000/adtest2.html"
        thread(name = "mt-adtest") {
            try {
                graph.settingsStore.update { it.copy(blockAds = true, adAllowSites = "", adAllowTargets = "", hideBarsWhileReading = false) }
                graph.adFilters.testRules = listOf("||adnet.test^", "||popunder.test^", "||cdn.test/ads/", "/bannieres-generiques/")
                graph.adFilters.rebuild()
                check("moteur : les règles de test sont chargées", waitFor(90_000) { graph.adFilters.engine?.check("http://adnet.test/x.js", "http://10.0.2.2:8000/", app.manhwa.core.ResType.SCRIPT)?.blocked == true },
                    graph.adFilters.summary)
                var waited = 0
                while (!c.isReady() && waited < 120) { Thread.sleep(500); waited++ }
                c.testSiteProxy = true
                c.testing = true
                load(base)
                val st = pageState(20_000)
                notes.put("état de la page : $st")
                val state = parseState(st)
                fun flag(name: String) = state.optBoolean(name, false)
                check("réseau : le script publicitaire n'est pas exécuté", !flag("adLoaded") && state.length() > 0, st)
                check("réseau : le cadre publicitaire est vide", !flag("frameLoaded"))
                check("réseau : la bannière d'une régie tierce est remplacée par un pixel", !flag("bannerReal"))
                check("réseau : l'image d'une règle de domaine (cdn.test/ads/) est bloquée", !flag("adImgReal"))
                check("images : les images du chapitre servies par un CDN tiers s'affichent", flag("cdn1Real") && flag("cdn2Real"))
                check("images : une règle générique ne bloque pas une image tierce", flag("genericReal"))
                check("images : l'image du site lui-même s'affiche", flag("sameReal"))
                check("pop-up : window.open par script est neutralisé", logCount("pop-up") >= 1 && flag("popupFake"), "pop-ups journalisés : ${logCount("pop-up")}")
                check("redirection : le changement de site automatique est refusé", c.currentUrl == base && logCount("redirection (liste)") + logCount("redirection") >= 1, c.currentUrl)
                // superposition invisible plein écran : le premier appui la retire sans quitter la page
                val ov0 = logCount("superposition")
                tap(100.0, 400.0)
                check("superposition : un lien invisible plein écran est retiré au premier appui", js("document.getElementById('ov')===null") == "true" && c.currentUrl == base && logCount("superposition") > ov0, c.currentUrl)
                // pop-up par un bouton, avec un vrai geste
                val p0 = logCount("pop-up"); val bp = center("btnPop"); tap(bp[0], bp[1])
                check("pop-up : window.open après un vrai geste est neutralisé", logCount("pop-up") > p0 && c.currentUrl == base, "pop-ups : ${logCount("pop-up")}")
                // vrai lien vers un domaine publicitaire : refusé
                val r0 = logCount("redirection (liste)"); val al = center("adlink"); tap(al[0], al[1])
                check("liste : un lien vers une régie connue est refusé même touché", c.currentUrl == base && logCount("redirection (liste)") > r0, c.currentUrl)
                // vrai lien vers un autre site : autorisé
                val ex = center("ext"); tap(ex[0], ex[1])
                check("lien : un vrai lien visible vers un autre site est suivi", waitFor(8000) { c.currentUrl.startsWith("http://friend.test/") }, c.currentUrl)
                // lien du site en nouvel onglet : suivi dans la page
                load(base); Thread.sleep(2500); tap(100.0, 400.0)
                val nx = center("next"); tap(nx[0], nx[1])
                check("lien : un lien du site en nouvel onglet s'ouvre dans la page", waitFor(8000) { c.currentUrl.endsWith("/adtest2_ch2.html") }, c.currentUrl)
                // bloqueur désactivé pour ce site : les régies redeviennent visibles
                load(base); main.post { c.toggleAdsHere() }; Thread.sleep(1500); waitFor(30_000) { !c.loading }
                val st2 = pageState(20_000) { it.optBoolean("adLoaded", false) }
                check("site exclu : bloqueur éteint, le script publicitaire s'exécute", parseState(st2).optBoolean("adLoaded", false), st2)
                main.post { c.toggleAdsHere() }; Thread.sleep(1500)
                check("site exclu : on peut le réactiver", graph.settingsStore.settings.adAllowSiteSet.isEmpty())
            } catch (e: Throwable) {
                notes.put("exception : $e"); check("scénario : aucune exception", false, e.toString())
            }
            val report = JSONObject().put("checks", checks).put("notes", notes)
                .put("served", JSONArray(c.testServed.toList())).put("log", graph.adFilters.log.export())
                .put("counts", JSONObject().put("total", graph.adFilters.log.total()).put("popup", graph.adFilters.log.count("pop-up")))
            val tmp = File(ctx.filesDir, "$reportName.tmp"); tmp.writeText(report.toString()); tmp.renameTo(File(ctx.filesDir, reportName))
            Log.i(TAG, "REPORT_READY $reportName")
            c.testSiteProxy = false; c.testing = false; running = false
        }
    }

    /**
     * Banc d'essai de traduction : lit files/lab.json (pages de répliques), traduit chaque page avec chaque variante
     * (v1, v2, v2r = v2 + relecture) et écrit files/lab_<nom>.json. Le contexte de chapitre est conservé d'une page à l'autre.
     */
    private fun runLab(ctx: Context, graph: AppGraph, intent: Intent) {
        running = true
        val name = intent.getStringExtra("mt_lab") ?: "lab"
        val variants = (intent.getStringExtra("mt_variants") ?: "v2").split(",").map { it.trim() }.filter { it.isNotEmpty() }
        val engine = TranslationEngineChoice.values().firstOrNull { it.name == intent.getStringExtra("mt_engine") } ?: TranslationEngineChoice.GEMMA_E2B
        graph.settingsStore.update { it.copy(engine = engine, useGpu = false, source = SourceLang.EN, target = TargetLang.FR) }
        thread(name = "mt-lab") {
            val result = JSONObject(); val variantsJson = JSONObject(); val notes = JSONArray()
            try {
                graph.llm.refresh()
                graph.gemma.generationTimeoutMs = LAB_GENERATION_TIMEOUT_MS      // l'émulateur de test n'a que son processeur : une page du grand modèle y approche la limite d'une minute, qui coupe la page entière
                val pages = JSONObject(File(ctx.filesDir, "lab.json").readText()).getJSONArray("pages")
                for (v in variants) {
                    graph.gemma.promptVariant = when { v.startsWith("v1") -> 1; v.startsWith("v3") -> 3; v.startsWith("v4") -> 4; else -> 2 }
                    graph.gemma.refine = v.endsWith("r")
                    graph.gemma.resetContext()
                    graph.gemma.seriesTitle = intent.getStringExtra("mt_series")
                    val out = JSONArray()
                    for (i in 0 until pages.length()) {
                        val raw = (0 until pages.getJSONArray(i).length()).map { pages.getJSONArray(i).getString(it) }
                        val texts = raw.map { app.manhwa.core.TextNormalizer.fixCase(it) } // comme dans le pipeline réel
                        val t0 = System.currentTimeMillis()
                        val tr = try { graph.gemma.translateWithGlossary(texts, "en", "fr", emptyList()) } catch (e: Throwable) { notes.put("$v page $i : $e"); texts.map { "" } }
                        out.put(JSONObject().put("page", i).put("ms", System.currentTimeMillis() - t0).put("calls", graph.gemma.lastCallDetail() ?: "").put("src", JSONArray(raw)).put("tr", JSONArray(tr.mapIndexed { k, t -> app.manhwa.core.TextNormalizer.matchCase(raw[k], t) })))
                    }
                    variantsJson.put(v, out)
                    notes.put("variante $v terminée")
                    File(ctx.filesDir, "lab_$name.partial.json").writeText(JSONObject().put("engine", engine.name).put("variants", variantsJson).put("notes", notes).toString())
                }
            } catch (e: Throwable) {
                notes.put("exception : $e")
            }
            graph.gemma.promptVariant = LlmPrompt.CURRENT; graph.gemma.refine = false; graph.gemma.generationTimeoutMs = GemmaTranslator.GENERATION_TIMEOUT_MS
            result.put("engine", engine.name).put("variants", variantsJson).put("notes", notes)
            val tmp = File(ctx.filesDir, "lab_$name.json.tmp"); tmp.writeText(result.toString()); tmp.renameTo(File(ctx.filesDir, "lab_$name.json"))
            Log.i(TAG, "REPORT_READY lab_$name.json")
            running = false
        }
    }
}
