package com.plumbingstore.app.util

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import com.plumbingstore.app.data.local.CompanyEntity
import com.plumbingstore.app.data.local.ProductEntity
import com.plumbingstore.app.data.repository.ImportMode
import com.plumbingstore.app.data.repository.ImportProductRow
import com.plumbingstore.app.data.repository.ImportResultSummary
import com.plumbingstore.app.data.repository.StoreRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.math.BigDecimal

object CompanyFileTransferHelper {

    const val DRIVE_FOLDER_URL = "https://drive.google.com/drive/folders/16JV8ifkclaxHyXAaooxGZTpNIj0R6t4d"
    private const val PREFS_NAME = "drive_manual_prefs"
    private const val KEY_UPLOADED_NAMES = "uploaded_drive_filenames"

    fun openDriveDatabaseFolder(context: Context) {
        val driveIntent = Intent(Intent.ACTION_VIEW, Uri.parse(DRIVE_FOLDER_URL)).apply {
            setPackage("com.google.android.apps.docs")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val canOpenInDriveApp = context.packageManager.queryIntentActivities(
            driveIntent,
            PackageManager.MATCH_DEFAULT_ONLY
        ).isNotEmpty()
        if (canOpenInDriveApp) {
            context.startActivity(driveIntent)
        } else {
            val browserIntent = Intent(Intent.ACTION_VIEW, Uri.parse(DRIVE_FOLDER_URL)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(browserIntent)
        }
    }

    fun wasFileUploadedBefore(context: Context, fileName: String): Boolean {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val set = prefs.getStringSet(KEY_UPLOADED_NAMES, emptySet()).orEmpty()
        return set.contains(fileName.trim())
    }

    fun markFileUploaded(context: Context, fileName: String) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val updated = prefs.getStringSet(KEY_UPLOADED_NAMES, emptySet()).orEmpty().toMutableSet()
        updated.add(fileName.trim())
        prefs.edit().putStringSet(KEY_UPLOADED_NAMES, updated).apply()
    }

    fun buildCompanyFileName(companyName: String): String {
        val safe = companyName.trim().replace(Regex("[^\\p{L}\\p{N}_\\- ]"), "_")
        return "${safe}.plumbing"
    }

    suspend fun exportCompanyToPlumbingFile(
        context: Context,
        company: CompanyEntity,
        products: List<ProductEntity>,
        customFileName: String? = null
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val dir = File(context.cacheDir, "company_exports").apply {
                if (!exists()) mkdirs()
            }
            val fileName = customFileName?.trim()?.ifBlank { null } ?: buildCompanyFileName(company.name)
            val file = File(dir, fileName)

            val root = JSONObject().apply {
                put("format", "plumbing_company_v1")
                put("companyName", company.name)
                put("discount1", company.defaultDiscountPercent)
                put("discount2", company.secondDiscountPercent)
                val arr = JSONArray()
                products.forEach { p ->
                    arr.put(
                        JSONObject().apply {
                            put("name", p.name)
                            put("code", p.code.orEmpty())
                            put("size", p.size.orEmpty())
                            put("category", p.category.orEmpty())
                            put("listPrice", p.listPrice.toPlainString())
                            put("wholesalePrice", p.wholesalePrice?.toPlainString().orEmpty())
                        }
                    )
                }
                put("products", arr)
            }

            FileOutputStream(file).use { fos ->
                fos.write(root.toString(2).toByteArray(Charsets.UTF_8))
            }
            file
        }
    }

    suspend fun importCompanyFromPlumbingUri(
        context: Context,
        uri: Uri,
        repository: StoreRepository
    ): Result<Pair<String, ImportResultSummary>> = withContext(Dispatchers.IO) {
        runCatching {
            val raw = context.contentResolver.openInputStream(uri)?.use {
                it.bufferedReader(Charsets.UTF_8).readText()
            } ?: error("تعذر قراءة الملف المختار.")

            val root = JSONObject(raw)
            val companyName = root.optString("companyName").trim()
            if (companyName.isBlank()) error("ملف الشركة غير صالح (اسم الشركة مفقود).")

            val d1 = root.optDouble("discount1", 0.0)
            val d2 = root.optDouble("discount2", 0.0)
            val arr = root.optJSONArray("products") ?: JSONArray()

            val rows = mutableListOf<ImportProductRow>()
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val pName = obj.optString("name").trim()
                val price = obj.optString("listPrice").trim().toBigDecimalOrNull() ?: continue
                val wholesale = obj.optString("wholesalePrice").trim().toBigDecimalOrNull()
                rows.add(
                    ImportProductRow(
                        name = pName,
                        code = obj.optString("code").trim().ifBlank { null },
                        companyName = companyName,
                        size = obj.optString("size").trim().ifBlank { null },
                        listPrice = price,
                        wholesalePrice = wholesale,
                        category = obj.optString("category").trim().ifBlank { null }
                    )
                )
            }

            repository.saveCompanyDiscount(
                name = companyName,
                discountPercent = d1,
                secondDiscountPercent = d2
            )
            val summary = repository.importProducts(rows, ImportMode.UPDATE_EXISTING)
            companyName to summary
        }
    }
}
