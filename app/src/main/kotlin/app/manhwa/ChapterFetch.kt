package app.manhwa

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.os.Handler
import android.os.Looper
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.manhwa.core.ChapterCatalog
import app.manhwa.core.KnownChapter
import app.manhwa.core.Sites
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONArray
import org.json.JSONObject
import kotlin.coroutines.resume

/**
 * « Ajouter tous les chapitres du site » depuis la fiche d'une œuvre : la page de l'œuvre est ouverte dans un navigateur caché (sans images, avec les mêmes cookies que
 * le lecteur), sa liste de chapitres relevée ([ChapterCatalog]) et ajoutée à la bibliothèque comme « Non lus ». Une liste que le site remplit par script est relue
 * jusqu'à ce qu'elle ne bouge plus. Un site protégé (page d'attente) ne donne rien : il faut alors ouvrir la page de l'œuvre dans le lecteur (⋮ › Ajouter les chapitres).
 */
class ChapterListFetcher(private val ctx: Context, private val library: LibraryStore) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    /** Sites dont la liste est en cours de lecture (clé d'œuvre) : la fiche le montre et n'en relance pas une seconde. */
    var busy by mutableStateOf(setOf<String>())
        private set

    /**
     * Relève les chapitres de l'œuvre [key] en essayant les pages [pages] dans l'ordre (voir [app.manhwa.core.BrowsingLibrary.catalogSources]) jusqu'à en trouver une liste ;
     * [done] reçoit le nombre ajouté et le nombre trouvé (0 trouvé : aucune liste lisible). Fil principal.
     */
    fun fetch(key: String, pages: List<String>, done: (added: Int, found: Int) -> Unit) {
        if (key in busy || pages.isEmpty()) return
        busy = busy + key
        scope.launch {
            var best: List<KnownChapter> = emptyList()
            try {
                for (page in pages) {
                    val found = read(page) ?: continue
                    if (found.size > best.size) best = found
                    if (best.size >= 2) break
                }
            } catch (_: Throwable) {}
            val added = if (best.isEmpty()) 0 else library.addCatalog(best)
            busy = busy - key
            done(added, best.size)
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun newWeb(): WebView = WebView(ctx).apply {
        settings.javaScriptEnabled = true
        settings.domStorageEnabled = true
        settings.blockNetworkImage = true
        settings.mediaPlaybackRequiresUserGesture = true
    }

    /** Ouvre [page] dans un navigateur caché et relève sa liste de chapitres ; null si la page ne s'ouvre pas (erreur, autre site, trop lente). */
    private suspend fun read(page: String): List<KnownChapter>? {
        val w = newWeb()
        // délais propres à cette lecture : une autre œuvre peut se lire en même temps
        val handler = Handler(Looper.getMainLooper())
        try {
            return withTimeoutOrNull(35_000L) {
                suspendCancellableCoroutine<List<KnownChapter>?> { cont ->
                    var gen = 0
                    var status = 0
                    var done = false
                    var polling = -1
                    var last: List<KnownChapter>? = null
                    var same = 0
                    fun finish(r: List<KnownChapter>?) { if (!done) { done = true; handler.removeCallbacksAndMessages(null); if (cont.isActive) cont.resume(r) } }
                    fun poll(g: Int, attempt: Int) {
                        handler.postDelayed({
                            if (done || g != gen) return@postDelayed
                            // la page descend jusqu'en bas avant chaque relevé : une liste qui se charge au défilement montre ainsi la suite
                            w.evaluateJavascript(SCROLL_JS + ChapterCatalog.COLLECT_JS) { raw ->
                                if (done || g != gen) return@evaluateJavascript
                                val found = parse(raw, page)
                                // une liste remplie par le script du site grandit d'une lecture à l'autre : on attend qu'elle n'ait pas bougé deux fois de suite
                                if (found != null && found.size == last?.size) same++ else same = 0
                                if (found != null && found.size >= (last?.size ?: 0)) last = found
                                val stable = found != null && found.size >= 2 && same >= 2 && attempt >= 2
                                if (stable || attempt >= POLLS_MAX) finish(last) else poll(g, attempt + 1)
                            }
                        }, if (attempt == 0) 800L else 1000L)
                    }
                    fun startPolling(g: Int) { if (polling != g) { polling = g; poll(g, 0) } }
                    w.webViewClient = object : WebViewClient() {
                        override fun onPageStarted(view: WebView, url: String, favicon: Bitmap?) { gen++; status = 0 }
                        override fun onReceivedHttpError(view: WebView, request: WebResourceRequest, errorResponse: WebResourceResponse) { if (request.isForMainFrame) status = errorResponse.statusCode }
                        override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) { if (request.isForMainFrame) finish(null) }
                        /** Le processus d'affichage (partagé avec la page lue) a disparu : sans réponse de notre part, Android arrête toute l'application. */
                        override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean { finish(null); return true }
                        override fun onPageFinished(view: WebView, url: String) {
                            val g = gen
                            if (!Sites.sameSite(Sites.hostOf(url), Sites.hostOf(page))) { finish(null); return }
                            // page en erreur ; une page d'attente d'un site protégé se remplace d'elle-même par la vraie : on lui laisse quelques secondes
                            if (status >= 400) { handler.postDelayed({ if (g == gen) finish(null) }, 8000L); return }
                            startPolling(g)
                        }
                    }
                    cont.invokeOnCancellation { handler.removeCallbacksAndMessages(null); try { w.stopLoading() } catch (_: Throwable) {} }
                    w.loadUrl(page)
                    // « page chargée » qui tarde (une ressource lente) : la liste est souvent lisible depuis longtemps
                    handler.postDelayed({ if (!done && status < 400 && polling < 0 && Sites.sameSite(Sites.hostOf(w.url), Sites.hostOf(page))) startPolling(gen) }, 12_000L)
                }
            }
        } finally {
            try { w.stopLoading(); w.destroy() } catch (_: Throwable) {}
        }
    }

    private fun parse(raw: String?, page: String): List<KnownChapter>? = try {
        val o = JSONObject(JSONArray("[${raw ?: "null"}]").optString(0, ""))
        val a = o.optJSONArray("links")
        val links = if (a == null) emptyList() else (0 until a.length()).mapNotNull { i -> a.optJSONArray(i)?.let { it.optString(0) to it.optString(1) } }
        ChapterCatalog.pick(o.optString("url").ifEmpty { page }, links, System.currentTimeMillis())
    } catch (_: Throwable) { null }

    private companion object {
        const val POLLS_MAX = 12
        const val SCROLL_JS = "try{var se=document.scrollingElement||document.body;se&&window.scrollTo(0,se.scrollHeight)}catch(e){};"
    }
}
