package fr.scodocprime.app

import android.content.Intent
import android.os.Bundle
import android.os.SystemClock
import android.view.WindowManager
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.ViewModelProvider
import fr.scodocprime.app.data.Prefs
import fr.scodocprime.app.ui.AppTheme
import fr.scodocprime.app.ui.Biometric
import fr.scodocprime.app.ui.LoginScreen
import fr.scodocprime.app.ui.MAX_LOCK_TRIES
import fr.scodocprime.app.ui.MainScreen
import fr.scodocprime.app.ui.MainViewModel
import fr.scodocprime.app.ui.Screen
import fr.scodocprime.app.ui.Themes
import fr.scodocprime.app.ui.legendary
import fr.scodocprime.app.ui.screenTexts
import fr.scodocprime.app.ui.tilts
import fr.scodocprime.app.ui.trackTouches
import fr.scodocprime.app.work.Notifier

class MainActivity : FragmentActivity() {
    private lateinit var vm: MainViewModel
    private lateinit var prefs: Prefs
    private var locked by mutableStateOf(false)
    private var intro by mutableStateOf(false)
    private var authInProgress = false
    private var lockAsks by androidx.compose.runtime.mutableIntStateOf(0)
    private var stoppedAt = 0L

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        Notifier.ensureChannels(this)
        prefs = Prefs(this)
        vm = ViewModelProvider(this)[MainViewModel::class.java]
        if (savedInstanceState == null) {
            locked = lockActive()
            intro = !locked
        } else {
            locked = lockActive() && savedInstanceState.getBoolean(KEY_LOCKED, true)
            stoppedAt = savedInstanceState.getLong(KEY_STOPPED_AT, 0L)
        }
        applySecure(prefs.lockEnabled)
        handleIntent(intent)

        setContent {
            val sites = androidx.compose.runtime.remember { fr.scodocprime.app.ui.site.SiteWebViews() }
            androidx.compose.runtime.DisposableEffect(Unit) { onDispose { sites.destroyAll() } }
            val kept = androidx.compose.runtime.saveable.rememberSaveableStateHolder()
            LaunchedEffect(vm.screen) {
                if (vm.screen != Screen.Login) return@LaunchedEffect
                sites.destroyAll()
                fr.scodocprime.app.ui.site.stopDownloads()
                kept.removeState(Screen.Main.name)
            }
            val themeId = Themes.byId(vm.activeTheme).id
            AppTheme(vm.theme, themeId) {
                LaunchedEffect(vm.lockEnabled) { applySecure(vm.lockEnabled) }
                val darkIcons = MaterialTheme.colorScheme.onBackground.luminance() < 0.5f
                LaunchedEffect(darkIcons, androidx.compose.ui.platform.LocalConfiguration.current.uiMode) {
                    enableEdgeToEdge()
                    androidx.core.view.WindowCompat.getInsetsController(window, window.decorView).apply {
                        isAppearanceLightStatusBars = darkIcons
                        isAppearanceLightNavigationBars = darkIcons
                    }
                }
                val spec = fr.scodocprime.app.ui.LocalAppTheme.current
                val touch = androidx.compose.runtime.remember { fr.scodocprime.app.ui.TouchState() }
                val allowed = fr.scodocprime.app.ui.rememberMotionAllowed()
                val motion = androidx.compose.runtime.remember { fr.scodocprime.app.ui.Motion { allowed.value && !vm.covered } }
                val tilt = fr.scodocprime.app.ui.rememberTilt(spec.tilts && !locked && allowed.value)
                androidx.compose.runtime.CompositionLocalProvider(
                    fr.scodocprime.app.ui.LocalTouch provides touch,
                    fr.scodocprime.app.ui.LocalTilt provides tilt,
                    fr.scodocprime.app.ui.LocalMotion provides motion,
                ) {
                androidx.compose.foundation.layout.Box(
                    Modifier
                        .fillMaxSize()
                        .background(fr.scodocprime.app.ui.LocalRootBackground.current)
                        .trackTouches(touch),
                ) {
                if (!locked) {
                    fr.scodocprime.app.ui.LegendDecor(if (spec.legendary) spec.id else "") { fr.scodocprime.app.ui.ThemeDecoration(spec.deco) }
                }
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    if (locked) {
                        LockScreen()
                    } else {
                        when (vm.screen) {
                            Screen.Login -> LoginScreen(vm)
                            Screen.Main -> kept.SaveableStateProvider(Screen.Main.name) { MainScreen(vm, sites) }
                        }
                    }
                }
                if (!locked && spec.legendary && !vm.covered) fr.scodocprime.app.ui.LegendOverlay(spec.id)
                if (intro && !locked) fr.scodocprime.app.ui.IntroSplash { intro = false }
                }
                }
            }
        }
    }

    @androidx.compose.runtime.Composable
    private fun LockScreen() {
        val canBio = androidx.compose.runtime.remember { Biometric.available(this) }
        if (!canBio) {
            LockFallback()
            return
        }
        LaunchedEffect(lockAsks) { unlock() }
        Column(
            Modifier.fillMaxSize().padding(32.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            fr.scodocprime.app.ui.ThemeMark(72.dp)
            Spacer(Modifier.height(16.dp))
            Icon(Icons.Default.Lock, null, Modifier.size(28.dp), tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.height(8.dp))
            Text(
                with(fr.scodocprime.app.ui.LocalAppTheme.current) { this.screenTexts.lockTitle },
                style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            )
            Spacer(Modifier.height(24.dp))
            Button(onClick = { unlock() }) { Text("Déverrouiller") }
        }
    }

    @androidx.compose.runtime.Composable
    private fun LockFallback() {
        var pass by androidx.compose.runtime.remember { mutableStateOf("") }
        var wrong by androidx.compose.runtime.remember { mutableStateOf(false) }
        var confirmWipe by androidx.compose.runtime.remember { mutableStateOf(false) }
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).safeDrawingPadding().imePadding().padding(32.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Icon(Icons.Default.Lock, null, Modifier.size(28.dp), tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.height(8.dp))
            Text("Blagnion est verrouillé", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(8.dp))
            Text(
                if (vm.canUnlockWithPassword) "Ton téléphone n'a plus de code de verrouillage. Retape ton mot de passe de l'université pour rouvrir l'appli."
                else "Ton téléphone n'a plus de code de verrouillage, et l'appli ne peut plus vérifier ton mot de passe. Tu peux effacer tes données et te reconnecter.",
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            )
            if (vm.canUnlockWithPassword) {
                Spacer(Modifier.height(16.dp))
                androidx.compose.material3.OutlinedTextField(
                    value = pass, onValueChange = { pass = it; wrong = false }, singleLine = true,
                    label = { Text("Mot de passe") },
                    isError = wrong,
                    supportingText = if (wrong) { { Text("Mot de passe incorrect, ${(MAX_LOCK_TRIES - vm.lockTries).let { if (it == 1) "1 essai restant" else "$it essais restants" }}") } } else null,
                    visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation(),
                    keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Password),
                )
                Spacer(Modifier.height(8.dp))
                Button(onClick = {
                    if (vm.unlockWithPassword(pass)) { pass = ""; locked = false } else wrong = true
                }, enabled = pass.isNotEmpty()) { Text("Rouvrir") }
            }
            Spacer(Modifier.height(16.dp))
            androidx.compose.material3.TextButton(onClick = { confirmWipe = true }) { Text("Effacer mes données et me déconnecter") }
        }
        if (confirmWipe) androidx.compose.material3.AlertDialog(
            onDismissRequest = { confirmWipe = false },
            title = { Text("Effacer tes données\u00A0?") },
            text = { Text("Tes notes, ton historique et tes identifiants enregistrés seront effacés de ce téléphone, et le verrouillage désactivé.") },
            confirmButton = { androidx.compose.material3.TextButton(onClick = { confirmWipe = false; vm.wipeFromLock(); locked = false }) { Text("Effacer") } },
            dismissButton = { androidx.compose.material3.TextButton(onClick = { confirmWipe = false }) { Text("Annuler") } },
        )
    }

    private fun lockActive() = prefs.lockEnabled

    private fun unlock() {
        if (authInProgress) return
        if (!Biometric.available(this)) return
        authInProgress = true
        Biometric.prompt(
            this, "Déverrouiller Blagnion",
            onError = { authInProgress = false },
        ) {
            authInProgress = false
            stoppedAt = 0L
            locked = false
        }
    }

    private fun applySecure(on: Boolean) {
        if (on) window.setFlags(WindowManager.LayoutParams.FLAG_SECURE, WindowManager.LayoutParams.FLAG_SECURE)
        else window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putBoolean(KEY_LOCKED, locked)
        outState.putLong(KEY_STOPPED_AT, if (stoppedAt == 0L && !isChangingConfigurations) SystemClock.elapsedRealtime() else stoppedAt)
    }

    override fun onStop() {
        super.onStop()
        if (!authInProgress && !isChangingConfigurations) stoppedAt = SystemClock.elapsedRealtime()
    }

    override fun onStart() {
        super.onStart()
        if (authInProgress) return
        if (locked) lockAsks++
        if (stoppedAt == 0L) return
        val away = SystemClock.elapsedRealtime() - stoppedAt
        if (lockActive() && away >= prefs.lockDelaySec * 1000L && !Biometric.ifRefused { locked = true }) locked = true
        stoppedAt = 0L
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIntent(intent)
    }

    private fun handleIntent(intent: Intent?) {
        val note = intent?.getStringExtra(Notifier.EXTRA_OPEN_NOTE)
        val sem = intent?.getStringExtra(Notifier.EXTRA_OPEN_SEM)
        if (note != null && sem != null) {
            vm.openNote(sem, note)
            intent?.removeExtra(Notifier.EXTRA_OPEN_NOTE)
        }
        if (intent?.getBooleanExtra(Notifier.EXTRA_OPEN_NEWS, false) == true) {
            vm.openNews()
            intent.removeExtra(Notifier.EXTRA_OPEN_NEWS)
        }
        if (intent?.getBooleanExtra(Notifier.EXTRA_OPEN_MAIL, false) == true) {
            vm.openMail()
            intent.removeExtra(Notifier.EXTRA_OPEN_MAIL)
        }
    }

    private companion object {
        const val KEY_LOCKED = "lock.locked"
        const val KEY_STOPPED_AT = "lock.stoppedAt"
    }
}
