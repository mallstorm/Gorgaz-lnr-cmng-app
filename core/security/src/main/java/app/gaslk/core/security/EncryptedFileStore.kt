package app.gaslk.core.security

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.CipherInputStream
import javax.crypto.CipherOutputStream
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** Binary AES-GCM storage for private cached documents such as PDF receipts. */
class EncryptedFileStore {
    private val alias = "gaslk_private_files_aes_v1"
    private val transformation = "AES/GCM/NoPadding"

    fun encrypt(source: File, target: File): File {
        target.parentFile?.mkdirs()
        val cipher = Cipher.getInstance(transformation).apply { init(Cipher.ENCRYPT_MODE, key()) }
        FileOutputStream(target).use { output ->
            val iv = cipher.iv
            require(iv.size <= 255)
            output.write(FILE_VERSION)
            output.write(iv.size)
            output.write(iv)
            CipherOutputStream(output, cipher).use { encrypted ->
                FileInputStream(source).use { input -> input.copyTo(encrypted, 64 * 1024) }
            }
        }
        return target
    }

    fun decrypt(source: File, target: File): File {
        target.parentFile?.mkdirs()
        FileInputStream(source).use { input ->
            val version = input.read()
            require(version == FILE_VERSION) { "Unsupported encrypted file version" }
            val ivSize = input.read()
            require(ivSize in 12..32)
            val iv = ByteArray(ivSize)
            require(input.read(iv) == ivSize)
            val cipher = Cipher.getInstance(transformation).apply {
                init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, iv))
            }
            CipherInputStream(input, cipher).use { clear ->
                FileOutputStream(target).use { output -> clear.copyTo(output, 64 * 1024) }
            }
        }
        return target
    }

    private fun key(): SecretKey {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (store.getKey(alias, null) as? SecretKey)?.let { return it }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        generator.init(
            KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setRandomizedEncryptionRequired(true)
                .build(),
        )
        return generator.generateKey()
    }

    private companion object { const val FILE_VERSION = 1 }
}
