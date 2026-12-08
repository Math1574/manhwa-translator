package app.manhwa

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Journal de traduction : une ligne JSON par page traduite (texte lu, traduction, problèmes détectés) et par correction manuelle.
 * Reste sur le téléphone ; l'utilisateur peut l'exporter pour signaler des erreurs. Taille limitée (les plus anciennes entrées sont supprimées).
 */
class TranslationJournal(private val file: File) {
    /** Taille au-delà de laquelle la moitié la plus ancienne est supprimée (agrandie pendant le mode collecte). */
    @Volatile var limitBytes: () -> Long = { MAX_BYTES }
    @Synchronized fun add(entry: JSONObject) {
        if (Ninja.on) return      // mode Ninja : rien n'est noté
        try {
            file.appendText(entry.toString() + "\n")
            if (file.length() > limitBytes()) trim()
        } catch (_: Throwable) {}
    }

    @Synchronized fun sizeBytes(): Long = if (file.exists()) file.length() else 0L
    @Synchronized fun entries(): Int = if (file.exists()) file.useLines { it.count() } else 0
    @Synchronized fun clear() { file.delete() }

    private fun trim() {
        val lines = file.readLines()
        file.writeText(lines.drop(lines.size / 2).joinToString("\n") + "\n")
    }

    /** Copie le journal dans le cache et ouvre le partage Android (messagerie, stockage, etc.). */
    @Synchronized fun share(ctx: Context) {
        if (!file.exists()) return
        val dir = File(ctx.cacheDir, "exports").apply { mkdirs() }
        dir.listFiles()?.forEach { it.delete() }
        val out = File(dir, "journal-traduction-" + SimpleDateFormat("yyyyMMdd-HHmm", Locale.US).format(Date()) + ".txt")
        file.copyTo(out, overwrite = true)
        val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.files", out)
        val send = Intent(Intent.ACTION_SEND).apply { type = "text/plain"; putExtra(Intent.EXTRA_STREAM, uri); addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION) }
        ctx.startActivity(Intent.createChooser(send, "Exporter le journal de traduction").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    private companion object { const val MAX_BYTES = 8L * 1024 * 1024 }
}

/**
 * Journal de bug : à part du journal de traduction, une ligne JSON par évènement du navigateur et de l'interface, très détaillée (pages, erreurs des sites,
 * requêtes retirées par le bloqueur, appuis et décisions sur les barres, clavier, fenêtres ouvertes par les sites, taille et focus de la vue web…), pour
 * comprendre un problème qu'on ne peut pas reproduire ailleurs que sur le téléphone. Il ne se remplit que si le réglage est activé (Réglages › Avancé ›
 * Diagnostic), jamais en mode Ninja ; taille limitée (la moitié la plus ancienne part au-delà de 6 Mo). Reste sur le téléphone ; exporté à la demande.
 */
class BugJournal(private val file: File, private val enabled: () -> Boolean) {
    /** La collecte est-elle active ? (réglage activé, hors mode Ninja) */
    val on: Boolean get() = try { enabled() && !Ninja.on } catch (_: Throwable) { false }

    /** Écriture sur un fil à part, dans l'ordre d'arrivée : noter un évènement ne ralentit jamais l'écran ni la page (ce qui fausserait ce qu'on cherche à voir). */
    private val writer = java.util.concurrent.Executors.newSingleThreadExecutor { r -> Thread(r, "journal-bug").apply { isDaemon = true; priority = Thread.MIN_PRIORITY } }

    /** Ajoute un évènement [type] (rien si la collecte est coupée). */
    fun add(type: String, o: JSONObject = JSONObject()) {
        if (!on) return
        try {
            if (!o.has("t")) o.put("t", System.currentTimeMillis())
            o.put("type", type)
            val line = o.toString()
            writer.execute { write(line) }
        } catch (_: Throwable) {}
    }

    @Synchronized private fun write(line: String) {
        try {
            file.appendText(line + "\n")
            if (file.length() > MAX_BYTES) { val lines = file.readLines(); file.writeText(lines.drop(lines.size / 2).joinToString("\n") + "\n") }
        } catch (_: Throwable) {}
    }

    @Synchronized fun sizeBytes(): Long = if (file.exists()) file.length() else 0L
    @Synchronized fun entries(): Int = if (file.exists()) file.useLines { it.count() } else 0
    @Synchronized fun clear() { file.delete() }

    /** Copie le journal dans le cache et ouvre le partage Android. */
    @Synchronized fun share(ctx: Context) {
        if (!file.exists()) return
        val dir = File(ctx.cacheDir, "exports").apply { mkdirs() }
        dir.listFiles()?.forEach { it.delete() }
        val out = File(dir, "journal-bug-" + SimpleDateFormat("yyyyMMdd-HHmm", Locale.US).format(Date()) + ".txt")
        file.copyTo(out, overwrite = true)
        val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.files", out)
        val send = Intent(Intent.ACTION_SEND).apply { type = "text/plain"; putExtra(Intent.EXTRA_STREAM, uri); addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION) }
        ctx.startActivity(Intent.createChooser(send, "Exporter le journal de bug").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    /**
     * Ce qu'il faut savoir du téléphone, une fois par lancement et à chaque activation : version de l'application et d'Android, appareil et surcouche, vue web
     * (paquet et version), écran, clavier choisi, échelles d'animation et de police, réglages.
     */
    fun session(ctx: Context, settings: String) {
        if (!on) return
        val o = JSONObject()
        try {
            val dm = ctx.resources.displayMetrics
            o.put("build", BuildConfig.BUILD_NUMBER).put("android", android.os.Build.VERSION.RELEASE).put("sdk", android.os.Build.VERSION.SDK_INT)
                .put("appareil", "${android.os.Build.MANUFACTURER} ${android.os.Build.MODEL} (${android.os.Build.DEVICE})").put("marque", android.os.Build.BRAND)
                .put("systeme", android.os.Build.DISPLAY).put("empreinte", android.os.Build.FINGERPRINT.take(160))
                .put("ecran", "${dm.widthPixels}x${dm.heightPixels} px, densité ${dm.density}, ${Math.round(dm.widthPixels / dm.density)}x${Math.round(dm.heightPixels / dm.density)} dp")
                .put("echellePolice", ctx.resources.configuration.fontScale)
            try {
                val wv = androidx.webkit.WebViewCompat.getCurrentWebViewPackage(ctx)
                o.put("vueWeb", "${wv?.packageName} ${wv?.versionName}")
            } catch (_: Throwable) {}
            try { o.put("clavierSysteme", android.provider.Settings.Secure.getString(ctx.contentResolver, android.provider.Settings.Secure.DEFAULT_INPUT_METHOD) ?: "") } catch (_: Throwable) {}
            try { o.put("echelleAnimations", android.provider.Settings.Global.getFloat(ctx.contentResolver, android.provider.Settings.Global.ANIMATOR_DURATION_SCALE, 1f)) } catch (_: Throwable) {}
            o.put("reglages", settings.lines().filter { it.isNotBlank() && !it.startsWith("#") }.joinToString("; ").take(3000))
        } catch (_: Throwable) {}
        add("session", o)
    }

    private companion object { const val MAX_BYTES = 6L * 1024 * 1024 }
}
