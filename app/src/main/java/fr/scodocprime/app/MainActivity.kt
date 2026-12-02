package fr.scodocprime.app

import android.content.Intent
import android.os.Bundle
import android.os.SystemClock
import android.view.WindowManager
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.foundation.background
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import fr.scodocprime.app.ui.screenTexts
import fr.scodocprime.app.ui.legendary
import fr.scodocprime.app.ui.trackTouches
import androidx.compose.ui.unit.sp
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.ViewModelProvider
import fr.scodocprime.app.data.Prefs
import fr.scodocprime.app.ui.AppTheme
import fr.scodocprime.app.ui.Biometric
import fr.scodocprime.app.ui.LoginScreen
import fr.scodocprime.app.ui.MainScreen
import fr.scodocprime.app.ui.MainViewModel
import fr.scodocprime.app.ui.Screen
import fr.scodocprime.app.ui.Themes
import fr.scodocprime.app.work.Notifier

class MainActivity : FragmentActivity() {
    private lateinit var vm: MainViewModel
    private lateinit var prefs: Prefs
    private var locked by mutableStateOf(false)
    private var intro by mutableStateOf(false)
    private var authInProgress = false
    private var stoppedAt = 0L

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        Notifier.ensureChannels(this)
        prefs = Prefs(this)
        vm = ViewModelProvider(this)[MainViewModel::class.java]
        if (savedInstanceState == null) {
            locked = lockActive()
            intro = true
        }
        applySecure(prefs.lockEnabled)
        handleIntent(intent)

        setContent {
            val themeId = Themes.byId(vm.activeTheme).let { if (it.nsfw && !vm.nsfwEnabled) "auto" else it.id }
            AppTheme(vm.theme, themeId) {
                val nsfwActive = Themes.byId(themeId).nsfw
                LaunchedEffect(vm.lockEnabled, nsfwActive) { applySecure(vm.lockEnabled || nsfwActive) }
                val spec = fr.scodocprime.app.ui.LocalAppTheme.current
                val touch = androidx.compose.runtime.remember { fr.scodocprime.app.ui.TouchState() }
                val tilt = fr.scodocprime.app.ui.rememberTilt(spec.legendary && !locked)
                androidx.compose.runtime.CompositionLocalProvider(
                    fr.scodocprime.app.ui.LocalTouch provides touch,
                    fr.scodocprime.app.ui.LocalTilt provides tilt,
                ) {
                // Fond du thème + décor animé, puis l'appli par-dessus (à l'envers pour « Australie »).
                androidx.compose.foundation.layout.Box(
                    Modifier
                        .fillMaxSize()
                        .background(fr.scodocprime.app.ui.LocalRootBackground.current)
                        .graphicsLayer { rotationZ = if (spec.upsideDown && !locked) 180f else 0f },
                        .then(if (spec.legendary) Modifier.trackTouches(touch) else Modifier),
                ) {
                if (!locked) {
                    if (spec.userImages) fr.scodocprime.app.ui.UserImagesBackground(spec.id, Modifier.fillMaxSize())
                    fr.scodocprime.app.ui.LegendDecor(if (spec.legendary) spec.id else "") { fr.scodocprime.app.ui.ThemeDecoration(spec.deco) }
                }
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    if (locked) {
                        LockScreen()
                    } else {
                        when (vm.screen) {
                            Screen.Login -> LoginScreen(vm)
                            Screen.Main -> MainScreen(vm)
                        }
                    }
                }
                if (!locked && spec.legendary) fr.scodocprime.app.ui.LegendOverlay(spec.id)
                if (!locked) fr.scodocprime.app.ui.LegendSounds(spec.id, vm, androidx.compose.runtime.remember { ViewModelProvider(this@MainActivity)[fr.scodocprime.app.ui.OnlineViewModel::class.java] })
                if (!locked) fr.scodocprime.app.ui.FireOverlay(vm.fireMult)
                if (intro && !locked) fr.scodocprime.app.ui.IntroSplash { intro = false }
                }
                }
            }
        }
    }

    @androidx.compose.runtime.Composable
    private fun LockScreen() {
        LaunchedEffect(Unit) { unlock() }
        Column(
            Modifier.fillMaxSize().padding(32.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(fr.scodocprime.app.ui.LocalAppTheme.current.emoji, fontSize = 56.sp)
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

    private fun lockActive() = prefs.lockEnabled && Biometric.available(this)

    private fun unlock() {
        if (authInProgress) return
        if (!Biometric.available(this)) {
            // Plus de verrouillage d'écran sur le téléphone : on ne bloque pas l'accès.
            locked = false
            return
        }
        authInProgress = true
        Biometric.prompt(
            this, "Déverrouiller ScoDoc Prime",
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

    override fun onStop() {
        super.onStop()
        // Icône de l'appli assortie au thème : changée quand on quitte l'appli (évite une fermeture en pleine utilisation).
        runCatching { fr.scodocprime.app.ui.IconAliases.apply(this, vm.activeTheme) }
        if (!authInProgress && !isChangingConfigurations) stoppedAt = SystemClock.elapsedRealtime()
    }

    override fun onResume() {
        super.onResume()
        runCatching { ViewModelProvider(this)[fr.scodocprime.app.ui.OnlineViewModel::class.java].onResume() }
    }

    override fun onStart() {
        super.onStart()
        if (authInProgress || stoppedAt == 0L) return
        val away = SystemClock.elapsedRealtime() - stoppedAt
        if (lockActive() && away >= prefs.lockDelaySec * 1000L) locked = true
        stoppedAt = 0L
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIntent(intent)
    }

    private fun handleIntent(intent: Intent?) {
        if (intent?.getBooleanExtra(Notifier.EXTRA_OPEN_NEWS, false) == true) {
            vm.openNews()
            intent.removeExtra(Notifier.EXTRA_OPEN_NEWS)
        }
    }
}
