package com.example.hardware

import android.content.Context
import android.net.Uri
import com.example.data.local.VienscoDatabase
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.security.SecureRandom
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class BackupRestoreManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val database: VienscoDatabase
) {
    companion object {
        private val MAGIC_HEADER = "VIENSCO_ENC_V1".toByteArray(Charsets.US_ASCII)
        private const val SALT_LEN = 16
        private const val IV_LEN = 12
        private const val PBKDF2_ITERATIONS = 100_000
        private const val DB_ENTRY_NAME = "database/viensco_mart.db"
        private const val IMAGES_ENTRY_PREFIX = "product_images/"
    }

    suspend fun exportBackupToUri(
        destinationUri: Uri,
        passphrase: String?
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            // Ensure pending SQLite writes are flushed cleanly before snapshot copy.
            database.openHelper.writableDatabase.query("PRAGMA wal_checkpoint(FULL)").use { }

            val dbFile = context.getDatabasePath(VienscoDatabase.DATABASE_NAME)
            if (!dbFile.exists()) {
                throw IllegalStateException("Database file not found yet.")
            }

            val zipBuffer = ByteArrayOutputStream()
            ZipOutputStream(zipBuffer).use { zos ->
                zos.putNextEntry(ZipEntry(DB_ENTRY_NAME))
                FileInputStream(dbFile).use { input ->
                    input.copyTo(zos)
                }
                zos.closeEntry()

                val imagesDir = File(context.filesDir, "product_images")
                if (imagesDir.exists() && imagesDir.isDirectory) {
                    imagesDir.listFiles()?.forEach { img ->
                        if (img.isFile) {
                            zos.putNextEntry(ZipEntry("$IMAGES_ENTRY_PREFIX${img.name}"))
                            FileInputStream(img).use { input ->
                                input.copyTo(zos)
                            }
                            zos.closeEntry()
                        }
                    }
                }
            }

            val rawBytes = zipBuffer.toByteArray()
            val payloadToWrite = if (!passphrase.isNullOrBlank()) {
                encryptPayload(rawBytes, passphrase)
            } else {
                rawBytes
            }

            context.contentResolver.openOutputStream(destinationUri)?.use { out ->
                out.write(payloadToWrite)
                out.flush()
            } ?: throw IllegalStateException("Cannot write to selected backup location.")
        }
    }

    suspend fun importBackupFromUri(
        sourceUri: Uri,
        passphrase: String?
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val fileBytes = context.contentResolver.openInputStream(sourceUri)?.use { input ->
                input.readBytes()
            } ?: throw IllegalStateException("Cannot read selected backup file.")

            val zipBytes = if (startsWithMagic(fileBytes)) {
                if (passphrase.isNullOrBlank()) {
                    throw IllegalArgumentException("This backup is encrypted. Enter the backup passphrase.")
                }
                decryptPayload(fileBytes, passphrase)
            } else {
                fileBytes
            }

            val stagingDir = File(context.cacheDir, "restore_staging_${System.currentTimeMillis()}")
            stagingDir.mkdirs()
            var stagedDbFile: File? = null
            val stagedImagesDir = File(stagingDir, "product_images").apply { mkdirs() }

            try {
                ZipInputStream(ByteArrayInputStream(zipBytes)).use { zis ->
                    var entry = zis.nextEntry
                    while (entry != null) {
                        if (!entry.isDirectory) {
                            val name = entry.name
                            when {
                                name == DB_ENTRY_NAME -> {
                                    val target = File(stagingDir, VienscoDatabase.DATABASE_NAME)
                                    FileOutputStream(target).use { out -> zis.copyTo(out) }
                                    stagedDbFile = target
                                }
                                name.startsWith(IMAGES_ENTRY_PREFIX) -> {
                                    val safeFileName = File(name).name
                                    if (safeFileName.isNotEmpty()) {
                                        val target = File(stagedImagesDir, safeFileName)
                                        FileOutputStream(target).use { out -> zis.copyTo(out) }
                                    }
                                }
                            }
                        }
                        zis.closeEntry()
                        entry = zis.nextEntry
                    }
                }

                val validDb = stagedDbFile
                    ?: throw IllegalArgumentException("Invalid backup archive: database file missing.")
                validateSqliteHeader(validDb)

                // Close Room cleanly before overwriting DB on disk.
                database.close()
                val liveDb = context.getDatabasePath(VienscoDatabase.DATABASE_NAME)
                liveDb.parentFile?.mkdirs()
                File(liveDb.absolutePath + "-wal").delete()
                File(liveDb.absolutePath + "-shm").delete()
                File(liveDb.absolutePath + "-journal").delete()
                validDb.copyTo(liveDb, overwrite = true)

                val liveImagesDir = File(context.filesDir, "product_images")
                if (liveImagesDir.exists()) {
                    liveImagesDir.deleteRecursively()
                }
                liveImagesDir.mkdirs()
                stagedImagesDir.listFiles()?.forEach { img ->
                    img.copyTo(File(liveImagesDir, img.name), overwrite = true)
                }
            } finally {
                stagingDir.deleteRecursively()
            }
            Unit
        }
    }

    private fun startsWithMagic(data: ByteArray): Boolean {
        if (data.size < MAGIC_HEADER.size) return false
        for (i in MAGIC_HEADER.indices) {
            if (data[i] != MAGIC_HEADER[i]) return false
        }
        return true
    }

    private fun validateSqliteHeader(file: File) {
        val header = ByteArray(16)
        FileInputStream(file).use { input ->
            val read = input.read(header)
            if (read < 16 || !String(header, 0, 15, Charsets.US_ASCII).startsWith("SQLite format 3")) {
                throw IllegalArgumentException("Backup database is corrupted or invalid.")
            }
        }
    }

    private fun deriveKey(passphrase: String, salt: ByteArray): SecretKeySpec {
        val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
        val spec = PBEKeySpec(passphrase.toCharArray(), salt, PBKDF2_ITERATIONS, 256)
        return SecretKeySpec(factory.generateSecret(spec).encoded, "AES")
    }

    private fun encryptPayload(plainBytes: ByteArray, passphrase: String): ByteArray {
        val random = SecureRandom()
        val salt = ByteArray(SALT_LEN).also(random::nextBytes)
        val iv = ByteArray(IV_LEN).also(random::nextBytes)
        val key = deriveKey(passphrase, salt)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(128, iv))
        val encrypted = cipher.doFinal(plainBytes)

        return ByteArrayOutputStream().apply {
            write(MAGIC_HEADER)
            write(salt)
            write(iv)
            write(encrypted)
        }.toByteArray()
    }

    private fun decryptPayload(payload: ByteArray, passphrase: String): ByteArray {
        val minLen = MAGIC_HEADER.size + SALT_LEN + IV_LEN + 16
        if (payload.size < minLen) {
            throw IllegalArgumentException("Encrypted backup is truncated or invalid.")
        }
        var offset = MAGIC_HEADER.size
        val salt = payload.copyOfRange(offset, offset + SALT_LEN)
        offset += SALT_LEN
        val iv = payload.copyOfRange(offset, offset + IV_LEN)
        offset += IV_LEN
        val ciphertext = payload.copyOfRange(offset, payload.size)

        val key = deriveKey(passphrase, salt)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, iv))
        return try {
            cipher.doFinal(ciphertext)
        } catch (e: Exception) {
            throw IllegalArgumentException("Incorrect backup passphrase or corrupted archive.", e)
        }
    }
}
