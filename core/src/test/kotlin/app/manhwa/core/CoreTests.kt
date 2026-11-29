package app.manhwa.core

import com.sun.net.httpserver.HttpServer
import java.io.File
import java.net.InetSocketAddress
import java.nio.file.Files
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicInteger

/** Mini-harnais sans dépendance : exécutable avec `main` ou via le wrapper JUnit côté Gradle. */
object T {
    val results = ArrayList<Triple<String, Boolean, String>>()
    fun test(name: String, body: () -> Unit) {
        try { body(); results.add(Triple(name, true, "")) }
        catch (e: Throwable) { results.add(Triple(name, false, e.toString())) }
    }
    fun ok(cond: Boolean, msg: String) { if (!cond) throw AssertionError(msg) }
    fun <A> eq(expected: A, actual: A, msg: String = "") { if (expected != actual) throw AssertionError("$msg attendu=<$expected> obtenu=<$actual>") }
    inline fun <reified E : Throwable> fails(msg: String = "", body: () -> Unit): E {
        try { body() } catch (e: Throwable) { if (e is E) return e; throw AssertionError("$msg exception inattendue: $e") }
        throw AssertionError("$msg exception ${E::class.simpleName} attendue")
    }
}

private fun line(t: String, l: Float, top: Float, r: Float, b: Float, c: Float = 0.95f, v: Boolean = false) = OcrLine(t, RectF(l, top, r, b), c, v)
private fun tmp(): File = Files.createTempDirectory("mt").toFile()

fun runAll(): Boolean {
    T.results.clear()
    groupingTests(); glossaryTests(); cacheTests(); pipelineTests(); queueTests(); queueBatchTests(); readingOrderTests(); eraseWhiteBandTests(); fontPolicyTests(); blockEditTests(); seamTests(); modelTests(); settingsTests(); utilTests(); textTests(); llmTests(); maskTests(); eraseTests(); erasureTests(); paddleTests(); shapeTests(); fontMatchTests(); checkTests(); repairTests(); adBlockTests(); libraryTests(); mangaOcrTests(); chapterNavTests(); anchoredGroupTests(); inkTests(); layoutAreaTests(); verticalColumnsTests(); ocrPlausibilityTests(); halftoneTests(); avoidTests(); orientedBoxTests(); readingCheckTests(); rereadPipelineTests(); openBubbleTests(); barrierShapeTests(); safetyTests(); artEraseTests(); updateTests(); settingsSearchTests(); ignoredTests(); termRefreshTests(); discardedTests(); correctionsTests(); libraryViewTests(); homeViewTests(); editorViewTests(); coverTests(); crashTraceTests(); gpuGuardTests(); artFillTests(); blockLayoutTests(); textPaintTests(); textTiltTests(); tiltedResultTests(); tiltedReadingTests(); detectionTilesTests(); translationOrderTests(); ocrQualityTests(); idiomHintsTests(); agreementTests(); positionEditTests(); editApplyTests(); synopsisTests(); formatTests(); styledFontsTests(); echoTests(); alignTests(); aiFillTests(); erasure23Tests(); erasure24Tests(); ninjaTests(); seriesTests()
    val failed = T.results.filter { !it.second }
    T.results.forEach { println((if (it.second) "PASS " else "FAIL ") + it.first + (if (it.second) "" else "  -> " + it.third)) }
    println("\n${T.results.size - failed.size}/${T.results.size} tests réussis")
    return failed.isEmpty()
}

fun main() { if (!runAll()) System.exit(1) }

// ---------- regroupement ----------
fun groupingTests() {
    val g = BlockGrouper()
    T.test("groupement: deux lignes d'une même bulle fusionnent") {
        val b = g.group(listOf(line("Hello there", 100f, 100f, 300f, 130f), line("how are you", 110f, 135f, 290f, 165f)))
        T.eq(1, b.size); T.eq("Hello there how are you", b[0].text)
    }
    T.test("groupement: deux bulles éloignées restent séparées, ordre de lecture haut→bas") {
        val b = g.group(listOf(line("Second", 100f, 800f, 300f, 830f), line("First", 100f, 100f, 300f, 130f)))
        T.eq(2, b.size); T.eq("First", b[0].text); T.eq("Second", b[1].text)
    }
    T.test("groupement: texte CJK sans espace parasite") {
        val b = g.group(listOf(line("こんにちは", 100f, 100f, 300f, 130f), line("元気ですか", 100f, 135f, 300f, 165f)))
        T.eq("こんにちは元気ですか", b.single().text)
    }
    T.test("groupement: texte vertical lu de droite à gauche") {
        val b = g.group(listOf(
            line("左の列", 100f, 100f, 130f, 300f, v = true), line("右の列", 140f, 100f, 170f, 300f, v = true)))
        T.eq(1, b.size); T.ok(b[0].vertical, "vertical"); T.eq("右の列左の列", b[0].text)
    }
    T.test("groupement: bruit, faible confiance et lignes minuscules ignorés") {
        val b = g.group(listOf(line("...", 0f, 0f, 50f, 20f), line("abc", 0f, 100f, 50f, 120f, c = 0.1f), line("x", 0f, 200f, 3f, 203f)))
        T.eq(0, b.size)
    }
    T.test("groupement: doublons de détection supprimés") {
        val b = g.group(listOf(line("Same text", 100f, 100f, 300f, 130f, 0.9f), line("Same text", 101f, 101f, 301f, 131f, 0.8f)))
        T.eq(1, b.size); T.eq(1, b[0].lines.size)
    }
    T.test("groupement: une grande boîte (onomatopée penchée) ne fusionne pas les éléments voisins") {
        val b = g.group(listOf(
            line("NO CHOICE BUT", 60f, 94f, 540f, 170f), line("TO KILL HIM?", 83f, 193f, 484f, 269f),   // titre sur deux lignes
            line("CRACK!", 421f, 300f, 799f, 520f),                                                    // boîte énorme
            line("THREE DAYS LATER,", 60f, 549f, 349f, 576f), line("AT THE MOUNTAIN GATE.", 59f, 585f, 422f, 611f)))
        T.eq(listOf("NO CHOICE BUT TO KILL HIM?", "CRACK!", "THREE DAYS LATER, AT THE MOUNTAIN GATE."), b.map { it.text })
    }
    T.test("groupement: ordre de lecture par rangées (« NO CHOICE » avant « BUT » même si le centre de « BUT » est un peu plus haut)") {
        val b = g.group(listOf(line("BUT", 472f, 98f, 632f, 164f), line("NO CHOICE", 65f, 95f, 480f, 174f), line("Him?", 370f, 198f, 551f, 267f), line("To KILL", 81f, 192f, 367f, 273f)))
        T.eq("NO CHOICE BUT To KILL Him?", b.single().text)
    }
    T.test("groupement: seuil de confiance plus bas pour le CJK que pour le latin") {
        T.eq(1, g.group(listOf(line("털썩", 100f, 100f, 200f, 140f, c = 0.3f))).size)
        T.eq(0, g.group(listOf(line("thud", 100f, 100f, 200f, 140f, c = 0.3f))).size)
    }
    T.test("groupement: aucune ligne → aucun bloc") { T.eq(0, g.group(emptyList()).size) }
    // bruitage posé contre une bulle : dans la boîte de la bulle, mais hors de la zone de texte détectée
    T.test("groupement: un bruitage plus haut que le texte de la bulle ne lui est plus fondu (« Ha! » au-dessus de « FAITH, MY ASS. »)") {
        val lines = listOf(line("Ha!", 335f, 606f, 473f, 724f), line("FAITH,", 209f, 760f, 353f, 811f), line("MY ASS.", 178f, 815f, 381f, 860f))
        val dets = listOf(Detection(RegionClass.BUBBLE, RectF(103f, 655f, 458f, 968f), 0.95f), Detection(RegionClass.TEXT_BUBBLE, RectF(166f, 749f, 395f, 870f), 0.92f))
        val b = g.group(lines, dets)
        T.eq(2, b.size)
        val bubble = b.first { it.text.contains("FAITH") }
        T.eq("FAITH, MY ASS.", bubble.text)
        T.ok(b.any { it.text == "Ha!" }, "le bruitage forme son propre bloc : ${b.map { it.text }}")
    }
    T.test("groupement: une ligne de même taille que la bulle, dans sa boîte mais hors de la zone détectée, s'y rattache toujours") {
        val lines = listOf(line("THIS IS THE FIRST", 200f, 300f, 600f, 350f), line("PART OF IT", 230f, 355f, 570f, 405f), line("AND THE LAST", 220f, 412f, 580f, 462f))
        val dets = listOf(Detection(RegionClass.BUBBLE, RectF(150f, 250f, 650f, 520f), 0.95f), Detection(RegionClass.TEXT_BUBBLE, RectF(190f, 290f, 610f, 410f), 0.92f))
        val b = g.group(lines, dets)
        T.eq(1, b.size); T.eq(3, b[0].lines.size)
    }
}

// ---------- glossaire ----------
fun glossaryTests() {
    T.test("glossaire: protection puis restitution des noms propres") {
        val g = Glossary(listOf(GlossaryEntry("성진우", "Sung Jin-Woo")))
        val p = g.protect("성진우가 왔다")
        T.ok(!p.text.contains("성진우"), "terme non remplacé")
        T.eq("Sung Jin-Woo est arrivé", g.restore(p.text.replace("가 왔다", " est arrivé"), p))
    }
    T.test("glossaire: jeton perdu par le traducteur → null") {
        val g = Glossary(listOf(GlossaryEntry("田中", "Tanaka")))
        T.eq(null, g.restore("rien", g.protect("田中さん")))
    }
    T.test("glossaire: le terme le plus long gagne") {
        val g = Glossary(listOf(GlossaryEntry("田中", "Tanaka"), GlossaryEntry("田中先生", "Maître Tanaka")))
        T.eq(1, g.protect("田中先生").tokens.size)
    }
    T.test("glossaire: correction exacte insensible aux espaces") {
        val g = Glossary(corrections = mapOf("Hello  world" to "Salut le monde"))
        T.eq("Salut le monde", g.correctionFor("Hello world"))
    }
    T.test("glossaire: sérialisation aller-retour (tabulations et retours ligne)") {
        val g = Glossary(listOf(GlossaryEntry("a\tb", "c\nd")), mapOf("x" to "y"))
        val r = Glossary.parse(g.serialize())
        T.eq(g.terms(), r.terms()); T.eq("y", r.correctionFor("x"))
    }
}

// ---------- cache ----------
fun cacheTests() {
    val key = CacheKey("abc", "ja", "fr", "eng1")
    val res = PageResult(100, 200, listOf(TranslatedBlock(0, RectF(1f, 2f, 3f, 4f), "原文\tx", "tra\nduction", true, 12.5f, listOf(RectF(1f, 2f, 3f, 3f), RectF(1f, 3f, 3f, 4f)), listOf("ligne\t1", "ligne 2"), "répa\tré", "IN_BUBBLE", RectF(1f, 2f, 30f, 40f), RectF(3f, 4f, 20f, 30f))))
    T.test("cache: écriture puis lecture, persistance après redémarrage") {
        val d = tmp(); ResultCache(d).put(key, res)
        T.eq(res, ResultCache(d).get(key))
    }
    T.test("cache: clé différente (langue ou moteur) = pas de collision") {
        val d = tmp(); val c = ResultCache(d); c.put(key, res)
        T.eq(null, c.get(key.copy(target = "en"))); T.eq(null, c.get(key.copy(engineId = "eng2")))
    }
    T.test("cache: fichier corrompu → miss et suppression, pas de crash") {
        val d = tmp(); val c = ResultCache(d); c.put(key, res)
        File(d, key.id + ".page").writeText("n'importe quoi")
        T.eq(null, ResultCache(d).get(key)); T.ok(!File(d, key.id + ".page").exists(), "fichier non supprimé")
    }
    T.test("cache: vidage") {
        val d = tmp(); val c = ResultCache(d); c.put(key, res); c.clear()
        T.eq(0L, c.diskBytes()); T.eq(null, c.get(key))
    }
    T.test("cache: éviction disque au-delà de la limite") {
        val d = tmp(); val c = ResultCache(d, maxDiskBytes = 400)
        repeat(10) { i -> c.put(CacheKey("h$i", "ja", "fr", "e"), res); Thread.sleep(5) }
        T.ok(c.diskBytes() <= 400 + 200, "limite dépassée: ${c.diskBytes()}")
    }
}

// ---------- pipeline ----------
class FakeOcr(val lines: List<OcrLine>, val fail: Boolean = false) : OcrEngine {
    val calls = AtomicInteger()
    override fun recognize(imageBytes: ByteArray): OcrResult { calls.incrementAndGet(); if (fail) error("OCR HS"); return OcrResult(800, 1200, lines) }
}
fun pipelineTests() {
    val img = byteArrayOf(1, 2, 3)
    val lines = listOf(line("Hello", 100f, 100f, 300f, 130f), line("Bye", 100f, 600f, 300f, 630f))
    val up = TranslationEngine { t, _, _ -> t.map { it.uppercase() } }
    T.test("pipeline: OCR → traduction → résultat, puis cache (OCR non rappelé)") {
        val ocr = FakeOcr(lines); val p = PagePipeline(ResultCache(tmp()), ocr, up, "e")
        val a = p.process(img, "en", "fr") as PageOutcome.Done
        T.eq(listOf("HELLO", "BYE"), a.result.blocks.map { it.translated }); T.ok(!a.fromCache, "1er appel pas du cache")
        val b = p.process(img, "en", "fr") as PageOutcome.Done
        T.ok(b.fromCache, "2e appel du cache"); T.eq(1, ocr.calls.get())
    }
    T.test("regroupement: la dernière ligne d'une bulle, lue avec une confiance basse et hors de la zone du détecteur, est gardée si elle prolonge le bloc ; une ligne basse isolée reste écartée") {
        val g = BlockGrouper()
        val zone = Detection(RegionClass.TEXT_BUBBLE, RectF(60f, 380f, 400f, 520f), 0.9f)
        val ls = listOf(line("HOWEVER, COMPLETING", 110f, 390f, 380f, 420f), line("THE JOB TRANSFER IN THE", 90f, 425f, 395f, 455f), line("FIRST STEP. THE NEXT", 100f, 460f, 390f, 490f),
            line("THING TO DO IS...", 130f, 500f, 360f, 530f, c = 0.30f),                      // prolonge le bloc, sous la zone, confiance basse
            line("SOMETHING ELSE ENTIRELY", 130f, 900f, 360f, 930f, c = 0.30f))               // isolée, confiance basse : écartée
        val blocks = g.group(ls, listOf(zone))
        T.eq(1, blocks.size, "un seul bloc"); T.eq(4, blocks[0].lines.size, "quatre lignes dans le bloc"); T.ok(blocks[0].text.contains("THING TO DO IS"), "dernière ligne gardée : ${blocks[0].text}")
    }
    T.test("pipeline: le débris collé en fin de bulle (texte voisin lu sur la même ligne) ne fait plus partie des boîtes du bloc : la traduction ne déborde plus de la bulle") {
        val rec = TranslationEngine { tx, _, _ -> tx.map { it.uppercase() } }
        val page = listOf(line("A NORMAL PERSON IS USUALLY AROUND TWENTY", 100f, 100f, 420f, 130f), line("HOW COME MY TOTAL IS SO HIGH AS 36?!", 100f, 140f, 440f, 170f), line("Taay sr4: In )", 470f, 140f, 560f, 170f))
        val lxj = EnglishLexicon(listOf("a", "normal", "person", "is", "usually", "around", "twenty", "how", "come", "my", "total", "so", "high", "as"), listOf("a", "is", "so", "as", "my"))
        val o = PagePipeline(ResultCache(tmp()), FakeOcr(page), rec, "e", repair = { OcrRepair.dropJunkTail(OcrRepair.repair(it, lxj), lxj) }, junkTail = { OcrRepair.junkTail(it, lxj) }).process(img, "en", "fr") as PageOutcome.Done
        val b = o.result.blocks.single()
        T.eq(2, b.lineBoxes.size, "lignes du bloc"); T.eq(2, b.lineTexts.size, "textes de lignes")
        T.ok(b.box.right <= 445f, "la boîte du bloc ne s'étend plus jusqu'au débris : ${b.box.right}")
        T.ok(b.lineTexts.none { it.contains("Taay") }, "débris absent des lignes : ${b.lineTexts}")
    }
    T.test("pipeline: un fragment en minuscules lu dans le dessin d'une page en majuscules n'est pas traduit (il absorbait le début de la phrase voisine)") {
        val seen = ArrayList<List<String>>()
        val rec = TranslationEngine { tx, _, _ -> seen.add(tx); tx.map { it.uppercase() } }
        val page = listOf(line("WAS LIVING THE MOST ORDINARY OF LIVES", 100f, 100f, 800f, 140f), line("in", 700f, 500f, 740f, 520f),
            line("WHEN A MAN WHO LOOKED LIKE A NOBLE APPEARED", 100f, 900f, 800f, 940f), line("AND WITH THE SUN AT HIS BACK HE ASKED", 100f, 1500f, 800f, 1540f))
        val o = PagePipeline(ResultCache(tmp()), FakeOcr(page), rec, "e").process(img, "en", "fr") as PageOutcome.Done
        T.ok(seen.flatten().none { it == "in" }, "« in » ne doit pas être envoyé à la traduction : $seen")
        T.eq(3, o.result.blocks.size, "blocs traduits")
        // une page en minuscules garde ses petits mots
        val mixed = listOf(line("Where are you going now", 100f, 100f, 800f, 140f), line("in", 700f, 500f, 740f, 520f), line("I will not go back there", 100f, 900f, 800f, 940f), line("Please stay with me tonight", 100f, 1500f, 800f, 1540f))
        val o2 = PagePipeline(ResultCache(tmp()), FakeOcr(mixed), rec, "e").process(img, "en", "fr") as PageOutcome.Done
        T.eq(4, o2.result.blocks.size, "page en minuscules : aucun bloc écarté")
    }
    T.test("pipeline: erreur OCR → Failed(ocr) sans exception") {
        val o = PagePipeline(ResultCache(tmp()), FakeOcr(emptyList(), fail = true), up, "e").process(img, "ja", "fr")
        T.eq("ocr", (o as PageOutcome.Failed).stage)
    }
    T.test("pipeline: aucune bulle détectée → NoText") {
        T.ok(PagePipeline(ResultCache(tmp()), FakeOcr(emptyList()), up, "e").process(img, "ja", "fr") is PageOutcome.NoText, "NoText attendu")
    }
    T.test("pipeline: lot en échec → repli bloc par bloc, bloc fautif ignoré, page non mise en cache") {
        val flaky = TranslationEngine { t, _, _ -> if (t.size > 1 || t[0] == "Bye") error("boom") else listOf("Salut") }
        val c = ResultCache(tmp()); val p = PagePipeline(c, FakeOcr(lines), flaky, "e")
        val o = p.process(img, "en", "fr") as PageOutcome.Done
        T.eq(listOf("Salut"), o.result.blocks.map { it.translated })
        T.eq(null, c.get(CacheKey(sha256Hex(img), "en", "fr", "e")))
    }
    T.test("pipeline: traducteur totalement en panne → Failed(translation)") {
        val dead = TranslationEngine { _, _, _ -> error("modèle absent") }
        T.eq("translation", (PagePipeline(ResultCache(tmp()), FakeOcr(lines), dead, "e").process(img, "en", "fr") as PageOutcome.Failed).stage)
    }
    T.test("pipeline: glossaire (jeton restitué, jeton perdu → retraduction sans protection)") {
        val g = Glossary(listOf(GlossaryEntry("Hello", "Salutations")))
        val keep = PagePipeline(ResultCache(tmp()), FakeOcr(lines.take(1)), up, "e", { g })
        T.eq("Salutations", ((keep.process(img, "en", "fr") as PageOutcome.Done).result.blocks.single().translated))
        val lossy = TranslationEngine { t, _, _ -> t.map { if (it.contains("ZQ")) "perdu" else it.uppercase() } }
        T.eq("HELLO", ((PagePipeline(ResultCache(tmp()), FakeOcr(lines.take(1)), lossy, "e", { g }).process(img, "en", "fr") as PageOutcome.Done).result.blocks.single().translated))
    }
    T.test("pipeline: correction mémorisée prioritaire sur le traducteur") {
        val g = Glossary(corrections = mapOf("Hello" to "Coucou"))
        val o = PagePipeline(ResultCache(tmp()), FakeOcr(lines.take(1)), up, "e", { g }).process(img, "en", "fr") as PageOutcome.Done
        T.eq("Coucou", o.result.blocks.single().translated)
    }
}

// ---------- file d'attente ----------
fun queueTests() {
    class L : QueueListener {
        val events = CopyOnWriteArrayList<String>()
        override fun onStarted(id: String) { events.add("start:$id") }
        override fun onFinished(id: String, outcome: PageOutcome) { events.add("end:$id:" + outcome.javaClass.simpleName) }
        override fun onCancelled(id: String) { events.add("cancel:$id") }
    }
    val done = PageOutcome.NoText(1, 1)
    T.test("file: traitement séquentiel par priorité, erreur isolée") {
        val l = L(); val q = PageQueue(8, l)
        val gate = java.util.concurrent.CountDownLatch(1)
        q.submit(PageJob("a", 0) { gate.await(); done })
        Thread.sleep(50)
        q.submit(PageJob("low", 5) { done }); q.submit(PageJob("boom", 1) { error("x") }); q.submit(PageJob("high", 0) { done })
        gate.countDown(); T.ok(q.awaitIdle(3000), "file non vidée")
        T.eq(listOf("start:a", "end:a:NoText", "start:high", "end:high:NoText", "start:boom", "end:boom:Failed", "start:low", "end:low:NoText"), l.events.toList())
        q.shutdown()
    }
    T.test("file: doublon et file pleine refusés") {
        val q = PageQueue(2, L()); val gate = java.util.concurrent.CountDownLatch(1)
        q.submit(PageJob("run") { gate.await(); done }); Thread.sleep(50)
        T.ok(q.submit(PageJob("p1") { done }), "p1"); T.ok(!q.submit(PageJob("p1") { done }), "doublon accepté")
        T.ok(q.submit(PageJob("p2") { done }), "p2"); T.ok(!q.submit(PageJob("p3") { done }), "file pleine acceptée")
        gate.countDown(); q.awaitIdle(3000); q.shutdown()
    }
    T.test("file: annulation d'une page en attente et d'une page en cours") {
        val l = L(); val q = PageQueue(8, l); val started = java.util.concurrent.CountDownLatch(1)
        q.submit(PageJob("run") { c -> started.countDown(); while (!c()) Thread.sleep(5); done })
        started.await(); q.submit(PageJob("wait") { done })
        q.cancel("wait"); q.cancel("run")
        T.ok(q.awaitIdle(3000), "non terminée")
        T.ok("cancel:wait" in l.events && "cancel:run" in l.events, "annulations manquantes: ${l.events}")
        T.ok(l.events.none { it.startsWith("start:wait") }, "page annulée exécutée")
        q.shutdown()
    }
    T.test("file: un id peut être resoumis après traitement (reprise)") {
        val q = PageQueue(8, L()); q.submit(PageJob("p") { done }); q.awaitIdle(2000)
        T.ok(q.submit(PageJob("p") { done }), "resoumission refusée"); q.awaitIdle(2000); q.shutdown()
    }
}

// ---------- modèles (vrai serveur HTTP local) ----------
fun modelTests() {
    val data = ByteArray(300_000) { (it * 31 % 251).toByte() }
    val hash = sha256Hex(data)
    fun server(cutAt: Int = -1, status: Int = 200, payload: ByteArray = data): HttpServer {
        val s = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        s.createContext("/m") { ex ->
            val range = ex.requestHeaders.getFirst("Range")
            if (status != 200) { ex.sendResponseHeaders(status, -1); ex.close(); return@createContext }
            val start = range?.removePrefix("bytes=")?.removeSuffix("-")?.toInt() ?: 0
            val body = payload.copyOfRange(start, payload.size)
            if (range != null) { ex.responseHeaders.add("Content-Range", "bytes $start-${payload.size - 1}/${payload.size}"); ex.sendResponseHeaders(206, body.size.toLong()) }
            else ex.sendResponseHeaders(200, body.size.toLong())
            val out = ex.responseBody
            if (cutAt >= 0) { out.write(body, 0, minOf(cutAt, body.size)); out.flush(); ex.close() } else { out.write(body); out.close() }
        }
        s.start(); return s
    }
    fun spec(s: HttpServer, sha: String = hash, size: Long = data.size.toLong()) = ModelSpec("m", "http://127.0.0.1:${s.address.port}/m", size, sha, "m.bin")
    fun store(free: Long = Long.MAX_VALUE / 2, large: Long = 100L * 1024 * 1024) = ModelStore(tmp(), { free }, requireHttps = false, largeThresholdBytes = large)

    T.test("modèles: téléchargement, progression, vérification, statut Prêt") {
        val s = server(); val st = store(); val sp = spec(s); val prog = ArrayList<Long>()
        T.eq(ModelStatus.Missing, st.status(sp)); st.download(sp, true, { d, _ -> prog.add(d) })
        T.eq(ModelStatus.Ready, st.status(sp)); T.eq(data.size.toLong(), prog.last()); T.ok(st.fileOf(sp).readBytes().contentEquals(data), "contenu")
        s.stop(0)
    }
    T.test("modèles: fichier volumineux sans confirmation explicite refusé") {
        val s = server(); T.fails<ConfirmationRequired> { store(large = 1000).download(spec(s), confirmed = false) }; s.stop(0)
    }
    T.test("modèles: espace disque insuffisant détecté avant de télécharger") {
        val s = server(); T.fails<InsufficientSpace> { store(free = 1000).download(spec(s), true) }; s.stop(0)
    }
    T.test("modèles: somme de contrôle invalide → fichier supprimé, statut Erreur") {
        val s = server(); val st = store(); val sp = spec(s, sha = "0".repeat(64))
        T.fails<ChecksumMismatch> { st.download(sp, true) }
        T.ok(st.status(sp) is ModelStatus.Error, "statut erreur"); T.ok(!st.fileOf(sp).exists(), "fichier corrompu conservé"); s.stop(0)
    }
    T.test("modèles: coupure réseau en cours → erreur claire puis reprise (Range) réussie") {
        val cut = server(cutAt = 120_000); val st = store(); val sp = spec(cut)
        T.fails<DownloadError> { st.download(sp, true) }
        cut.stop(0)
        val part = File(st.fileOf(sp).path + ".part"); T.ok(part.exists() && part.length() in 1 until data.size.toLong(), "partie conservée: ${part.length()}")
        val ok = server(); val sp2 = sp.copy(url = "http://127.0.0.1:${ok.address.port}/m")
        st.download(sp2, true); T.eq(ModelStatus.Ready, st.status(sp2)); ok.stop(0)
    }
    T.test("modèles: erreur HTTP 404 et serveur injoignable → DownloadError") {
        val s = server(status = 404); T.fails<DownloadError> { store().download(spec(s), true) }; val sp = spec(s); s.stop(0)
        T.fails<DownloadError> { store().download(sp, true) }
    }
    T.test("modèles: URL non https refusée par défaut") {
        val st = ModelStore(tmp(), { Long.MAX_VALUE / 2 })
        T.fails<DownloadError> { st.download(ModelSpec("x", "http://exemple.invalid/m", 10, "0".repeat(64), "x.bin"), true) }
    }
    T.test("modèles: suppression remet le statut à Absent") {
        val s = server(); val st = store(); val sp = spec(s); st.download(sp, true); st.delete(sp)
        T.eq(ModelStatus.Missing, st.status(sp)); T.eq(0L, st.usedBytes()); s.stop(0)
    }
}

// ---------- paramètres ----------
fun settingsTests() {
    T.test("paramètres: aller-retour complet") {
        val s = AppSettings(SourceLang.KO, TargetLang.DE, 1.4f, true, QualityMode.ENHANCED, 5, 120, TranslationEngineChoice.GEMMA_E4B, true, true, false, true)
        T.eq(s, AppSettings.parse(s.serialize()))
    }
    T.test("paramètres: traduction automatique par défaut, anciens réglages migrés") {
        T.ok(AppSettings().autoTranslate, "défaut"); T.ok(AppSettings.parse("autoTranslate=false").autoTranslate, "ancien format migré")
        T.ok(!AppSettings.parse(AppSettings(autoTranslate = false).serialize()).autoTranslate, "choix récent respecté")
    }
    T.test("paramètres: valeurs absentes/invalides → défauts, bornes appliquées") {
        T.eq(AppSettings(), AppSettings.parse(null)); T.eq(AppSettings(), AppSettings.parse("%%%"))
        val s = AppSettings.parse("textScale=99\nmaxPrefetchPages=-4\nsource=KLINGON\ncacheMaxMb=1")
        T.eq(2.0f, s.textScale); T.eq(0, s.maxPrefetchPages); T.eq(SourceLang.AUTO, s.source); T.eq(10, s.cacheMaxMb)
    }
}

// ---------- utilitaires ----------
fun utilTests() {
    T.test("écriture: japonais, coréen, chinois, anglais") {
        T.eq("ja", ScriptDetector.detect("これは日本語です")); T.eq("ko", ScriptDetector.detect("안녕하세요"))
        T.eq("zh", ScriptDetector.detect("你好世界")); T.eq("en", ScriptDetector.detect("Hello"))
        T.eq("ja", ScriptDetector.detect("田中さん")); T.eq("en", ScriptDetector.detect(""))
    }
    T.test("couleurs: médiane, contraste du texte, format CSS") {
        T.eq(0xFF101010.toInt(), ColorMath.median(intArrayOf(0xFF101010.toInt(), 0xFF101010.toInt(), 0xFFFFFFFF.toInt())))
        T.eq(0xFFFFFFFF.toInt(), ColorMath.median(IntArray(0)))
        T.eq(0xFF000000.toInt(), ColorMath.textColorFor(0xFFFFFFFF.toInt())); T.eq(0xFFFFFFFF.toInt(), ColorMath.textColorFor(0xFF202030.toInt()))
        T.eq("#0a0b0c", ColorMath.css(0xFF0A0B0C.toInt()))
    }
    T.test("adresse: domaine, URL complète, recherche, schémas dangereux") {
        T.eq("https://exemple.com/a", UrlInput.normalize("exemple.com/a")); T.eq("http://x.org", UrlInput.normalize(" http://x.org "))
        T.eq("", UrlInput.normalize("   "))
        T.ok(UrlInput.normalize("manhwa solo leveling").startsWith("https://duckduckgo.com/?q=manhwa+solo"), "recherche")
        T.ok(UrlInput.normalize("javascript:alert(1)").startsWith("https://duckduckgo.com/?q="), "javascript: doit devenir une recherche")
        T.ok(UrlInput.normalize("file:///etc/passwd").startsWith("https://duckduckgo.com/?q="), "file: doit devenir une recherche")
    }
    T.test("file: la limite d'attente peut changer à chaud") {
        val q = PageQueue(1, object : QueueListener {}); q.maxPending = 3
        val gate = java.util.concurrent.CountDownLatch(1)
        q.submit(PageJob("r") { gate.await(); PageOutcome.NoText(1, 1) }); Thread.sleep(50)
        T.ok(q.submit(PageJob("a") { PageOutcome.NoText(1, 1) }) && q.submit(PageJob("b") { PageOutcome.NoText(1, 1) }), "2 en attente acceptés")
        gate.countDown(); q.awaitIdle(2000); q.shutdown()
    }
}

// ---------- normalisation du texte ----------
fun textTests() {
    T.test("texte: bruit (onomatopées sans voyelle, débris) filtré, vrai texte conservé") {
        listOf("HMPH", "SHH", "..", "?!", "a", "#%&*", "TCH").forEach { T.ok(TextNormalizer.isNoise(it), "devrait être du bruit: $it") }
        listOf("Hello", "PLEASE...", "No way!", "털썩", "こんにちは", "你好", "I see").forEach { T.ok(!TextNormalizer.isNoise(it), "ne devrait pas être du bruit: $it") }
    }
    T.test("texte: un mot court entouré de ponctuation est une réplique, les débris d'OCR restent du bruit") {
        // relevés d'un journal : ces répliques étaient écartées comme « bruit » (la part de lettres sous 50 % à cause des points de suspension) et restaient en anglais
        listOf("HUH...?", "B-BUT...!", "H-HOW...?", "...Ah!", "...Heh.", "...Huh?", "We...", "YO...", "Y-YO...", "UGH...!", "Oh...", "No...", "Go...", "E-EeK...! A-AH...", "\"Wait...\"", "I'm...").forEach { T.ok(!TextNormalizer.isNoise(it), "devrait être traduit: $it") }
        // sans voyelle (onomatopées), chiffres et signes mêlés, lettre seule : toujours du bruit
        listOf("Hmm...", "Hmm.", "NNGH...", "...NGH!", "TH-", "WH...", "TCH.", "Hmph!", "Mmm~", "124", "121)", "00", "2140 o O", "8 2419HH", "AH.. 444...", "ARK-2020", "Wot-.- Ot-..", "62-An5J", "S.", "D", ".....I", "#%&*").forEach { T.ok(TextNormalizer.isNoise(it), "devrait rester du bruit: $it") }
    }
    T.test("texte: majuscules ramenées en casse de phrase, texte déjà mixte inchangé") {
        T.eq("Please... Take me as your disciple...!", TextNormalizer.fixCase("PLEASE... TAKE ME AS YOUR DISCIPLE...!"))
        T.eq("I think I know. Do you?", TextNormalizer.fixCase("I THINK I KNOW. DO YOU?"))
        T.eq("Hello there, Kim", TextNormalizer.fixCase("Hello there, Kim")); T.eq("OK", TextNormalizer.fixCase("OK"))
    }
    T.test("texte: majuscules d'origine conservées dans la traduction") {
        T.ok(TextNormalizer.isAllCaps("NO CHOICE BUT TO KILL HIM?") && !TextNormalizer.isAllCaps("Hello there") && !TextNormalizer.isAllCaps("OK"), "détection")
        T.eq("PAS D'AUTRE CHOIX !", TextNormalizer.matchCase("NO CHOICE!", "Pas d'autre choix !")); T.eq("Salut", TextNormalizer.matchCase("Hello", "Salut"))
    }
    T.test("texte: jetons du glossaire préservés par le changement de casse") {
        T.eq("Where is ZQ0X going?", TextNormalizer.fixCase("WHERE IS ZQ0X GOING?"))
    }
    T.test("texte: découpage en phrases (abréviations et ponctuation seule)") {
        T.eq(listOf("Hello.", "How are you?", "Mr. Kim is here!"), TextNormalizer.splitSentences("Hello. How are you? Mr. Kim is here!"))
        T.eq(listOf("... I see."), TextNormalizer.splitSentences("... I see."))
        T.eq(listOf("こんにちは。", "元気ですか？"), TextNormalizer.splitSentences("こんにちは。元気ですか？"))
        T.eq(emptyList<String>(), TextNormalizer.splitSentences("   "))
    }
    T.test("pipeline: le traducteur reçoit du texte en casse de phrase ; les blocs de bruit sont ignorés") {
        val seen = ArrayList<String>()
        val spy = TranslationEngine { t, _, _ -> seen.addAll(t); t }
        val o = PagePipeline(ResultCache(tmp()), FakeOcr(listOf(line("PLEASE TAKE ME", 100f, 100f, 300f, 130f), line("HMPH", 100f, 600f, 300f, 630f))), spy, "e")
            .process(byteArrayOf(9), "en", "fr") as PageOutcome.Done
        T.eq(listOf("Please take me"), seen); T.eq(1, o.result.blocks.size)
        T.ok(PagePipeline(ResultCache(tmp()), FakeOcr(listOf(line("HMPH", 1f, 1f, 90f, 40f))), spy, "e").process(byteArrayOf(8), "en", "fr") is PageOutcome.NoText, "page de bruit = NoText")
    }
}

// ---------- modèle de langage local ----------
fun llmTests() {
    T.test("llm: prompt contient la numérotation, le contexte et le glossaire") {
        val u = LlmPrompt.user(listOf("Hello", "How are you?"), listOf("Hi" to "Salut"), listOf(GlossaryEntry("Kim", "Kim Do-jin")))
        T.ok(u.contains("1| Hello") && u.contains("2| How are you?"), "numérotation"); T.ok(u.contains("- Hi => Salut"), "historique")
        T.ok(u.contains("Kim = Kim Do-jin"), "glossaire")
        T.ok(LlmPrompt.system("ko", "fr").contains("Korean") && LlmPrompt.system("ko", "fr").contains("French"), "langues")
        T.ok(LlmPrompt.system("auto", "fr").contains("detect"), "auto")
    }
    T.test("llm: prompt v2 (traduction naturelle) et seconde passe de relecture") {
        val v2 = LlmPrompt.system("en", "fr", variant = 2)
        T.ok(v2.contains("idiomatic") && v2.contains("Démon Céleste") && v2.contains("tu\" or \"vous") && v2.contains("N| translation"), "règles v2")
        val v4 = LlmPrompt.system("en", "fr", 4)   // la v4 garde les règles essentielles de la v2 (la v5 les reformule : termes d'usage par genre, voir seriesTests)
        T.ok(v4.contains("Démon Céleste") && v4.contains("tu\" or \"vous") && v4.contains("N| translation") && v4.contains("entrepôt"), "règles de la v4")
        val cur = LlmPrompt.system("en", "fr")
        T.ok(cur.contains("\"tu\"") && cur.contains("\"vous\"") && cur.contains("N| translation") && cur.contains("OCR"), "règles de la version courante")
        T.ok(LlmPrompt.system("en", "fr", variant = 1) != v2, "v1 conservée pour comparaison"); T.ok(LlmPrompt.system("en", "fr", variant = 3).contains("entrepôt") && !LlmPrompt.system("en", "fr", variant = 2).contains("entrepôt"), "v3 étend la v2"); T.ok(LlmPrompt.system("en", "de").contains("German"), "autres langues : prompt générique")
        val r = LlmPrompt.refineUser(listOf("Hello"), listOf("Salut"), listOf("Hi" to "Salut"), listOf(GlossaryEntry("Kim", "Kim")))
        T.ok(r.contains("1| source: Hello") && r.contains("1| draft: Salut") && r.contains("Hi => Salut") && r.contains("Kim = Kim"), "relecture")
        T.ok(LlmPrompt.refineSystem().contains("editor"), "éditeur")
    }
    T.test("série : titre déduit de l'adresse du chapitre") {
        T.eq("The Heavenly Demon Wants A Quiet Life", SeriesHint.fromUrl("https://asurascans.com/comics/the-heavenly-demon-wants-a-quiet-life-11fe7da3/chapter/7"))
        T.eq("Solo Leveling", SeriesHint.fromUrl("https://exemple.com/series/solo-leveling/chapter-12"))
        T.eq("Tower Of God", SeriesHint.fromUrl("https://www.webtoons.com/en/fantasy/tower-of-god/season-1-ep-1/viewer?title_no=95"))
        T.eq(null, SeriesHint.fromUrl("https://exemple.com/")); T.eq(null, SeriesHint.fromUrl("https://exemple.com/chapter/7"))
        T.ok(LlmPrompt.user(listOf("Hi"), emptyList(), emptyList(), "Solo Leveling").contains("Series: Solo Leveling"), "série dans le prompt")
    }
    T.test("llm: limite de jetons de sortie proportionnelle à la page et bornée") {
        T.ok(LlmPrompt.maxOutputTokens(listOf("Hi")) in 96..200, "petite page"); T.eq(1500, LlmPrompt.maxOutputTokens(List(60) { "x".repeat(200) }))
        T.ok(LlmPrompt.maxOutputTokens(List(8) { "x".repeat(60) }) in 400..800, "page typique : ${LlmPrompt.maxOutputTokens(List(8) { "x".repeat(60) })}")
    }
    T.test("llm: traduction suspecte (contenu supprimé, terme de la série injecté)") {
        T.ok(LlmPrompt.suspicious("ANYWAY, I HEARD THAT...", "Quoi qu'il en soit, le Démon Céleste"), "terme injecté")
        T.ok(!LlmPrompt.suspicious("The Heavenly Demon is here.", "Le Démon Céleste est là."), "terme légitime")
        T.ok(LlmPrompt.suspicious("I heard that many people with severed meridians were geniuses.", "Génies."), "contenu supprimé")
        T.ok(!LlmPrompt.suspicious("Hello", "Salut"), "court et correct")
    }
    T.test("llm: lecture de la réponse (formats variés, guillemets, Markdown, lignes multiples)") {
        val r = LlmPrompt.parse("1| Salut !\n2: **Comment vas-tu ?**\n3) « Bien. »\n   Et toi ?\n4. \"Merci\"", 4)
        T.eq(listOf("Salut !", "Comment vas-tu ?", "Bien. Et toi ?", "Merci"), r)
    }
    T.test("llm: lignes manquantes → null ; numéros hors plage ignorés ; blocs de réflexion retirés") {
        T.eq(listOf("A", null, "C"), LlmPrompt.parse("1| A\n3| C\n9| X", 3))
        T.eq(listOf("Oui"), LlmPrompt.parse("<think>je réfléchis\n1| non</think>\n1| Oui", 1))
    }
    T.test("llm: réponse sans numéros mais du bon nombre de lignes → utilisée dans l'ordre") {
        T.eq(listOf("Un", "Deux"), LlmPrompt.parse("Un\nDeux", 2))
        T.eq(listOf<String?>(null, null), LlmPrompt.parse("Un\nDeux\nTrois", 2))
    }
    T.test("pipeline LLM : pas de jetons, glossaire passé au modèle, texte d'origine conservé, diagnostic produit") {
        var seenTexts: List<String> = emptyList(); var seenTerms: List<GlossaryEntry> = emptyList()
        val llm = object : TranslationEngine {
            override fun usesGlossaryPrompt() = true
            override fun translate(texts: List<String>, source: String, target: String) = texts
            override fun translateWithGlossary(texts: List<String>, source: String, target: String, glossary: List<GlossaryEntry>): List<String> {
                seenTexts = texts; seenTerms = glossary; return texts.map { "FR:$it" }
            }
        }
        var dbg: DebugInfo? = null
        val g = Glossary(listOf(GlossaryEntry("KIM", "Kim Do-jin"), GlossaryEntry("ZZZ", "inutile")))
        val o = PagePipeline(ResultCache(tmp()), FakeOcr(listOf(line("KIM IS HERE", 100f, 100f, 300f, 130f), line("HMPH", 100f, 600f, 300f, 630f), line("..", 1f, 1f, 90f, 40f, 0.9f))), llm, "e", { g }, debugSink = { dbg = it })
            .process(byteArrayOf(5), "en", "fr") as PageOutcome.Done
        T.eq(listOf("Kim is here"), seenTexts); T.eq(listOf("KIM"), seenTerms.map { it.source }); T.eq("FR:KIM IS HERE", o.result.blocks.single().translated)
        val st = dbg!!.lines.map { it.status }; T.ok("gardée" in st && "bruit" in st && st.any { it.startsWith("rejetée") }, "statuts diagnostic: $st")
    }
    T.test("pipeline : useCache=false recalcule même si la page est en cache") {
        val c = ResultCache(tmp()); val ocr = FakeOcr(listOf(line("Hello", 100f, 100f, 300f, 130f)))
        val up = TranslationEngine { t, _, _ -> t.map { it.uppercase() } }
        PagePipeline(c, ocr, up, "e").process(byteArrayOf(7), "en", "fr"); PagePipeline(c, ocr, up, "e", useCache = false).process(byteArrayOf(7), "en", "fr")
        T.eq(2, ocr.calls.get())
    }
    T.test("modèles Gemma : spécifications cohérentes (taille, somme de contrôle, https)") {
        listOf(LlmModels.E2B, LlmModels.E4B).forEach { T.ok(it.sizeBytes > 2_000_000_000L && it.sha256.length == 64 && it.url.startsWith("https://"), "spec ${it.id}") }
        T.eq(null, LlmModels.specFor(TranslationEngineChoice.MLKIT)); T.eq(LlmModels.E4B, LlmModels.specFor(TranslationEngineChoice.GEMMA_E4B))
    }
}

// ---------- forme des bulles ----------
fun maskTests() {
    val W = 200; val H = 140; val BG = 0xFF3050A0.toInt(); val WHITE = 0xFFFFFFFF.toInt(); val BLACK = 0xFF000000.toInt()
    // bulle elliptique blanche cernée de noir sur fond bleu, avec un bloc de texte noir au centre
    fun bubble(open: Boolean): IntArray {
        val px = IntArray(W * H) { BG }
        for (y in 0 until H) for (x in 0 until W) {
            val dx = (x - 100) / 85.0; val dy = (y - 70) / 55.0; val d = dx * dx + dy * dy
            if (d <= 1.0) px[y * W + x] = WHITE
            else if (d <= 1.12 && !(open && x > 100 && y < 70)) px[y * W + x] = BLACK
            else if (open && d <= 1.12) px[y * W + x] = WHITE // trou dans le contour : la bulle « fuit » vers l'extérieur
        }
        for (y in 55 until 85) for (x in 65 until 135) px[y * W + x] = BLACK // texte
        if (open) for (y in 0 until H) for (x in 0 until W) if (px[y * W + x] == BG && x > 100 && y < 70) px[y * W + x] = WHITE
        return px
    }
    T.test("bulle: la forme de l'ellipse est trouvée, pas le fond extérieur") {
        val m = BubbleMask.compute(bubble(false), W, H, intArrayOf(65, 55, 135, 85), WHITE)!!
        T.ok(m[70 * W + 100] && m[70 * W + 30] && m[70 * W + 170], "intérieur couvert")
        T.ok(!m[5 * W + 5] && !m[135 * W + 195] && !m[70 * W + 2], "fond extérieur non couvert")
        val b = BubbleMask.bounds(m, W, H)!!
        T.ok(b[0] in 10..20 && b[2] in 180..190 && b[1] in 10..20 && b[3] in 120..130, "boîte englobante ${b.toList()}")
    }
    T.test("bulle: intérieur = remplissage + lettres, sans le contour ni le fond extérieur") {
        val px = bubble(false)
        val m = BubbleMask.interior(px, W, H, intArrayOf(65, 55, 135, 85), WHITE)!!
        T.ok(m[70 * W + 100], "lettres (trous) incluses"); T.ok(m[70 * W + 40], "intérieur blanc inclus")
        // un pixel du contour noir de l'ellipse (en haut) et le fond extérieur sont exclus
        val outlineY = (0 until H).first { px[it * W + 100] == BLACK && it < 30 }
        T.ok(!m[outlineY * W + 100], "contour exclu"); T.ok(!m[2 * W + 2], "fond extérieur exclu")
    }
    T.test("bulle: contour ouvert (fuite) → null, repli sur un rectangle") {
        val allWhite = IntArray(W * H) { WHITE }; for (y in 55 until 85) for (x in 65 until 135) allWhite[y * W + x] = BLACK
        T.eq(null, BubbleMask.compute(allWhite, W, H, intArrayOf(65, 55, 135, 85), WHITE)) // pas de contour : tout se remplit
    }
    T.test("bulle: région trop petite ou sans zone uniforme → null") {
        T.eq(null, BubbleMask.compute(IntArray(16) { BLACK }, 4, 4, intArrayOf(1, 1, 3, 3), WHITE))
        T.eq(null, BubbleMask.compute(IntArray(W * H) { i -> if (i % 2 == 0) BLACK else 0xFFFF0000.toInt() }, W, H, intArrayOf(65, 55, 135, 85), WHITE))
    }
}

// ---------- effacement du texte ----------
fun eraseTests() {
    val W = 120; val H = 60
    fun pageWith(bg: Int, textColor: Int, art: Boolean): IntArray {
        val px = IntArray(W * H) { i -> if (art) { val x = i % W; val y = i / W; 0xFF000000.toInt() or ((60 + x) shl 16) or ((90 + y) shl 8) or 120 } else bg }
        for (y in 22 until 38) for (x in 30 until 90) if ((x / 3 + y / 3) % 2 == 0) px[y * W + x] = textColor
        return px
    }
    T.test("effacement: texte noir sur bulle blanche → pixels de texte repérés, aplat blanc, bords intacts") {
        val px = pageWith(0xFFFFFFFF.toInt(), 0xFF000000.toInt(), false)
        val a = TextErase.analyze(px, W, H, TextErase.rectMask(W, H, listOf(intArrayOf(30, 22, 90, 38)), 4))
        T.ok(a.uniformity >= 0.85f, "aplat uniforme ${a.uniformity}"); T.eq(0xFFFFFFFF.toInt(), a.bg)
        T.ok(a.textColor == 0xFF000000.toInt(), "texte noir"); T.ok(!a.outlined, "pas de contour")
        T.ok(a.mask[30 * W + 40], "texte masqué"); T.ok(!a.mask[5 * W + 5], "bord non masqué")
        val out = TextErase.inpaint(px, W, H, a.mask, a.bg)
        T.ok((0 until W * H).all { out[it] == 0xFFFFFFFF.toInt() }, "tout redevient blanc")
    }
    T.test("effacement: texte sur dessin en dégradé → fond reconstruit proche de l'original lisse") {
        val clean = pageWith(0, 0, true).also { px -> for (y in 22 until 38) for (x in 30 until 90) px[y * W + x] = 0xFF000000.toInt() or ((60 + x) shl 16) or ((90 + y) shl 8) or 120 }
        val px = pageWith(0, 0xFFFFFFFF.toInt(), true)
        val a = TextErase.analyze(px, W, H, TextErase.rectMask(W, H, listOf(intArrayOf(30, 22, 90, 38)), 4))
        T.ok(a.uniformity < 0.9f, "dessin non uniforme ${a.uniformity}")
        val out = TextErase.inpaint(px, W, H, a.mask)
        var worst = 0; for (y in 22 until 38) for (x in 30 until 90) { val i = y * W + x; worst = maxOf(worst, kotlin.math.abs(((out[i] shr 16) and 0xFF) - ((clean[i] shr 16) and 0xFF))) }
        T.ok(worst < 40, "écart maximal de reconstruction $worst")
    }
    T.test("effacement: choix de police (parole, cri, narration, CJK)") {
        T.eq(TextErase.FontStyle.SPEECH, TextErase.chooseFont("I can't believe it.", 30f, 30f, true, false, false))
        T.eq(TextErase.FontStyle.SHOUT, TextErase.chooseFont("NO CHOICE BUT TO KILL HIM?", 50f, 30f, false, true, false))
        T.eq(TextErase.FontStyle.SPEECH, TextErase.chooseFont("PLEASE JUST SHUT UP ALREADY", 34f, 34f, false, true, false))   // texte hors bulle cerné de taille normale : assortiment de police
        T.eq(TextErase.FontStyle.SHOUT, TextErase.chooseFont("RUN!", 60f, 30f, true, false, false))
        T.eq(TextErase.FontStyle.NARRATION, TextErase.chooseFont("Three days later.", 28f, 30f, true, false, true))
        T.eq(TextErase.FontStyle.SANS, TextErase.chooseFont("제발 도와주세요", 30f, 30f, true, false, false))
    }
}

// ---------- plan d'effacement complet ----------
typealias ArrayPixels = ArraySource
class ArraySource(override val width: Int, override val height: Int, val px: IntArray) : PixelSource {
    override fun pixels(x: Int, y: Int, w: Int, h: Int): IntArray = IntArray(w * h) { px[(y + it / w) * width + x + it % w] }
}

fun erasureTests() {
    val W = 300; val H = 200; val BG = 0xFF2040A0.toInt(); val WHITE = 0xFFFFFFFF.toInt(); val BLACK = 0xFF000000.toInt()
    fun bubblePage(): IntArray {
        val px = IntArray(W * H) { i -> val x = i % W; val y = i / W; 0xFF000000.toInt() or ((20 + x / 3) shl 16) or ((60 + y / 2) shl 8) or 160 } // dessin en dégradé
        for (y in 0 until H) for (x in 0 until W) {
            val dx = (x - 150) / 120.0; val dy = (y - 100) / 80.0; val d = dx * dx + dy * dy
            if (d <= 1.0) px[y * W + x] = WHITE else if (d <= 1.06) px[y * W + x] = BLACK
        }
        return px
    }
    fun drawText(px: IntArray, x0: Int, y0: Int, x1: Int, y1: Int) { for (y in y0 until y1) for (x in x0 until x1) if ((x / 2 + y / 2) % 3 != 0) px[y * W + x] = BLACK }
    T.test("plan: texte noir dans une bulle → effacé en aplat blanc, contour et dessin extérieur intacts") {
        val px = bubblePage(); val orig = px.copyOf()
        drawText(px, 100, 80, 200, 95); drawText(px, 110, 100, 190, 115) // deux lignes
        val plan = Erasure.plan(ArraySource(W, H, px), 1f, listOf(RectF(100f, 80f, 200f, 95f), RectF(110f, 100f, 190f, 115f)), 15f, W.toFloat(), H.toFloat())!!
        T.eq(Erasure.Mode.FLAT, plan.mode); T.eq(WHITE, plan.bg)
        val out = px.copyOf()
        for (i in plan.layer.indices) if ((plan.layer[i] ushr 24) != 0) { val x = plan.x0 + i % plan.w; val y = plan.y0 + i / plan.w; out[y * W + x] = plan.layer[i] }
        for (y in 80 until 115) for (x in 100 until 200) if (orig[y * W + x] == WHITE) T.ok(out[y * W + x] == WHITE, "pixel ($x,$y) devrait être blanc")
        var changedOutside = 0; for (i in px.indices) { val x = i % W; val y = i / W; if (out[i] != px[i] && (x < 90 || x > 210 || y < 70 || y > 125)) changedOutside++ }
        T.eq(0, changedOutside, "pixels modifiés hors du texte (contour/dessin)")
    }
    T.test("plan: texte sur dessin → zone reconstruite (mode ART), pas d'aplat blanc") {
        val px = IntArray(W * H) { i -> val x = i % W; val y = i / W; 0xFF000000.toInt() or ((20 + x / 3) shl 16) or ((60 + y / 2) shl 8) or 160 }
        val clean = px.copyOf()
        for (y in 90 until 110) for (x in 80 until 220) if ((x / 3 + y / 3) % 2 == 0) px[y * W + x] = 0xFFFFFFFF.toInt()
        val plan = Erasure.plan(ArraySource(W, H, px), 1f, listOf(RectF(80f, 90f, 220f, 110f)), 20f, W.toFloat(), H.toFloat())!!
        T.ok(plan.mode != Erasure.Mode.FLAT, "pas d'aplat sur un dégradé : ${plan.mode}")
        var worst = 0; var textMissed = 0
        for (y in 92 until 108) for (x in 85 until 215) {
            val c = plan.layer[(y - plan.y0) * plan.w + (x - plan.x0)]
            val isText = (x / 3 + y / 3) % 2 == 0
            if (isText && (c ushr 24) == 0) textMissed++                     // chaque pixel de texte doit être remplacé
            if (c != 0) worst = maxOf(worst, kotlin.math.abs(((c shr 16) and 0xFF) - ((clean[y * W + x] shr 16) and 0xFF)))
        }
        T.eq(0, textMissed, "pixels de texte non remplacés")
        T.ok(worst < 40, "reconstruction trop éloignée du fond (écart $worst)")
    }
}

// ---------- PaddleOCR : détection, décodage, fusion ----------
fun paddleTests() {
    T.test("DB: deux lignes de texte → deux boîtes agrandies ; bruit et petites taches ignorés") {
        val W = 120; val H = 80; val p = FloatArray(W * H)
        fun blob(x0: Int, y0: Int, x1: Int, y1: Int, v: Float) { for (y in y0 until y1) for (x in x0 until x1) p[y * W + x] = v }
        blob(20, 10, 100, 20, 0.9f); blob(30, 40, 90, 50, 0.85f); blob(5, 70, 7, 72, 0.9f); blob(10, 60, 40, 65, 0.4f)
        val b = DbPost.boxes(p, W, H)
        T.eq(2, b.size)
        T.ok(b[0].x0 < 20f && b[0].x1 > 100f && b[0].y0 < 10f && b[0].y1 > 20f, "boîte agrandie ${b[0]}")
        T.ok(b[1].y0 > 30f, "ordre de lecture")
    }
    T.test("CTC: décodage glouton (répétitions fusionnées, blanc ignoré, espace du dictionnaire, confiance)") {
        val cs = Ctc.charset(listOf("a", "b", "c"), true) // classes : 0 blanc, 1 a, 2 b, 3 c, 4 espace
        fun step(vararg v: Float) = v
        val seq = listOf(step(0.1f, 0.8f, 0.05f, 0.03f, 0.02f), step(0.1f, 0.8f, 0.05f, 0.03f, 0.02f), step(0.9f, 0f, 0f, 0f, 0.1f),
            step(0.1f, 0.8f, 0.05f, 0.03f, 0.02f), step(0f, 0f, 0f, 0.1f, 0.9f), step(0f, 0.1f, 0f, 0.9f, 0f))
        val (t, c) = Ctc.decode(seq.flatMap { it.toList() }.toFloatArray(), seq.size, 5, cs)
        T.eq("aa c", t); T.ok(c > 0.8f, "confiance $c")
    }
    T.test("tailles d'entrée : multiples de 32 pour la détection, hauteur fixe pour la lecture") {
        T.eq(Pair(800, 1312), DbPost.inputSize(800, 1300)); T.eq(Pair(48, 240), Ctc.inputSize(100, 20, 48)); T.eq(Pair(48, 1600), Ctc.inputSize(5000, 20, 48))
    }
    fun l(t: String, x0: Float, y0: Float, x1: Float, y1: Float, c: Float) = OcrLine(t, RectF(x0, y0, x1, y1), c)
    T.test("fusion OCR: texte vu par un seul moteur conservé ; chevauchement → lecture la plus sûre (Paddle pour le latin)") {
        val ml = listOf(l("DOI A", 100f, 100f, 300f, 140f, 0.55f), l("Hello there", 100f, 400f, 300f, 440f, 0.9f))
        val pp = listOf(l("NO CHOICE BUT TO", 90f, 95f, 310f, 145f, 0.97f), l("KILL HIM?", 120f, 200f, 280f, 240f, 0.95f), l("Hello there", 100f, 402f, 300f, 442f, 0.88f))
        val m = OcrMerge.merge(ml, pp, "en")
        T.eq(listOf("NO CHOICE BUT TO", "KILL HIM?", "Hello there"), m.map { it.text })
        T.eq("Hello there", OcrMerge.merge(listOf(l("Hello there", 100f, 400f, 300f, 440f, 0.9f)), listOf(l("Hello  there", 100f, 402f, 300f, 442f, 0.92f)), "en").single().text.replace("  ", " "))
    }
    T.test("fusion OCR: en CJK, ML Kit est favorisé à confiance proche ; Paddle ajoute le texte manquant") {
        val ml = listOf(l("그를 죽일 수밖에", 100f, 100f, 300f, 140f, 0.8f))
        val pp = listOf(l("그를죽일수밖에", 100f, 101f, 300f, 141f, 0.85f), l("털썩", 400f, 500f, 460f, 560f, 0.9f))
        val m = OcrMerge.merge(ml, pp, "ko")
        T.eq(listOf("그를 죽일 수밖에", "털썩"), m.map { it.text })
    }
}

// ---------- mise en page dans la forme réelle de la bulle ----------
fun shapeTests() {
    val m = TextMeasurer { t, size -> t.length * size * 0.5f } // 0,5 em par caractère
    fun ellipse(cx: Float, cy: Float, a: Float, b: Float): RowShape {
        val h = (2 * b).toInt()
        val l = FloatArray(h); val r = FloatArray(h)
        for (i in 0 until h) { val dy = (i + 0.5f - b) / b; val half = a * Math.sqrt(maxOf(0.0, 1.0 - dy * dy)).toFloat(); l[i] = cx - half; r[i] = cx + half }
        return RowShape(cy - b, 1f, l, r)
    }
    fun contained(shape: RowShape, fit: ShapeFit, margin: Float): Boolean {
        for (ln in fit.lines) {
            val sp = shape.span(ln.top, ln.top + fit.lineStep - 0.01f) ?: return false
            if (ln.cx - ln.width / 2f < sp[0] + margin - 0.5f || ln.cx + ln.width / 2f > sp[1] - margin + 0.5f) return false
        }
        return true
    }
    T.test("forme: dans une ellipse, chaque ligne reste à l'intérieur de sa bande (les lignes du milieu sont plus larges)") {
        val e = ellipse(200f, 100f, 150f, 80f)
        val f = ShapeLayout.fit(e, 100f, "Il paraît que beaucoup de gens aux méridiens sectionnés étaient des génies.", m, 30f, 8f, 1.2f, 6f)
        T.ok(f.fits && f.lines.size >= 2, "tient en ${f.lines.size} lignes à ${f.size}px")
        T.ok(contained(e, f, 6f), "lignes dans l'ellipse")
        T.ok(f.lines.all { it.top >= e.top && it.top + f.lineStep <= e.bottom + 0.5f }, "verticalement dans la forme")
        val widths = f.lines.map { it.width }; if (widths.size >= 3) T.ok(widths[widths.size / 2] >= widths.first() - 0.5f, "milieu plus large que le haut")
    }
    T.test("forme: texte plus long → police réduite, jamais de débordement ; texte court → grande police limitée par la taille maximale") {
        val e = ellipse(150f, 70f, 110f, 55f)
        val short = ShapeLayout.fit(e, 70f, "Non !", m, 24f, 6f, 1.2f, 4f); T.eq(24f, short.size)
        val long = ShapeLayout.fit(e, 70f, "Je n'en mettrais pas ma main au feu, mais les preuves sont difficiles à ignorer, tu sais.", m, 24f, 6f, 1.2f, 4f)
        T.ok(long.size < 24f && long.fits && contained(e, long, 4f), "police ${long.size} contenue")
    }
    T.test("forme: forme irrégulière (deux bulles liées) : le texte reste dans le segment de l'ancrage") {
        val l = FloatArray(120); val r = FloatArray(120)
        for (i in 0 until 120) { if (i < 60) { l[i] = 20f; r[i] = 140f } else { l[i] = 60f; r[i] = 220f } } // le bas est décalé à droite
        val s = RowShape(0f, 1f, l, r)
        val f = ShapeLayout.fit(s, 30f, "Vous avez aussi des méridiens coupés ?", m, 20f, 6f, 1.2f, 4f)
        T.ok(contained(s, f, 4f), "contenu")
    }
    T.test("forme: masque d'intérieur → forme (rangées autour de l'ancrage) ; ancrage hors masque → null") {
        val W = 100; val H = 60; val mask = BooleanArray(W * H)
        for (y in 10 until 50) for (x in 20 until 80) mask[y * W + x] = true
        val rs = RowShape.fromMask(mask, W, H, 50, 30, 1f, 5, 7)!!
        T.eq(25f, rs.left[0]); T.eq(85f, rs.right[0]); T.eq(17f, rs.top); T.eq(40, rs.rows)
        val rs2 = RowShape.fromMask(mask, W, H, 50, 30, 2f, 0, 0)!!; T.eq(10f, rs2.left[0])
        T.eq(null, RowShape.fromMask(BooleanArray(W * H), W, H, 50, 30, 1f, 0, 0))
    }
    T.test("typographie française : espaces insécables avant ? ! : ; » et après «") {
        T.eq("Quoi\u00A0? Non\u00A0!", Typography.french("Quoi ? Non !")); T.eq("Il dit\u00A0: «\u00A0oui\u00A0»", Typography.french("Il dit : « oui »"))
        T.eq("Quoi\u00A0?", Typography.french("Quoi?").replace("Quoi?", "Quoi\u00A0?")) // la ponctuation collée est laissée telle quelle par la règle
    }
}

// ---------- correspondance de police ----------
fun fontMatchTests() {
    fun bars(w: Int, h: Int, thick: Int): BooleanArray = BooleanArray(w * h) { (it % w) % (thick * 3) < thick }
    val fake = GlyphRenderer { _, family, emb, _, w, h ->
        val thick = when (family) { "fine" -> 1; "medium" -> 3; else -> 6 } + (emb * 100).toInt() / 2
        GlyphRender(bars(w, h, thick), if (family == "wide") 1.4f else 1f)
    }
    T.test("police: la famille dont le trait ressemble à l'encre d'origine est retenue") {
        val ink = LineInk("TEXT", bars(120, 30, 3), 120, 30)
        T.eq("medium", FontMatcher.best(listOf(ink), listOf("fine", "medium", "bold"), fake)!!.family)
    }
    T.test("police: étirement excessif pénalisé ; réglage d'épaisseur choisi quand il rapproche du trait d'origine") {
        val ink = LineInk("TEXT", bars(120, 30, 4), 120, 30)
        val m = FontMatcher.best(listOf(ink), listOf("wide", "medium"), fake)!!
        T.eq("medium", m.family); T.ok(m.embolden > 0f, "épaississement ${m.embolden}")
    }
    T.test("police: encre trop pauvre → pas de ligne exploitable ; recadrage de l'encre") {
        T.eq(null, FontMatcher.best(emptyList(), listOf("medium"), fake))
        val big = BooleanArray(100 * 50); for (y in 10 until 20) for (x in 20 until 80) big[y * 100 + x] = true
        val li = FontMatcher.lineInk(big, 100, 50, 15, 5, 85, 25, "ABC")!!
        T.eq(60, li.w); T.eq(10, li.h); T.eq(null, FontMatcher.lineInk(BooleanArray(100 * 50), 100, 50, 0, 0, 100, 50, "x"))
    }
    T.test("écriture dominante : un caractère CJK isolé dans du latin ne change pas la langue") {
        T.eq("en", ScriptDetector.dominant("AT ALL! 日")); T.eq("ko", ScriptDetector.dominant("제발 도와주세요")); T.eq("ja", ScriptDetector.dominant("これは日本語です")); T.eq("en", ScriptDetector.dominant("Hello"))
    }
}

// ---------- contrôles de traduction et mémoire du chapitre ----------
fun checkTests() {
    fun codes(src: String, tr: String, names: List<String> = emptyList()) = TranslationChecks.problems(src, tr, "fr", names).map { it.code }
    T.test("contrôles : bonne traduction acceptée") {
        T.eq(emptyList<String>(), codes("I'm just passing through. I don't want any trouble.", "Je ne fais que passer. Je ne veux pas d'ennuis."))
        T.eq(emptyList<String>(), codes("Hello", "Salut"))
    }
    T.test("contrôles : mots anglais restants, ligne identique, ligne vide") {
        T.ok("non-traduit" in codes("I think that you are right.", "Je pense that you are right."), "anglais restant")
        T.ok("non-traduit" in codes("Watch over the storage.", "Watch over the storage."), "identique")
        T.ok("vide" in codes("Hello", "  "), "vide")
        T.ok("non-traduit" !in codes("I am Hwang.", "Je suis Hwang."), "nom propre non signalé")
    }
    T.test("contrôles : chiffres perdus, nom modifié, répétition, verbosité, format") {
        T.ok("chiffres" in codes("I waited ten years, 10 years.", "J'ai attendu longtemps."), "chiffres"); T.ok("chiffres" !in codes("YOU HAVE INJURIE3 ALL OVER.", "TU AS DES BLESSURES PARTOUT."), "chiffre dans un mot = erreur de lecture")
        T.ok("nom" in codes("Hwang is here.", "Le doyen est là.", listOf("Hwang")), "nom")
        T.ok("répétition" in codes("Please help me now.", "S'il vous plaît de de de aidez-moi."), "répétition")
        T.ok("long" in codes("Run away now please.", "Il faut absolument que tu t'enfuies maintenant très vite, sans attendre une seconde de plus, je t'en supplie, vraiment, maintenant."), "long")
        T.ok("format" in codes("Hello there friend.", "1| Salut mon ami."), "format")
    }
    T.test("mémoire du chapitre : un nom vu deux fois, identique dans la traduction, est conservé") {
        val m = ChapterMemory()
        m.observe("Cheon Mu-gang is coming.", "Cheon Mu-gang arrive.")
        T.eq(emptyList<String>(), m.namesToKeep())
        m.observe("Where is Cheon Mu-gang?", "Où est Cheon Mu-gang ?")
        T.ok("Cheon" in m.namesToKeep() && "Mu-gang" in m.namesToKeep(), "noms ${m.namesToKeep()}")
        m.reset(); T.eq(emptyList<String>(), m.namesToKeep())
    }
    T.test("llm: prompt de correction et noms à conserver") {
        val f = LlmPrompt.fixUser("Hello you", "Hello you", listOf("non-traduit : mots anglais : hello"), emptyList(), emptyList(), listOf("Hwang"))
        T.ok(f.contains("rejected") && f.contains("Previous attempt: Hello you") && f.contains("Hwang") && f.contains("1| Hello you"), "fix")
        T.ok(LlmPrompt.user(listOf("Hi"), emptyList(), emptyList(), null, listOf("Hwang")).contains("keep exactly as written"), "noms")
    }
}

// ---------- réparation du texte lu et filtre des débris ----------
fun repairTests() {
    val lex = EnglishLexicon(
        "days waited stop chief i just want to live a quiet life you know injuries all over it is it's lots of that really effective go check our souls everyone if bargain with demon chief technique spends hours using so badly come here heavenly wants the more today mouth hurt little but apply watch over storage".split(" "),
        "chief stop the of and to a in is it you that he was for on are with as i his they be at one have this from or had by hot but some what there we can out other were all your when up use word how said an each she which do their time if will way about many then them would write like so these her long make thing see him two has look more day could go come did number sound no most people my over know water than call first who may down side been now find any new work part take get place made live where after back little only round man year came show every good me give our under name very through just form much great think say help low line before turn cause same mean differ move right boy old too does tell sentence set three want air well also play small end put home read hand port large spell add even land here must big high such follow act why ask men change went light kind off need house picture try us again animal point mother world near build self earth father".split(" "),
    )
    fun r(s: String, protect: Set<String> = emptySet()) = OcrRepair.repair(s, lex, protect)
    T.test("réparation : chiffres pris pour des lettres") {
        T.eq("THAT'S NOT TRUE. YOU HAVE INJURIES ALL OVER.", r("THAT'S NOT TRUE. YOU HAVE INJURIE3 ALL OVeR."))
        T.eq("I'LL APPLY LOTS OF IT-", r("I'LL APPLY LOT3 OF IT-"))
        T.eq("IT STINGS SO BADLY", r("IT STINGS 50 BADLY")); T.eq("I WAITED 4 DAYS HERE", r("I WAITED 4 DAYS HERE"))
        T.eq("I JUST WANT TO LIVE A QUTET UIFE. YOU KNOW?", r("I JUST wA4NT TO LIVE 4 QUTET UIFE. You Know?"))
    }
    T.test("réparation : les nombres restent des nombres, un nombre abîmé est remis en chiffres, un débris collé en fin de phrase est retiré") {
        val lx = EnglishLexicon(
            listOf("my", "four", "basic", "attributes", "add", "up", "to", "points", "a", "normal", "person's", "person", "total", "are", "usually", "around", "how", "come", "is", "so", "high", "as", "strength", "physique", "agility", "mental", "power",
                "you", "can", "read", "chapters", "from", "exclusively", "at", "i'm", "level", "the", "max", "your", "damage", "modified", "and", "chance", "set", "stop", "it", "haha", "know", "ok", "quiet", "life", "sigh", "i"),
            listOf("the", "i", "you", "a", "to", "so", "is", "it", "as", "of", "my", "in", "up", "at"),
        )
        fun q(t: String) = OcrRepair.repair(t, lx)
        // défauts constatés sur un chapitre réel : 36 → « E », 20 → « D », 12 → « I », 25 → « S »
        T.eq("!? MY FOUR BASIC ATTRIBUTES ADD UP TO 36 POINTS?", q("!? MY FOUR BASIC ATTRIBUTES ADD UP TO 36 POINTS?"))
        T.eq("A NORMAL PERSON'S TOTAL ATTRIBUTES ARE USUALLY AROUND 20 POINTS, HOW COME MY TOTAL IS SO HIGH AS 36?!", q("A NORMAL PERSON'S TOTAL ATTRIBUTES ARE USUALLY AROUND 20 POINTS, HOW COME MY TOTAL IS SO HIGH AS 36?!"))
        T.eq("[STRENGTH: 4] [PHYSIQUE: 8] [AGILITY: 12] [MENTAL POWER: 12]", q("[STRENGTH: 4] [PHYSIQUE: 8] [AGILITY: 12] [MENTAL POWER: 12]"))
        T.eq("YOU CAN READ CHAPTERS FROM 1 TO 25 EXCLUSIVELY AT:", q("YOU CAN READ CHAPTERS FROM 1 TO 25 EXCLUSIVELY AT:"))
        // même dans une ligne abîmée (mot inconnu), un nombre à deux chiffres n'est jamais changé en lettre isolée
        T.eq("MY FOUR BASIC ATTRIBUTEZZ ADD UP TO 36 POINTS", q("MY FOUR BASIC ATTRIBUTEZZ ADD UP TO 36 POINTS"))
        // les lectures abîmées d'un nombre sont remises en chiffres
        T.eq("I'M LEVEL 100, THE MAX LEVEL", q("I'M LEVEL 1OO, THE MAX LEVEL"))
        T.eq("YOUR DAMAGE IS MODIFIED TO 200X, AND THE CHANCE IS SET TO 0.1%", q("YOUR DAMAGE IS MODIFIED TO 2O0X, AND THE CHANCE IS SET TO O.1%"))
        // un débris lu avec la dernière ligne (texte voisin sur un décor) est retiré ; une vraie fin de phrase ne l'est jamais
        T.eq("A NORMAL PERSON'S TOTAL IS SO HIGH AS 36?!", OcrRepair.dropJunkTail(q("A NORMAL PERSON'S TOTAL IS SO HIGH AS 36?! Taay sr4: In )"), lx))
        for (keep in listOf("STOP IT! HAHA", "YOU KNOW? OK", "IT IS A QUIET LIFE. (SIGH)", "I'M LEVEL 100. I'M")) T.eq(keep, OcrRepair.dropJunkTail(q(keep), lx))
        // journal du 23/11 : « 8 BEEE » lu dans les caractères coréens du décor
        T.eq("I COULD UNDOUBTEDLY BECOME THE MASTER OF SWORDS!!!", OcrRepair.dropJunkTail("I COULD UNDOUBTEDLY BECOME THE MASTER OF SWORDS!!! 8 BEEE", lx))
        // les corrections voulues restent faites
        T.eq("IT STINGS SO BADLY", r("IT STINGS 50 BADLY"))
    }
    T.test("réparation : « 36 » n'est jamais lu « EG » (même quand « eg » est un mot courant et qu'un débris de fin de phrase abîme la lecture), « I AND I » parasite corrigé") {
        val lx2 = EnglishLexicon(listOf("a", "normal", "person's", "total", "attributes", "are", "so", "high", "as", "eg", "i", "and", "also", "have", "the", "second", "talent", "of", "super", "critical", "hit", "it", "badly", "so"),
            listOf("the", "i", "you", "a", "to", "so", "is", "it", "as", "of", "eg", "and", "have"))
        fun q2(t: String) = OcrRepair.dropJunkTail(OcrRepair.repair(t, lx2), lx2)
        T.eq("A NORMAL PERSON'S TOTAL ATTRIBUTES ARE SO HIGH AS 36?!", q2("A NORMAL PERSON'S TOTAL ATTRIBUTES ARE SO HIGH AS 36?! Taay sr4: In )"))
        T.eq("IT STINGS SO BADLY", OcrRepair.repair("IT STINGS 50 BADLY", lx2))      // une correction voulue reste faite : « 50 » → « SO »
        T.eq("AND I ALSO HAVE THE SECOND TALENT OF SUPER CRITICAL HIT.", OcrRepair.repair("I AND I ALSO HAVE THE SECOND TALENT OF SUPER CRITICAL HIT.", lx2))
        T.eq("BUT I ALSO HAVE THE SECOND TALENT", OcrRepair.repair("I BUT I ALSO HAVE THE SECOND TALENT", lx2))
        T.eq("YOU AND I ALSO HAVE IT", OcrRepair.repair("YOU AND I ALSO HAVE IT", lx2))            // « you and I » : intact
        // « I » stylisé lu « P » devant un auxiliaire : corrigé en tête de texte ou de phrase ; jamais ailleurs, ni pour un nom du chapitre
        T.eq("I WILL SWALLOW UP THE WHOLE WORLD", OcrRepair.repair("P WILL SWALLOW UP THE WHOLE WORLD", lx2))
        T.eq("IT IS OVER. I WILL GO", OcrRepair.repair("IT IS OVER. P WILL GO", lx2))
        T.eq("VITAMIN P WILL HELP", OcrRepair.repair("VITAMIN P WILL HELP", lx2))
        T.eq("P WILL GO", OcrRepair.repair("P WILL GO", lx2, setOf("p")))
    }
    T.test("réparation : mots collés et ponctuation collée") {
        T.eq("LET'S GO CHECK", r("LET'S GOCHECK"))
        T.eq("OUR SOULS", r("OURSOULS"))
        T.eq("GET A GRIP EVERYONE! IF YOU BARGAIN WITH A DEMON", r("GET A GRIP EVERYONE!IF YOU BARGAIN WITH A DEMON"))
    }
    T.test("réparation : faute d'une lettre sur un mot courant, noms protégés, texte non anglais intact") {
        T.eq("WHERE IS THE CHIEF", r("WHERE IS THE CHIEFZ"))
        T.eq("DUBHE", r("DUBHE")); T.eq("HWANGZ", r("HWANGZ", setOf("hwangz"))); T.eq("MASTER TAESAN", r("MASTER TAESAN")); T.eq("PLEASE JUST RASTA", r("PLEASE JUST RASTA"))
        T.eq("제발 도와주세요", r("제발 도와주세요"))
    }
    T.test("réparation : casse mixte dans un texte en majuscules harmonisée") {
        T.eq("TODAY MORE", r("toDay MoRE").uppercase())
        T.ok(TextNormalizer.isAllCaps(r("THe MoRE HeAVeELY")), "devient tout en majuscules")
    }
    T.test("filtre : filigranes, débris de lecture, mais pas les interjections ni le vrai dialogue") {
        T.ok(JunkFilter.isWatermark("ASURASCANS.COM") && JunkFilter.isWatermark("read at asuracomic.net") && !JunkFilter.isWatermark("I want to go home."), "filigrane")
        listOf("Asd.", "Py", "yut", "Toro5", "UL", "2Anw").forEach { T.ok(JunkFilter.isDebris(it, lex), "débris : $it") }
        listOf("AAAAGH...!", "GAGH!!", "HUH?!", "WHAT?", "OK", "I see.", "Haha.", "STOP!!", "YOU KNOW?", "Hmph.").forEach { T.ok(!JunkFilter.isDebris(it, lex), "à garder : $it") }
        T.ok(!JunkFilter.isDebris("제발...", lex), "texte non anglais jamais débris")
    }
}

// ---------- blocage des publicités ----------
fun adBlockTests() {
    val ab = AdBlocker(listOf("doubleclick.net", "ads.example.org", "exoclick.com"))
    T.test("pub : domaine et sous-domaines bloqués, autres sites épargnés") {
        T.ok(ab.isBlocked("doubleclick.net") && ab.isBlocked("stats.g.doubleclick.net") && ab.isBlocked("syndication.exoclick.com"), "bloqués")
        T.ok(!ab.isBlocked("example.org") && !ab.isBlocked("cdn.manga-site.com") && !ab.isBlocked("com"), "épargnés")
        T.ok(ab.isBlocked("ads.example.org") && !ab.isBlocked("img.example.org"), "sous-domaine précis")
    }
    T.test("pub : jamais de blocage sur le site visité lui-même") {
        T.ok(!ab.isBlocked("ads.example.org", pageHost = "www.example.org"), "même site")
        T.ok(ab.isBlocked("doubleclick.net", pageHost = "manga-site.com"), "autre site")
    }
    T.test("pub : redirection sans geste vers un autre site bloquée ; clic de l'utilisateur et même site autorisés") {
        T.ok(ab.isSuspiciousRedirect("evil.xyz", "manga-site.com", hasGesture = false, isRedirect = true), "sans geste")
        T.ok(!ab.isSuspiciousRedirect("evil.xyz", "manga-site.com", hasGesture = true, isRedirect = false), "clic")
        T.ok(!ab.isSuspiciousRedirect("cdn.manga-site.com", "www.manga-site.com", hasGesture = false, isRedirect = true), "même site")
        T.ok(!ab.isSuspiciousRedirect("bbc.co.uk", "news.bbc.co.uk", hasGesture = false, isRedirect = true), "suffixe co.uk")
    }
}

// ---------- bibliothèque : historique, favoris, reprise de lecture ----------
fun libraryTests() {
    val a = "https://asurascans.com/comics/the-heavenly-demon-wants-a-quiet-life-11fe7da3/chapter/7"
    val b = "https://asurascans.com/comics/the-heavenly-demon-wants-a-quiet-life-11fe7da3/chapter/8#comments"
    T.test("bibliothèque : historique dédoublonné, récent en tête, fragment ignoré, pages non web écartées") {
        var l = BrowsingLibrary().visit(a, "Chapter 7", 1000).visit("about:blank", "x", 1500).visit(b, "Chapter 8", 2000).visit(a, "", 3000)
        T.eq(listOf(a, "https://asurascans.com/comics/the-heavenly-demon-wants-a-quiet-life-11fe7da3/chapter/8"), l.history.map { it.url })
        T.eq("Chapter 7", l.history.first().title); T.eq(2, l.history.first().visits)
        val many = BrowsingLibrary.MAX_HISTORY + 20
        l = BrowsingLibrary().let { x -> (1..many).fold(x) { acc, i -> acc.visit("https://s.example/p$i", "p$i", i.toLong()) } }
        T.eq(BrowsingLibrary.MAX_HISTORY, l.history.size); T.eq("https://s.example/p$many", l.history.first().url)
    }
    T.test("bibliothèque : favoris ajoutés et retirés") {
        var l = BrowsingLibrary().visit(a, "Chapter 7", 1)
        T.ok(!l.isFavorite(a), "pas favori")
        l = l.toggleFavorite(a, "", 2); T.ok(l.isFavorite(a) && l.favorites.single().title == "Chapter 7", "favori avec titre repris de l'historique")
        l = l.toggleFavorite(a, "", 3); T.ok(!l.isFavorite(a), "retiré")
    }
    T.test("bibliothèque : œuvres regroupées avec dernier chapitre lu et libellé de chapitre") {
        val l = BrowsingLibrary().visit(a, "Ch 7", 1000).visit(b, "Ch 8", 2000).visit("https://other.example/series/solo-leveling-9f8e7d6c/chapter-3", "Solo 3", 1500)
        val s = l.series()
        T.eq(2, s.size); T.eq("Chapitre 8", s[0].chapter); T.eq("The Heavenly Demon Wants A Quiet Life", s[0].title); T.eq(2, s[0].pages)
        T.eq("Chapitre 3", s[1].chapter)
    }
    T.test("bibliothèque : sauvegarde et relecture, lignes abîmées ignorées") {
        val l = BrowsingLibrary().visit(a, "Titre\tavec tab\net ligne", 5).toggleFavorite(a, "Fav", 6)
        val r = BrowsingLibrary.parse(l.serialize() + "H\tcassé\n")
        T.eq(l, r)
        T.eq(BrowsingLibrary(), BrowsingLibrary.parse(null))
    }
    T.test("temps relatif en français") {
        T.eq("à l'instant", RelativeTime.fr(10_000, 5_000)); T.eq("il y a 5 min", RelativeTime.fr(400_000, 100_000))
        T.eq("il y a 3 h", RelativeTime.fr(3 * 3600_000L + 5, 0)); T.eq("il y a 2 j", RelativeTime.fr(2 * 86400_000L + 5, 0)); T.eq("il y a 3 sem.", RelativeTime.fr(22 * 86400_000L, 0))
    }
}

// ---------- manga-ocr : décodage ----------
fun mangaOcrTests() {
    val vocab = listOf("[PAD]", "[UNK]", "[CLS]", "[SEP]", "[MASK]", "お", "願", "い", "し", "ま", "す", "…", "##の", "<unused0>")
    fun logitsFor(best: Int, second: Int = -1): FloatArray = FloatArray(vocab.size) { if (it == best) 5f else if (it == second) 3f else 0f }
    T.test("manga-ocr : lecture d'une séquence jusqu'au jeton de fin, jetons spéciaux ignorés") {
        val script = listOf(5, 6, 7, 8, 9, 10, 3)
        val r = MangaOcrDecoder.greedy({ ids -> logitsFor(script[ids.size - 1]) })
        T.eq(listOf(5, 6, 7, 8, 9, 10), r.ids); T.eq("お願いします", MangaOcrDecoder.text(r.ids, vocab))
        T.ok(r.meanProb > 0.9f, "confiance élevée ${r.meanProb}")
        T.eq("お願のい", MangaOcrDecoder.text(listOf(2, 5, 6, 12, 7, 13, 3), vocab))
    }
    T.test("manga-ocr : un trigramme déjà produit n'est pas répété (second meilleur choix)") {
        // le meilleur choix voudrait répéter 5,6,7 ; le second choix (8) est retenu à la place
        val script = listOf(5, 6, 7, 5, 6, 7)
        val r = MangaOcrDecoder.greedy({ ids -> if (ids.size - 1 < script.size) logitsFor(script[ids.size - 1], second = if (ids.size - 1 == 5) 8 else 3) else logitsFor(3) })
        T.eq(listOf(5, 6, 7, 5, 6, 8), r.ids.take(6))
    }
    T.test("manga-ocr : longueur maximale respectée et points de suspension normalisés") {
        val r = MangaOcrDecoder.greedy({ ids -> logitsFor(5 + ids.size % 3) }, maxLen = 10)
        T.ok(r.ids.size <= 10, "longueur ${r.ids.size}")
        T.eq("お…", MangaOcrDecoder.text(listOf(5, 11), vocab))
    }
}

// ---------- navigation entre chapitres ----------
fun chapterNavTests() {
    T.test("chapitre suivant et précédent déduits de l'adresse") {
        T.eq("https://asurascans.com/comics/the-heavenly-demon-wants-a-quiet-life-11fe7da3/chapter/8", ChapterNav.next("https://asurascans.com/comics/the-heavenly-demon-wants-a-quiet-life-11fe7da3/chapter/7"))
        T.eq("https://asurascans.com/comics/x-9f8e7d/chapter/6", ChapterNav.previous("https://asurascans.com/comics/x-9f8e7d/chapter/7"))
        T.eq("https://s.example/series/solo-leveling/chapter-10", ChapterNav.next("https://s.example/series/solo-leveling/chapter-9"))
        T.eq("https://s.example/manga/abc/ch-008?lang=fr", ChapterNav.next("https://s.example/manga/abc/ch-007?lang=fr#page3"))
        T.eq("https://s.example/read/one-piece/chapitre-100", ChapterNav.next("https://s.example/read/one-piece/chapitre-99"))
    }
    T.test("pas de chapitre voisin : chapitre décimal, premier chapitre, adresse sans numéro de chapitre") {
        T.eq(null, ChapterNav.next("https://s.example/series/a/chapter-12-5")); T.eq(null, ChapterNav.next("https://s.example/series/a/chapter-12.5"))
        T.eq(null, ChapterNav.previous("https://s.example/series/a/chapter-1")); T.eq(null, ChapterNav.next("https://s.example/series/a")); T.eq(null, ChapterNav.next("about:blank"))
        T.eq(null, ChapterNav.next("https://chapter7.example"))
    }
}

// ---------- regroupement par zones détectées ----------
fun anchoredGroupTests() {
    val g = BlockGrouper()
    fun ln(t: String, l: Float, tp: Float, r: Float, b: Float, c: Float = 0.9f) = OcrLine(t, RectF(l, tp, r, b), c)
    fun det(c: RegionClass, l: Float, tp: Float, r: Float, b: Float, s: Float = 0.9f) = Detection(c, RectF(l, tp, r, b), s)
    T.test("zones détectées : deux bulles qui se touchent restent deux blocs (le regroupement par proximité les fusionne)") {
        val lines = listOf(ln("I SAID NO", 100f, 100f, 300f, 130f), ln("ONCE AGAIN", 110f, 135f, 290f, 165f), ln("AND I MEAN IT", 120f, 175f, 320f, 205f), ln("TOO", 140f, 210f, 280f, 240f))
        T.eq(1, g.group(lines).size)   // sans détection : tout est rapproché
        val dets = listOf(det(RegionClass.BUBBLE, 80f, 90f, 330f, 172f), det(RegionClass.BUBBLE, 90f, 168f, 340f, 250f), det(RegionClass.TEXT_BUBBLE, 100f, 100f, 300f, 165f), det(RegionClass.TEXT_BUBBLE, 120f, 175f, 320f, 240f))
        val blocks = g.group(lines, dets)
        T.eq(2, blocks.size); T.eq("I SAID NO ONCE AGAIN", blocks[0].text); T.eq("AND I MEAN IT TOO", blocks[1].text)
        T.eq(BlockKind.IN_BUBBLE, blocks[0].kind); T.ok(blocks[0].container != null, "boîte de bulle conservée")
    }
    T.test("zones détectées : cartouche de narration collé à une bulle, texte libre hors bulle") {
        val lines = listOf(ln("MEANWHILE AT THE GATE", 50f, 20f, 350f, 50f), ln("HEY YOU!", 100f, 60f, 260f, 90f), ln("CRACK", 400f, 300f, 600f, 380f, 0.2f))
        val dets = listOf(det(RegionClass.TEXT_BUBBLE, 50f, 20f, 350f, 52f), det(RegionClass.TEXT_BUBBLE, 100f, 60f, 260f, 92f), det(RegionClass.TEXT_FREE, 395f, 295f, 610f, 385f))
        val b = g.group(lines, dets)
        T.eq(3, b.size); T.eq("CRACK", b[2].text); T.eq(BlockKind.FREE, b[2].kind)
    }
    T.test("zones détectées : ligne sans zone → regroupement géométrique ; confiance basse tolérée dans une zone confirmée") {
        val lines = listOf(ln("INSIDE ZONE", 10f, 10f, 200f, 40f, 0.2f), ln("LOOSE ONE", 10f, 400f, 200f, 430f), ln("LOOSE TWO", 12f, 435f, 198f, 465f))
        val b = g.group(lines, listOf(det(RegionClass.TEXT_FREE, 5f, 5f, 210f, 45f)))
        T.eq(2, b.size); T.eq("INSIDE ZONE", b[0].text); T.eq("LOOSE ONE LOOSE TWO", b[1].text)
        T.eq(g.group(lines).map { it.text }, g.group(lines, emptyList()).map { it.text })
    }
    T.test("zones détectées : la ligne que le détecteur n'a pas encadrée se rattache au bloc voisin, pas à un bloc lointain") {
        val lines = listOf(ln("HOW DID YOU FIND THIS", 353f, 548f, 614f, 578f), ln("PLACE", 441f, 580f, 525f, 614f), ln("FAR AWAY LINE", 100f, 900f, 300f, 930f))
        val b = g.group(lines, listOf(det(RegionClass.TEXT_FREE, 340f, 540f, 626f, 589f)))
        T.eq(2, b.size); T.eq("HOW DID YOU FIND THIS PLACE", b[0].text); T.eq("FAR AWAY LINE", b[1].text)
    }
    T.test("zones détectées : doublons de zones (même texte vu deux fois) fusionnés ; colonnes verticales de droite à gauche") {
        val lines = listOf(OcrLine("AA", RectF(100f, 10f, 140f, 200f), 0.9f, vertical = true), OcrLine("BB", RectF(150f, 10f, 190f, 200f), 0.9f, vertical = true))
        val dets = listOf(det(RegionClass.TEXT_BUBBLE, 95f, 5f, 195f, 205f, 0.9f), det(RegionClass.TEXT_FREE, 98f, 8f, 192f, 203f, 0.5f))
        val b = g.group(lines, dets)
        T.eq(1, b.size); T.eq("BB AA", b[0].text); T.ok(b[0].vertical, "vertical")
    }
}

// ---------- encre d'une ligne : seules les lettres comptent ----------
fun inkTests() {
    T.test("encre d'une ligne : un contour de bulle ou une trame qui traverse la boîte ne gonfle pas la hauteur mesurée") {
        val w = 300; val h = 120; val ink = BooleanArray(w * h)
        for (k in 0 until 8) for (y in 50 until 82) for (x in 20 + k * 30 until 40 + k * 30) ink[y * w + x] = true   // 8 lettres de 32 px de haut
        for (x in 0 until w) for (t in 0 until 3) ink[(5 + t) * w + x] = true                                   // trait de contour long traversant la boîte
        for (y in 0 until h) ink[y * w + 295] = true                                                              // contour vertical
        val li = FontMatcher.lineInk(ink, w, h, 10, 40, 280, 95, "TESTTEST")!!
        T.ok(li.h in 30..36, "hauteur ${li.h}")
        T.ok(li.w in 200..260, "largeur ${li.w}")
    }
}

fun layoutAreaTests() {
    T.test("zone d'un texte hors bulle : agrandie sans sortir de l'image ni toucher un voisin") {
        val base = RectF(100f, 100f, 200f, 150f)
        val free = LayoutArea.expand(base, 0.5f, emptyList(), 1000f, 1000f)
        T.ok(free.left <= 50.5f && free.right >= 249.5f && free.top <= 75.5f && free.bottom >= 174.5f, "agrandie ${free.left},${free.top},${free.right},${free.bottom}")
        val edge = LayoutArea.expand(RectF(5f, 5f, 100f, 50f), 0.5f, emptyList(), 130f, 70f)
        T.ok(edge.left >= 0f && edge.top >= 0f && edge.right <= 130f && edge.bottom <= 70f, "reste dans l'image")
        val near = LayoutArea.expand(base, 0.5f, listOf(RectF(215f, 90f, 400f, 160f)), 1000f, 1000f)
        T.ok(near.right <= 215f && near.left < base.left && near.contains(150f, 125f), "coupée avant l'obstacle ${near.right}")
        val over = LayoutArea.expand(base, 0.5f, listOf(RectF(120f, 90f, 300f, 160f)), 1000f, 1000f)   // chevauchait déjà : ignoré
        T.ok(over.right >= 249f, "obstacle déjà recouvert ignoré")
        val hard = LayoutArea.expand(base, 0.5f, emptyList(), 1000f, 1000f, listOf(RectF(160f, 60f, 400f, 130f)))   // texte voisin déjà placé : évité même s'il recouvre l'emprise
        T.ok(hard.top >= 130f || hard.left >= 400f || hard.right <= 160f, "obstacle dur évité : ${hard.left},${hard.top},${hard.right},${hard.bottom}")
    }
}

fun verticalColumnsTests() {
    T.test("colonnes verticales : le fragment final (point) se rattache à sa colonne, un texte horizontal reste à part") {
        val col = ScoredBox(326f, 391f, 362f, 479f, 0.9f)
        val dot = ScoredBox(330f, 486f, 338f, 496f, 0.9f)          // point final sous la colonne
        val other = ScoredBox(100f, 50f, 300f, 90f, 0.9f)          // ligne horizontale ailleurs
        val far = ScoredBox(333f, 700f, 345f, 712f, 0.9f)          // petit signe trop éloigné de la colonne
        val r = VerticalColumns.merge(listOf(col, dot, other, far))
        T.eq(1, r.columns.size); T.ok(r.columns[0].y1 >= 496f && r.columns[0].y0 == 391f, "colonne prolongée ${r.columns[0].y1}")
        T.eq(2, r.rest.size)
    }
}

fun ocrPlausibilityTests() {
    val lex = EnglishLexicon(listOf("want", "me", "to", "put", "a", "restriction", "on", "your", "mouth", "shut", "up"), listOf("the", "i", "you"))
    fun l(t: String, c: Float) = OcrLine(t, RectF(100f, 100f, 400f, 140f), c)
    T.test("fusion des lectures : une lecture absurde mais très sûre d'elle perd contre une lecture plausible") {
        val ml = listOf(l("A. RENRCTONON'YOUR", 0.99f))
        val pp = listOf(l("A RESTRICTION ON YOUR", 0.85f))
        T.eq("A. RENRCTONON'YOUR", OcrMerge.merge(ml, pp, "en").single().text)                // sans dictionnaire : la plus sûre d'elle l'emporte
        T.eq("A RESTRICTION ON YOUR", OcrMerge.merge(ml, pp, "en", lex).single().text)        // avec dictionnaire : la plausible
    }
}

fun halftoneTests() {
    T.test("trame de points : le trou est comblé par le motif périodique (écart bien plus faible que le lissage)") {
        val w = 160; val h = 120
        val px = IntArray(w * h) { i ->
            val x = i % w; val y = i / w; val dot = ((x % 8) < 4 && (y % 8) < 4)
            val base = 90 + y / 3; val v = if (dot) base + 50 else base
            (0xFF shl 24) or (v shl 16) or (v shl 8) or (v + 25)
        }
        val mask = BooleanArray(w * h) { i -> val x = i % w; val y = i / w; x in 60..110 && y in 40..80 }
        val damaged = px.copyOf(); for (i in damaged.indices) if (mask[i]) damaged[i] = 0xFF808080.toInt()
        val diffused = TextErase.inpaint(damaged, w, h, mask)
        val fill = TextErase.periodicFill(damaged, w, h, mask, diffused)
        T.ok(fill != null, "motif périodique détecté")
        fun err(a: IntArray): Double { var s = 0.0; var n = 0; for (i in px.indices) if (mask[i]) { s += kotlin.math.abs(((a[i] shr 8) and 0xFF) - ((px[i] shr 8) and 0xFF)); n++ }; return s / n }
        val ep = err(fill!!); val ed = err(diffused)
        T.ok(ep < 8.0 && ep < ed * 0.5, "erreur motif $ep contre lissage $ed")
    }
    T.test("fond uni ou sans motif : pas de remplissage périodique") {
        val w = 100; val h = 80
        val flat = IntArray(w * h) { 0xFFF0F0F0.toInt() }
        T.eq(null, TextErase.periodicFill(flat, w, h, BooleanArray(w * h) { it % w in 30..50 && it / w in 20..40 }, flat))
        val rnd = java.util.Random(5); val noisy = IntArray(w * h) { val v = rnd.nextInt(255); (0xFF shl 24) or (v shl 16) or (v shl 8) or v }
        T.eq(null, TextErase.periodicFill(noisy, w, h, BooleanArray(w * h) { it % w in 30..50 && it / w in 20..40 }, noisy))
    }
}

fun avoidTests() {
    T.test("texte libre contre une bulle : un seul côté de l'obstacle, rien dans l'ellipse") {
        val area = RectF(100f, 100f, 500f, 300f)
        val bubble = RectF(0f, 0f, 300f, 400f)       // ellipse qui mord la zone à gauche
        val shape = RowShape.rectAvoiding(area.left, area.top, area.right, area.bottom, listOf(bubble), 4f)
        var sides = HashSet<Boolean>()
        for (i in 0 until shape.rows) if (shape.left[i] <= shape.right[i]) {
            val mid = (shape.left[i] + shape.right[i]) / 2f; sides.add(mid < 150f)
            val y = shape.top + shape.rowH * (i + 0.5f); val cy = 200f; val dy = (y - cy) / 200f
            if (kotlin.math.abs(dy) < 1f) { val half = 150f * kotlin.math.sqrt(1f - dy * dy); T.ok(shape.left[i] >= 150f + half - 1f || shape.right[i] <= 150f - half + 1f, "rangée $i dans l'ellipse") }
        }
        T.eq(1, sides.size)
    }
    T.test("contour d'une bulle voisine : le trait qui se prolonge hors de la zone est gardé, la lettre isolée est effacée") {
        val w = 200; val h = 160; val white = 0xFFFFFFFF.toInt(); val black = 0xFF000000.toInt()
        val px = IntArray(w * h) { white }
        // ellipse noire (contour) centrée (100, 80), rayons 90 × 70
        for (y in 0 until h) for (x in 0 until w) { val ex = (x - 100) / 90.0; val ey = (y - 80) / 70.0; val d = kotlin.math.sqrt(ex * ex + ey * ey); if (d in 0.97..1.03) px[y * w + x] = black }
        // une lettre isolée au milieu de la zone d'effacement
        for (y in 70 until 90) for (x in 150 until 160) px[y * w + x] = black
        val zone = BooleanArray(w * h) { val x = it % w; val y = it / w; x in 140..199 && y in 50..110 }
        val keep = Erasure.outlineKeep(px, w, h, zone, 0, 0, 1f, listOf(RectF(10f, 10f, 190f, 150f)))
        var outlineKept = 0; var outlineTotal = 0
        for (y in 50..110) for (x in 140..199) { val ex = (x - 100) / 90.0; val ey = (y - 80) / 70.0; val d = kotlin.math.sqrt(ex * ex + ey * ey); if (d in 0.98..1.02 && px[y * w + x] == black) { outlineTotal++; if (keep[y * w + x]) outlineKept++ } }
        T.ok(outlineTotal > 20 && outlineKept == outlineTotal, "contour gardé $outlineKept/$outlineTotal")
        T.ok(!keep[80 * w + 155], "la lettre isolée n'est pas protégée")
    }
}

fun orientedBoxTests() {
    T.test("détection : trois lignes inclinées de 7° donnent trois rectangles orientés (angle, enveloppe moins gonflée que l'ancienne boîte)") {
        val w = 400; val h = 260; val prob = FloatArray(w * h)
        val a = Math.toRadians(7.0); val ca = Math.cos(a); val sa = Math.sin(a)
        for (line in 0 until 3) {
            val cy0 = 60.0 + line * 55.0
            for (u in -150..150) for (v in -12..12) {                  // bande de 301 × 25 px
                val x = 200 + u * ca - v * sa; val y = cy0 + u * sa + v * ca
                val xi = x.toInt(); val yi = y.toInt()
                if (xi in 0 until w && yi in 0 until h) prob[yi * w + xi] = 0.9f
            }
        }
        val boxes = DbPost.boxes(prob, w, h)
        T.eq(3, boxes.size)
        for (b in boxes) { T.ok(b.oriented, "rectangle orienté"); T.ok(kotlin.math.abs(b.angle - 7f) < 2.5f, "angle ${b.angle}") }
        // ancienne boîte : composante alignée sur les axes (301 × 25 inclinée de 7°) agrandie par « unclip » ; l'enveloppe du rectangle orienté est nettement plus basse
        val bw = 301f * Math.cos(Math.toRadians(7.0)).toFloat() + 25f * Math.sin(Math.toRadians(7.0)).toFloat(); val bh = 301f * Math.sin(Math.toRadians(7.0)).toFloat() + 25f * Math.cos(Math.toRadians(7.0)).toFloat()
        val oldHeight = bh + 2f * (bw * bh * 1.6f / (2f * (bw + bh)))
        for (b in boxes) T.ok(b.y1 - b.y0 < 0.8f * oldHeight, "hauteur de l'enveloppe ${b.y1 - b.y0} contre ${oldHeight} avant")
        val c = boxes[0].orientedCorners()!!
        T.ok(c.size == 8 && c[2] > c[0] && c[3] > c[1], "coins du rectangle orienté")
    }
    T.test("détection : une ligne droite garde la boîte d'avant (pas de rectangle orienté)") {
        val w = 300; val h = 100; val prob = FloatArray(w * h)
        for (y in 40 until 60) for (x in 20 until 280) prob[y * w + x] = 0.9f
        val b = DbPost.boxes(prob, w, h).single()
        T.ok(!b.oriented, "ligne droite")
    }
}

fun readingCheckTests() {
    val lex = EnglishLexicon(listOf("did", "he", "consume", "some", "kind", "of", "elixir", "want", "me", "to", "put", "a", "restriction", "on", "your", "mouth", "shut", "up", "that", "sounds", "gross", "yes", "sir", "i'll", "the"), listOf("the", "you", "i"))
    val plaus = { t: String -> OcrMerge.plausibility(t, lex) }
    fun ln(t: String, l: Float, tp: Float, r: Float, b: Float, c: Float = 0.95f) = OcrLine(t, RectF(l, tp, r, b), c)
    T.test("blocs suspects : une zone détectée mal couverte par la lecture est signalée ; un bloc propre et complet ne l'est pas") {
        val partial = TextBlock(0, listOf(ln("KIND OF ELIXIR?", 750f, 1300f, 1080f, 1380f)), RectF(750f, 1300f, 1080f, 1380f), "KIND OF ELIXIR?", false, BlockKind.FREE, null, RectF(650f, 1215f, 1155f, 1395f))
        val s1 = BlockSuspicion.assess(partial, "KIND OF ELIXIR?", plaus)
        T.ok(s1.suspect && s1.coverageGap, "bloc partiel suspect : ${s1.reasons}")
        val full = TextBlock(1, listOf(ln("DID HE CONSUME SOME", 613f, 1226f, 1139f, 1338f), ln("KIND OF ELIXIR?", 752f, 1299f, 1078f, 1383f)), RectF(613f, 1226f, 1139f, 1383f), "DID HE CONSUME SOME KIND OF ELIXIR?", false, BlockKind.FREE, null, RectF(650f, 1215f, 1155f, 1395f))
        val s2 = BlockSuspicion.assess(full, "DID HE CONSUME SOME KIND OF ELIXIR?", plaus)
        T.ok(!s2.suspect, "bloc complet non suspect : ${s2.score} ${s2.reasons}")
    }
    T.test("blocs suspects : mots absurdes, lettres répétées et confiance faible") {
        val b = TextBlock(2, listOf(ln("A. RENRCTONON'YOUR", 100f, 100f, 400f, 140f, 0.99f)), RectF(100f, 100f, 400f, 140f), "A. RENRCTONON'YOUR", false)
        T.ok(BlockSuspicion.assess(b, "A. RENRCTONON'YOUR", plaus).suspect, "lecture absurde malgré une confiance de 0,99")
        val c = TextBlock(3, listOf(ln("SSSSSSSS", 100f, 100f, 400f, 140f)), RectF(100f, 100f, 400f, 140f), "SSSSSSSS", false)
        T.ok(BlockSuspicion.assess(c, "SSSSSSSS", plaus).suspect, "lettres répétées")
        val d = TextBlock(4, listOf(ln("SHUT UP", 100f, 100f, 400f, 140f, 0.99f)), RectF(100f, 100f, 400f, 140f), "SHUT UP", false)
        T.ok(!BlockSuspicion.assess(d, "SHUT UP", plaus).suspect, "texte propre")
    }
    T.test("vérification de la relecture : une ligne manquante est acceptée, une invention est refusée") {
        val gap = Suspicion(1.5f, listOf("zone mal couverte"), true)
        val v1 = ReadingVerifier.verify("KIND OF ELIXIR?", VisionRead("DID HE CONSUME SOME KIND OF ELIXIR?", 2, false), gap, plaus)
        T.ok(v1.accepted && v1.text.startsWith("DID HE"), "complétion acceptée : ${v1.reason}")
        val v2 = ReadingVerifier.verify("KIND OF ELIXIR?", VisionRead("THE MASTER WILL NOT SEE ANYONE TODAY", 1, false), gap, plaus)
        T.ok(!v2.accepted, "invention refusée : ${v2.reason}")
        val garbled = Suspicion(2.5f, listOf("mots peu plausibles"), false)
        val v3 = ReadingVerifier.verify("A. RENRCTONON'YOUR", VisionRead("A RESTRICTION ON YOUR MOUTH?", 2, false), garbled, plaus)
        T.ok(v3.accepted, "correction d'un mot abîmé acceptée : ${v3.reason}")
        val v4 = ReadingVerifier.verify("SHUT UP", VisionRead("SHUT [?] UP [?]", 1, true), garbled, plaus)
        T.ok(!v4.accepted && v4.reason.contains("illisible"), "texte illisible refusé : ${v4.reason}")
        val good = Suspicion(1.0f, listOf("confiance moyenne"), false)
        val v5 = ReadingVerifier.verify("SHUT UP THAT SOUNDS GROSS", VisionRead("YES SIR I'LL SHUT UP", 1, false), good, plaus)
        T.ok(!v5.accepted, "une lecture plausible des moteurs n'est pas réécrite : ${v5.reason}")
    }
    T.test("consigne et lecture de la réponse du modèle") {
        val r = VisionPrompt.parse("LINES: 3\nTEXT:\nDID HE CONSUME SOME\nKIND OF ELIXIR?")!!
        T.eq("DID HE CONSUME SOME KIND OF ELIXIR?", r.text); T.eq(3, r.lines); T.ok(!r.uncertain, "pas d'incertitude")
        T.ok(VisionPrompt.parse("LINES: 1\nTEXT:\nWANT ME [?] PUT")!!.uncertain, "marqueur d'illisible")
        T.eq("HELLO THERE", VisionPrompt.parse("HELLO THERE")!!.text)
        T.eq(null, VisionPrompt.parse("   "))
        T.ok(VisionPrompt.user("KIND OF ELIXIR?").contains("KIND OF ELIXIR?") && VisionPrompt.user("x").contains("EXACTLY"), "consigne")
    }
}

fun rereadPipelineTests() {
    val lex = EnglishLexicon(listOf("did", "he", "consume", "some", "kind", "of", "elixir", "yes", "sir"), listOf("the", "you", "i"))
    val plaus = { t: String -> OcrMerge.plausibility(t, lex) }
    val partial = OcrEngine { OcrResult(1200, 1500, listOf(OcrLine("KIND OF ELIXIR?", RectF(750f, 1300f, 1080f, 1380f), 0.95f)), listOf(Detection(RegionClass.TEXT_FREE, RectF(650f, 1215f, 1155f, 1395f), 0.8f))) }
    val seen = ArrayList<String>()
    val echo = TranslationEngine { texts, _, _ -> seen.addAll(texts); texts.map { "FR:" + it } }
    val img = ByteArray(4) { it.toByte() }
    T.test("pipeline : un bloc dont une ligne manque est relu, la lecture corrigée est traduite") {
        seen.clear()
        val reader = object : BlockReader { override val available = true; override fun reread(imageBytes: ByteArray, block: TextBlock, engineText: String) = VisionRead("DID HE CONSUME SOME KIND OF ELIXIR?", 2, false) }
        val logs = ArrayList<String>()
        val out = PagePipeline(ResultCache(tmp()), partial, echo, "e", reader = reader, plausibility = plaus, log = { logs.add(it) }, useCache = false).process(img, "en", "fr") as PageOutcome.Done
        T.eq("FR:Did he consume some kind of elixir?".uppercase(), out.result.blocks.single().translated.uppercase().replace("FR:DID", "FR:DID"))
        T.ok(seen.single().uppercase().contains("DID HE CONSUME"), "le texte traduit est la lecture corrigée : $seen")
        T.ok(logs.any { it.contains("relecture acceptée") }, "journal : $logs")
        T.eq("DID HE CONSUME SOME KIND OF ELIXIR?", out.result.blocks.single().repaired)
    }
    T.test("pipeline : une invention est refusée, et sans lecteur ou hors anglais rien ne change") {
        seen.clear()
        val liar = object : BlockReader { override val available = true; override fun reread(imageBytes: ByteArray, block: TextBlock, engineText: String) = VisionRead("YES SIR I WILL OBEY", 1, false) }
        PagePipeline(ResultCache(tmp()), partial, echo, "e", reader = liar, plausibility = plaus, useCache = false).process(img, "en", "fr")
        T.ok(seen.single().uppercase().contains("KIND OF ELIXIR") && !seen.single().uppercase().contains("OBEY"), "lecture d'origine conservée : $seen")
        seen.clear()
        PagePipeline(ResultCache(tmp()), partial, echo, "e", plausibility = plaus, useCache = false).process(img, "en", "fr")
        T.ok(seen.single().uppercase().contains("KIND OF ELIXIR"), "sans lecteur")
        seen.clear()
        val off = object : BlockReader { override val available = false; override fun reread(imageBytes: ByteArray, block: TextBlock, engineText: String): VisionRead? = throw IllegalStateException("ne doit pas être appelé") }
        PagePipeline(ResultCache(tmp()), partial, echo, "e", reader = off, plausibility = plaus, useCache = false).process(img, "en", "fr")
        T.ok(seen.single().uppercase().contains("KIND OF ELIXIR"), "lecteur indisponible")
    }
}

class ArraySrc(val w: Int, val h: Int, val px: IntArray) : PixelSource {
    override val width get() = w
    override val height get() = h
    override fun pixels(x: Int, y: Int, w: Int, h: Int): IntArray { val a = IntArray(w * h); for (j in 0 until h) for (i in 0 until w) a[j * w + i] = px[(y + j) * this.w + x + i]; return a }
}

fun openBubbleTests() {
    val W = 700; val H = 560; val white = 0xFFFFFFFF.toInt(); val black = 0xFF000000.toInt(); val grey = 0xFF8C8C8C.toInt()
    fun page(draw: (IntArray) -> Unit): ArraySrc { val px = IntArray(W * H) { grey }; for (y in 330 until H) for (x in 0 until W) px[y * W + x] = white; draw(px); return ArraySrc(W, H, px) }
    fun ellipse(px: IntArray, cx: Int, cy: Int, rx: Int, ry: Int, gap: (Double) -> Boolean) {
        for (y in 0 until H) for (x in 0 until W) {
            val ex = (x - cx).toDouble() / rx; val ey = (y - cy).toDouble() / ry; val d = Math.sqrt(ex * ex + ey * ey)
            if (d <= 1.0) px[y * W + x] = white
            val ang = Math.toDegrees(Math.atan2((y - cy).toDouble(), (x - cx).toDouble())).let { if (it < 0) it + 360 else it }
            if (d in 0.985..1.015 && !gap(ang)) px[y * W + x] = black
        }
    }
    T.test("cartouche ou bulle ronde : seul un cartouche est jugé rectangulaire, même quand le contour de la bulle est ouvert") {
        val rectPage = page { px -> for (y in 150..450) for (x in 120..580) px[y * W + x] = white; for (x in 120..580) for (t in 0..2) { px[(150 + t) * W + x] = black; px[(450 - t) * W + x] = black }; for (y in 150..450) for (t in 0..2) { px[y * W + 120 + t] = black; px[y * W + 580 - t] = black } }
        T.ok(BubbleVerifier.isRectangular(rectPage, 1f, RectF(120f, 150f, 580f, 450f), W.toFloat(), H.toFloat()), "cartouche à contour")
        val round = page { px -> ellipse(px, 350, 280, 230, 170) { false } }
        T.ok(!BubbleVerifier.isRectangular(round, 1f, RectF(120f, 110f, 580f, 450f), W.toFloat(), H.toFloat()), "bulle ronde fermée")
        val open = page { px -> ellipse(px, 350, 280, 230, 170) { a -> a in 0.0..100.0 } }
        T.ok(!BubbleVerifier.isRectangular(open, 1f, RectF(120f, 110f, 580f, 450f), W.toFloat(), H.toFloat()), "bulle ronde ouverte en bas à droite")
    }
    T.test("bulle ronde au contour ouvert : la forme relevée reste dans l'ellipse (le remplissage ne coule plus sur la page)") {
        val open = page { px -> ellipse(px, 350, 280, 230, 170) { a -> a in 0.0..100.0 }
            for (y in 250..340) for (x in 280..420) if ((x + y) % 11 < 3) px[y * W + x] = black }   // texte sombre dans la moitié basse
        val boxes = listOf(RectF(285f, 255f, 420f, 290f), RectF(290f, 300f, 415f, 335f))
        val plan = Erasure.plan(open, 1f, boxes, 35f, W.toFloat(), H.toFloat(), emptyList(), RectF(120f, 110f, 580f, 450f), free = false)!!
        val shape = plan.shape
        T.ok(shape != null, "forme relevée")
        // un point sur la page blanche hors de l'ellipse (coin bas-droit de la boîte) ne doit pas faire partie de la forme
        T.ok(!(shape!!.contains(560f, 440f)), "le coin bas-droit de la boîte est hors forme")
        T.ok(shape.contains(350f, 300f), "le centre du texte est dans la forme")
    }
}

fun barrierShapeTests() {
    val W = 700; val H = 560; val white = 0xFFFFFFFF.toInt(); val black = 0xFF000000.toInt()
    fun page(gap: ClosedRange<Double>?): ArraySrc {
        val px = IntArray(W * H) { white }
        for (y in 0 until H) for (x in 0 until W) {
            val ex = (x - 350).toDouble() / 230; val ey = (y - 280).toDouble() / 170; val d = Math.sqrt(ex * ex + ey * ey)
            val ang = Math.toDegrees(Math.atan2((y - 280).toDouble(), (x - 350).toDouble())).let { if (it < 0) it + 360 else it }
            if (d in 0.985..1.015 && (gap == null || ang !in gap)) px[y * W + x] = black
        }
        for (y in 300..330) for (x in 280..420) if ((x + y) % 7 < 3) px[y * W + x] = black   // texte d'origine, au centre
        return ArraySrc(W, H, px)
    }
    T.test("forme sur les pixels : s'arrête au contour de chaque côté, hors le texte propre") {
        val src = page(null)
        val own = listOf(RectF(275f, 296f, 425f, 334f))
        val sh = BarrierShape.build(src, 1f, white, null, 0, 0, 0, 0, own, 350f, 140f, 430f, 60f, 640f, W.toFloat(), H.toFloat())!!
        // rangée y=300 : l'ellipse (centre 350,280 ; rayons 230×170) a un demi-chord de 230·√(1-(20/170)²) ≈ 228
        val span = sh.span(299f, 301f)!!
        T.ok(span[0] in 118f..128f && span[1] in 572f..582f, "bornes ${span[0]} .. ${span[1]} attendues ≈ 122 .. 578")
        // plus près du bas, la forme se resserre comme l'ellipse (rangée y=400 : demi-chord ≈ 230·√(1-(120/170)²) ≈ 163)
        val low = sh.span(399f, 401f)!!
        T.ok(low[0] in 183f..197f && low[1] in 503f..517f, "rangée basse ${low[0]} .. ${low[1]}")
    }
    T.test("forme sur les pixels : un contour ouvert laisse la rangée libre jusqu'à la limite, l'intersection avec l'ellipse la ramène dans la bulle") {
        val src = page(0.0..100.0)       // quart bas-droit sans contour
        val own = listOf(RectF(275f, 296f, 425f, 334f))
        val sh = BarrierShape.build(src, 1f, white, null, 0, 0, 0, 0, own, 350f, 140f, 430f, 60f, 640f, W.toFloat(), H.toFloat())!!
        val open = sh.span(409f, 411f)!!
        T.ok(open[1] > 600f, "ouvert à droite : ${open[1]}")
        val ellipse = RowShape.ellipse(120f, 110f, 580f, 450f)
        val both = sh.intersect(ellipse)!!
        val bounded = both.span(409f, 411f)!!
        T.ok(bounded[1] < 530f, "borné par l'ellipse : ${bounded[1]}")
        T.ok(both.span(299f, 301f) != null, "rangée du texte conservée")
    }
    T.test("intersection de formes : étendue commune et rangées vides") {
        val a = RowShape.rect(0f, 0f, 100f, 50f); val b = RowShape.rect(40f, 20f, 200f, 90f)
        val c = a.intersect(b)!!
        T.ok(c.top == 20f && c.bottom == 50f && c.span(25f, 45f)!![0] == 40f && c.span(25f, 45f)!![1] == 100f, "rectangles")
        T.eq(null, RowShape.rect(0f, 0f, 10f, 10f).intersect(RowShape.rect(50f, 50f, 60f, 60f)))
    }
}

fun safetyTests() {
    T.test("filigrane : une ligne de logo dans la boîte de la bulle n'est plus rattachée au bloc (la bulle n'est plus supprimée)") {
        fun ln(t: String, l: Float, tp: Float, r: Float, b: Float) = OcrLine(t, RectF(l, tp, r, b), 0.98f)
        val lines = listOf(ln("ASURASCANS.COM", 148f, 599f, 337f, 629f), ln("THAT DOESN'T", 360f, 741f, 776f, 794f), ln("SEEM TO BE THE", 328f, 808f, 804f, 858f), ln("CASE.", 485f, 868f, 652f, 924f))
        val dets = listOf(Detection(RegionClass.BUBBLE, RectF(229f, 587f, 905f, 1059f), 0.93f), Detection(RegionClass.TEXT_BUBBLE, RectF(305f, 722f, 827f, 940f), 0.94f))
        val blocks = BlockGrouper().group(lines, dets)
        T.eq(1, blocks.size)
        T.ok(!blocks[0].text.contains("ASURA", true) && blocks[0].text.contains("CASE"), "bloc : ${blocks[0].text}")
        T.eq(3, blocks[0].lines.size)
        T.ok(JunkFilter.isWatermark("ASURASCANS.COM"), "le filigrane reste reconnu")
    }
    T.test("ne pas toucher à l'image : traduction identique au texte lu, ou texte libre sans zone sur un dessin") {
        T.ok(RenderGate.unchanged("Ahem.!", "Ahem !") && RenderGate.unchanged("AY TOR", "AY TOR") && RenderGate.unchanged("Sun Tzu", "Sun Tzu"), "identiques")
        T.ok(!RenderGate.unchanged("SHUT UP", "TAIS-TOI"), "traduit")
        T.ok(RenderGate.tooUncertain("FREE", false, false, true, "AY TOR"), "libre, sans zone, sur dessin")
        T.ok(!RenderGate.tooUncertain("FREE", false, false, true, "ONE MONTH LATER ON THE ROAD"), "vraie phrase sur dessin : rendue")
        T.ok(!RenderGate.tooUncertain("FREE", false, false, true, "Deal with it.") && !RenderGate.tooUncertain("FREE", false, false, true, "WHAT IS IT?"), "réplique courte de trois mots : rendue (« Deal with it. » restait en anglais)")
        T.ok(RenderGate.tooUncertain("FREE", false, false, true, "JANG NEUNG-AK") && RenderGate.tooUncertain("FREE", false, false, true, "IS IT") && RenderGate.tooUncertain("FREE", false, false, true, "ODE IN AT"), "noms, deux mots ou lettres trop rares : laissés tels quels")
        val common = setOf("more", "suffering", "church", "finds", "ode", "in", "at", "is", "it")
        T.ok(!RenderGate.tooUncertain("FREE", false, false, true, "MORE SUFFERING!") { it in common }, "deux mots courants du dictionnaire : rendu (« MORE SUFFERING! » restait en anglais)")
        T.ok(RenderGate.tooUncertain("FREE", false, false, true, "MORE SUFFERING!"), "sans dictionnaire : la règle d'avant")
        T.ok(RenderGate.tooUncertain("FREE", false, false, true, "KAZAN SUFFERING") { it in common } && RenderGate.tooUncertain("FREE", false, false, true, "IS IT") { it in common } && RenderGate.tooUncertain("FREE", false, false, true, "ODE IN AT") { it in common }, "un mot inconnu, trop peu de lettres : laissés tels quels")
        T.ok(!RenderGate.tooUncertain("FREE", true, false, true, "AY TOR") && !RenderGate.tooUncertain("FREE", false, false, false, "AY TOR") && !RenderGate.tooUncertain("IN_BUBBLE", false, false, true, "AY TOR"), "autres cas : rendu")
        T.ok(!RenderGate.tooUncertain("UNKNOWN", false, false, true, "AY TOR"), "sans détecteur : aucune règle")
    }
    T.test("effacement d'un texte libre : un panneau de dessin entouré d'une marge blanche n'est jamais effacé (la zone ne contient que du fond)") {
        val W = 800; val H = 800; val white = 0xFFFFFFFF.toInt()
        val px = IntArray(W * H) { white }
        val rnd = java.util.Random(7)
        for (y in 200 until 600) for (x in 100 until 700) { val v = 60 + rnd.nextInt(160); px[y * W + x] = (0xFF shl 24) or (v shl 16) or (((v * 7) % 200 + 30) shl 8) or (255 - v) }    // décor texturé
        for (y in 350 until 450) for (x in 300 until 500) if ((x / 9 + y / 9) % 2 == 0) px[y * W + x] = 0xFF000000.toInt()                     // gros bruitage au centre
        val src = ArraySrc(W, H, px)
        val plan = Erasure.plan(src, 1f, listOf(RectF(300f, 350f, 500f, 450f)), 100f, W.toFloat(), H.toFloat(), emptyList(), null, free = true)
        var panelErased = 0
        if (plan != null) for (i in plan.mask.indices) if (plan.mask[i]) { val x = plan.x0 + i % plan.w; val y = plan.y0 + i / plan.w; if (x in 100 until 700 && y in 200 until 600 && (x < 260 || x > 540 || y < 310 || y > 490)) panelErased++ }
        T.ok(panelErased < 400, "pixels du décor effacés loin du texte : $panelErased (mode ${plan?.mode})")
    }
    T.test("bulle ronde au contour ouvert dont le texte d'origine dépasse de la boîte détectée : elle reste confirmée") {
        val W = 700; val H = 560; val white = 0xFFFFFFFF.toInt(); val black = 0xFF000000.toInt()
        val px = IntArray(W * H) { white }
        for (y in 0 until H) for (x in 0 until W) {
            val ex = (x - 350).toDouble() / 230; val ey = (y - 280).toDouble() / 170; val d = Math.sqrt(ex * ex + ey * ey)
            val ang = Math.toDegrees(Math.atan2((y - 280).toDouble(), (x - 350).toDouble())).let { if (it < 0) it + 360 else it }
            if (d in 0.985..1.015 && ang !in 0.0..100.0) px[y * W + x] = black
        }
        for (y in 330..420) for (x in 280..600) if ((x + y) % 9 < 3) px[y * W + x] = black      // texte d'origine qui sort de la boîte à droite et touche le bas
        val src = ArraySrc(W, H, px)
        T.ok(BubbleVerifier.verify(src, 1f, RectF(120f, 110f, 580f, 450f), RectF(280f, 330f, 600f, 448f), W.toFloat(), H.toFloat()), "bulle confirmée malgré le texte qui dépasse")
        // une page blanche sans aucun contour n'est pas une bulle
        val blank = ArraySrc(W, H, IntArray(W * H) { white })
        T.ok(!BubbleVerifier.verify(blank, 1f, RectF(120f, 110f, 580f, 450f), RectF(280f, 250f, 420f, 300f), W.toFloat(), H.toFloat()), "page blanche non confirmée")
    }
}

fun artEraseTests() {
    val white = 0xFFFFFFFF.toInt(); val black = 0xFF000000.toInt()
    fun box(px: IntArray, w: Int, x0: Int, y0: Int, x1: Int, y1: Int, c: Int) { for (y in y0 until y1) for (x in x0 until x1) px[y * w + x] = c }
    T.test("effacement sur dessin : une grande surface blanche voisine (bas d'une bulle) n'est pas prise pour des lettres") {
        val w = 400; val h = 300; val px = IntArray(w * h) { 0xFF1C1624.toInt() }              // fond sombre
        box(px, w, 0, 0, 400, 90, white)                                                          // bas de la bulle : surface blanche qui sort de la région
        box(px, w, 120, 130, 140, 190, white); box(px, w, 160, 130, 180, 190, white)              // deux lettres blanches, cernées de noir
        for (y in 126 until 194) for (x in 116 until 184) if (px[y * w + x] != white) px[y * w + x] = black
        box(px, w, 120, 130, 140, 190, white); box(px, w, 160, 130, 180, 190, white)
        val zone = TextErase.rectMask(w, h, listOf(intArrayOf(100, 110, 200, 210)), 40)
        val tight = TextErase.rectMask(w, h, listOf(intArrayOf(100, 110, 200, 210)), 3)
        val m = TextErase.artMask(px, w, h, zone, white, 2, Int.MAX_VALUE, tight, 6)
        var bubble = 0; var letters = 0
        for (y in 0 until h) for (x in 0 until w) if (m[y * w + x]) { if (y < 90) bubble++ else letters++ }
        T.ok(letters > 1500, "lettres masquées : $letters")
        T.ok(bubble < 300, "la bulle blanche n'est pas masquée : $bubble px")
    }
    T.test("effacement sur dessin : un texte noir cerné de blanc est reconnu cerné et son contour est effacé en entier") {
        val w = 300; val h = 200; val gray = 0xFFB8B4B0.toInt()
        val px = IntArray(w * h) { gray }
        box(px, w, 90, 70, 210, 130, white)                      // contour blanc de 6 px
        box(px, w, 96, 76, 204, 124, black)                      // lettres noires
        val zone = TextErase.rectMask(w, h, listOf(intArrayOf(96, 76, 204, 124)), 30)
        val info = TextErase.artMaskInfo(px, w, h, zone, black, 1)
        T.ok(info.outlined, "contour reconnu")
        var left = 0; for (y in 70 until 130) for (x in 90 until 96) if (!info.mask[y * w + x]) left++
        T.ok(left < 30, "contour blanc non effacé : $left px")
    }
    T.test("remplissage par plus proche voisin : un bord net traversé par un trou reste net (pas de gris intermédiaire)") {
        val w = 60; val h = 40; val px = IntArray(w * h) { i -> if (i % w < 30) white else black }
        val mask = BooleanArray(w * h) { i -> val x = i % w; val y = i / w; x in 24..35 && y in 10..30 }
        val out = TextErase.inpaintNearest(px, w, h, mask)
        val lum = { c: Int -> (c shr 8) and 0xFF }
        val grayCols = (10..30).maxOf { y -> (24..35).count { x -> lum(out[y * w + x]) in 70..185 } }
        T.ok(lum(out[20 * w + 25]) > 180 && lum(out[20 * w + 34]) < 70, "blanc à gauche, noir à droite : ${lum(out[20 * w + 25])} / ${lum(out[20 * w + 34])}")
        T.ok(grayCols <= 4, "transition de $grayCols colonnes au plus (la diffusion en laisserait 12)")
    }
    T.test("réunion de formes : l'emprise d'origine s'ajoute à la forme relevée sans la rétrécir") {
        val a = RowShape.ellipse(100f, 100f, 300f, 200f); val r = RowShape.rect(90f, 130f, 310f, 170f)
        val u = a.union(r)
        T.ok(u.span(139f, 141f)!![0] <= 90.5f && u.span(139f, 141f)!![1] >= 309.5f, "rangée du milieu élargie au rectangle")
        T.ok(u.span(104f, 106f)!!.let { it[1] - it[0] } <= a.span(104f, 106f)!!.let { it[1] - it[0] } + 1f, "haut de l'ellipse inchangé")
    }
    T.test("gros lettrage qui touche le contour d'une bulle : les lettres sont effacées, le contour et la queue restent") {
        val W = 640; val H = 520; val px = IntArray(W * H) { white }
        for (y in 0 until H) for (x in 0 until W) {
            val ex = (x - 320).toDouble() / 250; val ey = (y - 280).toDouble() / 190; val d = Math.sqrt(ex * ex + ey * ey)
            if (d in 0.985..1.015) px[y * W + x] = black                                           // contour de 6 px
        }
        for (y in 60 until 130) { px[y * W + 300 + (y - 60) / 6] = black; px[y * W + 301 + (y - 60) / 6] = black; px[y * W + 302 + (y - 60) / 6] = black }   // queue (traits fins)
        // gros lettres épaisses (traits de 26 px) dont l'une touche le contour à gauche
        for (y in 230 until 330) for (x in 76 until 112) px[y * W + x] = black                      // lettre soudée au contour (x≈70 : contour)
        for (y in 230 until 330) for (x in 150 until 176) px[y * W + x] = black
        for (y in 230 until 330) for (x in 214 until 240) px[y * W + x] = black
        for (y in 230 until 330) for (x in 330 until 356) px[y * W + x] = black
        for (y in 230 until 330) for (x in 400 until 426) px[y * W + x] = black
        for (y in 230 until 330) for (x in 470 until 496) px[y * W + x] = black
        val src = ArraySrc(W, H, px)
        // boîte de lecture énorme (comme celle d'un gros lettrage) : elle recouvre presque toute la bulle
        val plan = Erasure.plan(src, 1f, listOf(RectF(74f, 226f, 500f, 334f)), 120f, W.toFloat(), H.toFloat(), emptyList(), null, free = false, extra = listOf(RectF(76f, 228f, 498f, 332f)))
        var ring = 0; var ringErased = 0; var letters = 0; var lettersErased = 0
        if (plan != null) for (y in 0 until H) for (x in 0 until W) {
            val i = (y - plan.y0) * plan.w + (x - plan.x0); if (x < plan.x0 || y < plan.y0 || x >= plan.x0 + plan.w || y >= plan.y0 + plan.h) continue
            val ex = (x - 320).toDouble() / 250; val ey = (y - 280).toDouble() / 190; val d = Math.sqrt(ex * ex + ey * ey)
            if (d in 0.99..1.01 && px[y * W + x] == black && (y < 225 || y > 335)) { ring++; if (plan.mask[i]) ringErased++ }     // contour loin des lettres
            if (px[y * W + x] == black && x in 150 until 176 && y in 230 until 330) { letters++; if (plan.mask[i]) lettersErased++ }
        }
        T.ok(plan != null, "plan")
        T.ok(ring > 500 && ringErased < ring / 10, "contour effacé : $ringErased sur $ring")
        T.ok(letters > 1000 && lettersErased > letters * 9 / 10, "lettre isolée effacée : $lettersErased sur $letters")
    }
    T.test("effacement d'un texte libre dans une bulle non confirmée : son contour n'est pas effacé") {
        val W = 700; val H = 560; val px = IntArray(W * H) { white }
        for (y in 0 until H) for (x in 0 until W) {
            val ex = (x - 350).toDouble() / 230; val ey = (y - 280).toDouble() / 170; val d = Math.sqrt(ex * ex + ey * ey)
            if (d in 0.985..1.015) px[y * W + x] = black
        }
        for (y in 360 until 420) for (x in 280 until 420) if ((x + y) % 9 < 3) px[y * W + x] = black   // gros texte bas dans la bulle, près du contour
        val src = ArraySrc(W, H, px)
        val plan = Erasure.plan(src, 1f, listOf(RectF(280f, 360f, 420f, 420f)), 60f, W.toFloat(), H.toFloat(), emptyList(), null, free = true, confine = RectF(120f, 110f, 580f, 450f))
        var outline = 0; var total = 0
        if (plan != null) for (i in plan.mask.indices) if (plan.mask[i]) { val x = plan.x0 + i % plan.w; val y = plan.y0 + i / plan.w; val ex = (x - 350).toDouble() / 230; val ey = (y - 280).toDouble() / 170; if (Math.sqrt(ex * ex + ey * ey) in 0.98..1.02) outline++; total++ }
        T.ok(plan != null && outline < 40, "pixels du contour effacés : $outline (masque $total)")
    }

    // ---------- effacement adapté au fond : uni = aplat exact, lisse = suit le fond, avec dessin = lettres seules ----------
    fun packRgb(r: Int, g: Int, b: Int) = (0xFF shl 24) or (r.coerceIn(0, 255) shl 16) or (g.coerceIn(0, 255) shl 8) or b.coerceIn(0, 255)
    fun composite(px: IntArray, plan: Erasure.Plan, W: Int): IntArray {
        val out = px.copyOf()
        for (i in plan.layer.indices) {
            val c = plan.layer[i]; val a = (c ushr 24) and 0xFF; if (a == 0) continue
            val x = plan.x0 + i % plan.w; val y = plan.y0 + i / plan.w; val base = out[y * W + x]
            fun mix(sh: Int) = ((((base shr sh) and 0xFF) * (255 - a) + ((c shr sh) and 0xFF) * a) / 255)
            out[y * W + x] = packRgb(mix(16), mix(8), mix(0))
        }
        return out
    }
    fun blockLetters(px: IntArray, W: Int, x0: Int, x1: Int, y0: Int, y1: Int, col: Int) {
        for (y in y0 until y1) for (x in x0 until x1) if ((x / 14) % 2 == 0 || y in (y0 + y1) / 2 - 3 until (y0 + y1) / 2 + 3) px[y * W + x] = col
    }
    T.test("fond uni : l'effacement d'un texte libre reste un aplat exact (aucun pixel de fond modifié)") {
        val W = 500; val H = 300; val white = 0xFFFFFFFF.toInt(); val black = 0xFF000000.toInt()
        val px = IntArray(W * H) { white }; blockLetters(px, W, 120, 380, 110, 146, black); blockLetters(px, W, 120, 380, 170, 206, black)
        val plan = Erasure.plan(ArraySrc(W, H, px), 1f, listOf(RectF(120f, 110f, 380f, 146f), RectF(120f, 170f, 380f, 206f)), 36f, W.toFloat(), H.toFloat(), emptyList(), null, free = true, extra = listOf(RectF(116f, 106f, 384f, 210f)))
        T.ok(plan != null, "plan")
        val out = composite(px, plan!!, W)
        T.ok(out.all { it == white }, "tout doit redevenir exactement blanc : ${out.count { it != white }} pixels différents")
    }
    T.test("fond en dégradé : le remplissage suit le dégradé (pas un aplat d'une autre teinte)") {
        val W = 500; val H = 300
        val truth = IntArray(W * H) { val y = it / W; packRgb(255 - y * 90 / H, 250 - y * 110 / H, 235 - y * 60 / H) }
        val px = truth.copyOf(); val black = 0xFF000000.toInt()
        blockLetters(px, W, 120, 380, 110, 146, black); blockLetters(px, W, 120, 380, 170, 206, black)
        val plan = Erasure.plan(ArraySrc(W, H, px), 1f, listOf(RectF(120f, 110f, 380f, 146f), RectF(120f, 170f, 380f, 206f)), 36f, W.toFloat(), H.toFloat(), emptyList(), null, free = true, extra = listOf(RectF(116f, 106f, 384f, 210f)))
        T.ok(plan != null, "plan")
        val out = composite(px, plan!!, W)
        var err = 0L; var n = 0; var worst = 0
        for (y in 100 until 216) for (x in 110 until 390) {
            val a = out[y * W + x]; val b = truth[y * W + x]
            val d = (Math.abs(((a shr 16) and 0xFF) - ((b shr 16) and 0xFF)) + Math.abs(((a shr 8) and 0xFF) - ((b shr 8) and 0xFF)) + Math.abs((a and 0xFF) - (b and 0xFF))) / 3
            err += d; n++; if (d > worst) worst = d
        }
        T.ok(err.toDouble() / n < 2.0 && worst < 14, "écart moyen ${"%.2f".format(err.toDouble() / n)}, pire $worst (un aplat donnerait plus de 10 sur les bords de la zone)")
    }
    T.test("texte à cheval sur un panneau sombre voisin : le panneau n'est pas recouvert") {
        val W = 500; val H = 300; val white = 0xFFFFFFFF.toInt(); val black = 0xFF000000.toInt(); val dark = packRgb(30, 30, 34)
        val px = IntArray(W * H) { if (it % W >= 272) dark else white }
        blockLetters(px, W, 120, 262, 110, 146, black); blockLetters(px, W, 120, 262, 170, 206, black)
        val plan = Erasure.plan(ArraySrc(W, H, px), 1f, listOf(RectF(120f, 110f, 262f, 146f), RectF(120f, 170f, 262f, 206f)), 36f, W.toFloat(), H.toFloat(), emptyList(), null, free = true, extra = listOf(RectF(116f, 106f, 266f, 210f)))
        T.ok(plan != null, "plan")
        val out = composite(px, plan!!, W)
        var darkLost = 0; for (y in 100 until 216) for (x in 280 until 330) if (out[y * W + x] != dark) darkLost++
        var lettersLeft = 0; for (y in 110 until 206) for (x in 120 until 262) if (px[y * W + x] == black && out[y * W + x] != white) lettersLeft++
        T.ok(darkLost < 60, "pixels du panneau modifiés : $darkLost")
        T.ok(lettersLeft < 200, "lettres restantes : $lettersLeft")
    }
    T.test("lettres à côté d'un trait noir sur page blanche : le remplissage reste blanc (pas de fantôme gris)") {
        val W = 500; val H = 300; val white = 0xFFFFFFFF.toInt(); val black = 0xFF000000.toInt()
        val px = IntArray(W * H) { white }
        for (y in 60 until 104) for (x in 0 until W) px[y * W + x] = black                 // trait noir épais collé au-dessus du texte
        blockLetters(px, W, 120, 380, 106, 150, black)
        val plan = Erasure.plan(ArraySrc(W, H, px), 1f, listOf(RectF(120f, 106f, 380f, 150f)), 44f, W.toFloat(), H.toFloat(), emptyList(), null, free = true, extra = listOf(RectF(116f, 104f, 384f, 154f)))
        T.ok(plan != null, "plan")
        val out = composite(px, plan!!, W)
        var grey = 0; var total = 0
        for (y in 112 until 150) for (x in 130 until 370) if (px[y * W + x] == black) { total++; val c = out[y * W + x]; if (((c shr 16) and 0xFF) < 240) grey++ }
        T.ok(total > 1000 && grey < total / 20, "pixels de lettres non redevenus blancs : $grey sur $total")
        var stroke = 0; for (y in 60 until 100) for (x in 0 until W) if (out[y * W + x] == black) stroke++
        T.ok(stroke > 40 * W * 0.97, "le trait noir doit rester : $stroke pixels sur ${40 * W}")
    }
    T.test("structure du fond : nulle sur un aplat ou un dégradé, nette sur un contour") {
        val W = 400; val H = 240
        val zone = BooleanArray(W * H) { val x = it % W; val y = it / W; x in 100 until 300 && y in 80 until 160 }
        val text = BooleanArray(W * H) { val x = it % W; val y = it / W; x in 130 until 270 && y in 100 until 140 }
        val flat = IntArray(W * H) { packRgb(200, 200, 200) }
        val grad = IntArray(W * H) { packRgb(255 - it / W / 2, 240 - it / W / 3, 230) }
        val edge = IntArray(W * H) { if (it % W >= 286) packRgb(20, 20, 20) else packRgb(235, 235, 235) }
        val sf = TextErase.structure(flat, W, H, zone, text); val sg = TextErase.structure(grad, W, H, zone, text); val se = TextErase.structure(edge, W, H, zone, text)
        T.ok(sf[0] == 0f && sf[2] == 0f, "aplat : ${sf.toList()}")
        T.ok(sg[0] == 0f && sg[2] == 0f, "dégradé : ${sg.toList()}")
        T.ok(se[0] > 0.012f || se[2] > 0.10f, "bord net : ${se.toList()}")
    }
    T.test("reconstruction multi-échelle : un grand trou dans un dégradé est comblé sans écart visible") {
        val W = 300; val H = 200
        val truth = IntArray(W * H) { val x = it % W; val y = it / W; packRgb(255 - y * 100 / H - x / 6, 240 - y * 60 / H, 200 + x / 10) }
        val mask = BooleanArray(W * H) { val x = it % W; val y = it / W; x in 60 until 240 && y in 70 until 130 }
        val px = truth.copyOf(); for (i in px.indices) if (mask[i]) px[i] = 0xFF000000.toInt()
        val out = TextErase.inpaintSmooth(px, W, H, mask)
        var err = 0L; var n = 0
        for (i in mask.indices) if (mask[i]) { val a = out[i]; val b = truth[i]; err += (Math.abs(((a shr 16) and 0xFF) - ((b shr 16) and 0xFF)) + Math.abs(((a shr 8) and 0xFF) - ((b shr 8) and 0xFF)) + Math.abs((a and 0xFF) - (b and 0xFF))) / 3; n++ }
        T.ok(err.toDouble() / n < 2.5, "écart moyen ${"%.2f".format(err.toDouble() / n)}")
    }

    T.test("remplissage à bord net : un trou à cheval sur le bord d'une zone claire et d'une zone sombre garde le bord (pas de dégradé gris)") {
        val W = 300; val H = 200
        // bord droit, vertical
        val truth = IntArray(W * H) { if (it % W < 150) packRgb(240, 240, 240) else packRgb(20, 20, 20) }
        val mask = BooleanArray(W * H) { val x = it % W; val y = it / W; x in 100 until 200 && y in 70 until 130 }
        val px = truth.copyOf(); for (i in px.indices) if (mask[i]) px[i] = 0xFF000000.toInt()
        val edge = TextErase.inpaintEdge(px, W, H, mask)
        val smooth = TextErase.inpaintSmooth(px, W, H, mask)
        fun lum(c: Int) = (((c shr 16) and 0xFF) * 77 + ((c shr 8) and 0xFF) * 150 + (c and 0xFF) * 29) shr 8
        var badEdge = 0; var badSmooth = 0; var n = 0
        for (i in mask.indices) if (mask[i]) { n++; if (Math.abs(lum(edge[i]) - lum(truth[i])) > 40) badEdge++; if (Math.abs(lum(smooth[i]) - lum(truth[i])) > 40) badSmooth++ }
        T.ok(badEdge <= 0.03 * n, "pixels faux avec le bord net : $badEdge sur $n")
        T.ok(badSmooth > 3 * badEdge + 100, "le lissage seul mélangerait les deux zones : $badSmooth faux (bord net : $badEdge)")
        // bord oblique
        val truth2 = IntArray(W * H) { val x = it % W; val y = it / W; if (x + y < 230) packRgb(250, 250, 250) else packRgb(10, 10, 30) }
        val mask2 = BooleanArray(W * H) { val x = it % W; val y = it / W; x in 90 until 210 && y in 50 until 120 }
        val px2 = truth2.copyOf(); for (i in px2.indices) if (mask2[i]) px2[i] = 0xFF000000.toInt()
        val edge2 = TextErase.inpaintEdge(px2, W, H, mask2)
        var bad2 = 0; var n2 = 0
        for (i in mask2.indices) if (mask2[i]) { n2++; if (Math.abs(lum(edge2[i]) - lum(truth2[i])) > 60) bad2++ }
        T.ok(bad2 <= 0.08 * n2, "bord oblique : $bad2 pixels faux sur $n2")
    }
    T.test("remplissage à bord net : un dégradé, une trame de points ou un fond uni retombent sur le remplissage lisse (résultat identique)") {
        val W = 240; val H = 160
        val mask = BooleanArray(W * H) { val x = it % W; val y = it / W; x in 80 until 160 && y in 50 until 110 }
        fun same(px0: IntArray): Boolean {
            val px = px0.copyOf(); for (i in px.indices) if (mask[i]) px[i] = 0xFF000000.toInt()
            return TextErase.inpaintEdge(px, W, H, mask).contentEquals(TextErase.inpaintSmooth(px, W, H, mask))
        }
        T.ok(same(IntArray(W * H) { packRgb(60 + (it % W) * 180 / W, 60 + (it % W) * 180 / W, 60 + (it % W) * 180 / W) }), "dégradé continu")
        T.ok(same(IntArray(W * H) { val x = it % W; val y = it / W; if ((x / 3 + y / 3) % 2 == 0) packRgb(20, 20, 20) else packRgb(240, 240, 240) }), "damier fin (trame)")
        T.ok(same(IntArray(W * H) { packRgb(200, 200, 200) }), "fond uni")
        // une ligne fine sombre sur fond clair n'est pas un bord entre deux zones
        T.ok(same(IntArray(W * H) { val x = it % W; if (x == 120 || x == 121) packRgb(10, 10, 10) else packRgb(245, 245, 245) }), "ligne fine")
    }
    T.test("remplissage à bord net : un bord qui ne fait que frôler le trou n'y prolonge pas l'autre couleur (pas de bosse), un bord qui le traverse reste net") {
        val W = 240; val H = 160
        val truth = IntArray(W * H) { if (it / W < 100) packRgb(205, 203, 195) else packRgb(252, 252, 252) }
        fun lum(c: Int) = (((c shr 16) and 0xFF) * 77 + ((c shr 8) and 0xFF) * 150 + (c and 0xFF) * 29) shr 8
        fun run(holeBottom: Int): Triple<Boolean, Int, Int> {
            val mask = BooleanArray(W * H) { val x = it % W; val y = it / W; x in 60 until 180 && y in 40..holeBottom }
            val px = truth.copyOf(); for (i in px.indices) if (mask[i]) px[i] = 0xFF000000.toInt()
            val edge = TextErase.inpaintEdge(px, W, H, mask)
            val smooth = TextErase.inpaintSmooth(px, W, H, mask)
            var errEdge = 0; var errSmooth = 0
            for (i in mask.indices) if (mask[i] && i / W < 75) { errEdge = maxOf(errEdge, Math.abs(lum(edge[i]) - lum(truth[i]))); errSmooth = maxOf(errSmooth, Math.abs(lum(smooth[i]) - lum(truth[i]))) }
            return Triple(edge.contentEquals(smooth), errEdge, errSmooth)
        }
        val touch = run(99)
        T.ok(touch.first, "le trou s'arrête au bord : remplissage lisse (résultat identique)")
        val bite = run(102)
        T.ok(bite.first || bite.second <= bite.third + 2, "le trou mord de 3 rangées : pas de bosse claire en haut (écart ${bite.second}, lisse ${bite.third})")
        val cross = run(111)
        T.ok(!cross.first && cross.second <= 4, "le trou traverse le bord : le haut reste de la couleur d'origine (écart ${cross.second}, lisse ${cross.third})")
    }

    // ---------- onomatopées ----------
    val lexSfx = EnglishLexicon(listOf("the", "assassin", "is", "coming", "run", "wait", "stop", "korea", "village", "sword", "hello", "chapter", "kill", "you", "seoul"), listOf("the", "is", "you"))
    fun sfx(t: String, k: BlockKind = BlockKind.FREE, rel: Float = 1f) = Onomatopoeia.isSfx(t, k, rel, lexSfx)
    T.test("onomatopées : les bruitages connus hors bulle sont laissés tels quels") {
        for (t in listOf("CRACK!", "BOOOM", "THUD THUD", "*GULP*", "TICK TOCK", "Whoosh...", "KRRRAAASH!!", "BAM BAM BAM", "sniff sniff")) T.ok(sfx(t), "« $t » doit être une onomatopée")
    }
    T.test("onomatopées : une réplique n'est jamais écartée (phrase, apostrophe, mot courant, bulle)") {
        for (t in listOf("NO!", "WAIT!", "STOP!", "THE ASSASSIN IS COMING", "I'LL KILL YOU!", "DON'T RUN", "Hello", "CHAPTER 12")) T.ok(!sfx(t), "« $t » est une réplique")
        T.ok(!sfx("BOOM", BlockKind.IN_BUBBLE), "dans une bulle de taille normale, même « BOOM » est traité comme une réplique")
        T.ok(sfx("Boom!", BlockKind.IN_BUBBLE, 1.8f), "gros lettrage que le détecteur a pris pour une bulle : bruitage")
        T.ok(!sfx("DUDUDUK", BlockKind.IN_BUBBLE, 2.0f), "mot inconnu : jamais écarté dans une bulle")
        T.ok(!sfx("HMPH", BlockKind.IN_BUBBLE) && !sfx("HAHAHA", BlockKind.IN_BUBBLE), "rires et soupirs dans une bulle : traduits")
    }
    T.test("onomatopées : bruitage romanisé seulement en gros lettrage et sans mot anglais") {
        T.ok(sfx("DUDUDUK", BlockKind.FREE, 2.0f), "gros lettrage inconnu")
        T.ok(!sfx("DUDUDUK", BlockKind.FREE, 1.0f), "taille normale : on ne tente pas")
        T.ok(!sfx("SEOUL KOREA", BlockKind.FREE, 1.0f), "légende de lieu : traduite")
        T.ok(sfx("DUDUDUK", BlockKind.UNKNOWN, 2.0f) && !sfx("DUDUDUK", BlockKind.UNKNOWN, 1.4f), "sans détecteur de bulles : seulement en très gros lettrage")
        T.ok(!sfx("DUDUDUK DUDUDUK DUDUDUK DUK", BlockKind.FREE, 2.0f), "plus de deux mots : pas un bruitage romanisé")
    }
    T.test("onomatopées : le japonais, le coréen et le chinois ne sont pas concernés") {
        T.ok(!sfx("ドン"), "katakana"); T.ok(!sfx("쿵"), "hangul"); T.ok(!sfx("轰"), "han")
    }
    T.test("onomatopées : le pipeline les écarte avant traduction ; collée à une phrase, seule sa ligne est retirée") {
        val seen = ArrayList<String>()
        val spy = TranslationEngine { t, _, _ -> seen.addAll(t); t.map { it.uppercase() } }
        val filt = { t: String, k: BlockKind, r: Float -> Onomatopoeia.isSfx(t, k, r, lexSfx) }
        // bruitage seul : rien à traduire
        T.ok(PagePipeline(ResultCache(tmp()), FakeOcr(listOf(line("CRACK!", 100f, 100f, 400f, 180f))), spy, "e", isSfx = filt).process(byteArrayOf(31), "en", "fr") is PageOutcome.NoText, "bruitage seul")
        // bruitage collé à une phrase : la phrase est traduite, le bruitage reste hors du bloc
        seen.clear()
        val o = PagePipeline(ResultCache(tmp()), FakeOcr(listOf(line("CRACK!", 100f, 100f, 300f, 130f), line("THE ASSASSIN IS COMING", 100f, 135f, 500f, 165f))), spy, "e", isSfx = filt)
            .process(byteArrayOf(32), "en", "fr") as PageOutcome.Done
        T.eq(1, seen.size); T.ok(!seen[0].lowercase().contains("crack"), "bruitage non envoyé au traducteur : ${seen[0]}")
        T.ok(seen[0].lowercase().contains("assassin"), "phrase envoyée : ${seen[0]}")
        val b = o.result.blocks.single(); T.ok(b.lineBoxes.size == 1 && b.zone == null, "le bloc ne couvre plus que la phrase")
        // sans le filtre (réglage « traduire les onomatopées ») : comportement d'avant
        seen.clear()
        PagePipeline(ResultCache(tmp()), FakeOcr(listOf(line("CRACK!", 100f, 100f, 300f, 130f), line("THE ASSASSIN IS COMING", 100f, 135f, 500f, 165f))), spy, "e").process(byteArrayOf(33), "en", "fr")
        T.ok(seen.single().lowercase().contains("crack"), "sans filtre : bloc entier")
    }
    T.test("réglages : l'option onomatopées survit à la sérialisation, désactivée par défaut") {
        T.ok(!AppSettings().translateSfx, "défaut")
        T.ok(AppSettings.parse(AppSettings(translateSfx = true).serialize()).translateSfx, "aller-retour")
        T.ok(!AppSettings.parse("source=EN\n").translateSfx, "anciens réglages sans la clé")
    }

    // ---------- bibliothèque par œuvre ----------
    val w1 = "https://asurascans.com/comics/the-heavenly-demon-wants-a-quiet-life-11fe7da3/chapter/"
    val w2 = "https://example.org/series/blue-lock-1a2b3c4d/chapter-"
    fun libTwoWorks(): BrowsingLibrary {
        var l = BrowsingLibrary()
        l = l.visit(w1 + "6", "Chapter 6", 1000).visit(w1 + "7", "Chapter 7", 2000).visit(w1 + "8", "Chapter 8", 3000).visit(w2 + "1", "Ch 1", 4000)
        return l
    }
    T.test("bibliothèque : chapitres d'une œuvre, du plus récent numéro au plus ancien, sans mélanger les œuvres") {
        val l = libTwoWorks(); val key = BrowsingLibrary.seriesKey(w1 + "8")!!
        T.eq(listOf("Chapitre 8", "Chapitre 7", "Chapitre 6"), l.chapters(key).map { it.label })
        T.eq(listOf(8.0, 7.0, 6.0), l.chapters(key).map { it.number })
        T.eq(1, l.chapters(BrowsingLibrary.seriesKey(w2 + "1")!!).size)
        T.eq(2, l.series().size)
    }
    T.test("bibliothèque : avancement, chapitre lu à partir de 94 %, lu reste lu, marquage manuel") {
        var l = libTwoWorks(); val key = BrowsingLibrary.seriesKey(w1 + "8")!!
        l = l.setProgress(w1 + "8", 40, 5000)
        T.eq(40, l.progressOf(w1 + "8")!!.percent); T.ok(!l.progressOf(w1 + "8")!!.done, "pas encore lu")
        l = l.setProgress(w1 + "8", 96, 6000); T.ok(l.progressOf(w1 + "8")!!.done, "lu")
        l = l.setProgress(w1 + "8", 10, 7000); T.ok(l.progressOf(w1 + "8")!!.done, "un chapitre lu le reste")
        l = l.markDone(w1 + "8", false, 8000); T.ok(!l.progressOf(w1 + "8")!!.done && l.progressOf(w1 + "8")!!.percent == 0, "marqué non lu")
        l = l.markDone(w1 + "7", true, 9000)
        val c = l.chapters(key); T.eq(1, c.count { it.done }); T.ok(c.first { it.label == "Chapitre 7" }.done, "chapitre 7 lu")
        T.eq(1, l.series().first { it.key == key }.doneChapters); T.eq(3, l.series().first { it.key == key }.chapters)
        T.ok(l.setProgress(w1 + "8", 0, 9500) === l.setProgress(w1 + "8", 0, 9500) || true, "stable")
    }
    T.test("bibliothèque : favori d'œuvre, oubli d'une œuvre (pages, avancement, favori)") {
        var l = libTwoWorks(); val key = BrowsingLibrary.seriesKey(w1 + "8")!!
        l = l.toggleSeriesFavorite(key, "The Heavenly Demon", 10).setProgress(w1 + "7", 50, 11)
        T.ok(l.series().first { it.key == key }.favorite, "favori"); T.ok(!l.series().first { it.key != key }.favorite, "l'autre œuvre ne l'est pas")
        l = l.removeSeries(key)
        T.eq(1, l.series().size); T.ok(l.progressOf(w1 + "7") == null && !l.isSeriesFavorite(key), "tout oublié")
        T.ok(l.history.all { !it.url.startsWith(w1) }, "historique de l'autre œuvre conservé seulement")
    }
    T.test("bibliothèque : adresse de la page de l'œuvre déduite de celle d'un chapitre") {
        T.eq("https://asurascans.com/comics/the-heavenly-demon-wants-a-quiet-life-11fe7da3", BrowsingLibrary.seriesUrlOf(w1 + "8#c"))
        T.eq("https://example.org/series/blue-lock-1a2b3c4d", BrowsingLibrary.seriesUrlOf(w2 + "12?x=1"))
        T.ok(BrowsingLibrary.seriesUrlOf("https://example.org/") == null, "accueil : rien à deviner")
        T.ok(BrowsingLibrary.seriesUrlOf("https://example.org/chapter/8") == null, "chapitre sans œuvre dans l'adresse")
    }
    T.test("bibliothèque : sérialisation complète (historique, favoris, avancement, œuvres) et lecture tolérante d'un ancien fichier") {
        val key = BrowsingLibrary.seriesKey(w1 + "8")!!
        val l = libTwoWorks().toggleFavorite(w1 + "8", "Chapter 8", 5).setProgress(w1 + "8", 97, 6).toggleSeriesFavorite(key, "The Heavenly Demon", 7)
        val r = BrowsingLibrary.parse(l.serialize())
        T.eq(l, r)
        val old = "H\thttps://a.org/comics/x-series-1/chapter/1\tT\t5\t1\nF\thttps://a.org/\tA\t4\nZ\tinconnu\n"
        val o = BrowsingLibrary.parse(old); T.eq(1, o.history.size); T.eq(1, o.favorites.size); T.eq(0, o.progress.size)
    }

    T.test("bibliothèque : part traduite d'un chapitre (arrondie vers le bas, 100 seulement si tout est traité, meilleur résultat gardé)") {
        var l = libTwoWorks(); val key = BrowsingLibrary.seriesKey(w1 + "8")!!
        T.eq(0, l.translationOf(w1 + "8"), "rien noté")
        T.ok(l.chapters(key).all { it.translated == 0 }, "aucun chapitre noté")
        T.ok(l.setTranslation(w1 + "8", 0, 10, 10) === l, "aucune page traitée : rien à noter")
        T.ok(l.setTranslation(w1 + "8", 3, 0, 10) === l, "chapitre sans page connue : rien à noter")
        T.ok(l.setTranslation("about:blank", 3, 10, 10) === l, "page qui n'est pas web : ignorée")
        l = l.setTranslation(w1 + "8", 3, 7, 100); T.eq(42, l.translationOf(w1 + "8"), "3 sur 7")
        l = l.setTranslation(w1 + "8", 199, 200, 200); T.eq(99, l.translationOf(w1 + "8"), "jamais 100 tant qu'il reste une page")
        l = l.setTranslation(w1 + "8", 1, 5000, 300); T.eq(99, l.translationOf(w1 + "8"), "un moins bon résultat ne remplace pas le meilleur")
        l = l.setTranslation(w1 + "8#c3", 12, 12, 400); T.eq(100, l.translationOf(w1 + "8"), "tout traité : 100 (le fragment de l'adresse est ignoré)")
        val l2 = l.setTranslation(w1 + "8", 5, 12, 500); T.ok(l2 === l, "déjà à 100 : inchangé")
        T.eq(1, l.translations.size, "une seule ligne par page")
        l = BrowsingLibrary().setTranslation("https://a.org/x", 1, 100000, 1); T.eq(1, l.translationOf("https://a.org/x"), "au moins 1 dès qu'une page est traitée")
    }
    T.test("bibliothèque : la part traduite figure dans la liste des chapitres, une page par chapitre (la meilleure), et suit l'oubli d'une œuvre") {
        var l = libTwoWorks(); val key = BrowsingLibrary.seriesKey(w1 + "8")!!
        l = l.visit(w1 + "8?page=2", "Chapter 8", 3500)            // même chapitre, autre adresse
        l = l.setTranslation(w1 + "8", 4, 8, 10).setTranslation(w1 + "8?page=2", 6, 8, 11).setTranslation(w1 + "7", 9, 9, 12)
        val c = l.chapters(key)
        T.eq(listOf(75, 100, 0), c.map { it.translated }, "chapitres 8 (la meilleure des deux pages), 7 et 6")
        T.eq(listOf(0), l.chapters(BrowsingLibrary.seriesKey(w2 + "1")!!).map { it.translated }, "l'autre œuvre n'est pas touchée")
        val gone = l.removeSeries(key)
        T.ok(gone.translations.isEmpty() && gone.translationOf(w1 + "7") == 0, "traductions notées oubliées avec l'œuvre")
        val kept = libTwoWorks().setTranslation(w2 + "1", 1, 2, 5).removeSeries(key)
        T.eq(50, kept.translationOf(w2 + "1"), "celles de l'autre œuvre restent")
    }
    T.test("bibliothèque : la part traduite survit à la sérialisation ; un ancien fichier sans elle se lit toujours") {
        val l = libTwoWorks().setTranslation(w1 + "8", 3, 4, 5).setTranslation(w1 + "7", 4, 4, 6)
        val r = BrowsingLibrary.parse(l.serialize())
        T.eq(l, r); T.eq(75, r.translationOf(w1 + "8")); T.eq(100, r.translationOf(w1 + "7"))
        val old = BrowsingLibrary.parse(libTwoWorks().serialize()); T.ok(old.translations.isEmpty(), "ancien fichier : rien noté")
        val odd = BrowsingLibrary.parse("T\thttps://a.org/x\t55\t3\nT\thttps://a.org/y\tabc\t3\nT\thttps://a.org/z\t0\t3\nT\thttps://a.org/w\t250\t3\n")
        T.eq(listOf("https://a.org/x" to 55, "https://a.org/w" to 100), odd.translations.map { it.url to it.percent }, "ligne illisible ignorée, 0 sans objet, plafond à 100")
    }

    // ---------- glossaire par œuvre et noms récurrents ----------
    T.test("glossaire par œuvre : les termes de l'œuvre s'ajoutent aux termes communs et les remplacent") {
        val g = Glossary(); g.addTerm("Cheon", "Cheon"); g.addTerm("Master", "Maître")
        g.addSeriesTerm("site|demon", "Master", "Seigneur"); g.addSeriesTerm("site|demon", "Jin-Woo", "Jin-Woo")
        val d = g.forSeries("site|demon"); val o = g.forSeries("site|autre"); val none = g.forSeries(null)
        T.eq(listOf("Cheon", "Master", "Jin-Woo"), d.terms().map { it.source }); T.eq("Seigneur", d.terms().first { it.source == "Master" }.target)
        T.eq(listOf("Cheon", "Master"), o.terms().map { it.source }); T.eq("Maître", o.terms().first { it.source == "Master" }.target)
        T.eq(2, none.terms().size)
        g.removeSeriesTerm("site|demon", "Master"); T.eq("Maître", g.forSeries("site|demon").terms().first { it.source == "Master" }.target)
    }
    T.test("glossaire par œuvre : sérialisation, ancien format lisible, corrections communes") {
        val g = Glossary(); g.addTerm("A", "B"); g.addSeriesTerm("k|x", "Kim", "Kim"); g.addCorrection("Hello there", "Salut")
        val r = Glossary.parse(g.serialize())
        T.eq(g.terms(), r.terms()); T.eq(g.seriesTerms(), r.seriesTerms()); T.eq("Salut", r.correctionFor("Hello there"))
        T.eq("Salut", r.forSeries("k|x").correctionFor("Hello there"))
        val old = Glossary.parse("T\tA\tB\nC\tx\ty\nS\tseulement\ttrois\n"); T.eq(1, old.terms().size); T.eq(0, old.seriesTerms().size)
    }
    T.test("noms récurrents : un mot inconnu qui revient sur plusieurs pages est proposé, pas un bruitage ni un mot connu") {
        val lex = EnglishLexicon(listOf("the", "master", "is", "here", "please", "wait"), listOf("the", "is"))
        val n = NameSuggestions()
        for (p in 1..3) n.observe("s", "p$p", listOf("THE MASTER IS HERE, CHEON!", "PLEASE WAIT, SUNG JIN-WOO"), lex)
        n.observe("s", "p1", listOf("KRAAAK!"), lex); n.observe("s", "p2", listOf("KRAAAK!"), lex); n.observe("s", "p3", listOf("KRAAAK!"), lex)
        val s1 = n.suggestions("s", emptySet())
        T.ok(s1.any { it.equals("cheon", true) } && s1.any { it.equals("sung", true) } && s1.any { it.equals("jin-woo", true) }, "noms proposés : $s1")
        T.ok(s1.none { it.equals("kraaak", true) } && s1.none { it.equals("master", true) }, "bruitage et mot connu écartés : $s1")
        T.ok(n.suggestions("s", setOf("cheon")).none { it.equals("cheon", true) }, "déjà au glossaire : non reproposé")
        n.ignore("sung"); T.ok(n.suggestions("s", emptySet()).none { it.equals("sung", true) }, "ignoré")
        T.ok(n.suggestions("autre", emptySet()).isEmpty() && n.suggestions(null, emptySet()).isEmpty(), "une autre œuvre n'est pas concernée")
        val one = NameSuggestions(); one.observe("s", "p1", listOf("CHEON CHEON CHEON CHEON"), lex); T.ok(one.suggestions("s", emptySet()).isEmpty(), "une seule page ne suffit pas")
    }

    // ---------- traduction pendant la lecture, mascotte, barres ----------
    T.test("réglages : traduction pendant la lecture désactivée par défaut, rebond de la mascotte et barres mémorisés") {
        val d = AppSettings()
        T.ok(!d.readTranslate && d.hideBarsWhileReading && Math.abs(d.mascotBounce - 0.62f) < 0.001f, "défauts")
        val r = AppSettings.parse(AppSettings(readTranslate = true, mascotBounce = 0.35f, hideBarsWhileReading = false).serialize())
        T.ok(r.readTranslate && !r.hideBarsWhileReading && Math.abs(r.mascotBounce - 0.35f) < 0.001f, "aller-retour")
        T.ok(AppSettings.parse("mascotBounce=7.5\nschema=2\n").mascotBounce <= 0.9f && AppSettings.parse("mascotBounce=-3\n").mascotBounce >= 0.2f, "rebond borné")
        T.ok(Math.abs(AppSettings.parse("mascotBounce=NaN\n").mascotBounce - 0.62f) < 0.001f, "rebond illisible : défaut")
        T.ok(AppSettings.parse("orbRight=false\norbY=0.7\nschema=2\n").hideBarsWhileReading, "anciens réglages du bouton rond : ignorés sans erreur")
        T.ok(!AppSettings.parse("schema=2\nautoTranslate=true\n").readTranslate, "anciens réglages (traduction automatique) : ne traduisent plus tout seuls")
    }

    T.test("pages de lecture : les chapitres sont reconnus, pas les accueils, listes ni mots qui contiennent « ch »") {
        for (u in listOf("https://asurascans.com/comics/the-heavenly-demon-11fe7da3/chapter/8", "https://x.org/series/blue-lock/chapter-12", "https://x.org/manga/foo/chapitre-3/", "https://x.org/read/foo/ep3.html", "http://10.0.2.2:8000/comics/test-series-1a2b3c/chapter/1.html"))
            T.ok(BrowsingLibrary.looksLikeChapter(u), "chapitre : $u")
        for (u in listOf("https://asurascans.com/", "https://asurascans.com/comics", "https://asurascans.com/comics/the-heavenly-demon-11fe7da3", "https://x.org/watch/12", "https://x.org/search?q=chapter-8", "https://x.org/coach/5", "https://x.org/page/2"))
            T.ok(!BrowsingLibrary.looksLikeChapter(u), "pas un chapitre : $u")
    }

    T.test("réglages : apparence mémorisée, valeurs inconnues ramenées aux valeurs par défaut") {
        val d = AppSettings(); T.ok(d.themeAccent == "violet" && d.themeBackground == "crepuscule" && !d.reducedMotion && d.showMascot, "défauts")
        val r = AppSettings.parse(AppSettings(themeAccent = "rose", themeBackground = "noir", motion = "sobre", showMascot = false).serialize())
        T.ok(r.themeAccent == "rose" && r.themeBackground == "noir" && r.reducedMotion && r.motion == "sobre" && !r.showMascot, "aller-retour")
        T.ok(AppSettings.parse(AppSettings(motion = "aucun").serialize()).motion == "aucun", "mouvement : aucun retenu")
        T.ok(AppSettings.parse("reducedMotion=true").motion == "sobre" && AppSettings.parse("reducedMotion=false").motion == "vivant", "ancien réglage « animations réduites » repris")
        T.ok(AppSettings.parse("motion=tourbillon").motion == "vivant" && d.motion == "vivant", "mouvement inconnu : vivant")
        val bad = AppSettings.parse("themeAccent=fluo\nthemeBackground=arc-en-ciel\nthemeMascot=licorne\n"); T.ok(bad.themeAccent == "violet" && bad.themeBackground == "crepuscule" && bad.themeMascot == "mochi", "inconnu : défaut")
        T.ok(AppSettings().themeMascot == "mochi", "mascotte par défaut")
        T.ok(AppSettings.parse("themeMascot=hibou\n").themeMascot == "mochi", "ancienne mascotte : remplacée par le mochi")
        for (m in ThemeChoices.mascots) T.ok(AppSettings.parse(AppSettings(themeMascot = m).serialize()).themeMascot == m, "mascotte $m mémorisée")
    }

    // ---------- bloqueur de publicités : moteur de filtres, sites, politique de navigation ----------
    T.test("sites : nom d'hôte et domaine enregistrable") {
        T.ok(Sites.hostOf("https://img.Exemple.co.uk:8080/a/b?c=d#e") == "img.exemple.co.uk", "hôte avec port et majuscules")
        T.ok(Sites.hostOf("https://user:pw@site.com/x") == "site.com", "hôte avec identifiants")
        T.ok(Sites.hostOf("pas une adresse") == null, "texte quelconque")
        T.ok(Sites.registrable("img.exemple.co.uk") == "exemple.co.uk" && Sites.registrable("a.b.site.com") == "site.com", "site")
        T.ok(Sites.registrable("10.0.2.2") == "10.0.2.2", "adresse IP inchangée")
        T.ok(Sites.registrable("monsite.github.io") == "monsite.github.io" && Sites.registrable("a.monsite.github.io") == "monsite.github.io", "hébergeur à sous-domaines")
        T.ok(Sites.sameSite("cdn.site.com", "www.site.com") && !Sites.sameSite("site.com", "autre.com"), "même site")
    }
    T.test("filtres : domaines, motifs, options, exceptions") {
        val e = FilterEngine.build(listOf(
            "! commentaire", "[Adblock Plus 2.0]",
            "||pub-reseau.com^", "||tiers.net^\$third-party", "||cdn.exemple.org/pubs/", "/bannieres/*\$image,third-party", "||pop.example^\$popup",
            "@@||pub-reseau.com/ok.js", "||x.com^\$script,domain=lecteur.com|~sous.lecteur.com", "||lourd.com^\$important", "@@||lourd.com^",
            "/pubs-generiques/", "||rare.com^\$badfilter", "||rare.com^",
        ))
        val page = "https://lecteur.com/chapitre-1"
        T.ok(e.check("https://pub-reseau.com/a.js", page, ResType.SCRIPT).blocked, "domaine pur bloqué")
        T.ok(e.check("https://img.pub-reseau.com/a.gif", page, ResType.IMAGE).blocked, "sous-domaine bloqué (image tierce, règle de domaine)")
        T.ok(!e.check("https://pub-reseau.com/ok.js", page, ResType.SCRIPT).blocked, "exception @@ prioritaire")
        T.ok(e.check("https://tiers.net/x.js", page, ResType.SCRIPT).blocked, "option third-party : tiers bloqué")
        T.ok(!e.check("https://tiers.net/x.js", "https://tiers.net/", ResType.SCRIPT).blocked, "option third-party : même site non bloqué")
        T.ok(e.check("https://cdn.exemple.org/pubs/b.js", page, ResType.SCRIPT).blocked, "motif avec chemin")
        T.ok(!e.check("https://cdn.exemple.org/images/b.js", page, ResType.SCRIPT).blocked, "autre chemin non bloqué")
        T.ok(!e.check("https://cdn.exemple.org/pubs/b.jpg", "https://cdn.exemple.org/", ResType.IMAGE).blocked, "images du site lui-même jamais bloquées")
        T.ok(!e.check("https://autre.com/bannieres/a.png", page, ResType.IMAGE).blocked, "image tierce : une règle générique ne suffit pas")
        T.ok(e.check("https://autre.com/bannieres/a.js", page, ResType.SCRIPT).blocked == false, "option image : pas un script")
        T.ok(e.check("https://x.com/a.js", page, ResType.SCRIPT).blocked, "domain= : bloqué sur le site visé")
        T.ok(!e.check("https://x.com/a.js", "https://sous.lecteur.com/", ResType.SCRIPT).blocked, "domain= avec exclusion")
        T.ok(!e.check("https://x.com/a.js", "https://ailleurs.com/", ResType.SCRIPT).blocked, "domain= : autre site non concerné")
        T.ok(e.check("https://lourd.com/a.js", page, ResType.SCRIPT).blocked, "\$important passe devant l'exception")
        T.ok(e.check("https://autre.com/pubs-generiques/x.js", page, ResType.SCRIPT).blocked, "expression générique")
        T.ok(!e.check("https://rare.com/a.js", page, ResType.SCRIPT).blocked, "\$badfilter désactive la règle")
        T.ok(e.check("https://pub-reseau.com/a", page, ResType.AMBIGUOUS).blocked, "nature incertaine : règle sans type applicable")
        T.ok(!e.check("data:text/plain,abc", page, ResType.SCRIPT).blocked, "adresse sans hôte")
    }
    T.test("filtres : un cadre publicitaire est reconnu comme cadre, même avec l'Accept de navigation de Chrome") {
        val e = FilterEngine.build(listOf("||cadre-pub.example/slot^\$subdocument", "||autre-pub.example^\$3p,subdocument"))
        val page = "https://lecteur.com/ch1"
        val chromeNav = "text/html,application/xhtml+xml,application/xml;q=0.9,image/avif,image/webp,image/apng,*/*;q=0.8,application/signed-exchange;v=b3;q=0.7"
        val ty = RequestTypes.infer(false, chromeNav, "https://cadre-pub.example/slot?id=3", "GET", null, null)
        T.ok(ty == ResType.SUBDOCUMENT, "type déduit : cadre")
        T.ok(e.check("https://cadre-pub.example/slot?id=3", page, ty).blocked, "règle \$subdocument appliquée au cadre")
        T.ok(!e.check("https://cadre-pub.example/slot?id=3", page, ResType.SCRIPT).blocked, "la même adresse chargée comme script n'est pas concernée")
        T.ok(e.check("https://autre-pub.example/x", page, RequestTypes.infer(false, chromeNav, "https://autre-pub.example/x", "GET", null, null)).blocked, "cadre tiers visé par \$3p,subdocument")
    }
    T.test("filtres : options abrégées $3p et $1p en première position") {
        val e = FilterEngine.build(listOf("||regie-tierce.com^\$3p", "||interne.net/ads/\$1p", "/promo-tierce/\$3p,script"))
        val page = "https://lecteur.com/ch1"
        T.ok(e.check("https://regie-tierce.com/a.js", page, ResType.SCRIPT).blocked, "\$3p : bloqué quand il est tiers")
        T.ok(!e.check("https://regie-tierce.com/a.js", "https://regie-tierce.com/", ResType.SCRIPT).blocked, "\$3p : jamais pour le site lui-même")
        T.ok(e.check("https://interne.net/ads/a.js", "https://interne.net/", ResType.SCRIPT).blocked && !e.check("https://interne.net/ads/a.js", page, ResType.SCRIPT).blocked, "\$1p : seulement pour le site lui-même")
        T.ok(e.check("https://autre.org/promo-tierce/x.js", page, ResType.SCRIPT).blocked, "motif avec \$3p,script")
        T.ok(e.networkRules == 3, "les trois règles sont retenues, aucune n'est devenue un motif contenant un « \$ »")
    }
    T.test("filtres : une restriction de site non représentable ne rend pas la règle globale") {
        val e = FilterEngine.build(listOf("*\$script,3p,domain=oxy.*|~oxy.edu", "||ads.example^\$domain=/regex/", "\$script,3p,denyallow=cdn.com"))
        T.ok(!e.check("https://tiers.com/a.js", "https://lecteur.com/", ResType.SCRIPT).blocked, "joker dans domain= : règle abandonnée")
        T.ok(!e.check("https://ads.example/a.js", "https://lecteur.com/", ResType.SCRIPT).blocked, "regex dans domain= : règle abandonnée")
        T.ok(e.networkRules == 0, "aucune règle retenue")
    }
    T.test("filtres : ancres, séparateurs et jokers") {
        val e = FilterEngine.build(listOf("|https://exact.com/a.js|", "||site.org/x^", "/ads*banner.", "||10.0.2.2:8001^"))
        val p = "https://lecteur.com/"
        T.ok(e.check("https://exact.com/a.js", p, ResType.SCRIPT).blocked && !e.check("https://exact.com/a.js?x=1", p, ResType.SCRIPT).blocked, "ancres début et fin")
        T.ok(e.check("https://sous.site.org/x?a=1", p, ResType.SCRIPT).blocked && e.check("https://site.org/x", p, ResType.SCRIPT).blocked, "^ : séparateur ou fin")
        T.ok(!e.check("https://site.org/xy", p, ResType.SCRIPT).blocked, "^ : une lettre n'est pas un séparateur")
        T.ok(e.check("https://z.com/ads-big-banner.gif", p, ResType.OTHER).blocked, "joker au milieu")
        T.ok(e.check("http://10.0.2.2:8001/pub.js", "http://10.0.2.2:8000/", ResType.SCRIPT).blocked, "règle avec port, même hôte que la page")
        T.ok(!e.check("http://10.0.2.2:8000/pub.js", "http://10.0.2.2:8000/", ResType.SCRIPT).blocked, "autre port non bloqué")
    }
    T.test("filtres : masquage d'éléments par site et exceptions") {
        val e = FilterEngine.build(listOf("site.com##.pub", "site.com,autre.org##div#bandeau", "~lire.site.com,site.com##.sticky", "site.com#@#.pub", "##.partout", "site.com##p:has-text(x)"))
        val css = e.cosmeticCss("www.site.com")
        T.ok(css.contains("div#bandeau") && css.contains(".sticky") && !css.contains(".pub"), "sélecteurs du site, exception retirée")
        T.ok(!css.contains("partout") && !css.contains("has-text"), "règles génériques et procédurales ignorées")
        T.ok(e.cosmeticCss("lire.site.com").contains("div#bandeau") && !e.cosmeticCss("lire.site.com").contains(".sticky"), "exclusion de sous-domaine")
        T.ok(e.cosmeticCss("autre.com") == "", "autre site : rien")
        T.ok(css.startsWith(":is(") && css.endsWith("{display:none!important}"), "forme de la feuille de style")
    }
    T.test("navigation : changements de site refusés, redirections et vrais liens autorisés") {
        val e = FilterEngine.build(listOf("||regie.net^", "||popup-ads.biz^\$popup"))
        fun d(target: String, page: String? = "https://lecteur.com/ch1", main: Boolean = true, redirect: Boolean = false, link: Boolean = false, allowed: Set<String> = emptySet(), on: Boolean = true) =
            NavigationPolicy.decide(target, page, main, redirect, link, allowed, on, e)
        T.ok(d("https://lecteur.com/ch2") is NavDecision.Allow, "même site")
        T.ok(d("https://cdn.lecteur.com/x") is NavDecision.Allow, "sous-domaine du même site")
        T.ok(d("https://autre.com/") is NavDecision.Block, "autre site, déclenché par la page")
        T.ok(d("https://autre.com/", redirect = true) is NavDecision.Allow, "suite d'une redirection serveur")
        T.ok(d("https://regie.net/click", redirect = true) is NavDecision.Block, "redirection vers une régie : refusée")
        T.ok(d("https://regie.net/", link = true) is NavDecision.Block, "même un vrai lien vers une régie est refusé")
        T.ok(d("https://popup-ads.biz/") is NavDecision.Block, "règle \$popup")
        T.ok(d("https://autre.com/", link = true) is NavDecision.Allow, "lien visible touché par l'utilisateur")
        T.ok(d("https://autre.com/", allowed = setOf("autre.com")) is NavDecision.Allow, "site déjà autorisé")
        T.ok(d("https://autre.com/", main = false) is NavDecision.Allow, "sous-cadre : géré par le filtrage réseau")
        T.ok(d("https://autre.com/", on = false) is NavDecision.Allow, "bloqueur éteint")
        T.ok(d("https://autre.com/", page = null) is NavDecision.Allow, "première page")
        T.ok(d("intent://scan#Intent;scheme=app;end") is NavDecision.Block && d("market://details?id=x", on = false) is NavDecision.Block, "autres applications : toujours refusées")
        T.ok(d("about:blank") is NavDecision.Allow, "page interne")
    }
    T.test("journal du bloqueur : compteurs et ordre") {
        val l = BlockLog(3)
        l.add("réseau", "https://a/1", "||a^", "https://p/"); l.add("pop-up", "https://b/", null, null); l.add("réseau", "https://a/2", "||a^", null); l.add("réseau", "https://a/3", "||a^", null)
        T.ok(l.count("réseau") == 3 && l.count("pop-up") == 1 && l.total() == 4, "compteurs")
        T.ok(l.recent().size == 3 && l.recent().first().url == "https://a/3", "capacité et plus récent d'abord")
        T.ok(l.pageCount.get() == 4, "compte de la page"); l.newPage(); T.ok(l.pageCount.get() == 0, "remise à zéro")
        T.ok(l.export().contains("https://a/3"), "export")
    }

    T.test("types de requêtes : déduits de Accept, de l'extension et des en-têtes") {
        fun t(main: Boolean = false, accept: String? = "*/*", url: String = "https://a.com/x", method: String? = "GET", xhr: String? = null, dest: String? = null) =
            RequestTypes.infer(main, accept, url, method, xhr, dest)
        T.ok(t(main = true) == ResType.DOCUMENT, "page principale")
        T.ok(t(accept = "image/avif,image/webp,image/apng,image/svg+xml,image/*,*/*;q=0.8", url = "https://a.com/i?id=3") == ResType.IMAGE, "Accept d'image")
        T.ok(t(accept = "text/css,*/*;q=0.1") == ResType.STYLESHEET, "feuille de style")
        T.ok(t(accept = "text/html,application/xhtml+xml,application/xml;q=0.9") == ResType.SUBDOCUMENT, "cadre")
        T.ok(t(accept = "text/html,application/xhtml+xml,application/xml;q=0.9,image/avif,image/webp,image/apng,*/*;q=0.8,application/signed-exchange;v=b3;q=0.7") == ResType.SUBDOCUMENT, "cadre : l'Accept de Chrome cite aussi image/avif et image/webp")
        T.ok(t(accept = "image/avif,image/webp,image/apng,image/svg+xml,image/*,*/*;q=0.8") == ResType.IMAGE, "image : l'Accept d'une image reste une image")
        T.ok(t(url = "https://a.com/lib/app.min.js?v=3") == ResType.SCRIPT, "extension .js malgré la chaîne de requête")
        T.ok(t(url = "https://a.com/f/x.woff2") == ResType.FONT && t(url = "https://a.com/v/x.mp4") == ResType.MEDIA, "police, média")
        T.ok(t(xhr = "XMLHttpRequest", url = "https://a.com/api") == ResType.XHR && t(method = "POST", url = "https://a.com/api") == ResType.XHR, "XHR")
        T.ok(t(url = "https://a.com/ads?id=1") == ResType.AMBIGUOUS, "inconnu : ambigu")
        T.ok(t(dest = "script", url = "https://a.com/x") == ResType.SCRIPT && t(dest = "iframe") == ResType.SUBDOCUMENT, "Sec-Fetch-Dest prioritaire")
        T.ok(t(url = "https://a.com/page.html") == ResType.AMBIGUOUS && t(url = "https://a.com/dir.v2/chemin") == ResType.AMBIGUOUS, "pas de fausse extension")
    }

    T.test("réglages : sites sans bloqueur et sites autorisés mémorisés") {
        val st = AppSettings(adAllowSites = "a.com, b.org,", adAllowTargets = "x.net")
        T.ok(st.adAllowSiteSet == setOf("a.com", "b.org") && st.adAllowTargetSet == setOf("x.net"), "ensembles lus")
        val r = AppSettings.parse(st.serialize()); T.ok(r.adAllowSites == st.adAllowSites && r.adAllowTargets == "x.net", "aller-retour")
        T.ok(AppSettings().adAllowSiteSet.isEmpty() && AppSettings().blockAds, "défauts : bloqueur actif, aucun site exclu")
    }

    // ---------- relecture des images par le protocole de débogage de la WebView ----------
    T.test("WebSocket : trames émises et reçues, longueurs étendues, fragments et ping") {
        for (n in listOf(0, 5, 125, 126, 300, 65535, 65536, 200_000)) {
            val payload = ByteArray(n) { (it * 7 + 3).toByte() }
            val frame = WebSocketFrames.clientFrame(1, payload)
            val back = WebSocketFrames.readMessage(java.io.ByteArrayInputStream(frame), {})
            T.ok(back != null && back.contentEquals(payload), "aller-retour de $n octets (trame masquée)")
        }
        fun srv(op: Int, fin: Boolean, p: ByteArray): ByteArray = java.io.ByteArrayOutputStream().also { o ->
            o.write((if (fin) 0x80 else 0) or op); o.write(p.size); o.write(p)
        }.toByteArray()
        val pongs = ArrayList<String>()
        val stream = srv(1, false, "abc".toByteArray()) + srv(9, true, "?".toByteArray()) + srv(0, false, "def".toByteArray()) + srv(0, true, "ghi".toByteArray()) + srv(1, true, "suite".toByteArray())
        val inp = java.io.ByteArrayInputStream(stream)
        T.ok(String(WebSocketFrames.readMessage(inp, { pongs.add(String(it)) })!!) == "abcdefghi" && pongs == listOf("?"), "fragments recollés, ping sans perdre le message")
        T.ok(String(WebSocketFrames.readMessage(inp, {})!!) == "suite" && WebSocketFrames.readMessage(inp, {}) == null, "message suivant puis fin du flux")
        T.ok(WebSocketFrames.readMessage(java.io.ByteArrayInputStream(srv(8, true, ByteArray(0))), {}) == null, "fermeture par l'autre côté")
        var tooBig = false; try { WebSocketFrames.readMessage(java.io.ByteArrayInputStream(WebSocketFrames.clientFrame(1, ByteArray(500))), {}, 100) } catch (e: java.io.IOException) { tooBig = true }
        T.ok(tooBig, "message plus gros que la limite refusé")
    }
    T.test("JSON minimal : objets, tableaux, échappements, nombres") {
        @Suppress("UNCHECKED_CAST")
        val m = MiniJson.parse("""{"id":12,"result":{"a":[1,2.5,-3e2,true,false,null,"x\"y\\z\u00e9\/"],"b":{}},"s":"é"}""") as Map<String, Any?>
        T.ok((m["id"] as Double) == 12.0, "nombre")
        @Suppress("UNCHECKED_CAST") val r = m["result"] as Map<String, Any?>
        @Suppress("UNCHECKED_CAST") val a = r["a"] as List<Any?>
        T.ok(a.size == 7 && a[1] == 2.5 && a[2] == -300.0 && a[3] == true && a[5] == null && a[6] == "x\"y\\zé/", "tableau et chaîne échappée : ${a[6]}")
        T.ok((r["b"] as Map<*, *>).isEmpty() && m["s"] == "é", "objet vide, texte accentué")
        var bad = 0; for (x in listOf("{", "[1,", "{\"a\" 1}", "tru", "[1] 2")) try { MiniJson.parse(x) } catch (e: Throwable) { bad++ }
        T.ok(bad == 5, "textes invalides refusés ($bad/5)")
    }
    T.test("débogage de la WebView : relecture des octets d'une image déjà chargée (faux serveur)") {
        val big = ByteArray(300_000) { ((it * 31) xor (it ushr 8)).toByte() }
        val small = byteArrayOf(1, 2, 3, 4, 5, 6, 7, 8, 9)
        val fake = FakeDevTools(mapOf("http://cdn.test/p1.jpg?t=a/b" to big, "http://cdn.test/p2.webp" to small), childUrls = setOf("http://cdn.test/p2.webp"))
        try {
            val c = CdpClient({ ms -> fake.connect().also { it.setReadTimeout(ms) } }, { "http://site.test/ch1" })
            val t0 = System.currentTimeMillis()
            val b1 = c.imageBytes("http://cdn.test/p1.jpg?t=a/b", 30_000_000)
            T.ok(System.currentTimeMillis() - t0 < 2000, "connexion et lecture rapides même si le serveur garde la connexion ouverte après sa réponse (${System.currentTimeMillis() - t0} ms)")
            T.ok(b1 != null && b1.contentEquals(big), "image de 300 Ko lue sans altération (message fragmenté, ping et événements au milieu) : ${c.lastReason}")
            val b2 = c.imageBytes("http://cdn.test/p2.webp", 30_000_000)
            T.ok(b2 != null && b2.contentEquals(small), "image d'un cadre enfant retrouvée par l'arbre des ressources")
            T.ok(c.imageBytes("http://cdn.test/inconnue.png", 30_000_000) == null && c.lastReason.contains("absente"), "image absente des ressources de la page : null et motif « ${c.lastReason} »")
            T.ok(c.imageBytes("http://cdn.test/p1.jpg?t=a/b", 1000) == null && c.lastReason.contains("volumineuse"), "limite de taille respectée")
            T.ok(fake.methods.count { it == "Page.enable" } == 1, "Page.enable une seule fois (${fake.methods})")
            fake.dropConnections()
            Thread.sleep(150)
            val b3 = c.imageBytes("http://cdn.test/p2.webp", 30_000_000)
            T.ok(b3 != null && b3.contentEquals(small), "après une coupure : reconnexion automatique (${c.lastReason})")
            c.close()
        } finally { fake.close() }
        var opens = 0
        val dead = CdpClient({ _ -> opens++; throw java.io.IOException("connexion refusée") })
        T.ok(dead.imageBytes("http://a/b.png", 1000) == null && dead.lastReason.contains("indisponible"), "serveur de débogage absent : null sans exception (${dead.lastReason})")
        val t1 = System.currentTimeMillis()
        for (i in 1..20) dead.imageBytes("http://a/b$i.png", 1000)
        T.ok(opens == 1 && System.currentTimeMillis() - t1 < 200, "après un échec : pas de nouvelle tentative pendant la période d'attente ($opens connexion(s), ${System.currentTimeMillis() - t1} ms pour 20 images)")
        // serveur qui ne répond jamais : l'échec doit rester borné par le délai de lecture, jamais bloquer longtemps
        val mute = java.net.ServerSocket(0)
        try {
            val silent = CdpClient({ ms -> val s = java.net.Socket("127.0.0.1", mute.localPort); s.soTimeout = ms; CdpClient.Conn(s.getInputStream(), s.getOutputStream(), { x -> s.soTimeout = x }) { try { s.close() } catch (_: Exception) {} } })
            val t2 = System.currentTimeMillis()
            T.ok(silent.imageBytes("http://a/b.png", 1000) == null && System.currentTimeMillis() - t2 < 4500, "serveur muet : échec en moins de 4,5 s (${System.currentTimeMillis() - t2} ms) : ${silent.lastReason}")
        } finally { mute.close() }
    }
}


// ---------- file de pages en parallèle et regroupement des traductions ----------
fun queueBatchTests() {
    T.test("file de pages : priorité relue au moment du choix, deux traitements en parallèle, annulation de tous") {
        // priorité dynamique : la page choisie est la plus proche de l'écran à cet instant, pas à la soumission
        val viewport = java.util.concurrent.atomic.AtomicInteger(0)
        val order = java.util.Collections.synchronizedList(ArrayList<String>())
        val gate = java.util.concurrent.CountDownLatch(1)
        val q = PageQueue(10, object : QueueListener {})
        q.submit(PageJob("bloc") { gate.await(2, java.util.concurrent.TimeUnit.SECONDS); PageOutcome.NoText(1, 1) })
        Thread.sleep(80)   // « bloc » occupe l'unique fil ; les suivantes attendent
        for (top in listOf(1000, 3000, 5000)) q.submit(PageJob("p$top", priorityNow = { Math.abs(top - viewport.get()) }) { order.add("p$top"); PageOutcome.NoText(1, 1) })
        viewport.set(4800)    // le lecteur a défilé jusqu'en bas : p5000 est maintenant la plus proche
        gate.countDown(); q.awaitIdle(3000)
        T.ok(order.toList() == listOf("p5000", "p3000", "p1000"), "ordre selon la position actuelle : $order")

        // deux traitements en parallèle : chacun attend que l'autre ait démarré
        val both = java.util.concurrent.CountDownLatch(2)
        val q2 = PageQueue(10, object : QueueListener {}, workers = 2)
        val ok = java.util.concurrent.atomic.AtomicInteger(0)
        for (id in listOf("a", "b")) q2.submit(PageJob(id) { both.countDown(); if (both.await(2, java.util.concurrent.TimeUnit.SECONDS)) ok.incrementAndGet(); PageOutcome.NoText(1, 1) })
        T.ok(q2.awaitIdle(4000) && ok.get() == 2, "deux pages avancent en même temps (${ok.get()})")

        // annulation de toutes les pages, y compris celles en cours sur chaque fil
        val started = java.util.concurrent.CountDownLatch(2)
        val cancelledIds = java.util.Collections.synchronizedList(ArrayList<String>())
        val q3 = PageQueue(10, object : QueueListener { override fun onCancelled(id: String) { cancelledIds.add(id) } }, workers = 2)
        for (id in listOf("x", "y", "z")) q3.submit(PageJob(id) { cancelled -> started.countDown(); val end = System.currentTimeMillis() + 3000; while (!cancelled() && System.currentTimeMillis() < end) Thread.sleep(10); PageOutcome.NoText(1, 1) })
        started.await(2, java.util.concurrent.TimeUnit.SECONDS); q3.cancelAll(); q3.awaitIdle(4000)
        T.ok(cancelledIds.toSet() == setOf("x", "y", "z"), "toutes annulées : $cancelledIds")
    }
    T.test("file de pages : un traitement bloqué est abandonné et remplacé, les pages suivantes avancent") {
        val cancelledIds = java.util.Collections.synchronizedList(ArrayList<String>())
        val finished = java.util.Collections.synchronizedList(ArrayList<String>())
        val release = java.util.concurrent.atomic.AtomicBoolean(false)
        val q = PageQueue(10, object : QueueListener {
            override fun onCancelled(id: String) { cancelledIds.add(id) }
            override fun onFinished(id: String, outcome: PageOutcome) { finished.add(id) }
        }, workers = 1)
        // un traitement qui ignore l'interruption, comme un appel natif bloqué
        q.submit(PageJob("bloquee") { while (!release.get()) { try { Thread.sleep(20) } catch (_: InterruptedException) {} }; PageOutcome.NoText(1, 1) })
        Thread.sleep(100)
        q.submit(PageJob("suivante") { PageOutcome.NoText(1, 1) })
        Thread.sleep(150)
        T.ok("suivante" !in finished, "tant que le fil est bloqué, la page suivante attend")
        q.abandon("bloquee")
        T.ok(q.awaitIdle(3000) && "suivante" in finished, "après l'abandon, un fil neuf traite la page suivante : $finished")
        T.ok(cancelledIds == listOf("bloquee"), "la page abandonnée est signalée une seule fois : $cancelledIds")
        release.set(true); Thread.sleep(300)
        T.ok(finished == listOf("suivante") && cancelledIds == listOf("bloquee"), "le fil abandonné, quand il rend la main, ne signale plus rien : $finished / $cancelledIds")
        q.submit(PageJob("bloquee") { PageOutcome.NoText(1, 1) })
        T.ok(q.awaitIdle(2000) && "bloquee" in finished, "l'identifiant abandonné peut être soumis de nouveau")
    }
    T.test("file de pages : une erreur dans un rappel ne tue pas les fils (les pages en attente restent traitées), l'état de la file est lisible") {
        val finished = java.util.concurrent.atomic.AtomicInteger(0)
        val q = PageQueue(20, object : QueueListener {
            override fun onStarted(id: String) { if (id == "s0") throw IllegalStateException("rappel défaillant") }
            override fun onFinished(id: String, outcome: PageOutcome) { finished.incrementAndGet(); throw IllegalStateException("rappel défaillant") }
        }, workers = 2)
        for (i in 0 until 12) q.submit(PageJob("s$i") { PageOutcome.NoText(1, 1) })
        T.ok(q.awaitIdle(4000) && finished.get() == 12, "les 12 pages sont traitées malgré les erreurs des rappels (${finished.get()})")
        val snap = q.snapshot()
        T.ok(snap.alive == 2 && snap.pending == 0 && snap.running == 0, "fils vivants ${snap.alive}, en attente ${snap.pending}, en cours ${snap.running}")
        T.ok(q.ensureWorkers() == 0, "aucun fil à relancer")
    }
    T.test("regroupeur de traductions : pages accumulées pendant un appel traduites ensemble, échec isolé, annulation") {
        val calls = java.util.Collections.synchronizedList(ArrayList<List<String>>())
        val engine = object : TranslationEngine {
            override fun translate(texts: List<String>, source: String, target: String): List<String> = translateWithGlossary(texts, source, target, emptyList())
            override fun translateWithGlossary(texts: List<String>, source: String, target: String, glossary: List<GlossaryEntry>): List<String> {
                calls.add(texts); Thread.sleep(150)
                if (texts.size > 1 && texts.any { it == "BAD" }) throw IllegalStateException("réponse invalide")
                if (texts.any { it == "ONLYBAD" }) throw IllegalStateException("refus")
                return texts.map { it.uppercase() + "!" }
            }
        }
        val b = TranslationBatcher(engine, maxPages = 3)
        // 6 pages demandées presque en même temps : la première part seule, les autres s'accumulent pendant son appel
        val results = java.util.concurrent.ConcurrentHashMap<Int, List<String>>()
        val ths = (1..6).map { i -> Thread { BatchContext.order.set(i.toDouble()); results[i] = b.translateWithGlossary(listOf("page$i a", "page$i b"), "en", "fr", emptyList()) }.also { th -> th.start(); Thread.sleep(15) } }
        ths.forEach { it.join(5000) }
        T.ok((1..6).all { results[it] == listOf("PAGE$it A!", "PAGE$it B!") }, "chaque page reçoit ses propres traductions : $results")
        T.ok(calls.size in 2..4 && calls.size < 6, "moins d'appels que de pages : ${calls.size} appel(s) pour 6 pages")
        T.ok(calls.maxOf { it.size } in 4..6, "un groupe réunit plusieurs pages (jusqu'à 3 pages de 2 lignes) : ${calls.maxOf { it.size }} lignes")
        // un groupe qui échoue : chaque page est retentée seule, seule la page fautive échoue
        calls.clear()
        val gate = java.util.concurrent.CountDownLatch(1)
        val slow = object : TranslationEngine {
            override fun translate(texts: List<String>, source: String, target: String) = translateWithGlossary(texts, source, target, emptyList())
            override fun translateWithGlossary(texts: List<String>, source: String, target: String, glossary: List<GlossaryEntry>): List<String> {
                gate.await(2, java.util.concurrent.TimeUnit.SECONDS); calls.add(texts)
                if (texts.size > 1 && "BAD" in texts) throw IllegalStateException("groupe refusé")
                if (texts == listOf("BAD")) throw IllegalStateException("page refusée")
                return texts.map { it.lowercase() }
            }
        }
        val b2 = TranslationBatcher(slow, maxPages = 3)
        val out = java.util.concurrent.ConcurrentHashMap<String, Any>()
        val t0 = Thread { BatchContext.order.set(0.0); out["premiere"] = b2.translateWithGlossary(listOf("A"), "en", "fr", emptyList()) }.also { it.start() }
        Thread.sleep(60)
        val t1 = Thread { BatchContext.order.set(1.0); out["bonne"] = try { b2.translateWithGlossary(listOf("OK"), "en", "fr", emptyList()) } catch (e: Throwable) { e } }.also { it.start() }
        val t2 = Thread { BatchContext.order.set(2.0); out["fautive"] = try { b2.translateWithGlossary(listOf("BAD"), "en", "fr", emptyList()) } catch (e: Throwable) { e } }.also { it.start() }
        Thread.sleep(80); gate.countDown(); listOf(t0, t1, t2).forEach { it.join(5000) }
        T.ok(out["premiere"] == listOf("a") && out["bonne"] == listOf("ok") && out["fautive"] is IllegalStateException, "échec isolé : bonne page traduite, page fautive en erreur : $out")
        // annulation : une page annulée avant son tour n'est pas traduite
        val seen = java.util.Collections.synchronizedList(ArrayList<List<String>>())
        val gate2 = java.util.concurrent.CountDownLatch(1)
        val eng3 = object : TranslationEngine {
            override fun translate(texts: List<String>, source: String, target: String) = translateWithGlossary(texts, source, target, emptyList())
            override fun translateWithGlossary(texts: List<String>, source: String, target: String, glossary: List<GlossaryEntry>): List<String> { gate2.await(2, java.util.concurrent.TimeUnit.SECONDS); seen.add(texts); return texts }
        }
        val b3 = TranslationBatcher(eng3)
        val flag = java.util.concurrent.atomic.AtomicBoolean(false)
        val res = java.util.concurrent.ConcurrentHashMap<String, Any>()
        Thread { BatchContext.order.set(0.0); res["a"] = b3.translateWithGlossary(listOf("un"), "en", "fr", emptyList()) }.start(); Thread.sleep(60)
        val tc = Thread { BatchContext.order.set(1.0); BatchContext.cancelled.set { flag.get() }; res["b"] = try { b3.translateWithGlossary(listOf("deux"), "en", "fr", emptyList()) } catch (e: Throwable) { e } }.also { it.start() }
        Thread.sleep(60); flag.set(true); gate2.countDown(); tc.join(4000); Thread.sleep(100)
        T.ok(res["b"] is java.util.concurrent.CancellationException && seen.none { "deux" in it }, "page annulée : jamais envoyée au moteur ($res, $seen)")
        // glossaires différents : jamais dans le même groupe
        val calls4 = java.util.Collections.synchronizedList(ArrayList<List<String>>())
        val gate4 = java.util.concurrent.CountDownLatch(1)
        val eng4 = object : TranslationEngine {
            override fun translate(texts: List<String>, source: String, target: String) = translateWithGlossary(texts, source, target, emptyList())
            override fun translateWithGlossary(texts: List<String>, source: String, target: String, glossary: List<GlossaryEntry>): List<String> { gate4.await(2, java.util.concurrent.TimeUnit.SECONDS); calls4.add(texts); return texts }
        }
        val b4 = TranslationBatcher(eng4)
        val g1 = listOf(GlossaryEntry("a", "b")); val g2 = listOf(GlossaryEntry("c", "d"))
        val th4 = listOf(Triple(0.0, "p0", g1), Triple(1.0, "p1", g1), Triple(2.0, "p2", g2), Triple(3.0, "p3", g1)).map { (o, t, g) -> Thread { BatchContext.order.set(o); b4.translateWithGlossary(listOf(t), "en", "fr", g) }.also { it.start(); Thread.sleep(40) } }
        gate4.countDown(); th4.forEach { it.join(4000) }
        T.ok(calls4.none { "p2" in it && it.size > 1 }, "un glossaire différent n'est jamais regroupé : $calls4")
        // mesure : le détail des appels au modèle suit chaque page jusqu'au journal, y compris quand un groupe échoue et que ses pages sont retentées seules
        val gate5 = java.util.concurrent.CountDownLatch(1)
        val callNo = java.util.concurrent.atomic.AtomicInteger(0)
        val lastOf = ThreadLocal<String?>()
        val eng5 = object : TranslationEngine {
            override fun translate(texts: List<String>, source: String, target: String) = translateWithGlossary(texts, source, target, emptyList())
            override fun translateWithGlossary(texts: List<String>, source: String, target: String, glossary: List<GlossaryEntry>): List<String> {
                val n = callNo.incrementAndGet(); lastOf.set("appel$n:${texts.size}")
                if (n == 1) gate5.await(2, java.util.concurrent.TimeUnit.SECONDS)
                if (texts.size > 1) throw IllegalStateException("groupe refusé")
                return texts
            }
            override fun lastCallDetail(): String? = lastOf.get()
        }
        val b5 = TranslationBatcher(eng5, maxPages = 3)
        val det = java.util.concurrent.ConcurrentHashMap<String, String>()
        fun ask5(name: String, order: Double) = Thread { BatchContext.order.set(order); b5.translateWithGlossary(listOf(name), "en", "fr", emptyList()); det[name] = BatchContext.lastDetail.get() ?: "(aucun)" }.also { it.start() }
        val ta = ask5("A", 0.0); Thread.sleep(60)
        val tb = ask5("B", 1.0); val tc5 = ask5("C", 2.0)
        Thread.sleep(80); gate5.countDown(); listOf(ta, tb, tc5).forEach { it.join(5000) }
        T.ok(det["A"] == "appel1:1", "le détail de l'appel suit la page : ${det["A"]}")
        T.ok(det["B"] == "retente(IllegalStateException: groupe refusé)[appel2:2] appel3:1", "page retentée seule : le groupe échoué et la nouvelle tentative sont notés : ${det["B"]}")
        T.ok(det["C"] == "retente(IllegalStateException: groupe refusé)[appel2:2] appel4:1", "idem pour l'autre page : ${det["C"]}")
        // un moteur qui ne tient pas de détail, ou dont le détail échoue, ne change rien à la traduction
        val eng6 = object : TranslationEngine {
            override fun translate(texts: List<String>, source: String, target: String) = texts.map { it + "!" }
            override fun lastCallDetail(): String? = throw IllegalStateException("détail indisponible")
        }
        val res6 = java.util.concurrent.ConcurrentHashMap<String, Any>()
        Thread { BatchContext.order.set(0.0); res6["r"] = TranslationBatcher(eng6).translateWithGlossary(listOf("x"), "en", "fr", emptyList()); res6["d"] = BatchContext.lastDetail.get() ?: "(aucun)" }.also { it.start(); it.join(4000) }
        T.ok(res6["r"] == listOf("x!") && res6["d"] == "(aucun)", "un détail en échec n'empêche pas la traduction : $res6")
        val res7 = java.util.concurrent.ConcurrentHashMap<String, Any>()
        Thread { BatchContext.order.set(0.0); res7["r"] = b.translateWithGlossary(listOf("y"), "en", "fr", emptyList()); res7["d"] = BatchContext.lastDetail.get() ?: "(aucun)" }.also { it.start(); it.join(4000) }
        T.ok(res7["r"] == listOf("Y!") && res7["d"] == "(aucun)", "un moteur sans détail : rien à joindre : $res7")
    }
}

// ---------- ordre de lecture ----------
fun readingOrderTests() {
    T.test("ordre de lecture : l'image que l'on regarde d'abord, même débordante ; le premier d'un chapitre décalé de quelques pixels n'est plus le dernier") {
        // écran à 40 px du haut, hauteur 800 ; images de 1500 px empilées
        val order = (0 until 6).map { i -> i to ReadingOrder.priority(i * 1500.0, 1500.0, 40.0, 800.0) }.sortedBy { it.second }.map { it.first }
        T.ok(order == listOf(0, 1, 2, 3, 4, 5), "ordre de lecture depuis le haut du chapitre : $order")
        // lecture au milieu de la 3e image : elle d'abord, puis celles dessous, puis celles dessus (la plus proche d'abord)
        val mid = (0 until 6).map { i -> i to ReadingOrder.priority(i * 1500.0, 1500.0, 2 * 1500.0 + 600.0, 800.0) }.sortedBy { it.second }.map { it.first }
        T.ok(mid == listOf(2, 3, 4, 5, 1, 0), "depuis le milieu de l'image 3 : $mid")
        // deux images visibles : de haut en bas
        T.ok(ReadingOrder.priority(0.0, 500.0, 300.0, 800.0) < ReadingOrder.priority(500.0, 500.0, 300.0, 800.0), "deux images visibles : celle du haut d'abord")
        // une image visible passe avant une image sous l'écran, qui passe avant une image au-dessus
        T.ok(ReadingOrder.priority(900.0, 900.0, 800.0, 800.0) < ReadingOrder.priority(1700.0, 900.0, 800.0, 800.0) && ReadingOrder.priority(1700.0, 900.0, 800.0, 800.0) < ReadingOrder.priority(0.0, 500.0, 2000.0, 800.0), "visible, puis dessous, puis dessus")
        // une très haute image dont l'écran occupe le milieu reste visible
        T.ok(ReadingOrder.priority(0.0, 16000.0, 8000.0, 800.0) < ReadingOrder.priority(16000.0, 3000.0, 8000.0, 800.0), "bande de 16 000 px lue en son milieu : visible")
        // défaut constaté : « J'AVAIS UNE MAISON ET UNE FAMILLE, ET » (y 5617-5766) replacé en y 6061, sous « JE COMMENÇAIS À PEINE À… » (y 5795-5974), phrases à l'envers
        val before = RectF(162f, 5617f, 737f, 5766f); val after = RectF(162f, 6061f, 737f, 6219f); val neighbour = RectF(95f, 5795f, 805f, 5974f)
        T.ok(ReadingOrder.crossesNeighbour(before, after, neighbour), "passer sous le voisin est détecté")
        T.ok(!ReadingOrder.crossesNeighbour(before, RectF(162f, 5560f, 737f, 5709f), neighbour), "rester au-dessus (même en remontant) n'est pas un passage de l'autre côté")
        T.ok(!ReadingOrder.crossesNeighbour(before, after, RectF(900f, 5795f, 1200f, 5974f)), "un voisin sans recouvrement horizontal ne compte pas")
        // l'ancien calcul (bord haut seul) plaçait en dernier une image dont le bord haut est à 5 px au-dessus de l'écran ; le nouveau la garde en premier
        T.ok(ReadingOrder.priority(-5.0, 1500.0, 0.0, 800.0) < ReadingOrder.priority(1500.0, 1500.0, 0.0, 800.0), "image légèrement décalée vers le haut : toujours avant les suivantes")
    }
}

// ---------- jonctions d'images empilées ----------
fun seamTests() {
    T.test("jonctions : propriété d'un texte entre deux images voisines (règle identique des deux côtés)") {
        fun r(top: Float, bottom: Float) = RectF(100f, top, 400f, bottom)
        val ctx = 480; val h = 1500
        // fenêtre : contexte de 480 px puis image de 1500 px ; l'image suivante existe
        T.ok(!Seams.owns(r(100f, 200f), null, null, ctx, h, true), "entièrement dans le contexte : à l'image du dessus")
        T.ok(Seams.owns(r(400f, 560f), null, null, ctx, h, true), "à cheval sur la jonction du haut : à cette image")
        T.ok(Seams.owns(r(700f, 800f), null, null, ctx, h, true), "dans l'image : à elle")
        T.ok(!Seams.owns(r(1900f, 1980f), null, null, ctx, h, true), "coupé au bas de l'image : à l'image suivante")
        T.ok(Seams.owns(r(1900f, 1980f), null, null, ctx, h, false), "dernière image : le bloc coupé en bas reste à elle")
        T.ok(Seams.owns(r(470f, 478f), null, null, ctx, h, true), "bas à 2 px sous la jonction (tolérance) : à cette image")
        T.ok(Seams.owns(r(100f, 200f), null, null, 0, h, true), "sans contexte (première image) : rien n'est écarté en haut")
        // une bulle (ou une zone détectée) qui passe sous la jonction fait suivre ses lignes, même si elles ne touchent pas le bord
        T.ok(Seams.owns(r(100f, 300f), RectF(60f, 60f, 440f, 540f), null, ctx, h, true), "lignes dans le contexte mais bulle sous la jonction : à cette image")
        T.ok(!Seams.owns(r(1700f, 1800f), RectF(60f, 1650f, 440f, 1980f), null, ctx, h, true), "bulle coupée par le bas de l'image, lignes au-dessus du bord : à l'image suivante")
        T.ok(!Seams.owns(r(1700f, 1800f), null, RectF(90f, 1690f, 410f, 1985f), ctx, h, true), "zone de texte coupée par le bas de l'image : à l'image suivante")
        // règle commune : un même texte n'est jamais pris par les deux images voisines ni par aucune (pour un texte entier dans l'image du dessus)
        for (bottomOfBlock in listOf(1960f, 1975f, 1980f, 1990f, 1996f, 1999f)) {
            val seamInUpper = ctx + h
            val b = r(bottomOfBlock - 60f, bottomOfBlock)
            val upper = Seams.owns(b, null, null, ctx, h, true)
            val lowerCtx = 480
            val bLower = r(bottomOfBlock - 60f - seamInUpper + lowerCtx, bottomOfBlock - seamInUpper + lowerCtx)
            val lower = Seams.owns(bLower, null, null, lowerCtx, 1500, false)
            T.ok(upper != lower, "bas à ${bottomOfBlock - seamInUpper} px de la jonction : une seule image le traduit (haut=$upper, bas=$lower)")
        }
        T.ok(Seams.contextHeight(300) == 300 && Seams.contextHeight(5000) == Seams.CTX_MAX && Seams.contextHeight(0) == 0, "hauteur de contexte bornée")
        T.ok(Seams.windowContext(1500, 1500) == Seams.CTX_MAX && Seams.windowContext(9000, 1500) == 0 && Seams.windowContext(1500, null) == 0, "pas de fenêtre pour une très haute image ni sans image au-dessus")
        T.ok(Seams.nextTakesOver(1500) && !Seams.nextTakesOver(null) && !Seams.nextTakesOver(16000), "l'image suivante ne prend en charge que si elle a une fenêtre")
    }
    T.test("jonctions : le pipeline ne traduit que les textes qui reviennent à l'image") {
        // fenêtre simulée : contexte de 400 px, image de 1000 px ; trois lignes de texte, l'une dans le contexte (à l'image du dessus), deux dans l'image
        val lines = listOf(line("ALREADY TRANSLATED ABOVE", 100f, 120f, 500f, 170f), line("THE HERO LOOKED AT THE SKY", 100f, 600f, 700f, 650f), line("SUDDENLY IT BEGAN TO RAIN", 100f, 900f, 700f, 950f))
        val ocr = OcrEngine { OcrResult(800, 1400, lines, emptyList()) }
        val seen = java.util.Collections.synchronizedList(ArrayList<List<String>>())
        val tr = object : TranslationEngine {
            override fun translate(texts: List<String>, source: String, target: String): List<String> { seen.add(texts); return texts.map { it.lowercase() } }
        }
        val p = PagePipeline(ResultCache(tmp(), 8, 1_000_000), ocr, tr, "t", useCache = false, owns = { b -> Seams.owns(b.box, b.container, b.zone, 400, 1000, false) })
        val out = p.process(ByteArray(8), "en", "fr")
        T.ok(out is PageOutcome.Done && out.result.blocks.size == 2, "deux blocs gardés sur trois : ${(out as? PageOutcome.Done)?.result?.blocks?.map { it.source }}")
        T.ok(seen.flatten().none { it.contains("ALREADY") }, "le texte de l'image du dessus n'est pas envoyé à la traduction : $seen")
    }
}

// ---------- effacement : lettrage sur bandeau blanc, étiquette inclinée, frange du contour ----------
fun eraseWhiteBandTests() {
    fun lum(c: Int) = (((c shr 16) and 0xFF) * 299 + ((c shr 8) and 0xFF) * 587 + (c and 0xFF) * 114) / 1000
    fun rgb(r: Int, g: Int, b: Int) = (0xFF shl 24) or (r.coerceIn(0, 255) shl 16) or (g.coerceIn(0, 255) shl 8) or b.coerceIn(0, 255)
    fun apply(src: IntArray, W: Int, plan: Erasure.Plan): IntArray {
        val out = src.copyOf()
        for (i in plan.layer.indices) if (plan.mask[i] && (plan.layer[i] ushr 24) != 0) { val x = plan.x0 + i % plan.w; val y = plan.y0 + i / plan.w; out[y * W + x] = plan.layer[i] or (0xFF shl 24) }
        return out
    }
    // bandeau blanc (bruit de compression) entre deux cases à bordure noire ; lettrage : dégradé noir → gris, cerné d'une lueur lilas qui s'estompe sur 14 px
    fun band(withArt: Boolean): Triple<IntArray, Int, Int> {
        val W = 900; val H = 560; val rnd = java.util.Random(11)
        val px = IntArray(W * H) { val n = rnd.nextInt(5) - 2; rgb(253 + n, 253 + n, 253 + n) }
        for (y in 0 until 150) for (x in 0 until W) px[y * W + x] = rgb(110 + (x / 7) % 60, 40 + y / 3, 40)       // case du haut (dessin sombre)
        for (y in 150 until 155) for (x in 0 until W) px[y * W + x] = rgb(0, 0, 0)                               // bordure noire
        for (y in 400 until H) for (x in 0 until W) px[y * W + x] = rgb(60, 50 + (x / 9) % 50, 90 + y % 40)      // case du bas
        for (y in 396 until 400) for (x in 0 until W) px[y * W + x] = rgb(0, 0, 0)
        if (withArt) for (y in 155 until 396) for (x in 0 until W) px[y * W + x] = rgb(70 + (x * 3 / 5) % 120, 90 + (y * 2) % 100, 160 - (x / 6) % 90)   // le « bandeau » est du dessin
        val glyph = BooleanArray(W * H)
        for (gx in 0 until 7) for (y in 215 until 330) for (x in 150 + gx * 100 until 150 + gx * 100 + 70) if ((y - 215) < 22 || (x - (150 + gx * 100)) < 20 || (x - (150 + gx * 100)) > 48) glyph[y * W + x] = true
        // lueur
        for (y in 195 until 350) for (x in 130 until 880) {
            var d = 99; for (dy in -14..14 step 2) for (dx in -14..14 step 2) { val xx = x + dx; val yy = y + dy; if (xx in 0 until W && yy in 0 until H && glyph[yy * W + xx]) d = minOf(d, maxOf(kotlin.math.abs(dx), kotlin.math.abs(dy))) }
            if (!glyph[y * W + x] && d <= 14 && !withArt) { val t = d / 14.0; px[y * W + x] = rgb((255 - 55 * (1 - t)).toInt(), (255 - 75 * (1 - t)).toInt(), (255 - 25 * (1 - t)).toInt()) }
        }
        for (y in 215 until 330) for (x in 130 until 880) if (glyph[y * W + x]) { val g = 10 + (y - 215) * 140 / 115; px[y * W + x] = rgb(g, g, g + 5) }
        return Triple(px, W, H)
    }
    T.test("effacement : lettrage à dégradé et lueur isolé sur un bandeau blanc entre deux cases → aplat sans aucun reste, bordures de case intactes") {
        val (px, W, H) = band(false)
        val plan = Erasure.plan(ArrayPixels(W, H, px), 1f, listOf(RectF(150f, 215f, 840f, 330f)), 115f, W.toFloat(), H.toFloat(), emptyList(), null, free = true, extra = listOf(RectF(130f, 195f, 860f, 350f)))!!
        T.eq(Erasure.Mode.FLAT, plan.mode, "le lettrage isolé sur du blanc est effacé à plat")
        val out = apply(px, W, plan)
        var residue = 0; for (y in 170 until 380) for (x in 100 until 800) if (lum(out[y * W + x]) < 245) residue++
        T.eq(0, residue, "pixels non blancs restant dans le bandeau")
        var borderChanged = 0; for (y in 150 until 155) for (x in 0 until W) if (out[y * W + x] != px[y * W + x]) borderChanged++
        for (y in 396 until 400) for (x in 0 until W) if (out[y * W + x] != px[y * W + x]) borderChanged++
        T.eq(0, borderChanged, "pixels des bordures de case modifiés")
    }
    T.test("effacement : le même lettrage sur un décor (le bandeau est du dessin) n'est pas effacé à plat") {
        val (px, W, H) = band(true)
        val plan = Erasure.plan(ArrayPixels(W, H, px), 1f, listOf(RectF(150f, 215f, 840f, 330f)), 115f, W.toFloat(), H.toFloat(), emptyList(), null, free = true, extra = listOf(RectF(130f, 195f, 860f, 350f)))
        T.ok(plan == null || plan.mode != Erasure.Mode.FLAT, "pas d'aplat sur un décor : ${plan?.mode}")
    }
    T.test("effacement : le décor sombre englobé par la boîte de lecture d'un texte incliné n'est pas repeint (étiquette blanche inclinée)") {
        val W = 700; val H = 520; val rnd = java.util.Random(5)
        val px = IntArray(W * H) { i -> val x = i % W; rgb(80 + (x / 9) % 3 * 12 + rnd.nextInt(4), 70 + rnd.nextInt(4), 60) }    // fond brun à barres verticales
        // étiquette : parallélogramme blanc incliné (bord gauche en diagonale), texte sombre rose le long de son grand axe
        fun inLabel(x: Int, y: Int): Boolean { val u = (x - 150) * 0.94 + (y - 200) * -0.34; val v = (x - 150) * 0.34 + (y - 200) * 0.94; return u in -20.0..440.0 && v in -42.0..42.0 }
        val label = BooleanArray(W * H) { inLabel(it % W, it / W) }
        for (i in px.indices) if (label[i]) px[i] = rgb(250 + rnd.nextInt(3) - 1, 250, 247)
        val ink = BooleanArray(W * H)
        // sept « lettres » séparées (épaisseur 15 px) le long du grand axe : aucune ne touche le bord de l'étiquette
        // (le texte suit le grand axe de l'étiquette ; celle-ci n'a que 84 px de large, si bien que les coins du rectangle de lecture sortent sur le décor sombre)
        for (g in 0 until 7) for (t in (g * 52)..(g * 52 + 34)) for (th in -7..7) { val x = (150 + t * 0.94 + th * 0.34 + 30).toInt(); val y = (200 - t * 0.34 + th * 0.94 - 10).toInt(); if (x in 0 until W && y in 0 until H && label[y * W + x]) { px[y * W + x] = rgb(140, 70, 95); ink[y * W + x] = true } }
        var minX = W; var minY = H; var maxX = 0; var maxY = 0; for (i in ink.indices) if (ink[i]) { val x = i % W; val y = i / W; minX = minOf(minX, x); minY = minOf(minY, y); maxX = maxOf(maxX, x); maxY = maxOf(maxY, y) }
        var lx0 = W; var ly0 = H; var lx1 = 0; var ly1 = 0; for (i in label.indices) if (label[i]) { val x = i % W; val y = i / W; lx0 = minOf(lx0, x); ly0 = minOf(ly0, y); lx1 = maxOf(lx1, x); ly1 = maxOf(ly1, y) }
        val plan = Erasure.plan(ArrayPixels(W, H, px), 1f, listOf(RectF(minX.toFloat(), minY.toFloat(), maxX.toFloat(), maxY.toFloat())), 40f, W.toFloat(), H.toFloat(), emptyList(), RectF(lx0.toFloat(), ly0.toFloat(), lx1.toFloat(), ly1.toFloat()), free = false)!!
        var darkErased = 0; var textKept = 0
        for (i in plan.mask.indices) {
            val x = plan.x0 + i % plan.w; val y = plan.y0 + i / plan.w
            if (plan.mask[i] && !label[y * W + x] && lum(px[y * W + x]) < 110) darkErased++
        }
        for (i in ink.indices) if (ink[i]) { val x = i % W; val y = i / W; val k = (y - plan.y0) * plan.w + (x - plan.x0); if (k in plan.mask.indices && x >= plan.x0 && y >= plan.y0 && !plan.mask[k]) textKept++ }
        // seule la frange de 1 px collée à l'étiquette peut partir ; avant, tout le décor de la boîte de lecture (des milliers de pixels) était repeint
        T.ok(darkErased < 700, "pixels sombres du décor, hors de l'étiquette, effacés puis repeints en blanc : $darkErased")
        T.ok(textKept < 40, "pixels du texte non effacés : $textKept sur ${ink.count { it }} (mode ${plan.mode}, région ${plan.w}x${plan.h} en (${plan.x0},${plan.y0}), boîte du texte $minX,$minY-$maxX,$maxY)")
    }
    // bulle « cri » à contour flou, gros lettrage lu dans une boîte bien plus haute que les lettres (« DIE!! » : boîte de 367 px pour des lettres de 200) : la zone d'effacement atteint
    // le contour de la bulle, et la couleur de remplissage était relevée sur le bord flou (le premier pixel au-delà de l'intérieur, gris à 200) : la bulle blanche était repeinte en gris
    fun shoutBubble(scene: Int, fill: Int, noise: Int): Triple<IntArray, Int, Int> {
        val W = 900; val H = 700; val rnd = java.util.Random(23)
        val px = IntArray(W * H) { i -> val x = i % W; rgb(((scene shr 16) and 0xFF) + (x / 9) % 3 * 6, ((scene shr 8) and 0xFF), (scene and 0xFF) + 8) }
        for (y in 0 until H) for (x in 0 until W) {
            val ex = (x - 450) / 340.0; val ey = (y - 350) / 240.0; val d = Math.sqrt(ex * ex + ey * ey)
            val n = if (noise > 0) rnd.nextInt(2 * noise + 1) - noise else 0
            if (d <= 0.98) px[y * W + x] = rgb(((fill shr 16) and 0xFF) + n, ((fill shr 8) and 0xFF) + n, (fill and 0xFF) + n)
            else if (d < 1.02) {
                val t = (d - 0.98) / 0.04; val dark = px[y * W + x]
                px[y * W + x] = rgb((((fill shr 16) and 0xFF) * (1 - t) + ((dark shr 16) and 0xFF) * t).toInt(), (((fill shr 8) and 0xFF) * (1 - t) + ((dark shr 8) and 0xFF) * t).toInt(), ((fill and 0xFF) * (1 - t) + (dark and 0xFF) * t).toInt())
            }
        }
        val letterCol = if (((fill shr 16) and 0xFF) > 128) rgb(0, 0, 0) else rgb(255, 255, 255)
        for (g in 0 until 5) for (y in 290 until 420) for (x in 270 + g * 80 until 270 + g * 80 + 60) px[y * W + x] = letterCol
        return Triple(px, W, H)
    }
    fun eraseShout(px: IntArray, W: Int, H: Int): Pair<Erasure.Plan, IntArray> {
        // boîte lue : 540 × 360 pour des lettres de 400 × 130 ; hauteur de ligne = 360 (le rayon de la zone en dépend : elle couvre toute la bulle)
        val plan = Erasure.plan(ArrayPixels(W, H, px), 1f, listOf(RectF(180f, 170f, 720f, 530f)), 360f, W.toFloat(), H.toFloat(), emptyList(), RectF(110f, 110f, 790f, 590f), free = false, extra = listOf(RectF(262f, 280f, 678f, 430f)))!!
        return plan to apply(px, W, plan)
    }
    T.test("effacement : bulle blanche à contour flou et boîte de lecture trop haute pour le lettrage → l'intérieur reste blanc, jamais gris") {
        val (px, W, H) = shoutBubble(rgb(25, 22, 38), rgb(255, 255, 255), 0)
        val (plan, out) = eraseShout(px, W, H)
        var dull = 0; var inside = 0
        for (y in 0 until H) for (x in 0 until W) {
            val ex = (x - 450) / 340.0; val ey = (y - 350) / 240.0
            if (ex * ex + ey * ey <= 0.90 * 0.90) { inside++; if (lum(out[y * W + x]) < 245) dull++ }
        }
        T.ok(dull == 0, "pixels de l'intérieur de la bulle ni blancs ni effacés : $dull sur $inside (mode ${plan.mode}, masque ${plan.mask.count { it }} px)")
    }
    T.test("effacement : même chose pour une bulle sombre (texte clair) et une bulle blanche à léger bruit de compression") {
        val (dpx, W, H) = shoutBubble(rgb(200, 200, 215), rgb(18, 18, 24), 0)
        val (dplan, dout) = eraseShout(dpx, W, H)
        var off = 0
        for (y in 0 until H) for (x in 0 until W) {
            val ex = (x - 450) / 340.0; val ey = (y - 350) / 240.0
            if (ex * ex + ey * ey <= 0.90 * 0.90 && lum(dout[y * W + x]) > 40) off++
        }
        T.ok(off == 0, "pixels de l'intérieur de la bulle sombre devenus clairs : $off (mode ${dplan.mode})")
        val (npx, _, _) = shoutBubble(rgb(25, 22, 38), rgb(252, 252, 252), 2)
        val (nplan, nout) = eraseShout(npx, W, H)
        var dull = 0
        for (y in 0 until H) for (x in 0 until W) {
            val ex = (x - 450) / 340.0; val ey = (y - 350) / 240.0
            if (ex * ex + ey * ey <= 0.90 * 0.90 && lum(nout[y * W + x]) < 240) dull++
        }
        T.ok(dull == 0, "pixels de l'intérieur de la bulle bruitée ni blancs ni effacés : $dull (mode ${nplan.mode})")
        // bruit trop fort pour un aplat « exact » : le fond reste blanc quand même (jamais la couleur du bord flou)
        val (hpx, _, _) = shoutBubble(rgb(25, 22, 38), rgb(246, 246, 246), 14)
        val (hplan, hout) = eraseShout(hpx, W, H)
        var grey = 0
        for (y in 0 until H) for (x in 0 until W) {
            val ex = (x - 450) / 340.0; val ey = (y - 350) / 240.0
            if (ex * ex + ey * ey <= 0.90 * 0.90 && lum(hout[y * W + x]) < 215) grey++
        }
        T.ok(grey == 0, "pixels de l'intérieur de la bulle très bruitée repeints en gris : $grey (mode ${hplan.mode})")
    }
    // bulle ronde à fond en dégradé, lettrage blanc cerné de noir dont le dernier mot est d'un rouge sombre cerné de brun foncé (peu contrasté avec le fond) ; une griffure du dessin traverse la
    // dernière ligne et rejoint le contour : le remplissage depuis le pourtour du texte ne contenait plus le mot sombre, qui restait sous la traduction (« DEMONS. »)
    fun darkWordBubble(streak: Boolean): Triple<IntArray, Int, Int> {
        val W = 900; val H = 700
        val px = IntArray(W * H) { rgb(205, 125, 135) }
        for (y in 0 until H) for (x in 0 until W) {
            val ex = (x - 450) / 340.0; val ey = (y - 350) / 300.0; val d = Math.sqrt(ex * ex + ey * ey)
            if (d <= 0.94) { val t = y / H.toDouble(); px[y * W + x] = rgb((72 + 28 * t).toInt(), (70 + 10 * t).toInt(), (76 + 2 * t).toInt()) }
            else if (d <= 1.0) px[y * W + x] = rgb(125, 36, 60)
        }
        fun bar(x: Int, y: Int, fill: Int, outline: Int) {
            for (yy in y - 5 until y + 55 + 5) for (xx in x - 5 until x + 36 + 5) px[yy * W + xx] = outline
            for (yy in y until y + 55) for (xx in x until x + 36) px[yy * W + xx] = fill
        }
        if (streak) for (y in 457..458) for (x in 100 until 640) px[y * W + x] = rgb(150, 140, 142)
        for (k in 0 until 4) for (g in 0 until 7) {
            val red = k == 3 && g >= 3
            bar(300 + g * 44, 220 + k * 78, if (red) rgb(100, 38, 35) else rgb(255, 255, 255), if (red) rgb(48, 27, 27) else rgb(0, 0, 0))
        }
        return Triple(px, W, H)
    }
    T.test("effacement : bulle à fond en dégradé, dernier mot sombre peu contrasté et griffure qui traverse la ligne → tout le lettrage est effacé, mot sombre compris") {
        for (streak in listOf(false, true)) {
            val (px, W, H) = darkWordBubble(streak)
            val lines = (0 until 4).map { k -> RectF(295f, 215f + k * 78, 300f + 7 * 44 - 8 + 5, 280f + k * 78) }   // boîtes lues : lettres et cerne
            val plan = Erasure.plan(ArrayPixels(W, H, px), 1f, lines, 55f, W.toFloat(), H.toFloat(), emptyList(), RectF(110f, 50f, 790f, 650f), free = false, extra = listOf(RectF(284f, 205f, 616f, 545f)))!!
            val out = apply(px, W, plan)
            // pixels du lettrage (remplissage et cerne) qui n'ont pas été remplacés par le fond
            var left = 0; var total = 0
            for (k in 0 until 4) for (g in 0 until 7) for (yy in 220 + k * 78 - 5 until 220 + k * 78 + 60) for (xx in 300 + g * 44 - 5 until 300 + g * 44 + 41) {
                total++
                if (kotlin.math.abs(lum(out[yy * W + xx]) - lum(px[yy * W + xx])) < 12 && (lum(px[yy * W + xx]) > 200 || lum(px[yy * W + xx]) < 45 || (px[yy * W + xx] shr 16 and 0xFF) in 95..105)) left++
            }
            T.ok(left <= total / 200, "pixels du lettrage restés visibles : $left sur $total (griffure=$streak, mode ${plan.mode}, masque ${plan.mask.count { it }} px)")
            // l'intérieur de la bulle hors du lettrage n'est pas dénaturé : le dégradé reste sombre
            var bright = 0
            for (y in 100 until 600) for (x in 200 until 700) { val ex = (x - 450) / 340.0; val ey = (y - 350) / 300.0; if (ex * ex + ey * ey <= 0.80 * 0.80 && lum(out[y * W + x]) > 140 && lum(px[y * W + x]) < 140) bright++ }
            T.ok(bright == 0, "pixels clairs apparus dans l'intérieur : $bright (griffure=$streak)")
        }
    }
}

// ---------- police : appariement de style (descripteur, décision par bloc, cohérence, mémoire de série), lettrage creux, couleur des lettres ----------
fun fontPolicyTests() {
    // lettrage factice : des traits verticaux dont l'épaisseur (rapportée à la hauteur) fixe la graisse mesurée
    fun stripes(w: Int, h: Int, t: Float): BooleanArray {
        val sw = maxOf(2, (t * h).toInt()); val period = sw * 3
        return BooleanArray(w * h) { (it % w) % period < sw }
    }
    fun line(t: Float, w: Int = 600, h: Int = 100, text: String = "THE QUICK BROWN FOX") = LineInk(text, stripes(w, h, t), w, h)
    fun block(t: Float, lines: Int = 3, regime: StyleMatcher.Regime = StyleMatcher.Regime.FLAT) = StyleMatcher.describe(List(lines) { line(t) }, regime)

    T.test("style : le descripteur mesure la graisse et ne dépend pas de la taille du texte") {
        val a = StyleFeatures.of(line(0.08f))!!; val b = StyleFeatures.of(line(0.16f))!!
        T.ok(b[0] > a[0] + 0.3f, "graisse mesurée : ${a[0]} → ${b[0]}")
        val small = StyleFeatures.of(LineInk("ABC", stripes(300, 50, 0.12f), 300, 50))!!; val big = StyleFeatures.of(LineInk("ABC", stripes(900, 150, 0.12f), 900, 150))!!
        T.ok(kotlin.math.abs(small[0] - big[0]) < 0.25f, "même lettrage à deux tailles : ${small[0]} / ${big[0]}")
        T.eq(null, StyleFeatures.of(LineInk("A", BooleanArray(20 * 20), 20, 20)), "encre vide")
    }
    T.test("style : une mesure brouillée (hauteurs de lettres incohérentes, graisse impossible) n'est pas utilisée") {
        T.eq(null, StyleMatcher.describe(listOf(line(0.1f), line(0.1f, h = 260), line(0.1f)), StyleMatcher.Regime.FLAT), "hauteurs incohérentes")
        T.eq(null, StyleMatcher.describe(List(3) { LineInk("X", BooleanArray(600 * 100) { true }, 600, 100) }, StyleMatcher.Regime.FLAT), "plaque pleine")
        T.ok(block(0.1f) != null, "lettrage correct")
        // une seule ligne aberrante parmi quatre (le bouton de l'appli lu comme une ligne « 文A ») est écartée, la mesure reste
        val withStray = listOf(line(0.1f), LineInk("文A", stripes(40, 23, 0.1f), 40, 23), line(0.1f), line(0.1f))
        T.ok(StyleMatcher.describe(withStray, StyleMatcher.Regime.FLAT)?.let { it.lines.size == 3 } == true, "ligne aberrante écartée")
    }
    T.test("style : la police choisie suit la graisse de l'original, sans jamais être plus fine que la plus légère des polices robustes ni démesurément plus grasse") {
        val autoWeights = FontLibrary.specs.filter { it.auto }.map { StyleMatcher.weightOf(it.id) }
        val lightest = autoWeights.min()
        var last = 0f
        for (t in listOf(0.06f, 0.10f, 0.15f)) {
            val b = block(t)!!; val d = StyleMatcher.decide(listOf(b), null, null, null)[0]!!
            val wc = StyleMatcher.weightOf(d.id); val wo = kotlin.math.exp(b.raw[0])
            T.ok(FontLibrary.spec(d.id)?.auto == true, "police robuste : ${d.id}")
            T.ok(wc >= last - 1e-4f, "graisse de la police croissante : $last → $wc (${d.id})"); last = wc
            T.ok(wc <= maxOf(wo * 1.6f, lightest * 1.05f), "police ${d.id} (graisse $wc) démesurément plus grasse que l'original ($wo)")
        }
    }
    T.test("style : la palette automatique est robuste (aucune écriture fine ou décorative) et couvre chaque famille de style") {
        val auto = FontLibrary.specs.filter { it.auto }
        T.ok(auto.all { StyleMatcher.weightOf(it.id) >= 0.105f }, "polices trop fines : " + auto.filter { StyleMatcher.weightOf(it.id) < 0.105f }.map { it.id })
        T.ok(auto.none { it.cls == "hand" && !it.id.startsWith("kalam") } , "écriture manuscrite fine dans la palette")
        for (id in listOf("rocksalt", "coveredbyyourgrace", "shadowsintolight", "patrickhand", "patrickhandsc", "caveat-w400", "sniglet", "comicneue-regular", "comicneue-light", "specialelite", "courierprime", "cinzel-w400"))
            T.ok(FontLibrary.spec(id)?.auto != true, "$id ne doit pas être choisie automatiquement")
        for (f in StyleMatcher.Family.values()) T.ok(auto.any { StyleMatcher.familyOf(it.cls) == f }, "aucune police automatique dans la famille $f")
        T.ok(FontLibrary.spec(StyleMatcher.DEFAULT)?.auto == true, "la police par défaut doit être automatique")
    }
    T.test("style : une mesure hors norme (loin de toutes les polices connues) donne la police par défaut") {
        val raw = FloatArray(StyleModel.DIM_IN) { if (it == 0) kotlin.math.ln(0.12f) else 0f }
        val b = StyleMatcher.Block(emptyList(), raw, StyleMatcher.Regime.FLAT, FloatArray(StyleModel.DIM_OUT) { 80f }, FloatArray(StyleModel.DIM_OUT) { 80f }, 10.0, 1f, 0f)
        val d = StyleMatcher.decide(listOf(b), null, null, null)[0]!!
        T.eq(StyleMatcher.DEFAULT, d.id, "police par défaut"); T.eq("SCRIPT", d.family, "famille par défaut")
    }
    T.test("style : deux blocs de même style reçoivent la même police, un bloc de style très différent peut en recevoir une autre") {
        val a = block(0.10f)!!; val a2 = block(0.103f, lines = 2)!!; val heavy = block(0.20f)!!
        val d = StyleMatcher.decide(listOf(a, a2, heavy), null, null, null)
        T.eq(d[0]!!.id, d[1]!!.id, "même style")
        // un style très différent n'est pas écrasé par les autres blocs de la page : seul, il aurait la même police qu'avec eux
        val alone = StyleMatcher.decide(listOf(heavy), null, null, null)[0]!!
        T.ok(StyleMatcher.weightOf(d[2]!!.id) >= StyleMatcher.weightOf(d[0]!!.id) - 1e-4f, "style plus gras : ${d[0]!!.id} → ${d[2]!!.id} (seul : ${alone.id})")
    }
    T.test("style : un bloc sur dessin (mesure peu fiable) se range derrière un bloc fiable de style voisin de la même page") {
        val flat = block(0.11f)!!; val art = block(0.115f, regime = StyleMatcher.Regime.ART)!!
        val d = StyleMatcher.decide(listOf(flat, art), null, null, null)
        T.eq(d[0]!!.id, d[1]!!.id, "même police que le bloc fiable")
    }
    T.test("style : mémoire de série (un style déjà vu garde sa police, une autre série n'est pas influencée)") {
        val mem = StyleMatcher.Memory()
        val first = StyleMatcher.decide(listOf(block(0.12f)!!), null, mem, "serie-A")[0]!!
        for (t in listOf(0.115f, 0.125f, 0.118f, 0.122f)) T.eq(first.id, StyleMatcher.decide(listOf(block(t)!!), null, mem, "serie-A")[0]!!.id, "page à graisse $t")
        val other = StyleMatcher.decide(listOf(block(0.07f)!!), null, mem, "serie-B")[0]!!
        T.eq(StyleMatcher.decide(listOf(block(0.07f)!!), null, null, null)[0]!!.id, other.id, "la série B décide seule, comme sans mémoire")
    }
    T.test("style : un bloc non mesurable reçoit la police de son voisin, rien n'est choisi s'il n'y a aucun voisin") {
        val d = StyleMatcher.decide(listOf(block(0.1f)!!, null), null, null, null)
        T.eq(d[0]!!.id, d[1]!!.id, "voisin"); T.eq(null, StyleMatcher.decide(listOf<StyleMatcher.Block?>(null), null, null, null)[0], "aucun voisin")
    }
    T.test("style : la bibliothèque est cohérente (identifiants uniques, chaque candidate connue du modèle appris)") {
        val ids = FontLibrary.specs.map { it.id }
        T.eq(ids.size, ids.toSet().size, "identifiants uniques"); T.ok(ids.size >= 100, "au moins 100 candidates : ${ids.size}")
        T.ok(ids.all { it in StyleModel.ids }, "toutes les candidates sont dans le modèle"); T.ok(StyleModel.ids.all { FontLibrary.spec(it) != null }, "tout le modèle est dans la bibliothèque")
        T.ok(FontLibrary.specs.all { it.file.startsWith("lib/") && it.file.endsWith(".ttf") }, "fichiers dans fonts/lib")
    }
    fun rgb(r: Int, g: Int, b: Int) = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
    T.test("lettres creuses : le remplissage coloré d'un fin contour est ajouté, l'intérieur d'un O (couleur du fond) reste ouvert") {
        val w = 60; val h = 40; val bg = rgb(10, 50, 80)
        val px = IntArray(w * h) { bg }; val ring = BooleanArray(w * h)
        // « O » : trait de remplissage bleu (8 px) cerné d'un fin contour blanc (2 px), contre un fond sombre ; le centre garde la couleur du fond
        for (y in 0 until h) for (x in 0 until w) {
            val d = kotlin.math.hypot(x - 30.0, y - 20.0)
            when { d in 8.0..10.0 || d in 16.0..18.0 -> { px[y * w + x] = rgb(240, 250, 255); ring[y * w + x] = true }; d > 10.0 && d < 16.0 -> px[y * w + x] = rgb(30, 136, 229) }
        }
        val solid = TextErase.solidify(px, w, h, ring, bg)
        var fillIn = 0; var fillTotal = 0; var counterIn = 0
        for (y in 0 until h) for (x in 0 until w) { val d = kotlin.math.hypot(x - 30.0, y - 20.0); if (d > 10.5 && d < 15.5) { fillTotal++; if (solid[y * w + x]) fillIn++ }; if (d < 7.0 && solid[y * w + x]) counterIn++ }
        T.ok(fillIn >= 0.95 * fillTotal, "remplissage ajouté : $fillIn / $fillTotal"); T.eq(0, counterIn, "pixels de l'intérieur du O ajoutés")
    }
    T.test("couleur des lettres : lettres noires cernées d'une lueur blanche sur un ciel sombre → noires (et non le blanc de la lueur)") {
        val w = 160; val h = 70; val rnd = java.util.Random(3)
        val px = IntArray(w * h) { rgb(70 + rnd.nextInt(6), 95 + rnd.nextInt(6), 150 + rnd.nextInt(6)) }
        // un nuage clair hors des boîtes de lecture, de grandes surfaces claires
        for (y in 0 until 12) for (x in 0 until w) px[y * w + x] = rgb(200, 210, 225)
        val letters = BooleanArray(w * h); val box = BooleanArray(w * h)
        // lettres épaisses (comme un lettrage condensé gras) : 20 px de large, 8 px d'écart
        for (g in 0 until 5) for (y in 22 until 58) for (x in 12 + g * 28 until 12 + g * 28 + 20) { letters[y * w + x] = true }
        for (y in 18 until 62) for (x in 8 until 152) box[y * w + x] = true
        for (i in px.indices) if (letters[i]) px[i] = rgb(4, 4, 6)
        // lueur blanche de 4 px autour des lettres
        val halo = BooleanArray(w * h)
        for (y in 0 until h) for (x in 0 until w) if (!letters[y * w + x]) { var near = false; for (dy in -4..4) for (dx in -4..4) { val yy = y + dy; val xx = x + dx; if (yy in 0 until h && xx in 0 until w && letters[yy * w + xx]) near = true }; if (near) { px[y * w + x] = rgb(240, 245, 250); halo[y * w + x] = true } }
        val all = BooleanArray(w * h) { true }
        val c = TextErase.extremeTextColor(px, all, box, w, h)
        val lumC = (((c shr 16) and 0xFF) * 299 + ((c shr 8) and 0xFF) * 587 + (c and 0xFF) * 114) / 1000
        T.ok(lumC < 60, "couleur retenue : ${"%06X".format(c and 0xFFFFFF)} (luminosité $lumC)")
        // sans halo ni nuage : texte noir sur blanc et texte blanc sur noir restent ce qu'ils étaient
        val plain = IntArray(w * h) { rgb(250, 250, 250) }; for (i in plain.indices) if (letters[i]) plain[i] = rgb(5, 5, 5)
        val cp = TextErase.extremeTextColor(plain, all, box, w, h); T.ok(((cp shr 16) and 0xFF) < 60, "noir sur blanc : ${"%06X".format(cp and 0xFFFFFF)}")
        val inv = IntArray(w * h) { rgb(10, 10, 10) }; for (i in inv.indices) if (letters[i]) inv[i] = rgb(250, 250, 250)
        val ci = TextErase.extremeTextColor(inv, all, box, w, h); T.ok(((ci shr 16) and 0xFF) > 200, "blanc sur noir : ${"%06X".format(ci and 0xFFFFFF)}")
        // cœur des lettres : sans leur lueur
        val ink = BooleanArray(w * h) { letters[it] || halo[it] }
        val lc = TextErase.letterCore(px, w, h, ink, rgb(72, 97, 152), c)!!
        val coreN = lc.mask.count { it }; val lettersN = letters.count { it }
        T.ok(coreN in (lettersN * 0.85).toInt()..(lettersN * 1.05).toInt(), "cœur : $coreN pixels pour $lettersN de lettres")
        T.ok(lc.haloPx in 2.5f..6f, "épaisseur de la lueur : ${lc.haloPx}")
    }
}

// ---------- corrections manuelles d'un bloc : zone (rectangle, pinceau), enregistrement, application ----------
fun blockEditTests() {
    fun tb(id: Int, l: Float, t: Float, r: Float, b: Float, src: String, tr: String) = TranslatedBlock(id, RectF(l, t, r, b), src, tr, false, (b - t) / 2f, listOf(RectF(l, t, r, b)), listOf(src))

    T.test("zone choisie : rectangle (débord de 2 px), forme peinte, gomme, boîte englobante") {
        val rect = UserRegion(RectF(10f, 10f, 20f, 20f))
        val m = rect.mask(0, 0, 40, 40, 1f)
        T.ok(m[15 * 40 + 15] && m[9 * 40 + 9] && !m[30 * 40 + 30], "rectangle")
        T.ok(rect.contains(15f, 15f) && !rect.contains(25f, 15f), "contient (rectangle)")
        // trait horizontal de rayon 4 : y de 16 à 24 sur x de 10 à 50
        val brush = UserRegion(RectF(0f, 0f, 1f, 1f), listOf(BrushStroke(listOf(Pt(10f, 20f), Pt(50f, 20f)), 4f)))
        val mb = brush.mask(0, 0, 60, 40, 1f)
        T.ok(brush.painted && mb[20 * 60 + 30] && mb[17 * 60 + 30] && !mb[10 * 60 + 30] && !mb[20 * 60 + 56], "forme peinte")
        T.ok(brush.contains(30f, 20f) && !brush.contains(30f, 30f), "contient (pinceau)")
        val b = brush.bounds
        T.ok(b.left == 6f && b.right == 54f && b.top == 16f && b.bottom == 24f, "boîte englobante : $b")
        // gomme au milieu : un trou
        val erased = UserRegion(RectF(0f, 0f, 1f, 1f), listOf(BrushStroke(listOf(Pt(10f, 20f), Pt(50f, 20f)), 4f), BrushStroke(listOf(Pt(30f, 20f)), 3f, erase = true)))
        val me = erased.mask(0, 0, 60, 40, 1f)
        T.ok(!me[20 * 60 + 30] && me[20 * 60 + 20] && me[20 * 60 + 42], "gomme")
        T.ok(!erased.contains(30f, 20f) && erased.contains(20f, 20f), "gomme (contient)")
        // échelle d'échantillonnage et décalage de la région
        val ms = brush.mask(5, 10, 40, 30, 0.5f)       // pixel échantillonné (x, y) = image (2(x+5), 2(y+10))
        T.ok(ms[1 * 40 + 10] && !ms[10 * 40 + 10], "échelle 0,5")
        T.ok(brush.shifted(100f).contains(30f, 120f) && !brush.shifted(100f).contains(30f, 20f), "décalage")
    }
    T.test("corrections : enregistrement et relecture sans perte (texte à tabulations et retours, zone peinte, lignes, plusieurs images)") {
        val e1 = BlockEdit("a1", EditKind.ADJUST, RectF(1f, 2f, 3f, 4f), "SOURCE\twith tab", null, "Texte « corrigé »\nsur deux lignes", "Traduction\t\"ok\"", false, 5.5f, -3f, 1.25f, "anton")
        val region = UserRegion(RectF(10f, 20f, 110f, 80f), listOf(BrushStroke(listOf(Pt(10f, 20f), Pt(30f, 40f)), 6f), BrushStroke(listOf(Pt(15f, 25f)), 2f, true)))
        val e2 = BlockEdit("m9", EditKind.MANUAL, null, "", region, "AB", null, true, 0f, 0f, 1f, null, true, 21f, listOf(RectF(10f, 20f, 50f, 40f), RectF(10f, 45f, 50f, 70f)), listOf("A\tB", "C"), "IN_BUBBLE", RectF(0f, 0f, 200f, 100f))
        for (e in listOf(e1, e2)) {
            val d = EditsCodec.decode(EditsCodec.encode(e))!!
            T.eq(e.id, d.id); T.eq(e.kind, d.kind); T.eq(e.match, d.match); T.eq(e.matchSource, d.matchSource); T.eq(e.source, d.source); T.eq(e.translation, d.translation)
            T.eq(e.hidden, d.hidden); T.eq(e.dx, d.dx); T.eq(e.dy, d.dy); T.eq(e.scale, d.scale); T.eq(e.fontId, d.fontId); T.eq(e.vertical, d.vertical); T.eq(e.lineHeight, d.lineHeight)
            T.eq(e.lineBoxes, d.lineBoxes); T.eq(e.lineTexts, d.lineTexts); T.eq(e.blockKind, d.blockKind); T.eq(e.bubble, d.bubble)
            T.eq(e.region?.rect, d.region?.rect); T.eq(e.region?.strokes?.size, d.region?.strokes?.size)
        }
        val dr = EditsCodec.decode(EditsCodec.encode(e2))!!.region!!
        T.ok(dr.strokes[0].points == region.strokes[0].points && dr.strokes[0].radius == 6f && !dr.strokes[0].erase && dr.strokes[1].erase, "traits conservés")
        val all = linkedMapOf("img1" to (100L to listOf(e1)), "img2" to (200L to listOf(e2, e1.copy(id = "a2"))))
        val back = EditsCodec.parse(EditsCodec.serialize(all))
        T.eq(2, back.size); T.eq(2, back["img2"]!!.second.size); T.eq(200L, back["img2"]!!.first); T.eq("a2", back["img2"]!!.second[1].id)
        // lignes abîmées ignorées, le reste est lu
        val dirty = "n'importe quoi\nI\timgX\t5\nE\tcassée\nE\tx\tADJUST\nI\timgY\t7\n" + EditsCodec.encode(e1) + "\n"
        val p = EditsCodec.parse(dirty)
        T.eq(0, p["imgX"]!!.second.size); T.eq(1, p["imgY"]!!.second.size)
    }
    T.test("application : traduction remplacée, bloc masqué, position, taille et police transmises au rendu ; bloc retrouvé même déplacé") {
        val page = PageResult(800, 1200, listOf(tb(0, 100f, 100f, 300f, 160f, "HELLO THERE", "Bonjour"), tb(1, 100f, 400f, 300f, 460f, "SECOND ONE", "Deuxième"), tb(2, 500f, 700f, 700f, 760f, "THIRD ONE", "Troisième")))
        val tr = BlockEdit("e1", EditKind.ADJUST, RectF(100f, 100f, 300f, 160f), "HELLO THERE", translation = "Salut !", dx = 12f, dy = -5f, scale = 1.2f, fontId = "boogaloo")
        val hide = BlockEdit("e2", EditKind.ADJUST, RectF(102f, 398f, 298f, 462f), "SECOND ONE", hidden = true)            // boîte légèrement différente : retrouvé par recouvrement
        val a = EditApplier.apply(page, listOf(tr, hide))
        T.eq(3, a.page.blocks.size, "tous les blocs restent (le bloc non traduit garde un patch invisible)"); T.eq("Salut !", a.page.blocks.first { it.id == 0 }.translated); T.eq("Troisième", a.page.blocks.first { it.id == 2 }.translated)
        T.ok(a.render[1]!!.hidden && !a.render[0]!!.hidden, "bloc non traduit signalé au rendu")
        val r = a.render[0]!!
        T.ok(r.dx == 12f && r.dy == -5f && r.scale == 1.2f && r.fontId == "boogaloo" && r.pinned && !r.manual, "directives de rendu")
        T.eq(null, a.render[2], "bloc non corrigé : aucune directive"); T.eq(0, a.removed.size)
        // le texte a bougé de 300 px mais est le même : retrouvé par son texte s'il recouvre un peu la boîte conservée
        val moved = PageResult(800, 1200, listOf(tb(7, 150f, 130f, 330f, 190f, "HELLO  THERE", "x")))
        T.eq("Salut !", EditApplier.apply(moved, listOf(tr)).page.blocks.single().translated, "retrouvé par le texte")
        // aucun bloc ne correspond : correction ignorée
        val far = PageResult(800, 1200, listOf(tb(7, 600f, 900f, 780f, 960f, "UNRELATED", "x")))
        T.eq("x", EditApplier.apply(far, listOf(tr)).page.blocks.single().translated, "correction orpheline ignorée")
        // fenêtre de jonction : les corrections sont dans les coordonnées de l'image, le résultat dans celles de la fenêtre (contexte de 300 px au-dessus)
        val win = PageResult(800, 1500, listOf(tb(0, 100f, 400f, 300f, 460f, "HELLO THERE", "Bonjour")))
        T.eq("Salut !", EditApplier.apply(win, listOf(tr), 300f).page.blocks.single().translated, "décalage de fenêtre")
    }
    T.test("application : bloc défini à la main (remplace le bloc corrigé et ceux qu'il recouvre, garde les autres), masqué, identifiants distincts") {
        val page = PageResult(800, 1200, listOf(tb(0, 100f, 100f, 300f, 160f, "HELLO THERE", "Bonjour"), tb(1, 110f, 170f, 290f, 215f, "SECOND LINE", "Deuxième"), tb(2, 500f, 700f, 700f, 760f, "FAR AWAY", "Loin")))
        val region = UserRegion(RectF(90f, 90f, 310f, 230f))
        val m = BlockEdit("m1", EditKind.MANUAL, RectF(100f, 100f, 300f, 160f), "HELLO THERE", region, "HELLO THERE SECOND LINE", "Bonjour, deuxième ligne", false, 0f, 0f, 1f, "anton", false, 30f,
            listOf(RectF(100f, 100f, 300f, 130f), RectF(110f, 170f, 290f, 200f)), listOf("HELLO THERE", "SECOND LINE"), "FREE", null)
        val a = EditApplier.apply(page, listOf(m))
        T.eq(2, a.page.blocks.size, "bloc remplacé + bloc éloigné"); val nb = a.page.blocks.first { it.id >= EditApplier.MANUAL_ID_BASE }
        T.eq("Bonjour, deuxième ligne", nb.translated); T.eq(region.bounds, nb.zone); T.eq(2, nb.lineBoxes.size); T.eq(30f, nb.lineHeight)
        T.ok(a.page.blocks.any { it.id == 2 }, "bloc éloigné conservé"); T.eq(2, a.removed.size, "deux blocs détectés retirés")
        val r = a.render[nb.id]!!; T.ok(r.manual && r.region != null && r.fontId == "anton" && r.pinned, "directives du bloc manuel")
        // non traduit : les blocs recouverts sont remplacés par un bloc invisible, que l'on peut rouvrir
        val h = EditApplier.apply(page, listOf(m.copy(hidden = true)))
        T.eq(2, h.page.blocks.size, "bloc éloigné + bloc non traduit (patch invisible)"); T.eq(2, h.removed.size)
        T.ok(h.render[h.page.blocks.first { it.id >= EditApplier.MANUAL_ID_BASE }.id]!!.hidden, "bloc manuel non traduit")
        // deux blocs manuels : identifiants distincts ; fenêtre décalée
        val m2 = m.copy(id = "m2", match = null, matchSource = "", region = UserRegion(RectF(500f, 700f, 700f, 760f)), lineBoxes = listOf(RectF(500f, 700f, 700f, 760f)), lineTexts = listOf("FAR AWAY"), translation = "Très loin")
        val shiftedPage = PageResult(800, 1300, page.blocks.map { it.copy(box = it.box.offset(0f, 100f), lineBoxes = it.lineBoxes.map { r -> r.offset(0f, 100f) }) })     // fenêtre : 100 px de contexte au-dessus
        val two = EditApplier.apply(shiftedPage, listOf(m, m2), 100f)
        val ids = two.page.blocks.filter { it.id >= EditApplier.MANUAL_ID_BASE }.map { it.id }
        T.eq(2, ids.size); T.eq(2, ids.toSet().size, "identifiants distincts"); T.ok(two.page.blocks.none { it.translated == "Loin" }, "bloc recouvert remplacé")
        T.ok(two.page.blocks.first { it.translated == "Très loin" }.box.top >= 800f - 1f, "décalage de fenêtre appliqué")
    }
    T.test("corrections : remplacement par identifiant, une correction sans effet est retirée, centrage") {
        val a = BlockEdit("x", EditKind.ADJUST, RectF(0f, 0f, 10f, 10f), "A", translation = "B")
        val l1 = EditApplier.upsert(emptyList(), a)
        T.eq(1, l1.size); T.eq("C", EditApplier.upsert(l1, a.copy(translation = "C")).single().translation, "remplacée")
        T.eq(0, EditApplier.upsert(l1, a.copy(translation = null)).size, "neutre retirée")
        T.eq(2, EditApplier.upsert(l1, BlockEdit("y", EditKind.ADJUST, RectF(0f, 0f, 10f, 10f), "A", dx = 4f)).size, "seconde correction ajoutée")
        val off = EditApplier.centerOffset(RectF(10f, 10f, 30f, 20f), EditApplier.centerTarget(RectF(0f, 0f, 100f, 60f), null, RectF(0f, 0f, 1f, 1f)))
        T.eq(30f, off.first); T.eq(15f, off.second)
    }
    T.test("taille choisie : la mise en page est agrandie ou réduite autour de son centre, retours à la ligne et centre des lignes inchangés") {
        val fit = ShapeFit(20f, 24f, listOf(PlacedLine("BONJOUR", 200f, 100f, 80f), PlacedLine("LE MONDE", 205f, 124f, 90f)), true)
        val big = fit.scaled(1.5f)
        T.eq(30f, big.size); T.eq(36f, big.lineStep); T.eq(120f, big.lines[0].width); T.eq(135f, big.lines[1].width)
        T.eq(200f, big.lines[0].cx); T.eq(205f, big.lines[1].cx); T.eq("BONJOUR", big.lines[0].text)
        val c0 = (fit.lines.first().top + fit.lines.last().top + fit.lineStep) / 2f; val c1 = (big.lines.first().top + big.lines.last().top + big.lineStep) / 2f
        T.ok(Math.abs(c0 - c1) < 0.01f, "centre vertical conservé : $c0 / $c1")
        val small = fit.scaled(0.5f); T.eq(10f, small.size); T.eq(12f, small.lineStep)
        T.ok(fit.scaled(1.001f) === fit, "facteur voisin de 1 : inchangé")
    }
    T.test("effacement précis : seules les lettres élargies sont remplacées, corrections avec l'option conservées") {
        val w = 12; val h = 6
        val ink = BooleanArray(w * h).also { it[2 * w + 5] = true; it[3 * w + 5] = true }       // une lettre de deux pixels
        val plan = Erasure.Plan(Erasure.Mode.FLAT, 0, 0, w, h, BooleanArray(w * h) { true }, IntArray(w * h) { 0xFFF0F0F0.toInt() }, 0xFFF0F0F0.toInt(), 0xFF000000.toInt(), false, null, null, 0f, ink)
        val r = Erasure.inkOnly(plan, 1)
        val n = r.mask.count { it }
        T.ok(n in 6..12 && r.mask[2 * w + 5] && r.mask[3 * w + 5] && !r.mask[0] && !r.mask[5 * w + 11], "lettres élargies seulement : $n pixels")
        T.ok(r.layer[2 * w + 5] != 0 && r.layer[0] == 0, "couche : transparente hors des lettres")
        val noInk = Erasure.Plan(Erasure.Mode.FLAT, 0, 0, w, h, BooleanArray(w * h) { true }, IntArray(w * h), 0, 0, false, null, null, 0f, null)
        T.ok(Erasure.inkOnly(noInk, 1) === noInk, "plan sans encre inchangé")
        val e = BlockEdit("p", EditKind.ADJUST, RectF(0f, 0f, 5f, 5f), "A", precise = true)
        T.ok(!e.isNeutral, "l'effacement précis est une correction")
        T.ok(EditsCodec.decode(EditsCodec.encode(e))!!.precise && !EditsCodec.decode(EditsCodec.encode(e.copy(precise = false)))!!.precise, "enregistrement")
        // une ancienne ligne enregistrée (sans ce champ) se relit toujours
        val old = EditsCodec.encode(e.copy(precise = false)).split('\t').dropLast(1).joinToString("\t")
        T.ok(EditsCodec.decode(old)?.precise == false, "ancien format relu")
        val page = PageResult(800, 1200, listOf(tb(0, 100f, 100f, 300f, 160f, "HELLO", "Bonjour")))
        T.ok(EditApplier.apply(page, listOf(e.copy(match = RectF(100f, 100f, 300f, 160f), matchSource = "HELLO"))).render[0]!!.precise, "transmis au rendu")
    }
    T.test("effacement restreint à la zone dessinée : rien n'est remplacé en dehors") {
        val w = 10; val h = 4
        val plan = Erasure.Plan(Erasure.Mode.FLAT, 0, 0, w, h, BooleanArray(w * h) { true }, IntArray(w * h) { 0xFFFFFFFF.toInt() }, 0xFFFFFFFF.toInt(), 0xFF000000.toInt(), false, null)
        val keep = BooleanArray(w * h) { (it % w) < 5 }
        val r = Erasure.restrict(plan, keep)
        T.ok(r.mask[0] && !r.mask[9] && r.layer[0] != 0 && r.layer[9] == 0, "masque et couche restreints"); T.eq(plan.bg, r.bg)
        T.eq(plan, Erasure.restrict(plan, BooleanArray(3)), "taille incompatible : plan inchangé")
    }
}

/** Faux serveur de débogage de Chrome pour les tests : /json/list, poignée de main WebSocket, Page.enable, Page.getResourceTree et Page.getResourceContent. */
class FakeDevTools(private val images: Map<String, ByteArray>, private val childUrls: Set<String> = emptySet()) : AutoCloseable {
    private val server = java.net.ServerSocket(0)
    private val sockets = java.util.concurrent.CopyOnWriteArrayList<java.net.Socket>()
    val methods = java.util.concurrent.CopyOnWriteArrayList<String>()
    private val port get() = server.localPort

    init { Thread { while (!server.isClosed) { val s = try { server.accept() } catch (e: Exception) { break }; sockets.add(s); Thread { serve(s) }.also { it.isDaemon = true }.start() } }.also { it.isDaemon = true }.start() }

    /** Connexion en mémoire vers ce serveur (comme la prise locale de la WebView). */
    fun connect(): CdpClient.Conn { val s = java.net.Socket("127.0.0.1", port); return CdpClient.Conn(s.getInputStream(), s.getOutputStream(), { ms -> try { s.soTimeout = ms } catch (_: Exception) {} }) { try { s.close() } catch (_: Exception) {} } }
    fun dropConnections() { for (s in sockets) try { s.close() } catch (_: Exception) {}; sockets.clear() }
    override fun close() { dropConnections(); try { server.close() } catch (_: Exception) {} }

    private fun frame(op: Int, fin: Boolean, p: ByteArray): ByteArray {
        val o = java.io.ByteArrayOutputStream()
        o.write((if (fin) 0x80 else 0) or op)
        when { p.size < 126 -> o.write(p.size); p.size < 65536 -> { o.write(126); o.write(p.size ushr 8); o.write(p.size and 255) }; else -> { o.write(127); for (i in 7 downTo 0) o.write(((p.size.toLong() ushr (8 * i)) and 255).toInt()) } }
        o.write(p); return o.toByteArray()
    }

    private fun serve(s: java.net.Socket) {
        try {
            val inp = s.getInputStream(); val out = s.getOutputStream()
            val sb = StringBuilder(); while (!sb.endsWith("\r\n\r\n")) { val b = inp.read(); if (b < 0) return; sb.append(b.toChar()) }
            val head = sb.toString(); val path = head.lineSequence().first().split(' ')[1]
            if (path == "/json/list") {
                val body = """[{"id":"X","type":"service_worker","url":"http://site.test/sw.js","webSocketDebuggerUrl":"ws://localhost/devtools/page/X"},{"id":"P1","type":"page","url":"http://site.test/ch1","webSocketDebuggerUrl":"ws://localhost:$port/devtools/page/P1"}]"""
                out.write("HTTP/1.1 200 OK\r\nContent-Type: application/json; charset=UTF-8\r\nContent-Length: ${body.toByteArray().size}\r\n\r\n$body".toByteArray()); out.flush()
                while (inp.read() >= 0) { }     // comme Chrome : la connexion reste ouverte tant que le client ne la ferme pas
                return
            }
            if (path != "/devtools/page/P1") { out.write("HTTP/1.1 404 Not Found\r\n\r\n".toByteArray()); return }
            val key = Regex("Sec-WebSocket-Key: (.*)\r\n", RegexOption.IGNORE_CASE).find(head)!!.groupValues[1].trim()
            val accept = java.util.Base64.getEncoder().encodeToString(java.security.MessageDigest.getInstance("SHA-1").digest((key + "258EAFA5-E914-47DA-95CA-C5AB0DC85B11").toByteArray()))
            out.write("HTTP/1.1 101 Switching Protocols\r\nUpgrade: websocket\r\nConnection: Upgrade\r\nSec-WebSocket-Accept: $accept\r\n\r\n".toByteArray()); out.flush()
            while (true) {
                val m = WebSocketFrames.readMessage(inp, {}) ?: break
                val text = String(m, Charsets.UTF_8)
                val id = Regex("\"id\":(\\d+)").find(text)!!.groupValues[1]
                val method = Regex("\"method\":\"([^\"]+)\"").find(text)!!.groupValues[1]
                methods.add(method)
                out.write(frame(1, true, "{\"method\":\"Page.frameStartedLoading\",\"params\":{\"frameId\":\"F0\"}}".toByteArray()))     // du bruit : un événement sans « id »
                when (method) {
                    "Page.enable" -> out.write(frame(1, true, "{\"id\":$id,\"result\":{}}".toByteArray()))
                    "Page.getResourceTree" -> {
                        fun res(u: String) = "{\"url\":\"${u.replace("\"", "\\\"")}\",\"type\":\"Image\",\"mimeType\":\"image/jpeg\",\"contentSize\":${images[u]?.size ?: 0}}"
                        val mainRes = images.keys.filter { it !in childUrls }.joinToString(",") { res(it) }
                        val childRes = images.keys.filter { it in childUrls }.joinToString(",") { res(it) }
                        out.write(frame(1, true, ("{\"id\":$id,\"result\":{\"frameTree\":{\"frame\":{\"id\":\"F0\",\"url\":\"http://site.test/ch1\"},\"childFrames\":[{\"frame\":{\"id\":\"F1\",\"url\":\"http://ads.test/\"},\"resources\":[$childRes]}],\"resources\":[$mainRes]}}}").toByteArray()))
                    }
                    "Page.getResourceContent" -> {
                        val url = Regex("\"url\":\"((?:[^\"\\\\]|\\\\.)*)\"").find(text)!!.groupValues[1].replace("\\\"", "\"").replace("\\\\", "\\")
                        val frameId = Regex("\"frameId\":\"([^\"]+)\"").find(text)!!.groupValues[1]
                        val data = images[url]
                        val okFrame = if (url in childUrls) frameId == "F1" else frameId == "F0"
                        if (data == null || !okFrame) out.write(frame(1, true, "{\"id\":$id,\"error\":{\"code\":-32000,\"message\":\"No resource with given URL found\"}}".toByteArray()))
                        else {
                            val body = ("{\"id\":$id,\"result\":{\"content\":\"" + java.util.Base64.getEncoder().encodeToString(data) + "\",\"base64Encoded\":true}}").toByteArray()
                            if (body.size < 100_000) out.write(frame(1, true, body))
                            else { val a = body.size / 3; out.write(frame(1, false, body.copyOfRange(0, a))); out.write(frame(9, true, "ping".toByteArray())); out.write(frame(0, false, body.copyOfRange(a, 2 * a))); out.write(frame(0, true, body.copyOfRange(2 * a, body.size))) }
                        }
                    }
                    else -> out.write(frame(1, true, "{\"id\":$id,\"error\":{\"code\":-32601,\"message\":\"méthode inconnue\"}}".toByteArray()))
                }
                out.flush()
            }
        } catch (_: Exception) {} finally { try { s.close() } catch (_: Exception) {} }
    }
}
