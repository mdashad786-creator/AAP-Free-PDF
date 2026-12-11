package com.example.security

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.Closeable
import java.io.File
import java.security.KeyStore
import java.security.SecureRandom
import java.util.UUID
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

class PdfRendererSession internal constructor(
    private val pfd: ParcelFileDescriptor,
    private val renderer: PdfRenderer
) : Closeable {
    private val renderMutex = Mutex()
    private var closed = false

    val pageCount: Int get() = renderer.pageCount

    suspend fun renderPage(pageIndex: Int, targetWidthPx: Int): Bitmap = withContext(Dispatchers.IO) {
        renderMutex.withLock {
            check(!closed) { "PDF session closed" }
            val safeIndex = pageIndex.coerceIn(0, (renderer.pageCount - 1).coerceAtLeast(0))
            renderer.openPage(safeIndex).use { page ->
                val width = targetWidthPx.coerceIn(640, 2000)
                val height = ((page.height.toFloat() / page.width.toFloat()) * width)
                    .toInt()
                    .coerceAtLeast(100)
                val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
                bitmap.eraseColor(Color.WHITE)
                page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                bitmap
            }
        }
    }

    override fun close() {
        if (closed) return
        closed = true
        runCatching { renderer.close() }
        runCatching { pfd.close() }
    }
}

class SecureVaultStorage(context: Context) {
    private val appContext = context.applicationContext
    private val vaultDir = File(appContext.filesDir, VAULT_DIR_NAME).apply { mkdirs() }
    private val ephemeralDir = File(appContext.cacheDir, EPHEMERAL_DIR_NAME).apply { mkdirs() }
    private val keyRegex = Regex("^[a-zA-Z0-9_\\-]{8,64}$")

    init {
        purgeStaleEphemeralFiles()
    }

    fun purgeStaleEphemeralFiles() {
        ephemeralDir.listFiles()?.forEach { file ->
            runCatching { file.delete() }
        }
    }

    suspend fun storeEncryptedPdf(pdfBytes: ByteArray): Pair<String, Int> = withContext(Dispatchers.IO) {
        validatePdfBytes(pdfBytes)
        val pageCount = probePdfPageCount(pdfBytes)
        val key = UUID.randomUUID().toString()
        val encrypted = encrypt(pdfBytes)
        val target = resolveVaultFile(key)
        target.writeBytes(encrypted)
        key to pageCount
    }

    suspend fun replaceEncryptedPdf(oldKey: String, newPdfBytes: ByteArray): Pair<String, Int> =
        withContext(Dispatchers.IO) {
            val result = storeEncryptedPdf(newPdfBytes)
            deleteEncryptedPdf(oldKey)
            result
        }

    suspend fun deleteEncryptedPdf(vaultFileKey: String) = withContext(Dispatchers.IO) {
        if (!keyRegex.matches(vaultFileKey)) return@withContext
        val file = resolveVaultFile(vaultFileKey)
        if (file.exists()) {
            file.delete()
        }
    }

    suspend fun openEncryptedPdfRenderer(vaultFileKey: String): PdfRendererSession =
        withContext(Dispatchers.IO) {
            require(keyRegex.matches(vaultFileKey)) { "Invalid vault file key" }
            val encryptedFile = resolveVaultFile(vaultFileKey)
            require(encryptedFile.exists()) { "Encrypted PDF not found in vault" }
            val decryptedBytes = decrypt(encryptedFile.readBytes())

            val tempFile = File.createTempFile("v_", ".tmp", ephemeralDir)
            try {
                tempFile.writeBytes(decryptedBytes)
                val pfd = ParcelFileDescriptor.open(tempFile, ParcelFileDescriptor.MODE_READ_ONLY)
                // Immediately unlink temp file path so zero plaintext PDF remains discoverable on disk
                tempFile.delete()
                val renderer = PdfRenderer(pfd)
                PdfRendererSession(pfd, renderer)
            } catch (e: Exception) {
                tempFile.delete()
                throw e
            }
        }

    private fun validatePdfBytes(bytes: ByteArray) {
        require(bytes.isNotEmpty()) { "Selected PDF file is empty" }
        require(bytes.size <= MAX_PDF_BYTES) { "PDF exceeds maximum 30 MB vault limit" }
        val header = bytes.copyOfRange(0, minOf(bytes.size, 8)).toString(Charsets.US_ASCII)
        require(header.contains("%PDF-")) { "Invalid file format: expected a valid PDF document" }
    }

    private fun probePdfPageCount(bytes: ByteArray): Int {
        val tempFile = File.createTempFile("probe_", ".tmp", ephemeralDir)
        return try {
            tempFile.writeBytes(bytes)
            ParcelFileDescriptor.open(tempFile, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                tempFile.delete()
                PdfRenderer(pfd).use { renderer ->
                    require(renderer.pageCount > 0) { "PDF contains no readable pages" }
                    renderer.pageCount
                }
            }
        } finally {
            tempFile.delete()
        }
    }

    private fun resolveVaultFile(key: String): File {
        require(keyRegex.matches(key)) { "Unsafe vault key" }
        val candidate = File(vaultDir, "$key.enc")
        val baseCanonical = vaultDir.canonicalPath
        val targetCanonical = candidate.canonicalPath
        require(targetCanonical.startsWith(baseCanonical + File.separator)) {
            "Path traversal blocked"
        }
        return candidate
    }

    private fun getOrCreateMasterKey(): SecretKey {
        return try {
            val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
            val existing = keyStore.getKey(KEY_ALIAS, null) as? SecretKey
            if (existing != null) {
                existing
            } else {
                val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
                generator.init(
                    KeyGenParameterSpec.Builder(
                        KEY_ALIAS,
                        KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
                    )
                        .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                        .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                        .setKeySize(256)
                        .build()
                )
                generator.generateKey()
            }
        } catch (_: Exception) {
            getOrCreateFallbackKey()
        }
    }

    private fun getOrCreateFallbackKey(): SecretKey {
        val keyFile = File(vaultDir, ".fallback_master.key")
        return if (keyFile.exists()) {
            SecretKeySpec(keyFile.readBytes(), "AES")
        } else {
            val raw = ByteArray(32).also { SecureRandom().nextBytes(it) }
            keyFile.writeBytes(raw)
            SecretKeySpec(raw, "AES")
        }
    }

    private fun encrypt(plainBytes: ByteArray): ByteArray {
        val cipher = Cipher.getInstance(CIPHER_TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateMasterKey())
        val iv = cipher.iv
        val cipherText = cipher.doFinal(plainBytes)
        return byteArrayOf(iv.size.toByte()) + iv + cipherText
    }

    private fun decrypt(payload: ByteArray): ByteArray {
        require(payload.size > 16) { "Corrupted encrypted vault entry" }
        val ivLength = payload[0].toInt() and 0xFF
        val iv = payload.copyOfRange(1, 1 + ivLength)
        val cipherText = payload.copyOfRange(1 + ivLength, payload.size)
        val cipher = Cipher.getInstance(CIPHER_TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, getOrCreateMasterKey(), GCMParameterSpec(GCM_TAG_BITS, iv))
        return cipher.doFinal(cipherText)
    }

    companion object {
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val KEY_ALIAS = "SecureNotesVaultMasterKey"
        private const val CIPHER_TRANSFORMATION = "AES/GCM/NoPadding"
        private const val GCM_TAG_BITS = 128
        private const val VAULT_DIR_NAME = "secure_vault"
        private const val EPHEMERAL_DIR_NAME = "ephemeral_pdf"
        private const val MAX_PDF_BYTES = 30 * 1024 * 1024
    }
}
