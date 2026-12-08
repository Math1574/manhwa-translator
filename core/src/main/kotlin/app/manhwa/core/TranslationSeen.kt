package app.manhwa.core

import java.io.File

/**
 * Images déjà traduites (diagnostic des retraductions, journal du 05/12 : un chapitre relu a été retraduit en entier alors que la clé du cache n'avait pas changé).
 * Pour chaque image d'un chapitre (adresse sans l'identifiant de l'œuvre, qui change sur certains sites, et numéro d'image), la clé du cache sous laquelle sa traduction a été rangée.
 * Quand une image est traduite à nouveau, le journal dit depuis combien de temps elle l'avait été, si la clé est la même et si son fichier existe encore : la raison exacte
 * (fichier effacé, image servie différemment par le site, réglage ou version changés) se lit alors dans le journal suivant.
 *
 * Fichier texte, une ligne ajoutée par image traduite (page \t clé \t description \t date) ; relu au démarrage, il garde les [max] dernières images et se compacte s'il grossit.
 */
class TranslationSeen(private val file: File, private val max: Int = 3000) {
    class Entry(val keyId: String, val desc: String, val time: Long)

    private val map = object : LinkedHashMap<String, Entry>(256, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Entry>?) = size > max
    }
    private var loaded = false
    private var lines = 0

    @Synchronized private fun load() {
        if (loaded) return
        loaded = true
        try {
            if (!file.exists()) return
            file.forEachLine { l ->
                val p = l.split('\t')
                if (p.size == 4) p[3].toLongOrNull()?.let { t -> map[p[0]] = Entry(p[1], p[2], t); lines++ }
            }
            if (lines > max * 3 / 2) compact()
        } catch (_: Throwable) {}
    }

    private fun compact() {
        try {
            val tmp = File(file.path + ".tmp")
            tmp.writeText(map.entries.joinToString("") { (k, e) -> "$k\t${e.keyId}\t${e.desc}\t${e.time}\n" })
            if (!tmp.renameTo(file)) { file.delete(); tmp.renameTo(file) }
            lines = map.size
        } catch (_: Throwable) {}
    }

    @Synchronized fun lookup(page: String): Entry? { load(); return map[page] }

    @Synchronized fun record(page: String, keyId: String, desc: String, time: Long) {
        load()
        val clean = desc.replace('\t', ' ').replace('\n', ' ')
        map[page] = Entry(keyId, clean, time)
        try { file.appendText("$page\t$keyId\t$clean\t$time\n"); lines++ } catch (_: Throwable) {}
        if (lines > max * 3 / 2) compact()
    }

    /** Clés de cache des pages traduites, par chapitre (l'adresse de [pageKey] sans le numéro d'image) : sert à vérifier la traduction notée dans la bibliothèque (voir [TranslationAudit]). */
    @Synchronized fun byChapter(): Map<String, List<String>> {
        load()
        val out = HashMap<String, MutableList<String>>()
        for ((k, e) in map) out.getOrPut(k.substringBeforeLast('#')) { ArrayList() }.add(e.keyId)
        return out
    }

    @Synchronized fun clear() { map.clear(); lines = 0; try { file.delete() } catch (_: Throwable) {} }

    companion object {
        /** Identifiant d'une image d'un chapitre : adresse sans requête, sans l'identifiant hexadécimal collé au nom de l'œuvre (« -ce13e3a9 »), plus le numéro de l'image. */
        fun pageKey(url: String, imageId: String): String =
            url.substringBefore('#').substringBefore('?').trimEnd('/').replace(Regex("-[0-9a-f]{6,}(?=/)"), "") + "#" + imageId
    }
}
