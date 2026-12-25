package fr.scodocprime.app.ui

import android.content.Context
import android.content.ContextWrapper
import androidx.biometric.BiometricManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.WindowManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.platform.LocalContext
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_STRONG
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_WEAK
import androidx.biometric.BiometricManager.Authenticators.DEVICE_CREDENTIAL
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity

object Biometric {
    private val AUTH = if (Build.VERSION.SDK_INT in 26..29) BIOMETRIC_WEAK or DEVICE_CREDENTIAL else BIOMETRIC_STRONG or DEVICE_CREDENTIAL

    private const val ANSWER_MS = 2000L
    private var asking = false
    private var refused: (() -> Unit)? = null

    fun ifRefused(then: () -> Unit): Boolean {
        if (Build.VERSION.SDK_INT >= 30 || !asking) return false
        refused = then
        Handler(Looper.getMainLooper()).postDelayed({ if (refused === then) answered(ok = false) }, ANSWER_MS)
        return true
    }

    private fun answered(ok: Boolean) {
        val then = refused
        asking = false
        refused = null
        if (!ok) then?.invoke()
    }

    fun available(ctx: Context): Boolean =
        BiometricManager.from(ctx).canAuthenticate(AUTH) == BiometricManager.BIOMETRIC_SUCCESS

    fun prompt(
        activity: FragmentActivity,
        title: String,
        subtitle: String? = null,
        onError: (String) -> Unit = {},
        onSuccess: () -> Unit,
    ) {
        val prompt = BiometricPrompt(
            activity,
            ContextCompat.getMainExecutor(activity),
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    answered(ok = true)
                    onSuccess()
                }

                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                    answered(ok = false)
                    onError(errString.toString())
                }
            },
        )
        val info = BiometricPrompt.PromptInfo.Builder()
            .setTitle(title)
            .apply { if (subtitle != null) setSubtitle(subtitle) }
            .setAllowedAuthenticators(AUTH)
            .build()
        asking = true
        prompt.authenticate(info)
    }
}

@Composable
fun SecureWhile(on: Boolean, keep: Boolean = false) {
    val window = LocalContext.current.findActivity()?.window
    DisposableEffect(on, keep) {
        if (on) window?.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        onDispose { if (on && !keep) window?.clearFlags(WindowManager.LayoutParams.FLAG_SECURE) }
    }
}

fun Context.findActivity(): FragmentActivity? {
    var c: Context? = this
    while (c is ContextWrapper) {
        if (c is FragmentActivity) return c
        c = c.baseContext
    }
    return null
}
