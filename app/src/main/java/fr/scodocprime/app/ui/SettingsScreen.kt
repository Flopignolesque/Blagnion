package fr.scodocprime.app.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.FileProvider
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import fr.scodocprime.app.BuildConfig
import fr.scodocprime.app.R
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class, androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(vm: MainViewModel) {
    val ctx = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val activity = ctx.findActivity()
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    var showCredDialog by remember { mutableStateOf(false) }
    var showUrlDialog by remember { mutableStateOf(false) }
    var showLogout by remember { mutableStateOf(false) }
    var showDelete by remember { mutableStateOf(false) }
    var devTaps by remember { mutableStateOf(0) }
    var revealed by remember { mutableStateOf<String?>(null) }
    var trustedHosts by remember { mutableStateOf(vm.prefs.extraCasHosts.sorted()) }

    var notifBlocked by remember { mutableStateOf(!NotificationManagerCompat.from(ctx).areNotificationsEnabled()) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        notifBlocked = !NotificationManagerCompat.from(ctx).areNotificationsEnabled()
    }

    LaunchedEffect(revealed) { if (revealed != null) { delay(20_000); revealed = null } }
    DisposableEffect(Unit) { onDispose { revealed = null } }
    SecureWhile(revealed != null, keep = vm.lockEnabled)
    LaunchedEffect(vm.message) {
        val msg = vm.message ?: return@LaunchedEffect
        try {
            snackbar.showSnackbar(msg)
        } finally {
            if (vm.message == msg) vm.message = null
        }
    }
    val editCreds = { vm.credsError = null; showCredDialog = true }

    fun authThen(title: String, needed: Boolean = true, action: () -> Unit) {
        if (activity == null || !Biometric.available(ctx)) {
            if (needed) vm.message = "Il te faut d'abord un verrouillage d'écran (code, empreinte ou visage) sur ton téléphone."
            else action()
            return
        }
        Biometric.prompt(activity, title, onError = { }, onSuccess = action)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Paramètres", fontWeight = FontWeight.Bold) },
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { pad ->
        LazyColumn(
            Modifier.padding(pad).fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item { SectionTitle("Compte") }
            item {
                AppCard(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(vertical = 8.dp)) {
                        val user = vm.savedUser.takeIf { vm.hasCreds }
                        if (user != null && vm.savedRefused) {
                            ListItem(
                                headlineContent = { Text("Mot de passe refusé", color = MaterialTheme.colorScheme.error) },
                                supportingContent = {
                                    Text("L'université a refusé ton mot de passe enregistré. La reconnexion automatique est en pause pour ne pas bloquer ton compte\u00A0: appuie ici pour taper le nouveau.")
                                },
                                leadingContent = { Icon(Icons.Default.Warning, null, tint = MaterialTheme.colorScheme.error) },
                                modifier = Modifier.clickable { authThen("Modifier les identifiants", needed = false) { editCreds() } },
                                colors = transparent(),
                            )
                        }
                        if (user == null) {
                            ListItem(
                                headlineContent = { Text("Enregistrer mes identifiants") },
                                supportingContent = { Text("Pour que l'appli se reconnecte toute seule. Chiffrés, ils restent sur ce téléphone.") },
                                leadingContent = { Icon(Icons.Default.Person, null) },
                                modifier = Modifier.clickable { editCreds() },
                                colors = transparent(),
                            )
                        } else {
                            ListItem(
                                headlineContent = { Text(user) },
                                supportingContent = { Text("Identifiant enregistré") },
                                leadingContent = { Icon(Icons.Default.Person, null) },
                                colors = transparent(),
                            )
                            ListItem(
                                headlineContent = {
                                    Text(revealed ?: "••••••••••", fontFamily = if (revealed != null) FontFamily.Monospace else null)
                                },
                                supportingContent = { Text("Mot de passe") },
                                leadingContent = { Icon(Icons.Default.Lock, null) },
                                trailingContent = {
                                    IconButton(onClick = {
                                        if (revealed != null) revealed = null
                                        else authThen("Afficher le mot de passe") { revealed = vm.revealPassword() }
                                    }) {
                                        Icon(
                                            painterResource(if (revealed != null) R.drawable.ic_visibility_off else R.drawable.ic_visibility),
                                            if (revealed != null) "Masquer" else "Afficher",
                                        )
                                    }
                                },
                                colors = transparent(),
                            )
                            FlowRow(
                                Modifier.padding(start = ROW_TEXT, end = 16.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                OutlinedButton(onClick = { authThen("Modifier les identifiants", needed = false) { editCreds() } }) {
                                    Icon(Icons.Default.Edit, null)
                                    Text(" Modifier")
                                }
                                OutlinedButton(onClick = { showDelete = true }) {
                                    Icon(Icons.Default.Delete, null)
                                    Text(" Supprimer")
                                }
                            }
                        }
                        SwitchRow(
                            Icons.Default.Refresh, "Reconnexion automatique",
                            if (vm.hasCreds) "Quand la session ScoDoc expire. Les notifs en ont besoin." else "Enregistre d'abord tes identifiants",
                            vm.autoLogin && vm.hasCreds,
                            enabled = vm.hasCreds,
                        ) { vm.setAutoLoginEnabled(it) }
                        ListItem(
                            headlineContent = { Text("Se déconnecter") },
                            leadingContent = { Icon(Icons.AutoMirrored.Filled.ExitToApp, null) },
                            modifier = Modifier.clickable { showLogout = true },
                            colors = transparent(),
                        )
                    }
                }
            }

            item { SectionTitle("Sécurité") }
            item {
                AppCard(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(vertical = 8.dp)) {
                        SwitchRow(
                            Icons.Default.Lock, "Verrouiller l'appli",
                            "Demande ton code, ton empreinte ou ton visage à l'ouverture, et bloque les captures d'écran",
                            vm.lockEnabled,
                        ) { on ->
                            authThen(if (on) "Activer le verrouillage" else "Désactiver le verrouillage", needed = on) { vm.setLock(on) }
                        }
                        if (vm.lockEnabled) {
                            ChoiceRow("Redemander après", listOf(0 to "Immédiat", 60 to "1 min", 300 to "5 min"), vm.lockDelay) {
                                vm.setLockDelaySec(it)
                            }
                        }
                        if (trustedHosts.isNotEmpty()) ListItem(
                            headlineContent = { Text("Sites autorisés") },
                            supportingContent = { Text("Blagnion y remplit tes identifiants à ta place.") },
                            leadingContent = { Icon(Icons.Default.CheckCircle, null) },
                            colors = transparent(),
                        )
                        trustedHosts.forEach { h ->
                            ListItem(
                                headlineContent = { Text(h, fontFamily = FontFamily.Monospace, fontSize = 14.sp) },
                                leadingContent = { Spacer(Modifier.width(24.dp)) },
                                trailingContent = {
                                    TextButton(onClick = {
                                        vm.prefs.extraCasHosts = vm.prefs.extraCasHosts - h
                                        trustedHosts = vm.prefs.extraCasHosts.sorted()
                                    }) { Text("Retirer") }
                                },
                                colors = transparent(),
                            )
                        }
                    }
                }
            }

            item { SectionTitle("Notifications") }
            item {
                AppCard(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(vertical = 8.dp)) {
                        if (notifBlocked && (vm.notifEnabled || vm.mailNotif)) {
                            ListItem(
                                headlineContent = { Text("Notifications bloquées par ton téléphone", color = MaterialTheme.colorScheme.error) },
                                supportingContent = { Text("Appuie ici pour les autoriser dans les réglages") },
                                leadingContent = { Icon(Icons.Default.Warning, null, tint = MaterialTheme.colorScheme.error) },
                                modifier = Modifier.clickable { openNotificationSettings(ctx) },
                                colors = transparent(),
                            )
                        }
                        SwitchRow(
                            Icons.Default.Notifications, "Nouvelles notes",
                            when {
                                !vm.notifEnabled -> "Une notif dès qu'une note apparaît"
                                !vm.hasCreds -> "S'arrêtera quand ta session expirera\u00A0: enregistre tes identifiants, plus haut"
                                !vm.autoLogin -> "S'arrêtera quand ta session expirera\u00A0: active la reconnexion automatique, plus haut"
                                else -> "Une notif dès qu'une note apparaît"
                            },
                            vm.notifEnabled,
                        ) { vm.toggleNotif(it) }
                        SwitchRow(
                            Icons.Default.Email, "Nouveaux mails",
                            if (vm.mailTesting) "Connexion à la messagerie…" else "Une notif avec l'expéditeur et l'objet",
                            vm.mailNotif, enabled = !vm.mailTesting,
                        ) { vm.toggleMailNotif(it) }
                        if (vm.notifEnabled || vm.mailNotif) {
                            SwitchRow(
                                ImageVector.vectorResource(R.drawable.ic_visibility), "Détail sur l'écran verrouillé",
                                if (vm.lockEnabled) "Impossible tant que «\u00A0Verrouiller l'appli\u00A0» est activé"
                                else if (vm.notesOnLockScreen) "La note ou l'objet du mail se lit sans déverrouiller"
                                else "Masqué\u00A0: seul «\u00A0Nouvelle note\u00A0» ou «\u00A0Nouveau mail\u00A0» s'affiche",
                                vm.notesOnLockScreen && !vm.lockEnabled,
                                enabled = !vm.lockEnabled,
                            ) { on -> if (on) authThen("Afficher le détail sur l'écran verrouillé") { vm.changeNotesOnLockScreen(true) } else vm.changeNotesOnLockScreen(false) }
                        }
                        if (vm.notifEnabled || vm.mailNotif) {
                            ChoiceRow("Vérifier toutes les", listOf(15 to "15 min", 30 to "30 min", 60 to "1 h"), vm.freq) {
                                vm.setFrequency(it)
                            }
                            SwitchRow(MoonIcon, "Heures calmes", "Aucune notif pendant ces heures, elles arrivent après", vm.quietEnabled) {
                                vm.setQuiet(it)
                            }
                            if (vm.quietEnabled) {
                                Row(
                                    Modifier.padding(start = ROW_TEXT, end = 16.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text("De ")
                                    HourPicker(vm.quietStart) { vm.setQuiet(true, start = it) }
                                    Text(" à ")
                                    HourPicker(vm.quietEnd) { vm.setQuiet(true, end = it) }
                                }
                                if (vm.quietStart == vm.quietEnd) Text(
                                    "Choisis deux heures différentes, sinon rien n'est coupé.", Modifier.padding(start = ROW_TEXT, end = 16.dp, bottom = 8.dp),
                                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error,
                                )
                            }
                            ListItem(
                                headlineContent = { Text("Vérifier maintenant") },
                                supportingContent = if (vm.checkingNow) { { Text("Vérification en cours…") } } else null,
                                leadingContent = { Icon(Icons.Default.Refresh, null) },
                                modifier = Modifier.clickable(enabled = !vm.checkingNow) { vm.checkNow() },
                                colors = transparent(),
                            )
                        }
                    }
                }
            }

            item { SectionTitle("Emploi du temps") }
            item { AppCard(Modifier.fillMaxWidth()) { fr.scodocprime.app.ui.edt.EdtSettingsCard { vm.pickGroup() } } }

            item { SectionTitle("Apparence") }
            item {
                AppCard(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(vertical = 4.dp)) {
                        val current = Themes.byId(vm.activeTheme)
                        if (current.hasModes) ChoiceRow("Mode", current.modes(), current.shownMode(vm.theme)) { vm.setThemeMode(it) }
                        ListItem(
                            headlineContent = { Text("Thème") },
                            supportingContent = { Text(current.name) },
                            leadingContent = {
                                ThemePreview(
                                    current,
                                    Modifier.size(24.dp).clip(androidx.compose.foundation.shape.RoundedCornerShape(7.dp)),
                                    emojiSize = 12,
                                )
                            },
                            modifier = Modifier.clickable { vm.open(Route.Themes) },
                            colors = transparent(),
                        )
                    }
                }
            }

            item { SectionTitle("À propos") }
            item {
                AppCard(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(vertical = 8.dp)) {
                        if (vm.devMode) ListItem(
                            headlineContent = { Text("Exporter les données brutes") },
                            supportingContent = { Text("Fichier JSON de ton relevé (contient tes notes et ton nom) pour améliorer l'appli") },
                            leadingContent = { Icon(Icons.Default.Share, null) },
                            modifier = Modifier.clickable {
                                authThen("Exporter les données") { scope.launch {
                                    val f = vm.exportFile()
                                    val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.fileprovider", f)
                                    val send = Intent(Intent.ACTION_SEND)
                                        .setType("application/json")
                                        .putExtra(Intent.EXTRA_STREAM, uri)
                                        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                    ctx.startActivity(Intent.createChooser(send, "Exporter les données"))
                                } }
                            },
                            colors = transparent(),
                        )
                        if (vm.devMode) ListItem(
                            headlineContent = { Text("Quitter le mode développeur") },
                            leadingContent = { Icon(Icons.Default.Close, null) },
                            modifier = Modifier.clickable { vm.changeDevMode(false) },
                            colors = transparent(),
                        )
                        ListItem(
                            headlineContent = { Text("Adresse ScoDoc") },
                            supportingContent = { Text(if (vm.urlChecking) "Vérification de la nouvelle adresse…" else vm.baseUrl) },
                            leadingContent = { Icon(Icons.Default.Edit, null) },
                            modifier = Modifier.clickable(enabled = !vm.urlChecking) {
                                if (vm.hasCreds || vm.lockEnabled) {
                                    authThen("Modifier l'adresse ScoDoc", needed = false) { showUrlDialog = true }
                                } else {
                                    showUrlDialog = true
                                }
                            },
                            colors = transparent(),
                        )
                        VersionRow(
                            onTap = {
                                if (vm.devMode) return@VersionRow
                                devTaps++
                                if (devTaps >= 7) {
                                    devTaps = 0
                                    authThen("Activer le mode développeur") { vm.changeDevMode(true) }
                                }
                            },
                            onHold = {
                                devTaps = 0
                                if (!vm.kawaiiUnlocked) {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    vm.unlockKawaii()
                                }
                            },
                        )
                        OutlinedButton(
                            onClick = { vm.checkUpdate() },
                            enabled = !vm.updateChecking,
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                        ) {
                            Text(if (vm.updateChecking) "Recherche en cours…" else "Rechercher une mise à jour")
                        }
                    }
                }
            }
        }
    }

    vm.mailProblem?.let { p ->
        val clip = androidx.compose.ui.platform.LocalClipboardManager.current
        val detail = (p as? fr.scodocprime.app.mail.MailResult.Blocked)?.detail
        AlertDialog(
            onDismissRequest = { vm.mailProblem = null },
            title = { Text("Notifs de mails impossibles") },
            text = {
                Text(
                    when (p) {
                        fr.scodocprime.app.mail.MailResult.NoCredentials -> "Enregistre tes identifiants et active la reconnexion automatique, plus haut dans cette page."
                        fr.scodocprime.app.mail.MailResult.BadPassword -> "La messagerie a refusé ton mot de passe. Vérifie tes identifiants enregistrés, puis réessaie."
                        fr.scodocprime.app.mail.MailResult.Offline -> "Pas de connexion internet. Réessaie plus tard."
                        else -> "La messagerie n'a pas laissé l'appli se connecter. Rien n'a été activé.\n\n$detail"
                    },
                )
            },
            confirmButton = { TextButton(onClick = { vm.mailProblem = null }) { Text("Fermer") } },
            dismissButton = { if (detail != null) TextButton(onClick = { clip.setText(androidx.compose.ui.text.AnnotatedString(detail)) }) { Text("Copier le détail") } },
        )
    }

    if (showDelete) AlertDialog(
        onDismissRequest = { showDelete = false },
        title = { Text("Supprimer tes identifiants\u00A0?") },
        text = { Text("Ta session reste ouverte pour l'instant. Quand elle expirera, il faudra retaper ton mot de passe, et les notifs s'arrêteront.") },
        confirmButton = {
            TextButton(onClick = { showDelete = false; authThen("Supprimer les identifiants", needed = false) { revealed = null; vm.deleteCreds() } }) { Text("Supprimer") }
        },
        dismissButton = { TextButton(onClick = { showDelete = false }) { Text("Annuler") } },
    )

    if (showLogout) {
        var keepUser by remember { mutableStateOf(false) }
        AlertDialog(
            onDismissRequest = { showLogout = false },
            title = { Text("Se déconnecter\u00A0?") },
            text = {
                Column {
                    Text("Tes notes, ton historique, tes simulations, ton mot de passe enregistré et tes sessions Iris et Mails seront effacés de ce téléphone. Les réglages restent, sauf les notifs de mails, à réactiver.")
                    if (vm.savedUser != null) Row(
                        Modifier.padding(top = 12.dp).heightIn(min = 48.dp).toggleable(value = keepUser, role = Role.Checkbox) { keepUser = it },
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        androidx.compose.material3.Checkbox(checked = keepUser, onCheckedChange = null)
                        Text("Garder mon identifiant (sans le mot de passe)")
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showLogout = false; vm.logout(keepUser) }) { Text("Se déconnecter") } },
            dismissButton = { TextButton(onClick = { showLogout = false }) { Text("Annuler") } },
        )
    }
    if (showCredDialog) {
        CredentialsDialog(
            initialUser = vm.savedUser ?: "", locked = vm.lockEnabled, busy = vm.credsChecking, error = vm.credsError,
            onDismiss = { showCredDialog = false; vm.cancelCredsCheck() },
            onSave = { u, p -> vm.checkAndSave(u, p) { showCredDialog = false } },
        )
    }
    if (showUrlDialog) {
        var url by remember { mutableStateOf(vm.baseUrl) }
        AlertDialog(
            onDismissRequest = { showUrlDialog = false },
            title = { Text("Adresse ScoDoc étudiant") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("À changer seulement si ton ScoDoc a une autre adresse. Passer à un autre site te déconnecte et efface tes notes et tes identifiants de ce téléphone.")
                    OutlinedTextField(
                        value = url, onValueChange = { url = it }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { showUrlDialog = false; vm.setUrl(url) }) { Text("Valider") }
            },
            dismissButton = { TextButton(onClick = { showUrlDialog = false }) { Text("Annuler") } },
        )
    }
}

fun openNotificationSettings(ctx: Context) {
    val notifications = Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS)
        .putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, ctx.packageName)
    val details = Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", ctx.packageName, null))
    runCatching { ctx.startActivity(notifications) }.onFailure { runCatching { ctx.startActivity(details) } }
}

@Composable
private fun transparent() = ListItemDefaults.colors(containerColor = androidx.compose.ui.graphics.Color.Transparent)

const val SECRET_HOLD_MS = 10_000L

@Composable
fun VersionRow(onTap: () -> Unit, onHold: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    var held by remember { mutableStateOf(false) }
    val hold by rememberUpdatedState(onHold)
    LaunchedEffect(source) {
        source.interactions.filterIsInstance<PressInteraction>().collectLatest {
            if (it is PressInteraction.Press) {
                held = false
                delay(SECRET_HOLD_MS)
                held = true
                hold()
            }
        }
    }
    ListItem(
        headlineContent = { Text("Blagnion, ton compagnon d'IUT") },
        supportingContent = { Text("Version ${BuildConfig.VERSION_NAME}\nAppli étudiante, non officielle") },
        leadingContent = { Icon(Icons.Default.Info, null) },
        modifier = Modifier.clickable(interactionSource = source, indication = LocalIndication.current) {
            if (!held) onTap()
            held = false
        },
        colors = transparent(),
    )
}

private val ROW_TEXT = 56.dp

private val MoonIcon: ImageVector by lazy {
    ImageVector.Builder("Lune", 24.dp, 24.dp, 24f, 24f)
        .addPath(
            addPathNodes("M12.34 2.02C6.59 1.82 2 6.42 2 12c0 5.52 4.48 10 10 10 3.71 0 6.93-2.02 8.66-5.02C13.15 16.73 8.57 8.55 12.34 2.02z"),
            fill = SolidColor(androidx.compose.ui.graphics.Color.Black),
        )
        .build()
}

@Composable
internal fun SwitchRow(icon: ImageVector, title: String, subtitle: String?, checked: Boolean, enabled: Boolean = true, onChange: (Boolean) -> Unit) {
    ListItem(
        headlineContent = { Text(title) },
        supportingContent = if (subtitle != null) { { Text(subtitle) } } else null,
        leadingContent = { Icon(icon, null) },
        trailingContent = { Switch(checked = checked, onCheckedChange = null, enabled = enabled) },
        modifier = Modifier.toggleable(value = checked, enabled = enabled, role = Role.Switch, onValueChange = onChange),
        colors = transparent(),
    )
}

@Composable
internal fun ChoiceRow(title: String, options: List<Pair<Int, String>>, selected: Int, start: Dp = ROW_TEXT, onSelect: (Int) -> Unit) {
    Column(Modifier.padding(start = start, end = 16.dp, top = 8.dp, bottom = 8.dp)) {
        Text(title, style = MaterialTheme.typography.bodyLarge)
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.horizontalScroll(androidx.compose.foundation.rememberScrollState()),
        ) {
            options.forEach { (v, label) ->
                FilterChip(selected = selected == v, onClick = { onSelect(v) }, label = { Text(label) })
            }
        }
    }
}

@Composable
private fun HourPicker(hour: Int, onPick: (Int) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        TextButton(onClick = { open = true }) {
            Text("${hour}h", fontWeight = FontWeight.Bold)
            Icon(Icons.Default.ArrowDropDown, null)
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            (0..23).forEach { h ->
                DropdownMenuItem(text = { Text("${h}h") }, onClick = { onPick(h); open = false })
            }
        }
    }
}

@Composable
private fun CredentialsDialog(
    initialUser: String, locked: Boolean, busy: Boolean, error: String?, onDismiss: () -> Unit, onSave: (String, String) -> Unit,
) {
    var user by remember { mutableStateOf(initialUser) }
    var pass by remember { mutableStateOf("") }
    var show by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        properties = androidx.compose.ui.window.DialogProperties(
            securePolicy = if (show || locked) androidx.compose.ui.window.SecureFlagPolicy.SecureOn else androidx.compose.ui.window.SecureFlagPolicy.Inherit,
        ),
        title = { Text("Identifiants de l'université") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = user, onValueChange = { user = it }, singleLine = true, enabled = !busy,
                    label = { Text("Identifiant ou email") }, modifier = Modifier.fillMaxWidth(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                )
                OutlinedTextField(
                    value = pass, onValueChange = { pass = it }, singleLine = true, enabled = !busy, isError = error != null,
                    label = { Text("Mot de passe") }, modifier = Modifier.fillMaxWidth(),
                    supportingText = error?.let { { Text(it, Modifier.semantics { liveRegion = LiveRegionMode.Polite }) } },
                    visualTransformation = if (show) VisualTransformation.None else PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    trailingIcon = {
                        IconButton(onClick = { show = !show }) {
                            Icon(painterResource(if (show) R.drawable.ic_visibility_off else R.drawable.ic_visibility), if (show) "Masquer" else "Afficher")
                        }
                    },
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Lock, null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.width(8.dp))
                    Text(
                        "Chiffrés avec le coffre-fort du téléphone, envoyés uniquement aux pages de connexion de l'université.",
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onSave(user, pass) }, enabled = !busy && user.isNotBlank() && pass.isNotEmpty()) {
                Text(if (busy) "Vérification…" else "Enregistrer")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Annuler") } },
    )
}
