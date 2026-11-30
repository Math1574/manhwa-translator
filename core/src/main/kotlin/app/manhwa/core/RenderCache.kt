package app.manhwa.core

import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream

/**
 * Dessin déjà fait des pages (couches d'effacement et de texte, telles qu'elles sont posées sur la page) : une page déjà traduite se réaffiche sans être redessinée
 * (le dessin d'une image, effacement par IA compris, prenait plusieurs secondes, et les images se dessinent une à une).
 *
 * Le dessin est repris tel quel, à l'octet près, sous une clé qui réunit tout ce dont il dépend (image, résultat de la traduction, corrections, réglages du dessin,
 * module d'effacement par IA, version de l'application : voir l'appelant) ; si l'un change, la clé change et la page est redessinée. Avec lui, [Entry.tape] : ce que ce
 * dessin avait appris des polices de l'œuvre ([StyleMatcher.Memory]), rejoué quand il est repris, pour que les pages suivantes choisissent leurs polices comme si
 * celle-ci venait d'être dessinée.
 *
 * Disque : un fichier compressé par page ; au-delà de [maxDiskBytes], les moins récemment affichés sont supprimés. Mode privé (Ninja) : rien n'est lu ni écrit sur le
 * disque, une petite mémoire à part ([privateEntries] pages) sert pendant la session et se vide à sa fin.
 */
class RenderCache(private val dir: File, private val maxDiskBytes: Long = 200L * 1024 * 1024, private val privateEntries: Int = 32) {

    class Entry(val payload: String, val tape: List<StyleMatcher.Memory.Remembered>)

    @Volatile var isolated = false
        private set
    private val priv = object : LinkedHashMap<String, Entry>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Entry>?) = size > privateEntries
    }

    @Synchronized fun beginIsolation() { priv.clear(); isolated = true }
    @Synchronized fun endIsolation() { isolated = false; priv.clear() }

    private fun file(key: String) = File(dir, "$key.rc")

    @Synchronized fun get(key: String): Entry? {
        if (isolated) return priv[key]
        val f = file(key)
        if (!f.exists()) return null
        return try {
            decode(GZIPInputStream(f.inputStream()).use { it.readBytes() }.toString(Charsets.UTF_8)).also { f.setLastModified(System.currentTimeMillis()) }
        } catch (e: Exception) {
            f.delete(); null     // fichier abîmé (écriture interrompue) : la page sera redessinée
        }
    }

    @Synchronized fun put(key: String, entry: Entry) {
        if (isolated) { priv[key] = entry; return }
        try {
            dir.mkdirs()
            val bytes = ByteArrayOutputStream().also { b -> GZIPOutputStream(b).use { it.write(encode(entry).toByteArray(Charsets.UTF_8)) } }.toByteArray()
            val tmp = File(dir, "$key.tmp")
            tmp.writeBytes(bytes)
            val dst = file(key)
            if (!tmp.renameTo(dst)) { dst.delete(); tmp.renameTo(dst) }
            evict()
        } catch (_: Exception) {
            // disque plein ou dossier inaccessible : le dessin n'est simplement pas gardé
        }
    }

    @Synchronized fun diskBytes(): Long = dir.listFiles { f -> f.name.endsWith(".rc") }?.sumOf { it.length() } ?: 0L

    @Synchronized fun clear() {
        priv.clear()
        dir.listFiles()?.forEach { it.delete() }
    }

    private fun evict() {
        val files = dir.listFiles { f -> f.name.endsWith(".rc") }?.sortedBy { it.lastModified() }?.toMutableList() ?: return
        var total = files.sumOf { it.length() }
        while (total > maxDiskBytes && files.size > 1) {
            val f = files.removeAt(0)
            total -= f.length()
            f.delete()
        }
    }

    companion object {
        private const val HEADER = "RC1"

        /** Clé d'un dessin : empreinte de tout ce dont il dépend (dans l'ordre donné). */
        fun key(parts: List<String>): String = sha256Hex(parts.joinToString("\u0000").toByteArray(Charsets.UTF_8))

        fun encode(e: Entry): String = buildString {
            append(HEADER).append('\n').append(e.tape.size).append('\n')
            for (r in e.tape) {
                append(esc(r.key)).append('\t').append(esc(r.id)).append('\t').append(r.weight.toString()).append('\t').append(esc(r.ident)).append('\t')
                r.z.joinTo(this, ",") { it.toString() }
                append('\n')
            }
            append(e.payload)
        }

        fun decode(s: String): Entry {
            var pos = 0
            fun line(): String { val end = s.indexOf('\n', pos); require(end >= 0) { "fin inattendue" }; return s.substring(pos, end).also { pos = end + 1 } }
            require(line() == HEADER) { "en-tête invalide" }
            val n = line().toInt()
            val tape = ArrayList<StyleMatcher.Memory.Remembered>(n)
            repeat(n) {
                val p = line().split('\t')
                require(p.size == 5) { "ligne invalide" }
                val z = if (p[4].isEmpty()) FloatArray(0) else p[4].split(',').map { it.toFloat() }.toFloatArray()
                tape.add(StyleMatcher.Memory.Remembered(unesc(p[0]), z, unesc(p[1]), p[2].toDouble(), unesc(p[3])))
            }
            return Entry(s.substring(pos), tape)
        }

        private fun esc(s: String) = s.replace("\\", "\\\\").replace("\t", "\\t").replace("\n", "\\n")
        private fun unesc(s: String): String {
            val b = StringBuilder(s.length); var i = 0
            while (i < s.length) {
                val c = s[i]
                if (c == '\\' && i + 1 < s.length) { b.append(when (s[i + 1]) { 't' -> '\t'; 'n' -> '\n'; else -> s[i + 1] }); i += 2 } else { b.append(c); i++ }
            }
            return b.toString()
        }
    }
}
