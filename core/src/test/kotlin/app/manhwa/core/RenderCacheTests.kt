package app.manhwa.core

import java.io.File

/** Dessin déjà fait des pages (réaffichage sans redessiner) : reprise à l'identique, mémoire des polices rejouée, place bornée, mode privé, réglages de la clé. */
fun renderCacheTests() {
    fun tmpDir(): File = java.nio.file.Files.createTempDirectory("rc").toFile()
    val payload = "{\"w\":800,\"h\":1200,\"patches\":[{\"x\":1,\"png\":\"data:image/png;base64,AAAA\",\"tr\":\"« Où vas-tu ? »\\n\\tsuite\"}]}\nligne 2\tavec tabulation"
    val tape = listOf(
        StyleMatcher.Memory.Remembered("The Tang Clan\tChronicles\n2", floatArrayOf(0.1f, -1.25e-7f, 3.4028235E38f, Float.MIN_VALUE), "comicneue", 2.5, "bulle\\gras"),
        StyleMatcher.Memory.Remembered("Œuvre", FloatArray(0), "noto-700-100", 1.0, ""),
    )

    T.test("dessins mis de côté : repris à l'identique, mémoire des polices comprise (caractères spéciaux, nombres exacts)") {
        val c = RenderCache(tmpDir())
        val k = RenderCache.key(listOf("rc1", "294", "image", "page"))
        T.eq(null, c.get(k))
        c.put(k, RenderCache.Entry(payload, tape))
        val e = c.get(k)!!
        T.eq(payload, e.payload)
        T.eq(tape.size, e.tape.size)
        for (i in tape.indices) {
            T.eq(tape[i].key, e.tape[i].key); T.eq(tape[i].id, e.tape[i].id); T.eq(tape[i].weight, e.tape[i].weight); T.eq(tape[i].ident, e.tape[i].ident)
            T.ok(tape[i].z.contentEquals(e.tape[i].z), "z différent : ${e.tape[i].z.toList()}")
        }
        // relu depuis le disque par un autre exemplaire (après un redémarrage de l'application)
        T.eq(payload, RenderCache(c.let { it.javaClass.getDeclaredField("dir").apply { isAccessible = true }.get(it) as File }).get(k)!!.payload)
    }

    T.test("dessins mis de côté : la clé change avec chacune de ses parties, et ne dépend que d'elles") {
        val a = RenderCache.key(listOf("rc1", "294", "x", "y"))
        T.eq(a, RenderCache.key(listOf("rc1", "294", "x", "y")))
        T.ok(a != RenderCache.key(listOf("rc1", "295", "x", "y")), "version ignorée")
        T.ok(a != RenderCache.key(listOf("rc1", "294", "x", "y2")), "page ignorée")
        T.ok(RenderCache.key(listOf("ab", "c")) != RenderCache.key(listOf("a", "bc")), "parties collées")
    }

    T.test("dessins mis de côté : rejouer ce qu'un dessin a appris donne la même mémoire des polices que le dessin lui-même") {
        val drawn = StyleMatcher.Memory(); val replayed = StyleMatcher.Memory()
        // un peu d'histoire commune (pages précédentes)
        drawn.remember("s", floatArrayOf(0f, 0f, 0f), "noto", 1.0); replayed.remember("s", floatArrayOf(0f, 0f, 0f), "noto", 1.0)
        val (r, learned) = drawn.recording {
            drawn.remember("s", floatArrayOf(0.01f, 0f, 0f), "noto", 2.0)          // même police : le centre glisse
            drawn.remember("s", floatArrayOf(5f, 5f, 5f), "comicneue", 1.5, "gras")
            drawn.remember(null, floatArrayOf(1f), "x", 1.0)                            // sans œuvre : rien d'appris, rien de noté
            42
        }
        T.eq(42, r); T.eq(2, learned.size)
        replayed.replay(RenderCache.decode(RenderCache.encode(RenderCache.Entry("{}", learned))).tape)
        for (q in listOf(floatArrayOf(0f, 0f, 0f), floatArrayOf(5f, 5f, 5f))) for (ident in listOf("", "gras")) {
            val a = drawn.neighbors("s", q, ident).map { (e, d) -> listOf(e.id, e.weight, e.z.toList(), e.ident, d) }
            val b = replayed.neighbors("s", q, ident).map { (e, d) -> listOf(e.id, e.weight, e.z.toList(), e.ident, d) }
            T.eq(a, b, "voisins de ${q.toList()} / $ident")
        }
        // hors enregistrement, rien n'est noté
        val (_, none) = drawn.recording { 0 }
        drawn.remember("s", floatArrayOf(9f, 9f, 9f), "noto", 1.0)
        T.eq(0, none.size)
    }

    T.test("dessins mis de côté : au-delà de la place permise, les moins récemment affichés partent") {
        val d = tmpDir()
        val big = "x".repeat(4000) + (0 until 4000).joinToString("") { ((it * 7919) % 97 + 32).toChar().toString() }     // peu compressible
        val one = RenderCache(tmpDir()).also { it.put("p", RenderCache.Entry(big + 0, emptyList())) }.diskBytes()
        val c = RenderCache(d, maxDiskBytes = one * 3 + one / 2)
        for (i in 0..2) c.put("p$i", RenderCache.Entry(big + i, emptyList()))
        for (i in 0..2) File(d, "p$i.rc").setLastModified(1_000_000L * (i + 1))
        T.ok(c.get("p0") != null, "page absente")           // p0 vient d'être réaffiché : c'est désormais le plus récent
        c.put("p3", RenderCache.Entry(big + 3, emptyList()))
        T.ok(c.diskBytes() <= one * 3 + one / 2, "place dépassée : ${c.diskBytes()}")
        T.eq(false, File(d, "p1.rc").exists(), "le moins récemment affiché devait partir")
        T.ok(File(d, "p0.rc").exists() && File(d, "p2.rc").exists() && File(d, "p3.rc").exists(), "page récente supprimée")
    }

    T.test("dessins mis de côté : un fichier abîmé est ignoré et supprimé ; tout vider vide tout") {
        val d = tmpDir(); val c = RenderCache(d)
        File(d, "bad.rc").writeText("pas du gzip")
        T.eq(null, c.get("bad")); T.ok(!File(d, "bad.rc").exists(), "fichier abîmé gardé")
        c.put("a", RenderCache.Entry("{}", emptyList())); c.put("b", RenderCache.Entry("{}", tape))
        T.ok(c.diskBytes() > 0, "rien d'écrit")
        c.clear()
        T.eq(0L, c.diskBytes()); T.eq(null, c.get("a"))
    }

    T.test("dessins mis de côté : en mode Ninja, rien n'est lu ni écrit sur le disque, et tout s'oublie à la sortie") {
        val d = tmpDir(); val c = RenderCache(d)
        c.put("habituel", RenderCache.Entry("{\"a\":1}", emptyList()))
        val before = d.listFiles()!!.map { it.name + ":" + it.length() }.sorted()
        c.beginIsolation()
        T.eq(null, c.get("habituel"))
        c.put("prive", RenderCache.Entry("{\"b\":2}", tape))
        T.eq("{\"b\":2}", c.get("prive")!!.payload)
        T.eq(before, d.listFiles()!!.map { it.name + ":" + it.length() }.sorted())
        c.endIsolation()
        T.eq(null, c.get("prive")); T.eq("{\"a\":1}", c.get("habituel")!!.payload)
    }

    T.test("dessins mis de côté : les réglages de la clé — stables (sans date), insensibles à l'interface, sensibles au dessin") {
        val s = AppSettings()
        T.eq(s.renderSignature(), s.renderSignature())
        T.ok(!s.renderSignature().contains("#"), "commentaire (date) dans la signature")
        T.eq(s.renderSignature(), s.copy(themeAccent = "rose", motion = "sobre", readTranslate = true, librarySort = "title", hideBarsWhileReading = false, mascotBounce = 0.3f).renderSignature())
        T.ok(s.renderSignature() != s.copy(textScale = 1.2f).renderSignature(), "taille du texte ignorée")
        T.ok(s.renderSignature() != s.copy(target = TargetLang.EN).renderSignature(), "langue cible ignorée")
        T.ok(s.renderSignature() != s.copy(aiErase = !s.aiErase).renderSignature(), "effacement par IA ignoré")
        T.ok(s.renderSignature() != s.copy(translateSfx = !s.translateSfx).renderSignature(), "onomatopées ignorées")
    }
}
