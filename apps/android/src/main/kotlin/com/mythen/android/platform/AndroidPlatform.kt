package com.mythen.android.platform

import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import com.mythen.core.ProtectedStorage
import com.mythen.core.StorageReadResult
import java.io.File
import java.io.FileNotFoundException
import java.io.FileOutputStream
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.KeyStore
import java.security.KeyStoreException
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Android Keystore-backed AES-256-GCM storage for Mythen local state (SEC-005).
 *
 * Blob format: [12-byte GCM IV][ciphertext + 16-byte authentication tag].
 * Never falls back to plaintext storage when keystore or filesystem operations fail.
 */
class KeystoreProtectedStorage(
    private val context: Context
) : ProtectedStorage {

    private val lock = Any()

    override fun read(): StorageReadResult = readEncryptedFile(PRIMARY_FILE_NAME)

    override fun writeAtomic(bytes: ByteArray): Boolean =
        writeEncryptedFileAtomic(PRIMARY_FILE_NAME, PRIMARY_TEMP_FILE_NAME, bytes)

    override fun readBackup(): StorageReadResult = readEncryptedFile(BACKUP_FILE_NAME)

    override fun writeBackup(bytes: ByteArray): Boolean =
        writeEncryptedFileAtomic(BACKUP_FILE_NAME, BACKUP_TEMP_FILE_NAME, bytes)

    private fun readEncryptedFile(fileName: String): StorageReadResult = synchronized(lock) {
        val target = File(context.filesDir, fileName)
        if (!target.exists()) {
            return StorageReadResult.Missing
        }
        return try {
            if (!target.isFile) {
                return StorageReadResult.Unavailable("InvalidStorageEntry")
            }
            val blob = target.readBytes()
            val plaintext = decrypt(blob)
            StorageReadResult.Ok(plaintext)
        } catch (_: FileNotFoundException) {
            StorageReadResult.Missing
        } catch (e: Exception) {
            StorageReadResult.Unavailable(sanitizedErrorName(e))
        }
    }

    private fun writeEncryptedFileAtomic(
        targetFileName: String,
        tempFileName: String,
        plaintext: ByteArray
    ): Boolean = synchronized(lock) {
        val dir = context.filesDir
        val target = File(dir, targetFileName)
        val temp = File(dir, tempFileName)
        return try {
            if (!dir.exists() && !dir.mkdirs()) {
                return false
            }
            val blob = encrypt(plaintext)
            FileOutputStream(temp, false).use { out ->
                out.write(blob)
                out.flush()
                try {
                    out.fd.sync()
                } catch (_: Exception) {
                    // Best-effort fsync; atomic move still executes below.
                }
            }
            moveAtomically(temp, target)
            true
        } catch (_: Exception) {
            bestEffortDelete(temp)
            false
        }
    }

    private fun encrypt(plaintext: ByteArray): ByteArray {
        val key = getOrCreateKey()
        val cipher = Cipher.getInstance(CIPHER_TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, key)
        val iv = cipher.iv
        require(iv != null && iv.size == GCM_IV_LENGTH_BYTES) { "Invalid IV length" }
        val ciphertext = cipher.doFinal(plaintext)
        val blob = ByteArray(iv.size + ciphertext.size)
        System.arraycopy(iv, 0, blob, 0, iv.size)
        System.arraycopy(ciphertext, 0, blob, iv.size, ciphertext.size)
        return blob
    }

    private fun decrypt(blob: ByteArray): ByteArray {
        val minSize = GCM_IV_LENGTH_BYTES + GCM_TAG_LENGTH_BYTES
        require(blob.size >= minSize) { "Truncated encrypted blob" }
        val key = getExistingKey()
            ?: throw KeyStoreException("Missing keystore key")
        val iv = blob.copyOfRange(0, GCM_IV_LENGTH_BYTES)
        val ciphertext = blob.copyOfRange(GCM_IV_LENGTH_BYTES, blob.size)
        val cipher = Cipher.getInstance(CIPHER_TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_LENGTH_BITS, iv))
        return cipher.doFinal(ciphertext)
    }

    private fun getExistingKey(): SecretKey? {
        val keyStore = KeyStore.getInstance(KEYSTORE_PROVIDER).apply { load(null) }
        if (!keyStore.containsAlias(KEY_ALIAS)) {
            return null
        }
        val key = keyStore.getKey(KEY_ALIAS, null)
            ?: throw KeyStoreException("Null keystore entry")
        return key as? SecretKey ?: throw KeyStoreException("Unexpected key type")
    }

    private fun getOrCreateKey(): SecretKey {
        getExistingKey()?.let { return it }
        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(KEY_SIZE_BITS)
            .setRandomizedEncryptionRequired(true)
            .build()
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE_PROVIDER)
            .apply { init(spec) }
            .generateKey()
    }

    private fun moveAtomically(source: File, target: File) {
        val sourcePath = source.toPath()
        val targetPath = target.toPath()
        try {
            Files.move(
                sourcePath,
                targetPath,
                StandardCopyOption.REPLACE_EXISTING,
                StandardCopyOption.ATOMIC_MOVE
            )
        } catch (_: AtomicMoveNotSupportedException) {
            Files.move(
                sourcePath,
                targetPath,
                StandardCopyOption.REPLACE_EXISTING
            )
        }
    }

    private fun bestEffortDelete(file: File) {
        try {
            if (file.exists()) {
                file.delete()
            }
        } catch (_: Exception) {
            // Ignore cleanup failure; caller receives false.
        }
    }

    private fun sanitizedErrorName(error: Throwable): String {
        return error.javaClass.simpleName.ifBlank { "StorageError" }
    }

    companion object {
        private const val KEYSTORE_PROVIDER = "AndroidKeyStore"
        private const val KEY_ALIAS = "mythen.store.v1"
        private const val CIPHER_TRANSFORMATION = "AES/GCM/NoPadding"
        private const val GCM_IV_LENGTH_BYTES = 12
        private const val GCM_TAG_LENGTH_BITS = 128
        private const val GCM_TAG_LENGTH_BYTES = GCM_TAG_LENGTH_BITS / 8
        private const val KEY_SIZE_BITS = 256
        private const val PRIMARY_FILE_NAME = "mythen_state_v1.enc"
        private const val PRIMARY_TEMP_FILE_NAME = "mythen_state_v1.tmp"
        private const val BACKUP_FILE_NAME = "mythen_state_v1.bak"
        private const val BACKUP_TEMP_FILE_NAME = "mythen_state_v1.bak.tmp"
    }
}

/**
 * Helper for checking and invoking Android device credential verification (UI-10, SEC-005).
 */
object DeviceAuthHelper {

    fun isDeviceSecure(context: Context): Boolean {
        val keyguardManager =
            context.getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager ?: return false
        return keyguardManager.isDeviceSecure
    }

    @Suppress("DEPRECATION")
    fun createConfirmCredentialIntent(
        context: Context,
        title: String,
        description: String
    ): Intent? {
        val keyguardManager =
            context.getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager ?: return null
        if (!keyguardManager.isDeviceSecure) {
            return null
        }
        return keyguardManager.createConfirmDeviceCredentialIntent(title, description)
    }
}
