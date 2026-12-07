package app.manhwa.core

import java.io.File
import java.lang.reflect.Modifier
import java.util.IdentityHashMap
import java.util.zip.ZipFile

/**
 * Inventaire de toutes les expressions régulières gardées par le cœur (champs des objets et des classes, après leur initialisation), écrit dans
 * build/regex-patterns.jsonl : l'intégration continue les fait compiler par ICU, le moteur d'Android (ci/icu/icucheck.py). La JVM des tests accepte des
 * motifs que le téléphone refuse (Build 307 : un regard en arrière de longueur variable empêchait tout le module de retouches de se charger).
 */
fun regexInventoryTests() {
    T.test("inventaire des expressions régulières du cœur, pour la vérification par ICU (le moteur d'Android)") {
        val seen = IdentityHashMap<Any, Boolean>()
        val out = LinkedHashSet<String>()
        fun esc(s: String) = buildString {
            append('"')
            for (c in s) when (c) { '\\' -> append("\\\\"); '"' -> append("\\\""); '\n' -> append("\\n"); '\t' -> append("\\t"); else -> if (c < ' ') append("\\u%04x".format(c.code)) else append(c) }
            append('"')
        }
        fun walk(o: Any?, depth: Int, where: String) {
            if (o == null || depth > 6 || seen.containsKey(o)) return
            seen[o] = true
            when (o) {
                is Regex -> { out.add("{\"w\":${esc(where)},\"p\":${esc(o.pattern)}}"); return }
                is java.util.regex.Pattern -> { out.add("{\"w\":${esc(where)},\"p\":${esc(o.pattern())}}"); return }
                is String, is Number, is Boolean, is Char -> return
                is Map<*, *> -> { for ((k, v) in o.entries.take(5000)) { walk(k, depth + 1, where); walk(v, depth + 1, where) }; return }
                is Iterable<*> -> { for (x in o.take(5000)) walk(x, depth + 1, where); return }
                is Array<*> -> { for (x in o.take(5000)) walk(x, depth + 1, where); return }
                is Lazy<*> -> { try { walk(o.value, depth + 1, where) } catch (_: Throwable) {}; return }
            }
            val c = o.javaClass
            if (!c.name.startsWith("app.manhwa") && !c.name.startsWith("kotlin.collections") && !c.name.startsWith("java.util")) return
            var k: Class<*>? = c
            while (k != null && k != Any::class.java) {
                for (f in k.declaredFields) {
                    if (Modifier.isStatic(f.modifiers)) continue
                    try { f.isAccessible = true; walk(f.get(o), depth + 1, where + "." + f.name) } catch (_: Throwable) {}
                }
                k = k.superclass
            }
        }
        // classes du cœur : dossier (gradle) ou archive (tests lancés à la main)
        val loc = File(TranslationPost::class.java.protectionDomain.codeSource.location.toURI())
        val names = if (loc.isDirectory) loc.walkTopDown().filter { it.isFile && it.name.endsWith(".class") }
            .map { it.relativeTo(loc).path.replace(File.separatorChar, '/') }.filter { it.startsWith("app/manhwa/core/") }.toList()
        else ZipFile(loc).use { z -> z.entries().toList().map { it.name }.filter { it.startsWith("app/manhwa/core/") && it.endsWith(".class") } }
        val failed = ArrayList<String>()
        for (n in names.map { it.removeSuffix(".class").replace('/', '.') }) {
            if (n.contains("Tests") || n.endsWith("Kt") && n.contains("Test")) continue
            val c = try { Class.forName(n, true, TranslationPost::class.java.classLoader) } catch (e: Throwable) { failed.add("$n : $e"); continue }
            for (f in c.declaredFields) {
                if (!Modifier.isStatic(f.modifiers)) continue
                try { f.isAccessible = true; walk(f.get(null), 0, n + "." + f.name) } catch (_: Throwable) {}
            }
        }
        T.ok(failed.isEmpty(), "classes du cœur qui ne s'initialisent pas : $failed")
        T.ok(out.size >= 500, "inventaire trop court (${out.size} motifs) : le parcours des classes a raté")
        val dest = File("build/regex-patterns.jsonl")
        dest.parentFile.mkdirs()
        dest.writeText(out.joinToString("\n") + "\n")
        println("inventaire : ${out.size} motifs dans ${dest.absolutePath}")
    }
}
