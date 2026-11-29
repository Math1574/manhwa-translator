package app.manhwa

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.manhwa.core.UpdatePlanner
import java.util.Locale

private fun mo(bytes: Long) = String.format(Locale.FRANCE, "%.0f", bytes / 1_048_576.0)

/** Au repos (rien de nouveau, ou pas encore vérifié) : une seule ligne avec le bouton de vérification ; la carte complète n'apparaît que lorsqu'il y a quelque chose à faire. */
@Composable
private fun CompactUpdate(u: UpdateManager) {
    val cs = MaterialTheme.colorScheme
    val line = buildString {
        append(if (u.current > 0) "Version installée : build ${u.current}" else "Version de développement (sans numéro de build)")
        if (u.state == UpdateState.UP_TO_DATE) {
            append(" · à jour")
            if (u.lastCheckMs > 0) append(" (vérifiée ").append(app.manhwa.core.RelativeTime.fr(System.currentTimeMillis(), u.lastCheckMs)).append(")")
        }
    }
    MochiCard(Modifier.fillMaxWidth(), contentPadding = 14.dp) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            IconBlob(AppIcons.CloudDownload, size = 40.dp)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f).padding(end = 10.dp)) {
                Text("Mise à jour de l'application", style = MaterialTheme.typography.titleMedium)
                Text(line, style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
            }
            SoftButton(if (u.state == UpdateState.UP_TO_DATE) "Revérifier" else "Vérifier", { u.check() }, compact = true)
        }
        val info = u.message
        if (info != null) { Spacer(Modifier.height(6.dp)); Text(info, style = MaterialTheme.typography.bodySmall, color = cs.secondary) }
    }
}

/** Carte « Mise à jour » : version installée, nouveautés de la version disponible, téléchargement et installation. */
@Composable
fun UpdateCard(graph: AppGraph) {
    val u = graph.updater
    if (u.state == UpdateState.IDLE || u.state == UpdateState.UP_TO_DATE) { CompactUpdate(u); return }
    val cs = MaterialTheme.colorScheme
    var notesOpen by remember { mutableStateOf(false) }
    val latest = u.latest
    val latestNumber = latest?.let { UpdatePlanner.buildOf(it.tag) }
    // une version attend : la carte s'éclaire de la couleur d'accent
    MochiCard(Modifier.fillMaxWidth(), tint = cs.primary, level = Pate.RAISED) {
        Text("Mise à jour de l'application", style = MaterialTheme.typography.titleMedium)
        Text(
            if (u.current > 0) "Version installée : build ${u.current}" else "Version de développement (sans numéro de build)",
            style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant,
        )
        Spacer(Modifier.height(10.dp))
        when (u.state) {
            UpdateState.IDLE, UpdateState.UP_TO_DATE -> {}     // affichés par CompactUpdate
            UpdateState.CHECKING -> Row(verticalAlignment = Alignment.CenterVertically) {
                MochiLoader()
                Spacer(Modifier.width(10.dp))
                Text("Vérification…", style = MaterialTheme.typography.bodyMedium)
            }
            UpdateState.AVAILABLE, UpdateState.READY -> {
                val ready = u.state == UpdateState.READY
                Text(
                    (if (ready) "Version $latestNumber prête à installer" else "Version $latestNumber disponible") + (latest?.let { " (${mo(it.apkSize)} Mo)" } ?: ""),
                    style = MaterialTheme.typography.titleSmall, color = cs.primary,
                )
                val preview = latest?.let { UpdatePlanner.cleanNotes(it.notes, 260) }.orEmpty()
                if (preview.isNotBlank()) { Spacer(Modifier.height(6.dp)); Text(preview, style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant) }
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (ready) PrimaryButton("Installer", { u.install() }, compact = true) else PrimaryButton("Télécharger", { u.download() }, compact = true)
                    SoftButton("Nouveautés", { notesOpen = true }, compact = true)
                }
                if (ready) {
                    Spacer(Modifier.height(8.dp))
                    Text("Android vous demandera de confirmer ; l'application se ferme pendant l'installation, rouvrez-la ensuite. Vos réglages, votre bibliothèque et vos modèles sont conservés.", style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
                }
            }
            UpdateState.DOWNLOADING -> {
                Text("Téléchargement de la version $latestNumber : ${(u.progress * 100).toInt()} %" + (latest?.let { " (${u.receivedBytes / 1_048_576} sur ${mo(it.apkSize)} Mo)" } ?: ""), style = MaterialTheme.typography.bodyMedium)
                Spacer(Modifier.height(8.dp))
                MochiProgress(u.progress, Modifier.fillMaxWidth(), height = 8.dp, grow = false)
                Spacer(Modifier.height(10.dp))
                SoftButton("Interrompre", { u.cancel() }, compact = true)
                Spacer(Modifier.height(6.dp))
                Text("Gardez l'application ouverte. Si la connexion coupe, le téléchargement reprend là où il s'est arrêté.", style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
            }
            UpdateState.ERROR -> {
                Text(u.message ?: "Une erreur est survenue.", style = MaterialTheme.typography.bodyMedium, color = cs.error)
                Spacer(Modifier.height(10.dp))
                SoftButton("Réessayer", { if (u.latest != null) u.download() else u.check() }, compact = true)
            }
        }
        val info = u.message
        if (info != null && u.state != UpdateState.ERROR) { Spacer(Modifier.height(8.dp)); Text(info, style = MaterialTheme.typography.bodySmall, color = cs.secondary) }
    }
    if (notesOpen) {
        MochiDialog(
            onDismissRequest = { notesOpen = false }, title = "Nouveautés",
            buttons = { d -> TextAction("Fermer", { d.close { notesOpen = false } }) },
        ) { Text(UpdatePlanner.combine(u.newer), style = MaterialTheme.typography.bodyMedium) }
    }
}

/** Fenêtres affichées par-dessus l'application : nouveautés de la version qui vient d'être installée (une seule fois). */
@Composable
fun UpdateHost(graph: AppGraph) {
    val u = graph.updater
    val text = u.whatsNew ?: return
    // la mascotte accueille la nouvelle version (une seule fois)
    MochiDialog(
        onDismissRequest = { u.dismissWhatsNew() }, title = "Mise à jour effectuée (build ${u.current})",
        buttons = { d -> PrimaryButton("OK", { d.close { u.dismissWhatsNew() } }, compact = true) },
    ) {
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { MascotPortrait(88.dp, always = true) }
        Text(text, style = MaterialTheme.typography.bodyMedium)
    }
}

/** Vrai quand une version plus récente attend (pastille sur l'onglet Réglages). */
fun UpdateManager.hasNews(): Boolean = state == UpdateState.AVAILABLE || state == UpdateState.READY || state == UpdateState.DOWNLOADING
