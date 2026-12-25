package fr.scodocprime.app.data

import android.os.SystemClock
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import java.security.KeyStoreException
import javax.crypto.BadPaddingException
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

data class Credentials(val user: String, val pass: String)

object Crypto {
    const val CREDS = "scodocprime_creds"
    const val DATA = "scodocprime_data"
    private const val TRANSFORM = "AES/GCM/NoPadding"

    private fun store() = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }

    private fun existing(alias: String): SecretKey? = store().getKey(alias, null) as? SecretKey

    @Synchronized
    private fun key(alias: String): SecretKey {
        repeat(3) {
            existing(alias)?.let { k -> return k }
            SystemClock.sleep(50)
        }
        val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        gen.init(
            KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build()
        )
        return gen.generateKey()
    }

    private fun <T> patient(action: () -> T): T {
        var tries = 0
        while (true) {
            try {
                return action()
            } catch (e: BadPaddingException) {
                throw e
            } catch (e: IllegalArgumentException) {
                throw e
            } catch (e: Exception) {
                if (++tries == 3) throw e
                SystemClock.sleep(50L * tries)
            }
        }
    }

    fun encrypt(plain: String, alias: String = CREDS, aad: String? = null): String = patient {
        val c = Cipher.getInstance(TRANSFORM)
        c.init(Cipher.ENCRYPT_MODE, key(alias))
        aad?.let { c.updateAAD(it.toByteArray(Charsets.UTF_8)) }
        val out = c.iv + c.doFinal(plain.toByteArray(Charsets.UTF_8))
        Base64.encodeToString(out, Base64.NO_WRAP)
    }

    fun decrypt(s: String, alias: String = CREDS, aad: String? = null): String? = runCatching { open(s, alias, aad) }.getOrNull()

    fun open(s: String, alias: String, aad: String?): String? = try {
        patient {
            val b = Base64.decode(s, Base64.NO_WRAP)
            val c = Cipher.getInstance(TRANSFORM)
            c.init(Cipher.DECRYPT_MODE, existing(alias) ?: throw KeyStoreException("clé absente"), GCMParameterSpec(128, b, 0, 12))
            aad?.let { c.updateAAD(it.toByteArray(Charsets.UTF_8)) }
            String(c.doFinal(b, 12, b.size - 12), Charsets.UTF_8)
        }
    } catch (_: BadPaddingException) {
        null
    } catch (_: IllegalArgumentException) {
        null
    }

    fun forget(alias: String) {
        runCatching { store().deleteEntry(alias) }
    }
}

class CredentialStore(private val prefs: Prefs) {
    fun has(): Boolean = prefs.credUser != null && prefs.credPass != null

    fun save(c: Credentials) {
        val user = Crypto.encrypt(c.user)
        val pass = Crypto.encrypt(c.pass)
        trust()
        prefs.credUser = user
        prefs.credPass = pass
    }

    fun trust() {
        prefs.credsRejected = false
        prefs.casFails = 0
        prefs.mailCredsRejected = false
        prefs.mailFails = 0
        prefs.mailTroubleNotified = false
    }

    fun user(): String? = prefs.credUser?.let { Crypto.decrypt(it) }

    fun load(): Credentials? {
        val u = prefs.credUser?.let { Crypto.decrypt(it) } ?: return null
        val p = prefs.credPass?.let { Crypto.decrypt(it) } ?: return null
        return Credentials(u, p)
    }

    fun clear() {
        prefs.credUser = null
        prefs.credPass = null
        trust()
    }

    fun forAutoLogin(): Credentials? = if (prefs.autoLogin) load() else null
}
