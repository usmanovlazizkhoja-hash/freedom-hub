package freedomhub.core

import android.content.SharedPreferences
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.core.content.edit
import java.security.GeneralSecurityException
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** Keeps the key of the node encrypted. The encryption key itself never leaves the phone's Keystore. */
class KeyBox(private val preferences: SharedPreferences) {
    fun read(): String = try {
        val saved = preferences.getString(NAME, null)?.let { Base64.decode(it, Base64.NO_WRAP) }
        if (saved == null) "" else {
            val cipher = Cipher.getInstance(KIND)
            cipher.init(Cipher.DECRYPT_MODE, secret(), GCMParameterSpec(128, saved, 0, IV))
            String(cipher.doFinal(saved, IV, saved.size - IV))
        }
    } catch (_: GeneralSecurityException) {
        ""
    } catch (_: IllegalArgumentException) {
        ""
    }

    /** An empty key removes the saved one. Returns false if the phone refused. */
    fun write(key: String): Boolean = try {
        val saved = if (key.isEmpty()) null else {
            val cipher = Cipher.getInstance(KIND)
            cipher.init(Cipher.ENCRYPT_MODE, secret())
            Base64.encodeToString(cipher.iv + cipher.doFinal(key.toByteArray()), Base64.NO_WRAP)
        }
        preferences.edit(commit = true) { putString(NAME, saved) }
        read() == key
    } catch (_: GeneralSecurityException) {
        false
    }

    private fun secret(): SecretKey {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (store.getKey(NAME, null) as? SecretKey)?.let { return it }
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").run {
            init(KeyGenParameterSpec.Builder(NAME, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .build())
            generateKey()
        }
    }

    private companion object {
        const val NAME = "node.key"
        const val KIND = "AES/GCM/NoPadding"
        const val IV = 12
    }
}
