package app.manhwa

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import app.manhwa.core.ChapterNav
import app.manhwa.core.LlmModels
import app.manhwa.core.ModelSpec
import app.manhwa.core.QualityMode
import app.manhwa.core.SourceLang
import app.manhwa.core.TargetLang
import app.manhwa.core.TranslationEngineChoice
import app.manhwa.core.RelativeTime
import app.manhwa.core.UrlInput
import java.util.Locale

// ---------------- Modèles ----------------

@Composable
fun ModelsScreen(graph: AppGraph) {
    val m = graph.models
    LaunchedEffect(Unit) { m.refresh(); graph.llm.refresh(); graph.jaPack.refresh() }
    val llm = graph.llm
    val ctxForRam = LocalContext.current
    var confirm by remember { mutableStateOf<ModelSpec?>(null) }
    val anyDownload = llm.busy.values.any { it }
    val view = LocalView.current
    DisposableEffect(anyDownload) { view.keepScreenOn = anyDownload; onDispose { view.keepScreenOn = false } }

    confirm?.let { spec ->
        MochiDialog(
            onDismissRequest = { confirm = null }, title = "Télécharger ${gemmaName(spec)} ?",
            buttons = { d ->
                TextAction("Annuler", { d.close { confirm = null } })
                PrimaryButton("Télécharger", { d.close { llm.download(spec); confirm = null } }, compact = true)
            },
        ) {
            Text(
                "Le fichier pèse ${gb(spec.sizeBytes)} Go. Utilisez le Wi-Fi et gardez l'application ouverte pendant le téléchargement ; " +
                    "il peut être repris s'il est interrompu. Une fois téléchargé, la traduction fonctionne sans connexion.",
                style = MaterialTheme.typography.bodyMedium,
            )
        }
    }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SectionLabel("Gemma 4 · traduction de qualité")
        Text(
            "Modèle exécuté sur le téléphone : il traduit la page entière avec le contexte et le glossaire. Gratuit, sans compte (licence Apache 2.0).",
            color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall,
        )
        val totalRamGb = remember {
            val mi = android.app.ActivityManager.MemoryInfo()
            (ctxForRam.getSystemService(Context.ACTIVITY_SERVICE) as android.app.ActivityManager).getMemoryInfo(mi)
            mi.totalMem / 1_073_741_824.0
        }
        Text(
            String.format(Locale.FRANCE, "Mémoire de ce téléphone : %.0f Go. ", totalRamGb) +
                if (totalRamGb >= 11) "E4B est recommandé (un peu plus précis) ; E2B reste plus rapide." else "E2B est recommandé.",
            color = MaterialTheme.colorScheme.secondary,
        )
        llm.specs.forEach { spec -> GemmaCard(spec, llm) { confirm = spec } }
        SectionLabel("ML Kit · traduction légère")
        Text(
            "Chaque langue se télécharge une fois (≈ 30 Mo, via les serveurs de Google) ; ensuite tout fonctionne sans connexion. L'anglais est intégré ; le japonais → français passe par l'anglais.",
            color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall,
        )
        MochiCard(Modifier.fillMaxWidth(), contentPadding = 14.dp) {
            Text("Reconnaissance du texte (OCR)", style = MaterialTheme.typography.titleMedium)
            Text("Prête : coréen, chinois, latin et japonais horizontal intégrés. Le japonais vertical est un module à part, ci-dessous.", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
        }
        JapanesePackCard(graph)
        SectionLabel("Effacement par IA")
        InpaintPackCard(graph)
        m.languages.forEach { (code, name) ->
            val st = m.status[code] ?: "absent"
            MochiCard(Modifier.fillMaxWidth(), contentPadding = 14.dp) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(name, style = MaterialTheme.typography.titleMedium)
                        Text(
                            when {
                                st == "ready" -> "Prêt"
                                st == "downloading" -> "Téléchargement en cours…"
                                st.startsWith("error:") -> "Erreur : " + st.removePrefix("error:")
                                else -> "Absent (≈ 30 Mo)"
                            },
                            color = if (st.startsWith("error:")) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        if (st == "downloading") MochiLoader(Modifier.padding(top = 6.dp))
                    }
                    when (st) {
                        "ready" -> SoftButton("Supprimer", { m.delete(code) }, compact = true)
                        "downloading" -> {}
                        else -> PrimaryButton("Télécharger", { m.download(code) }, compact = true)
                    }
                }
            }
        }
    }
}

internal fun gb(bytes: Long) = String.format(Locale.FRANCE, "%.1f", bytes / 1_000_000_000.0)
internal fun gemmaName(spec: ModelSpec) = if (spec == LlmModels.E2B) "Gemma 4 E2B" else "Gemma 4 E4B"

@Composable
private fun GemmaCard(spec: ModelSpec, llm: LlmModelsManager, onAskDownload: () -> Unit) {
    val ready = llm.ready[spec.id] == true
    val busy = llm.busy[spec.id] == true
    val pct = llm.progress[spec.id] ?: 0f
    val err = llm.error[spec.id]
    MochiCard(Modifier.fillMaxWidth(), contentPadding = 14.dp) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).padding(end = 8.dp)) {
                Text(gemmaName(spec), style = MaterialTheme.typography.titleMedium)
                Text(
                    if (spec == LlmModels.E2B) "Rapide, bonne qualité · ${gb(spec.sizeBytes)} Go" else "Meilleure qualité, plus lent · ${gb(spec.sizeBytes)} Go",
                    color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall,
                )
                Text(
                    when {
                        busy -> "Téléchargement : ${String.format(Locale.FRANCE, "%.1f", pct * 100)} % (${(llm.downloaded[spec.id] ?: 0L) / 1_000_000} Mo)"
                        ready -> "Prêt"
                        err != null -> "Erreur : $err"
                        else -> "Absent"
                    },
                    color = if (err != null && !busy) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                )
                if (busy) MochiProgress(pct, Modifier.fillMaxWidth().padding(top = 8.dp), grow = false)
            }
            when {
                busy -> SoftButton("Annuler", { llm.cancel(spec) }, compact = true)
                ready -> SoftButton("Supprimer", { llm.delete(spec) }, compact = true)
                else -> PrimaryButton(if (err != null) "Reprendre" else "Télécharger", onAskDownload, compact = true)
            }
        }
    }
}

@Composable
private fun JapanesePackCard(graph: AppGraph) {
    val pack = graph.jaPack
    var confirm by remember { mutableStateOf(false) }
    val size = String.format(Locale.FRANCE, "%.0f", pack.totalBytes / 1_048_576.0)
    if (confirm) {
        MochiDialog(
            onDismissRequest = { confirm = false }, title = "Télécharger le lecteur de japonais vertical ?",
            buttons = { d ->
                TextAction("Annuler", { d.close { confirm = false } })
                PrimaryButton("Télécharger", { d.close { pack.download(); confirm = false } }, compact = true)
            },
        ) { Text("Le module pèse environ $size Mo. Utilisez le Wi-Fi et gardez l'application ouverte ; le téléchargement reprend s'il est interrompu. Ensuite la lecture reste 100 % locale.", style = MaterialTheme.typography.bodyMedium) }
    }
    MochiCard(Modifier.fillMaxWidth(), contentPadding = 14.dp) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).padding(end = 8.dp)) {
                Text("Japonais vertical (manga-ocr)", style = MaterialTheme.typography.titleMedium)
                Text(
                    "Lit le texte vertical des mangas japonais. Facultatif (module de $size Mo) : sans lui, PaddleOCR et ML Kit lisent le japonais.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall,
                )
                Text(
                    when {
                        pack.bundled -> "Intégré à cette version"
                        pack.busy -> "Téléchargement : ${String.format(Locale.FRANCE, "%.1f", pack.progress * 100)} %"
                        pack.ready -> "Prêt"
                        pack.error != null -> "Erreur : ${pack.error}"
                        !pack.offered -> "Indisponible dans cette version"
                        else -> "Non téléchargé"
                    },
                    color = if (pack.error != null && !pack.busy) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                )
                if (pack.busy) MochiProgress(pack.progress, Modifier.fillMaxWidth().padding(top = 8.dp), grow = false)
            }
            when {
                pack.bundled || !pack.offered -> {}
                pack.busy -> SoftButton("Annuler", { pack.cancel() }, compact = true)
                pack.ready -> SoftButton("Supprimer", { try { graph.paddleModels.manga.close() } catch (_: Throwable) {}; pack.delete() }, compact = true)
                else -> PrimaryButton(if (pack.error != null) "Reprendre" else "Télécharger", { confirm = true }, compact = true)
            }
        }
    }
}

@Composable
private fun InpaintPackCard(graph: AppGraph) {
    val pack = graph.inpaintPack
    val store = graph.settingsStore
    val s = store.settings
    var confirm by remember { mutableStateOf(false) }
    val size = String.format(Locale.FRANCE, "%.0f", pack.totalBytes / 1_048_576.0)
    if (confirm) {
        MochiDialog(
            onDismissRequest = { confirm = false }, title = "Télécharger l'effacement par IA ?",
            buttons = { d ->
                TextAction("Annuler", { d.close { confirm = false } })
                PrimaryButton("Télécharger", { d.close { pack.download(); confirm = false } }, compact = true)
            },
        ) { Text("Le module pèse environ $size Mo. Utilisez le Wi-Fi et gardez l'application ouverte ; le téléchargement reprend s'il est interrompu. Ensuite tout reste sur le téléphone.", style = MaterialTheme.typography.bodyMedium) }
    }
    MochiCard(Modifier.fillMaxWidth(), contentPadding = 14.dp) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).padding(end = 8.dp)) {
                Text("Dessin sous le texte (LaMa manga)", style = MaterialTheme.typography.titleMedium)
                Text(
                    "Quand un texte est posé sur un dessin, l'IA redessine ce qu'il cachait (cheveux, contours, textures) au lieu d'une tache floue. Les bulles blanches ne changent pas. " +
                        "Facultatif (module de $size Mo) ; compte 1 à 3 secondes de plus par texte concerné.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall,
                )
                Text(
                    when {
                        pack.busy -> "Téléchargement : ${String.format(Locale.FRANCE, "%.1f", pack.progress * 100)} %"
                        pack.ready && graph.lama.lastError != null -> "Prêt, mais le modèle a échoué : ${graph.lama.lastError}"
                        pack.ready -> if (s.aiErase) "Prêt, utilisé" else "Prêt, coupé"
                        pack.error != null -> "Erreur : ${pack.error}"
                        !pack.offered -> "Indisponible dans cette version"
                        else -> "Non téléchargé"
                    },
                    color = if (pack.error != null && !pack.busy) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                )
                if (pack.busy) MochiProgress(pack.progress, Modifier.fillMaxWidth().padding(top = 8.dp), grow = false)
            }
            when {
                !pack.offered -> {}
                pack.busy -> SoftButton("Annuler", { pack.cancel() }, compact = true)
                pack.ready -> SoftButton("Supprimer", { graph.lama.close(); pack.delete() }, compact = true)
                else -> PrimaryButton(if (pack.error != null) "Reprendre" else "Télécharger", { confirm = true }, compact = true)
            }
        }
        if (pack.ready) {
            Spacer(Modifier.height(10.dp))
            SwitchRow("Utiliser l'effacement par IA", null, s.aiErase) { v -> store.update { it.copy(aiErase = v) }; if (!v) graph.lama.close() }
        }
    }
}

// ---------------- Glossaire ----------------

private data class GlossaryRow(val series: String?, val source: String, val target: String)

/**
 * Glossaire. Sans [fixed], « cette œuvre » est celle de la page lue ; avec [fixed] (clé et nom d'une œuvre de la bibliothèque), c'est cette œuvre-là, qu'elle soit ouverte ou non.
 */
@Composable
fun GlossaryScreen(graph: AppGraph, fixed: Pair<String, String>? = null) {
    val g = graph.glossary
    val c = graph.controller
    val series = fixed?.first ?: c.currentSeriesKey
    val seriesName = fixed?.second ?: if (series != null) (app.manhwa.core.SeriesHint.fromUrl(c.currentUrl) ?: series) else null
    var scopeSeries by remember { mutableStateOf(series != null) }
    var src by remember { mutableStateOf("") }
    var dst by remember { mutableStateOf("") }
    var tick by remember { mutableStateOf(0) }
    val forSeries = scopeSeries && series != null
    val known = remember(tick, g.terms.size, g.seriesTerms.size) {
        (g.terms.map { it.source.lowercase() } + g.seriesTerms.filter { it.series == series }.map { it.source.lowercase() }).toSet()
    }
    val suggestions = remember(tick, series, known) { if (forSeries) graph.names.suggestions(series, known) else emptyList() }
    val rows = (if (forSeries) g.seriesTerms.filter { it.series == series }.map { GlossaryRow(it.series, it.source, it.target) } else emptyList()) +
        g.terms.map { GlossaryRow(null, it.source, it.target) }
    // toute la page défile (et pas seulement la liste des termes) : le clavier ouvert ou une longue liste de noms ne cachent plus le bouton « Ajouter »
    val seen = remember { HashSet<Any>() }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item(key = "intro") {
            Text(
                "Le terme d'origine est remplacé par votre traduction ; un terme d'œuvre ne vaut que pour cette œuvre. " +
                    "Seuls les textes qui contiennent le terme sont retraduits : un aperçu est proposé pour les pages ouvertes, les autres pages déjà traduites se mettent à jour quand vous les affichez.",
                color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall,
            )
        }
        item(key = "scope") {
            ChipRow(
                listOf("Toutes les œuvres", if (seriesName != null) "Cette œuvre : $seriesName" else "Cette œuvre (ouvrez-en une)"),
                if (forSeries) 1 else 0, { i -> scopeSeries = i == 1 },
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), enabled = { i -> i == 0 || series != null },
            )
        }
        if (suggestions.isNotEmpty()) item(key = "names") {
            MochiCard(Modifier.fillMaxWidth(), contentPadding = 14.dp) {
                Text("Noms qui reviennent souvent", style = MaterialTheme.typography.titleSmall)
                Text("Gardés tels quels, ils ne seront plus traduits de travers.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                suggestions.forEach { name ->
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(name, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                        TextAction("Garder tel quel", { g.addForSeries(series!!, name, name); tick++; c.refreshOpenPages() })
                        TextAction("Ignorer", { graph.names.ignore(name); tick++ }, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
        item(key = "form") {
            MochiCard(Modifier.fillMaxWidth(), contentPadding = 14.dp) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    LabeledField("Terme d'origine", src, { src = it }, Modifier.fillMaxWidth(), placeholder = "ex. 성진우")
                    LabeledField("Traduction", dst, { dst = it }, Modifier.fillMaxWidth(), placeholder = "ex. Sung Jin-Woo")
                    PrimaryButton(
                        if (forSeries) "Ajouter à cette œuvre" else "Ajouter pour toutes les œuvres",
                        { c.addTermsWithPreview(listOf(app.manhwa.core.GlossaryEntry(src.trim(), dst.trim())), if (forSeries) series else null) { src = ""; dst = ""; tick++ } },
                        Modifier.fillMaxWidth(), enabled = src.isNotBlank() && dst.isNotBlank(),
                    )
                }
            }
        }
        if (rows.isNotEmpty()) item(key = "sep") { SectionLabel("Termes (${rows.size})") }
        items(rows.withIndex().toList(), key = { (it.value.series ?: "*") + "|" + it.value.source }) { (i, e) ->
            Entrance((e.series ?: "*") + "|" + e.source, i, seen) {
                MochiCard(Modifier.fillMaxWidth(), contentPadding = 0.dp) {
                    Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("${e.source}  →  ${e.target}", style = MaterialTheme.typography.bodyLarge)
                            if (e.series != null) Text("Cette œuvre", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                        }
                        TextAction("Retirer", { if (e.series != null) g.removeForSeries(e.series, e.source) else g.remove(e.source) })
                    }
                }
            }
        }
    }
}
