package com.plumbingstore.app.util

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.pdf.PdfDocument
import androidx.core.content.FileProvider
import com.plumbingstore.app.data.local.InvoiceItemEntity
import com.plumbingstore.app.data.local.InvoiceWithItems
import com.plumbingstore.app.data.local.PipeUnitRule
import java.io.File
import java.io.FileOutputStream
import java.math.BigDecimal
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object InvoicePdfGenerator {

    fun generateInvoicePdf(
        context: Context,
        invoiceWithItems: InvoiceWithItems,
        includeSettlement: Boolean = true
    ): Result<File> {
        return runCatching {
            val outDir = File(context.filesDir, FileStorageHelper.DIR_INVOICE_EXPORTS).apply {
                if (!exists()) mkdirs()
            }
            val labelId = if (invoiceWithItems.invoice.id > 0L) {
                invoiceWithItems.invoice.id.toString()
            } else {
                "Draft_${System.currentTimeMillis() % 10000}"
            }
            val file = File(outDir, "Invoice_${labelId}_${System.currentTimeMillis()}.pdf")

            val document = PdfDocument()
            var pageNumber = 1
            var page = document.startPage(PdfDocument.PageInfo.Builder(595, 842, pageNumber).create())
            var canvas = page.canvas

            val tealPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#0D736E")
                textSize = 18f
                isFakeBoldText = true
                textAlign = Paint.Align.RIGHT
            }
            val sectionPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#09524F")
                textSize = 13f
                isFakeBoldText = true
                textAlign = Paint.Align.RIGHT
            }
            val headerBgPaint = Paint().apply {
                color = Color.parseColor("#E6F3F2")
            }
            val redHeaderBgPaint = Paint().apply {
                color = Color.parseColor("#FFEBEE")
            }
            val thPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#09524F")
                textSize = 11f
                isFakeBoldText = true
                textAlign = Paint.Align.RIGHT
            }
            val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#1A2424")
                textSize = 10.5f
                textAlign = Paint.Align.RIGHT
            }
            val mutedPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#5E6E6E")
                textSize = 10f
                textAlign = Paint.Align.RIGHT
            }
            val linePaint = Paint().apply {
                color = Color.parseColor("#DCE6E6")
                strokeWidth = 1f
            }

            val rightX = 555f
            val leftX = 40f
            var y = 44f

            fun ensureSpace(needed: Float) {
                if (y + needed > 800f) {
                    document.finishPage(page)
                    pageNumber++
                    page = document.startPage(PdfDocument.PageInfo.Builder(595, 842, pageNumber).create())
                    canvas = page.canvas
                    y = 44f
                }
            }

            fun drawFiveColumnHeader(isReturn: Boolean = false) {
                ensureSpace(30f)
                val bg = if (isReturn) redHeaderBgPaint else headerBgPaint
                thPaint.color = if (isReturn) Color.parseColor("#991B1B") else Color.parseColor("#09524F")
                canvas.drawRoundRect(RectF(leftX, y - 14f, rightX, y + 8f), 6f, 6f, bg)
                canvas.drawText("البند", 548f, y, thPaint)
                canvas.drawText("الشركة", 335f, y, thPaint)
                canvas.drawText("الكمية", 245f, y, thPaint)
                canvas.drawText("السعر", 175f, y, thPaint)
                canvas.drawText("الإجمالي", 105f, y, thPaint)
                y += 22f
            }

            fun drawFiveColumnRows(rows: List<InvoiceItemEntity>) {
                rows.forEach { item ->
                    ensureSpace(22f)
                    val title = buildString {
                        append(item.productName)
                        if (!item.size.isNullOrBlank()) append(" (${item.size})")
                    }.take(34)
                    val comp = (item.companyName ?: "—").take(14)
                    val qtyText = PipeUnitRule.formatQuantityWithUnit(item.quantity, item.productName)
                    canvas.drawText(title, 548f, y, bodyPaint)
                    canvas.drawText(comp, 335f, y, mutedPaint)
                    canvas.drawText(qtyText, 245f, y, bodyPaint)
                    canvas.drawText(item.unitFinalPrice.toPlainString(), 175f, y, mutedPaint)
                    canvas.drawText("${item.lineTotal.toPlainString()} ج.م", 105f, y, bodyPaint)
                    y += 8f
                    canvas.drawLine(leftX, y, rightX, y, linePaint)
                    y += 14f
                }
            }

            // Header
            canvas.drawText("دليل السباكة والصحي — فاتورة مبيعات", rightX, y, tealPaint)
            y += 22f
            val dateText = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US)
                .format(Date(invoiceWithItems.invoice.createdAt))
            canvas.drawText("رقم الفاتورة: #INV-$labelId   |   التاريخ: $dateText", rightX, y, mutedPaint)
            y += 16f
            invoiceWithItems.invoice.customerName?.takeIf { it.isNotBlank() }?.let {
                val phone = invoiceWithItems.invoice.customerPhone?.takeIf { p -> p.isNotBlank() }?.let { p -> "  |  هاتف: $p" }.orEmpty()
                val addr = invoiceWithItems.invoice.customerAddress?.takeIf { a -> a.isNotBlank() }?.let { a -> "  |  $a" }.orEmpty()
                canvas.drawText("العميل: $it$phone$addr", rightX, y, bodyPaint)
                y += 18f
            }
            y += 6f

            // Invoice Table
            drawFiveColumnHeader(isReturn = false)
            drawFiveColumnRows(invoiceWithItems.invoiceItems)

            ensureSpace(70f)
            y += 6f
            canvas.drawText("الإجمالي الكلي: ${invoiceWithItems.invoiceTotal.toPlainString()} ج.م", rightX, y, tealPaint)
            y += 18f
            canvas.drawText(
                "المدفوع (تنزيل): ${invoiceWithItems.paidCapped.toPlainString()} ج.م   |   الباقي من الفاتورة: ${invoiceWithItems.invoiceRemaining.toPlainString()} ج.م",
                rightX,
                y,
                bodyPaint
            )
            y += 24f

            // Withdrawals & Returns & Settlement if present
            if (includeSettlement && (invoiceWithItems.withdrawalItems.isNotEmpty() || invoiceWithItems.returnItems.isNotEmpty())) {
                if (invoiceWithItems.withdrawalItems.isNotEmpty()) {
                    ensureSpace(50f)
                    canvas.drawText("كشف السحب (${invoiceWithItems.withdrawalItems.size} بند)", rightX, y, sectionPaint)
                    y += 18f
                    drawFiveColumnHeader(isReturn = false)
                    drawFiveColumnRows(invoiceWithItems.withdrawalItems)
                    canvas.drawText("إجمالي السحب: ${invoiceWithItems.withdrawalsTotal.toPlainString()} ج.م", rightX, y, sectionPaint)
                    y += 22f
                }

                if (invoiceWithItems.returnItems.isNotEmpty()) {
                    ensureSpace(50f)
                    canvas.drawText("كشف المرتجع (${invoiceWithItems.returnItems.size} بند)", rightX, y, sectionPaint)
                    y += 18f
                    drawFiveColumnHeader(isReturn = true)
                    drawFiveColumnRows(invoiceWithItems.returnItems)
                    canvas.drawText("إجمالي المرتجع: ${invoiceWithItems.returnsTotal.toPlainString()} ج.م", rightX, y, sectionPaint)
                    y += 22f
                }

                ensureSpace(90f)
                canvas.drawLine(leftX, y, rightX, y, linePaint)
                y += 18f
                canvas.drawText("تصفية الحساب", rightX, y, tealPaint)
                y += 18f
                canvas.drawText("باقي الفاتورة: ${invoiceWithItems.invoiceRemaining.toPlainString()} ج.م", rightX, y, bodyPaint)
                y += 16f
                canvas.drawText("المسحوبات الإضافية (+): ${invoiceWithItems.withdrawalsTotal.toPlainString()} ج.م", rightX, y, bodyPaint)
                y += 16f
                canvas.drawText("يُخصم المرتجع (-): ${invoiceWithItems.returnsTotal.toPlainString()} ج.م", rightX, y, bodyPaint)
                y += 20f
                val bal = invoiceWithItems.finalSettlementBalance
                val balLabel = when {
                    bal > BigDecimal.ZERO -> "الباقي النهائي (على العميل): ${bal.toPlainString()} ج.م"
                    bal < BigDecimal.ZERO -> "فائض للعميل: ${bal.abs().toPlainString()} ج.م"
                    else -> "الحساب خالص: 0.00 ج.م"
                }
                canvas.drawText(balLabel, rightX, y, tealPaint)
                y += 24f
            }

            ensureSpace(24f)
            canvas.drawText("شكراً لك لتعاملك معنا", rightX, y, mutedPaint)

            document.finishPage(page)
            FileOutputStream(file).use { fos ->
                document.writeTo(fos)
            }
            document.close()
            file
        }
    }

    fun sharePdf(context: Context, pdfFile: File) {
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            pdfFile
        )
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "application/pdf"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, "مشاركة الفاتورة PDF"))
    }
}
