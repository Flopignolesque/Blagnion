package fr.scodocprime.app.ui

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import fr.scodocprime.app.data.AppUpdate
import fr.scodocprime.app.work.AppInstaller
import kotlin.math.roundToInt

const val UPDATE_EVERY_MS = 24 * 3600_000L
const val UPDATE_SNOOZE_MS = 3 * 24 * 3600_000L

sealed interface UpdateStep {
    val update: AppUpdate

    data class Ask(override val update: AppUpdate) : UpdateStep
    data class Permission(override val update: AppUpdate) : UpdateStep
    data class Downloading(override val update: AppUpdate, val progress: Float) : UpdateStep
    data class Installing(override val update: AppUpdate) : UpdateStep
    data class Failed(override val update: AppUpdate, val reason: String) : UpdateStep
}

private fun available(u: AppUpdate) = "La version ${u.version} est disponible\u00A0!"

private fun question(u: AppUpdate) = "Veux-tu la télécharger (${(u.size / 1_000_000.0).roundToInt().coerceAtLeast(1)}\u00A0Mo)\u00A0?"

@Composable
fun UpdateCard(u: AppUpdate, onDownload: () -> Unit, onLater: () -> Unit) {
    AppCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(start = 16.dp, end = 12.dp, top = 14.dp, bottom = 6.dp)) {
            Text(available(u), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text(question(u), style = MaterialTheme.typography.bodyMedium)
            Row(Modifier.align(Alignment.End).padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = onLater) { Text("Plus tard") }
                Button(onClick = onDownload, modifier = Modifier.padding(start = 8.dp)) { Text("Télécharger") }
            }
        }
    }
}

private fun openInBrowser(ctx: Context, u: AppUpdate): Boolean = try {
    ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(u.apkUrl)))
    true
} catch (_: ActivityNotFoundException) {
    false
}

@Composable
fun UpdateDialogs(vm: MainViewModel) {
    val ctx = LocalContext.current
    when (val step = vm.updateStep) {
        null -> {}
        is UpdateStep.Ask -> AlertDialog(
            onDismissRequest = { vm.closeUpdate() },
            title = { Text(available(step.update)) },
            text = { Text(question(step.update)) },
            confirmButton = { TextButton(onClick = { vm.startUpdate(step.update) }) { Text("Télécharger") } },
            dismissButton = { TextButton(onClick = { vm.closeUpdate() }) { Text("Plus tard") } },
        )
        is UpdateStep.Permission -> {
            LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
                if (AppInstaller.allowed(ctx)) vm.startUpdate(step.update)
            }
            AlertDialog(
                onDismissRequest = { vm.closeUpdate() },
                title = { Text("Une autorisation à donner") },
                text = { Text("Pour s'installer toute seule, Blagnion a besoin de ton accord. Active l'option sur l'écran suivant, puis reviens ici. C'est à faire une seule fois.") },
                confirmButton = {
                    TextButton(onClick = {
                        try {
                            ctx.startActivity(AppInstaller.permissionIntent(ctx))
                        } catch (_: ActivityNotFoundException) {
                            if (openInBrowser(ctx, step.update)) vm.closeUpdate()
                        }
                    }) { Text("Ouvrir les réglages") }
                },
                dismissButton = { TextButton(onClick = { vm.closeUpdate() }) { Text("Plus tard") } },
            )
        }
        is UpdateStep.Downloading -> AlertDialog(
            onDismissRequest = {},
            title = { Text("Téléchargement de la version ${step.update.version}") },
            text = {
                Column {
                    LinearProgressIndicator(progress = { step.progress }, modifier = Modifier.fillMaxWidth(), drawStopIndicator = {})
                    Spacer(Modifier.height(12.dp))
                    Text("${(step.progress * 100).toInt()}\u00A0%. L'appli se fermera pour s'installer, tu n'auras plus qu'à la rouvrir.")
                }
            },
            confirmButton = { TextButton(onClick = { vm.closeUpdate() }) { Text("Annuler") } },
        )
        is UpdateStep.Installing -> {
            LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { AppInstaller.askNow(ctx) }
            AlertDialog(
                onDismissRequest = {},
                title = { Text("Installation de la version ${step.update.version}") },
                text = {
                    Column {
                        LinearProgressIndicator(Modifier.fillMaxWidth())
                        Spacer(Modifier.height(12.dp))
                        Text("L'appli va se fermer. Rouvre-la ensuite, tes données sont conservées.")
                    }
                },
                confirmButton = { TextButton(onClick = { vm.closeUpdate() }) { Text("Annuler") } },
            )
        }
        is UpdateStep.Failed -> AlertDialog(
            onDismissRequest = { vm.closeUpdate() },
            title = { Text("Mise à jour impossible") },
            text = { Text("${step.reason}. Tu peux réessayer ou télécharger le fichier dans ton navigateur.") },
            confirmButton = { TextButton(onClick = { vm.startUpdate(step.update) }) { Text("Réessayer") } },
            dismissButton = { TextButton(onClick = { if (openInBrowser(ctx, step.update)) vm.closeUpdate() }) { Text("Navigateur") } },
        )
    }
}
