package com.plumbingstore.app.util

import android.content.Context
import android.net.Uri
import android.webkit.MimeTypeMap
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

object FileStorageHelper {
    const val DIR_PRODUCT_IMAGES = "product_images"
    const val DIR_CATALOG_IMAGES = "catalog_images"
    const val DIR_CATALOG_PDFS = "catalog_pdfs"
    const val DIR_INVOICE_EXPORTS = "invoice_exports"

    fun copyUriToInternalStorage(
        context: Context,
        sourceUri: Uri,
        subDirectory: String,
        fallbackExtension: String = "jpg"
    ): String? {
        return runCatching {
            val targetDir = File(context.filesDir, subDirectory).apply {
                if (!exists()) mkdirs()
            }
            val mimeType = context.contentResolver.getType(sourceUri)
            val ext = MimeTypeMap.getSingleton()
                .getExtensionFromMimeType(mimeType)
                ?.takeIf { it.isNotBlank() }
                ?: fallbackExtension

            val destFile = File(targetDir, "${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(8)}.$ext")
            context.contentResolver.openInputStream(sourceUri)?.use { input ->
                FileOutputStream(destFile).use { output ->
                    input.copyTo(output)
                }
            } ?: return null

            destFile.absolutePath
        }.getOrNull()
    }

    fun deleteInternalFile(filePath: String?) {
        if (filePath.isNullOrBlank()) return
        runCatching {
            val file = File(filePath)
            if (file.exists() && file.isFile) {
                file.delete()
            }
        }
    }
}
