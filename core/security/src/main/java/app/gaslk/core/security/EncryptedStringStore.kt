package app.gaslk.core.security

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

class EncryptedStringStore(context: Context) {
    private val prefs = context.getSharedPreferences("gaslk_secure_v1", Context.MODE_PRIVATE)
    private val cipher = AndroidKeystoreCipher()

    fun put(key: String, value: String) {
        prefs.edit().putString(key, cipher.encrypt(value)).apply()
    }

    /**
     * Synchronous durable write for authentication/session material.
     *
     * A server session must be on disk before the network call that created it is allowed to
     * complete from the application's point of view. Otherwise a very fast task swipe/process
     * death can race SharedPreferences.apply() and make a valid PHP session disappear on the
     * next launch.
     */
    fun putDurable(key: String, value: String): Boolean =
        prefs.edit().putString(key, cipher.encrypt(value)).commit()

    fun get(key: String): String? = prefs.getString(key, null)?.let(cipher::decrypt)

    fun remove(key: String) {
        prefs.edit().remove(key).apply()
    }

    /** Synchronous counterpart used when invalidating persisted authentication state. */
    fun removeDurable(key: String): Boolean = prefs.edit().remove(key).commit()

    fun clear() {
        prefs.edit().clear().apply()
    }

    /** Encrypt arbitrary cached payloads before they are written to Room. */
    fun encryptValue(value: String): String = cipher.encrypt(value)

    /** Returns null if the device key changed or the ciphertext is corrupted. */
    fun decryptValue(value: String): String? = cipher.decrypt(value)
}

private class AndroidKeystoreCipher {
    private val alias = "gaslk_session_aes_v1"
    private val transformation = "AES/GCM/NoPadding"

    fun encrypt(plain: String): String {
        val c = Cipher.getInstance(transformation)
        c.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
        val encrypted = c.doFinal(plain.toByteArray(Charsets.UTF_8))
        return Base64.encodeToString(c.iv, Base64.NO_WRAP) + ":" +
            Base64.encodeToString(encrypted, Base64.NO_WRAP)
    }

    fun decrypt(payload: String): String? = runCatching {
        val parts = payload.split(':', limit = 2)
        require(parts.size == 2)
        val iv = Base64.decode(parts[0], Base64.NO_WRAP)
        val encrypted = Base64.decode(parts[1], Base64.NO_WRAP)
        val c = Cipher.getInstance(transformation)
        c.init(Cipher.DECRYPT_MODE, getOrCreateKey(), GCMParameterSpec(128, iv))
        c.doFinal(encrypted).toString(Charsets.UTF_8)
    }.getOrNull()

    private fun getOrCreateKey(): SecretKey {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (store.getKey(alias, null) as? SecretKey)?.let { return it }

        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        generator.init(
            KeyGenParameterSpec.Builder(
                alias,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setRandomizedEncryptionRequired(true)
                .build(),
        )
        return generator.generateKey()
    }
}
