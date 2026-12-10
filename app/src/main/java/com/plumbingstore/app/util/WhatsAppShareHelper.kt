package com.plumbingstore.app.util

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import androidx.core.content.FileProvider
import com.plumbingstore.app.data.local.CompanyEntity
import com.plumbingstore.app.data.local.InvoiceWithItems
import com.plumbingstore.app.data.local.ProductEntity
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object WhatsAppShareHelper {

    private val WHATSAPP_PACKAGES = listOf("com.whatsapp", "com.whatsapp.w4b")

    fun shareTextToWhatsApp(
        context: Context,
        text: String,
        chooserTitle: String = "إرسال عبر واتساب"
    ) {
        val baseIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, text)
        }
        launchWithWhatsAppPriority(context, baseIntent, chooserTitle)
    }

    fun shareFileToWhatsApp(
        context: Context,
        file: File,
        mimeType: String,
        caption: String? = null,
        chooserTitle: String = "إرسال الملف عبر واتساب"
    ) {
        if (!file.exists()) return
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file
        )
        val baseIntent = Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            if (!caption.isNullOrBlank()) {
                putExtra(Intent.EXTRA_TEXT, caption)
            }
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        launchWithWhatsAppPriority(context, baseIntent, chooserTitle)
    }

    fun shareMultipleFilesToWhatsApp(
        context: Context,
        files: List<File>,
        mimeType: String,
        caption: String? = null,
        chooserTitle: String = "إرسال الملفات عبر واتساب"
    ) {
        val validFiles = files.filter { it.exists() }
        if (validFiles.isEmpty()) return
        if (validFiles.size == 1) {
            shareFileToWhatsApp(context, validFiles.first(), mimeType, caption, chooserTitle)
            return
        }

        val uris = ArrayList<Uri>(validFiles.size)
        for (file in validFiles) {
            uris.add(
                FileProvider.getUriForFile(
                    context,
                    "${context.packageName}.fileprovider",
                    file
                )
            )
        }

        val baseIntent = Intent(Intent.ACTION_SEND_MULTIPLE).apply {
            type = mimeType
            putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
            if (!caption.isNullOrBlank()) {
                putExtra(Intent.EXTRA_TEXT, caption)
            }
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        launchWithWhatsAppPriority(context, baseIntent, chooserTitle)
    }

    private fun launchWithWhatsAppPriority(
        context: Context,
        baseIntent: Intent,
        chooserTitle: String
    ) {
        val pm = context.packageManager
        for (pkg in WHATSAPP_PACKAGES) {
            val targeted = Intent(baseIntent).apply { setPackage(pkg) }
            val resolved = pm.queryIntentActivities(targeted, PackageManager.MATCH_DEFAULT_ONLY)
            if (resolved.isNotEmpty()) {
                context.startActivity(targeted)
                return
            }
        }
        context.startActivity(Intent.createChooser(baseIntent, chooserTitle))
    }

    fun formatInvoiceForWhatsApp(invoiceWithItems: InvoiceWithItems): String {
        val dateText = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US)
            .format(Date(invoiceWithItems.invoice.createdAt))
        val invLabel = if (invoiceWithItems.invoice.id > 0L) "#INV-${invoiceWithItems.invoice.id}" else "مسودة"

        return buildString {
            appendLine("*فاتورة مبيعات - دليل السباكة والصحي*")
            appendLine("رقم الفاتورة: $invLabel | التاريخ: $dateText")
            invoiceWithItems.invoice.customerName?.takeIf { it.isNotBlank() }?.let {
                appendLine("العميل: $it")
            }
            invoiceWithItems.invoice.customerPhone?.takeIf { it.isNotBlank() }?.let {
                appendLine("الهاتف: $it")
            }
            appendLine("----------------------")
            invoiceWithItems.invoiceItems.forEachIndexed { idx, item ->
                val qtyText = com.plumbingstore.app.data.local.PipeUnitRule.formatQuantityWithUnit(item.quantity, item.productName)
                val comp = item.companyName?.takeIf { it.isNotBlank() }?.let { " [$it]" }.orEmpty()
                val sz = item.size?.takeIf { it.isNotBlank() }?.let { " ($it)" }.orEmpty()
                appendLine("${idx + 1}. ${item.productName}$sz$comp — $qtyText × ${item.unitFinalPrice.toPlainString()} = ${item.lineTotal.toPlainString()} ج.م")
            }
            appendLine("----------------------")
            appendLine("*الإجمالي الكلي: ${invoiceWithItems.invoiceTotal.toPlainString()} ج.م*")
            appendLine("المدفوع: ${invoiceWithItems.paidCapped.toPlainString()} ج.م")
            appendLine("الباقي من الفاتورة: ${invoiceWithItems.invoiceRemaining.toPlainString()} ج.م")
            if (invoiceWithItems.withdrawalItems.isNotEmpty() || invoiceWithItems.returnItems.isNotEmpty()) {
                appendLine("----------------------")
                appendLine("*تصفية الحساب:*")
                appendLine("• باقي الفاتورة: ${invoiceWithItems.invoiceRemaining.toPlainString()} ج.م")
                appendLine("• المسحوبات الإضافية (+): ${invoiceWithItems.withdrawalsTotal.toPlainString()} ج.م")
                appendLine("• يُخصم المرتجع (-): ${invoiceWithItems.returnsTotal.toPlainString()} ج.م")
                appendLine("*الباقي النهائي: ${invoiceWithItems.finalSettlementBalance.toPlainString()} ج.م*")
            }
            appendLine("شكراً لك لتعاملك معنا")
        }
    }

    fun formatCompanyPriceListForWhatsApp(
        company: CompanyEntity,
        products: List<ProductEntity>
    ): String {
        return buildString {
            appendLine("*لستة أسعار: ${company.name}*")
            appendLine("نظام الخصم: ${company.formatDiscountBadge()}")
            appendLine("----------------------")
            products.forEachIndexed { idx, p ->
                val net = company.calculateNetPrice(p.listPrice).stripTrailingZeros().toPlainString()
                val list = p.listPrice.stripTrailingZeros().toPlainString()
                val sizePart = p.size?.takeIf { it.isNotBlank() }?.let { " [$it]" }.orEmpty()
                appendLine("${idx + 1}. ${p.name}$sizePart")
                if (company.effectiveDiscountPercent > 0.0) {
                    appendLine("   لستة: $list ج.م | صافي: *$net ج.م*")
                } else {
                    appendLine("   السعر: *$net ج.م*")
                }
            }
        }
    }

    fun exportCompanyPriceListCsv(
        context: Context,
        company: CompanyEntity,
        products: List<ProductEntity>
    ): Result<File> = runCatching {
        val exportDir = File(context.cacheDir, "exports").apply {
            if (!exists()) mkdirs()
        }
        val safeName = company.name.replace(Regex("[^\\p{L}\\p{N}_-]"), "_")
        val file = File(exportDir, "PriceList_${safeName}_${System.currentTimeMillis()}.csv")

        val csv = buildString {
            append('\uFEFF')
            appendLine("الكود,اسم الصنف,الشركة,المقاس,سعر اللستة,الخصم الأول %,الخصم الثاني %,السعر الصافي,سعر الجملة")
            for (p in products) {
                val net = company.calculateNetPrice(p.listPrice).stripTrailingZeros().toPlainString()
                val list = p.listPrice.stripTrailingZeros().toPlainString()
                val wholesale = p.wholesalePrice?.stripTrailingZeros()?.toPlainString().orEmpty()
                appendLine(
                    listOf(
                        escapeCsv(p.code.orEmpty()),
                        escapeCsv(p.name),
                        escapeCsv(company.name),
                        escapeCsv(p.size.orEmpty()),
                        list,
                        company.defaultDiscountPercent.toString(),
                        company.secondDiscountPercent.toString(),
                        net,
                        wholesale
                    ).joinToString(",")
                )
            }
        }

        FileOutputStream(file).use { fos ->
            fos.write(csv.toByteArray(Charsets.UTF_8))
        }
        file
    }

   private fun escapeCsv(value: String): String {
        return if (value.contains(',') || value.contains('"') || value.contains('\n')) {
            "\"" + value.replace("\"", "\"\"") + "\""
        } else {
            value
        }
    }
}
