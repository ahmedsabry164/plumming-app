package com.plumbingstore.app.util

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import androidx.core.content.FileProvider
import com.plumbingstore.app.data.local.AppDatabase
import kotlinx.coroutines.Dispatchers
import android.util.Base64
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

data class BackupSummary(
    val filesArchived: Int,
    val totalBytes: Long
)

data class RestoreSummary(
    val filesRestored: Int
)

data class LastBackupMeta(
    val timestampMillis: Long,
    val targetLabel: String,
    val sizeBytes: Long
)

object BackupRestoreManager {

    private const val PREFS_NAME = "plumbing_store_backup_prefs"
    private const val KEY_LAST_BACKUP_TIME = "last_backup_time"
    private const val KEY_LAST_BACKUP_TARGET = "last_backup_target"
        private const val KEY_LAST_BACKUP_SIZE = "last_backup_size"
    private const val KEY_DRIVE_SCRIPT_URL = "drive_script_url"
    const val DRIVE_SYNC_SECRET = "PlumbingStore_2026_DriveSync"

    private const val ZIP_DB_PREFIX = "database/"
    private const val ZIP_FILES_PREFIX = "files/"

    private val BACKUP_MEDIA_DIRS = listOf(
        FileStorageHelper.DIR_PRODUCT_IMAGES,
        FileStorageHelper.DIR_CATALOG_IMAGES,
        FileStorageHelper.DIR_CATALOG_PDFS,
        FileStorageHelper.DIR_INVOICE_EXPORTS
    )

    fun getLastBackupMeta(context: Context): LastBackupMeta? {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val time = prefs.getLong(KEY_LAST_BACKUP_TIME, 0L)
        if (time <= 0L) return null
        return LastBackupMeta(
            timestampMillis = time,
            targetLabel = prefs.getString(KEY_LAST_BACKUP_TARGET, "Google Drive").orEmpty(),
            sizeBytes = prefs.getLong(KEY_LAST_BACKUP_SIZE, 0L)
        )
    }

    private fun recordBackupMeta(context: Context, targetLabel: String, sizeBytes: Long) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putLong(KEY_LAST_BACKUP_TIME, System.currentTimeMillis())
            .putString(KEY_LAST_BACKUP_TARGET, targetLabel)
            .putLong(KEY_LAST_BACKUP_SIZE, sizeBytes)
            .apply()
    }

    suspend fun createBackupZip(
        context: Context,
        destinationUri: Uri
    ): Result<BackupSummary> = withContext(Dispatchers.IO) {
        runCatching {
            val dbFile = context.getDatabasePath(AppDatabase.DATABASE_NAME)
            if (!dbFile.exists()) {
                error("ملف قاعدة البيانات غير موجود حالياً.")
            }

            AppDatabase.getInstance(context).openHelper.writableDatabase.let { db ->
                if (db.isOpen) {
                    db.query("PRAGMA wal_checkpoint(FULL)").close()
                }
            }

            var archivedCount = 0
            var totalBytes = 0L

            context.contentResolver.openOutputStream(destinationUri)?.use { rawOut ->
                ZipOutputStream(BufferedOutputStream(rawOut)).use { zipOut ->
                    archivedCount++
                    totalBytes += addFileToZip(
                        file = dbFile,
                        entryName = "$ZIP_DB_PREFIX${AppDatabase.DATABASE_NAME}",
                        zipOut = zipOut
                    )

                    for (dirName in BACKUP_MEDIA_DIRS) {
                        val dir = File(context.filesDir, dirName)
                        if (dir.exists() && dir.isDirectory) {
                            dir.walkTopDown()
                                .filter { it.isFile }
                                .forEach { file ->
                                    val relativePath = file.relativeTo(context.filesDir).path
                                        .replace(File.separatorChar, '/')
                                    archivedCount++
                                    totalBytes += addFileToZip(
                                        file = file,
                                        entryName = "$ZIP_FILES_PREFIX$relativePath",
                                        zipOut = zipOut
                                    )
                                }
                        }
                    }
                }
            } ?: error("تعذر إنشاء ملف النسخة الاحتياطية في المسار المختار.")

            recordBackupMeta(context, "حفظ محلي / SAF", totalBytes)
            BackupSummary(
                filesArchived = archivedCount,
                totalBytes = totalBytes
            )
        }
    }

    suspend fun createShareableBackupZipFile(context: Context): Result<File> =
        withContext(Dispatchers.IO) {
            runCatching {
                val dbFile = context.getDatabasePath(AppDatabase.DATABASE_NAME)
                if (!dbFile.exists()) {
                    error("ملف قاعدة البيانات غير موجود حالياً.")
                }

                AppDatabase.getInstance(context).openHelper.writableDatabase.let { db ->
                    if (db.isOpen) {
                        db.query("PRAGMA wal_checkpoint(FULL)").close()
                    }
                }

                val outDir = File(context.cacheDir, "exports").apply {
                    if (!exists()) mkdirs()
                }
                val stamp = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date())
                val zipFile = File(outDir, "PlumbingStore_Backup_$stamp.zip")
                if (zipFile.exists()) zipFile.delete()

                ZipOutputStream(BufferedOutputStream(FileOutputStream(zipFile))).use { zipOut ->
                    addFileToZip(
                        file = dbFile,
                        entryName = "$ZIP_DB_PREFIX${AppDatabase.DATABASE_NAME}",
                        zipOut = zipOut
                    )
                    for (dirName in BACKUP_MEDIA_DIRS) {
                        val dir = File(context.filesDir, dirName)
                        if (dir.exists() && dir.isDirectory) {
                            dir.walkTopDown()
                                .filter { it.isFile }
                                .forEach { file ->
                                    val relativePath = file.relativeTo(context.filesDir).path
                                        .replace(File.separatorChar, '/')
                                    addFileToZip(
                                        file = file,
                                        entryName = "$ZIP_FILES_PREFIX$relativePath",
                                        zipOut = zipOut
                                    )
                                }
                        }
                    }
                }
                zipFile
            }
        }

    fun launchGoogleDriveUpload(context: Context, zipFile: File) {
        if (!zipFile.exists()) return
        recordBackupMeta(context, "Google Drive الشخصي", zipFile.length())

        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            zipFile
        )
        val baseIntent = Intent(Intent.ACTION_SEND).apply {
            type = "application/zip"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, zipFile.name)
            putExtra(Intent.EXTRA_TEXT, "نسخة احتياطية كاملة - تطبيق دليل السباكة والصحي")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }

        val drivePackage = "com.google.android.apps.docs"
        val targeted = Intent(baseIntent).apply { setPackage(drivePackage) }
        val resolved = context.packageManager.queryIntentActivities(
            targeted,
            PackageManager.MATCH_DEFAULT_ONLY
        )
        if (resolved.isNotEmpty()) {
            context.startActivity(targeted)
        } else {
            context.startActivity(Intent.createChooser(baseIntent, "رفع النسخة الاحتياطية على Google Drive"))
        }
    }

    suspend fun restoreBackupZip(
        context: Context,
        sourceUri: Uri
    ): Result<RestoreSummary> = withContext(Dispatchers.IO) {
        runCatching {
            val tempDir = File(context.cacheDir, "restore_staging_${System.currentTimeMillis()}")
            if (tempDir.exists()) tempDir.deleteRecursively()
            tempDir.mkdirs()

            try {
                var hasDatabaseFile = false
                var extractedCount = 0

                context.contentResolver.openInputStream(sourceUri)?.use { rawIn ->
                    ZipInputStream(BufferedInputStream(rawIn)).use { zipIn ->
                        var entry = zipIn.nextEntry
                        while (entry != null) {
                            val entryName = entry.name.replace('\\', '/')
                            if (!entry.isDirectory && isSafeEntryPath(entryName)) {
                                if (entryName == "$ZIP_DB_PREFIX${AppDatabase.DATABASE_NAME}") {
                                    hasDatabaseFile = true
                                }
                                val outFile = File(tempDir, entryName)
                                val canonicalTemp = tempDir.canonicalPath
                                val canonicalOut = outFile.canonicalPath
                                if (!canonicalOut.startsWith("$canonicalTemp${File.separator}")) {
                                    error("ملف النسخة الاحتياطية يحتوي على مسار غير آمن.")
                                }
                                outFile.parentFile?.mkdirs()
                                FileOutputStream(outFile).use { fos ->
                                    zipIn.copyTo(fos)
                                }
                                extractedCount++
                            }
                            zipIn.closeEntry()
                            entry = zipIn.nextEntry
                        }
                    }
                } ?: error("تعذر قراءة ملف النسخة الاحتياطية المختار.")

                if (!hasDatabaseFile) {
                    error("الملف المختار ليس نسخة احتياطية صالحة لتطبيق دليل السباكة والصحي.")
                }

                AppDatabase.closeAndReset()

                val targetDbFile = context.getDatabasePath(AppDatabase.DATABASE_NAME)
                targetDbFile.parentFile?.mkdirs()
                listOf("", "-journal", "-wal", "-shm").forEach { suffix ->
                    val oldFile = File("${targetDbFile.path}$suffix")
                    if (oldFile.exists()) oldFile.delete()
                }

                val stagedDbFile = File(tempDir, "$ZIP_DB_PREFIX${AppDatabase.DATABASE_NAME}")
                stagedDbFile.copyTo(targetDbFile, overwrite = true)

                for (dirName in BACKUP_MEDIA_DIRS) {
                    val targetMediaDir = File(context.filesDir, dirName)
                    if (targetMediaDir.exists()) {
                        targetMediaDir.deleteRecursively()
                    }
                    targetMediaDir.mkdirs()

                    val stagedMediaDir = File(tempDir, "$ZIP_FILES_PREFIX$dirName")
                    if (stagedMediaDir.exists() && stagedMediaDir.isDirectory) {
                        stagedMediaDir.copyRecursively(targetMediaDir, overwrite = true)
                    }
                }

                AppDatabase.getInstance(context)

                RestoreSummary(filesRestored = extractedCount)
            } finally {
                tempDir.deleteRecursively()
            }
        }
    }

    private fun addFileToZip(
        file: File,
        entryName: String,
        zipOut: ZipOutputStream
    ): Long {
        zipOut.putNextEntry(ZipEntry(entryName))
        FileInputStream(file).use { fis ->
            fis.copyTo(zipOut)
        }
        zipOut.closeEntry()
        return file.length()
    }

    private fun isSafeEntryPath(entryName: String): Boolean {
        if (entryName.isBlank() || entryName.startsWith("/") || entryName.contains("..")) {
            return false
        }
        return entryName.startsWith(ZIP_DB_PREFIX) || entryName.startsWith(ZIP_FILES_PREFIX)
    }

}
