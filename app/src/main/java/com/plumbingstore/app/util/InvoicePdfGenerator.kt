package com.plumbingstore.app.util

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.pdf.PdfDocument
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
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

enum class InvoicePrintMode(val documentTitle: String, val filePrefix: String) {
    INVOICE_ONLY("فاتورة مبيعات", "SalesInvoice"),
    WITHDRAWALS_ONLY("السحب", "Withdrawals"),
    RETURNS_ONLY("المرتجع", "Returns"),
    FULL_SETTLEMENT("تصفية الفاتورة", "Settlement")
}

object InvoicePdfGenerator {

    private const val PAGE_W = 595
    private const val PAGE_H = 842
    private const val MARGIN_X = 32f

    private val NAVY = Color.parseColor("#13243C")
    private val ROYAL_BLUE = Color.parseColor("#0B5AA8")
    private val LIGHT_BLUE = Color.parseColor("#1D73C8")
    private val ACCENT_GRAY = Color.parseColor("#E6EBF1")
    private val ROW_ALT = Color.parseColor("#F4F7FA")
    private val BORDER_COLOR = Color.parseColor("#CBD5E1")
    private val TEXT_DARK = Color.parseColor("#0F172A")
    private val TEXT_MUTED = Color.parseColor("#475569")
    private val RED_ACCENT = Color.parseColor("#B91C1C")

    fun generateInvoicePdf(
        context: Context,
        invoiceWithItems: InvoiceWithItems,
        mode: InvoicePrintMode = InvoicePrintMode.FULL_SETTLEMENT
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
            val file = File(outDir, "${mode.filePrefix}_${labelId}_${System.currentTimeMillis()}.pdf")

            val document = PdfDocument()
            var pageNumber = 1
            var page = document.startPage(PdfDocument.PageInfo.Builder(PAGE_W, PAGE_H, pageNumber).create())
            var canvas = page.canvas

            val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                textSize = 24f
                isFakeBoldText = true
                textAlign = Paint.Align.RIGHT
            }
            val metaBoldPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = TEXT_DARK
                textSize = 11.5f
                isFakeBoldText = true
                textAlign = Paint.Align.RIGHT
            }
            val metaNormalPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = TEXT_MUTED
                textSize = 11f
                textAlign = Paint.Align.RIGHT
            }
            val sectionHeaderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = NAVY
                textSize = 13f
                isFakeBoldText = true
                textAlign = Paint.Align.RIGHT
            }
            val thPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                textSize = 11f
                isFakeBoldText = true
                textAlign = Paint.Align.CENTER
            }
            val cellCenterPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = TEXT_DARK
                textSize = 10.5f
                textAlign = Paint.Align.CENTER
            }
            val cellRightPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = TEXT_DARK
                textSize = 10.5f
                textAlign = Paint.Align.RIGHT
            }
            val totalLabelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                textSize = 12f
                isFakeBoldText = true
                textAlign = Paint.Align.CENTER
            }
            val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = BORDER_COLOR
                style = Paint.Style.STROKE
                strokeWidth = 0.8f
            }

            fun drawHeaderBanner(c: Canvas, title: String) {
                // Top light accent stripe
                c.drawRect(0f, 36f, PAGE_W.toFloat(), 48f, Paint().apply { color = ACCENT_GRAY })

                // Left Royal Blue bar
                c.drawRect(0f, 0f, 240f, 36f, Paint().apply { color = ROYAL_BLUE })

                // Slanted lighter blue stripe
                val slantLight = Path().apply {
                    moveTo(232f, 0f)
                    lineTo(260f, 0f)
                    lineTo(298f, 64f)
                    lineTo(270f, 64f)
                    close()
                }
                c.drawPath(slantLight, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = LIGHT_BLUE })

                // Slanted dark blue stripe
                val slantMid = Path().apply {
                    moveTo(260f, 0f)
                    lineTo(286f, 0f)
                    lineTo(324f, 64f)
                    lineTo(298f, 64f)
                    close()
                }
                c.drawPath(slantMid, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = ROYAL_BLUE })

                // Right Navy main title block with slanted left edge
                val navyPath = Path().apply {
                    moveTo(284f, 0f)
                    lineTo(PAGE_W.toFloat(), 0f)
                    lineTo(PAGE_W.toFloat(), 74f)
                    lineTo(328f, 74f)
                    close()
                }
                c.drawPath(navyPath, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = NAVY })

                // Title text inside Navy block
                c.drawText(title, PAGE_W - 30f, 48f, titlePaint)
            }

            fun drawFooterBar(c: Canvas) {
                val h = PAGE_H.toFloat()
                // Thin blue line above footer
                c.drawRect(0f, h - 22f, PAGE_W.toFloat(), h - 19f, Paint().apply { color = ROYAL_BLUE })
                // Bottom royal blue left half
                c.drawRect(0f, h - 14f, 295f, h, Paint().apply { color = ROYAL_BLUE })
                // Bottom navy right half with slanted join
                val navyFoot = Path().apply {
                    moveTo(298f, h - 14f)
                    lineTo(PAGE_W.toFloat(), h - 14f)
                    lineTo(PAGE_W.toFloat(), h)
                    lineTo(286f, h)
                    close()
                }
                c.drawPath(navyFoot, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = NAVY })
            }

            drawHeaderBanner(canvas, mode.documentTitle)
            drawFooterBar(canvas)

            var y = 104f
            val rightX = PAGE_W - MARGIN_X
            val leftColX = 270f

            val invNum = if (invoiceWithItems.invoice.id > 0L) invoiceWithItems.invoice.id.toString() else "جديدة"
            val dateStr = SimpleDateFormat("yyyy/MM/dd", Locale.ENGLISH).format(Date(invoiceWithItems.invoice.createdAt))
            val customer = invoiceWithItems.invoice.customerName?.ifBlank { "........................" } ?: "........................"
            val phone = invoiceWithItems.invoice.customerPhone?.ifBlank { "........................" } ?: "........................"

            // Metadata block (Right: Invoice # & Date | Left: Customer & Phone)
            canvas.drawText("رقم الفاتورة: $invNum", rightX, y, metaBoldPaint)
            canvas.drawText("العميل: $customer", leftColX, y, metaBoldPaint)
            y += 22f
            canvas.drawText("التاريخ: $dateStr", rightX, y, metaNormalPaint)
            canvas.drawText("الهاتف: $phone", leftColX, y, metaNormalPaint)
            y += 24f

            fun newPageIfNeeded(requiredHeight: Float) {
                if (y + requiredHeight > PAGE_H - 44f) {
                    document.finishPage(page)
                    pageNumber++
                    page = document.startPage(PdfDocument.PageInfo.Builder(PAGE_W, PAGE_H, pageNumber).create())
                    canvas = page.canvas
                    drawHeaderBanner(canvas, mode.documentTitle)
                    drawFooterBar(canvas)
                    y = 98f
                }
            }

            // Table column boundaries (RTL from right to left):
            // Total width = 595 - 64 = 531
            // Cols: م (36) | اسم الصنف (255) | الكمية (70) | السعر (80) | الإجمالي (90)
            val xLeft = MARGIN_X // 32
            val xTotalEnd = xLeft + 90f // 122
            val xPriceEnd = xTotalEnd + 80f // 202
            val xQtyEnd = xPriceEnd + 70f // 272
            val xNameEnd = xQtyEnd + 255f // 527
            val xRight = xNameEnd + 36f // 563

            fun drawItemsTable(
                sectionTitle: String?,
                items: List<InvoiceItemEntity>,
                totalLabel: String,
                totalValue: BigDecimal,
                minRows: Int,
                headerColor: Int = ROYAL_BLUE
            ) {
                if (sectionTitle != null) {
                    newPageIfNeeded(58f)
                    canvas.drawText(sectionTitle, rightX, y, sectionHeaderPaint)
                    y += 12f
                } else {
                    newPageIfNeeded(44f)
                }

                // Table header
                val headerH = 26f
                canvas.drawRect(xLeft, y, xRight, y + headerH, Paint().apply { color = headerColor })
                val headerTextY = y + 17f
                canvas.drawText("الإجمالي", (xLeft + xTotalEnd) / 2f, headerTextY, thPaint)
                canvas.drawText("السعر", (xTotalEnd + xPriceEnd) / 2f, headerTextY, thPaint)
                canvas.drawText("الكمية", (xPriceEnd + xQtyEnd) / 2f, headerTextY, thPaint)
                canvas.drawText("اسم الصنف", (xQtyEnd + xNameEnd) / 2f, headerTextY, thPaint)
                canvas.drawText("م", (xNameEnd + xRight) / 2f, headerTextY, thPaint)

                // White vertical dividers in header
                val whiteDiv = Paint().apply { color = Color.WHITE.and(0x80FFFFFF.toInt()); strokeWidth = 0.8f }
                listOf(xTotalEnd, xPriceEnd, xQtyEnd, xNameEnd).forEach { vx ->
                    canvas.drawLine(vx, y, vx, y + headerH, whiteDiv)
                }
                y += headerH

                val rowCount = maxOf(items.size, minRows)
                val rowH = 24f
                for (idx in 0 until rowCount) {
                    newPageIfNeeded(rowH + 8f)
                    val bgColor = if (idx % 2 == 1) ROW_ALT else Color.WHITE
                    canvas.drawRect(xLeft, y, xRight, y + rowH, Paint().apply { color = bgColor })
                    canvas.drawRect(xLeft, y, xRight, y + rowH, borderPaint)
                    listOf(xTotalEnd, xPriceEnd, xQtyEnd, xNameEnd).forEach { vx ->
                        canvas.drawLine(vx, y, vx, y + rowH, borderPaint)
                    }

                    val textY = y + 16f
                    val serial = String.format(Locale.ENGLISH, "%02d", idx + 1)
                    canvas.drawText(serial, (xNameEnd + xRight) / 2f, textY, cellCenterPaint)

                    if (idx < items.size) {
                        val item = items[idx]
                        val displayName = buildString {
                            append(item.productName)
                            if (!item.size.isNullOrBlank()) append(" (${item.size})")
                            if (!item.companyName.isNullOrBlank()) append(" - ${item.companyName}")
                        }.take(44)
                        canvas.drawText(displayName, xNameEnd - 8f, textY, cellRightPaint)
                        canvas.drawText(
                            PipeUnitRule.formatQuantityWithUnit(item.quantity, item.productName),
                            (xPriceEnd + xQtyEnd) / 2f,
                            textY,
                            cellCenterPaint
                        )
                        canvas.drawText(
                            item.unitFinalPrice.stripTrailingZeros().toPlainString(),
                            (xTotalEnd + xPriceEnd) / 2f,
                            textY,
                            cellCenterPaint
                        )
                        canvas.drawText(
                            item.lineTotal.stripTrailingZeros().toPlainString(),
                            (xLeft + xTotalEnd) / 2f,
                            textY,
                            cellCenterPaint
                        )
                    }
                    y += rowH
                }

                // Bottom-left Royal Blue Total box (exact match to template)
                newPageIfNeeded(34f)
                val totH = 26f
                canvas.drawRect(xLeft, y, xPriceEnd, y + totH, Paint().apply { color = headerColor })
                canvas.drawLine(xTotalEnd, y, xTotalEnd, y + totH, whiteDiv)
                canvas.drawText(totalLabel, (xTotalEnd + xPriceEnd) / 2f, y + 17f, totalLabelPaint)
                canvas.drawText(
                    "${totalValue.stripTrailingZeros().toPlainString()} ج.م",
                    (xLeft + xTotalEnd) / 2f,
                    y + 17f,
                    totalLabelPaint
                )
                y += totH + 16f
            }

            when (mode) {
                InvoicePrintMode.INVOICE_ONLY -> {
                    drawItemsTable(
                        sectionTitle = null,
                        items = invoiceWithItems.invoiceItems,
                        totalLabel = "الإجمالي",
                        totalValue = invoiceWithItems.invoiceTotal,
                        minRows = 12
                    )
                    if (invoiceWithItems.paidCapped > BigDecimal.ZERO) {
                        newPageIfNeeded(56f)
                        val boxTop = y - 6f
                        canvas.drawRect(xLeft, boxTop, xQtyEnd, boxTop + 48f, Paint().apply { color = ROW_ALT })
                        canvas.drawRect(xLeft, boxTop, xQtyEnd, boxTop + 48f, borderPaint)
                        canvas.drawText(
                            "المدفوع: ${invoiceWithItems.paidCapped.stripTrailingZeros().toPlainString()} ج.م",
                            xQtyEnd - 10f,
                            boxTop + 18f,
                            metaBoldPaint
                        )
                        canvas.drawText(
                            "الباقي من الفاتورة: ${invoiceWithItems.invoiceRemaining.stripTrailingZeros().toPlainString()} ج.م",
                            xQtyEnd - 10f,
                            boxTop + 38f,
                            metaBoldPaint
                        )
                        y = boxTop + 58f
                    }
                }

                InvoicePrintMode.WITHDRAWALS_ONLY -> {
                    drawItemsTable(
                        sectionTitle = null,
                        items = invoiceWithItems.withdrawalItems,
                        totalLabel = "إجمالي السحب",
                        totalValue = invoiceWithItems.withdrawalsTotal,
                        minRows = 12
                    )
                }

                InvoicePrintMode.RETURNS_ONLY -> {
                    drawItemsTable(
                        sectionTitle = null,
                        items = invoiceWithItems.returnItems,
                        totalLabel = "إجمالي المرتجع",
                        totalValue = invoiceWithItems.returnsTotal,
                        minRows = 12,
                        headerColor = RED_ACCENT
                    )
                }

                InvoicePrintMode.FULL_SETTLEMENT -> {
                    if (invoiceWithItems.invoiceItems.isNotEmpty()) {
                        drawItemsTable(
                            sectionTitle = "أولاً: بنود الفاتورة",
                            items = invoiceWithItems.invoiceItems,
                            totalLabel = "إجمالي الفاتورة",
                            totalValue = invoiceWithItems.invoiceTotal,
                            minRows = 1
                        )
                    }
                    if (invoiceWithItems.withdrawalItems.isNotEmpty()) {
                        drawItemsTable(
                            sectionTitle = "ثانياً: المسحوبات الإضافية",
                            items = invoiceWithItems.withdrawalItems,
                            totalLabel = "إجمالي السحب",
                            totalValue = invoiceWithItems.withdrawalsTotal,
                            minRows = 1
                        )
                    }
                    if (invoiceWithItems.returnItems.isNotEmpty()) {
                        drawItemsTable(
                            sectionTitle = "ثالثاً: المرتجعات",
                            items = invoiceWithItems.returnItems,
                            totalLabel = "إجمالي المرتجع",
                            totalValue = invoiceWithItems.returnsTotal,
                            minRows = 1,
                            headerColor = RED_ACCENT
                        )
                    }

                    // Final 4-step settlement summary box in matching Navy & Royal Blue design
                    newPageIfNeeded(148f)
                    val boxTop = y
                    val boxH = 126f
                    canvas.drawRect(xLeft, boxTop, xRight, boxTop + 26f, Paint().apply { color = NAVY })
                    canvas.drawText("ملخص تصفية الحساب", (xLeft + xRight) / 2f, boxTop + 17f, totalLabelPaint)

                    canvas.drawRect(xLeft, boxTop + 26f, xRight, boxTop + boxH, Paint().apply { color = ROW_ALT })
                    canvas.drawRect(xLeft, boxTop, xRight, boxTop + boxH, borderPaint)

                    val valPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        color = TEXT_DARK
                        textSize = 11.5f
                        isFakeBoldText = true
                        textAlign = Paint.Align.LEFT
                    }
                    var sy = boxTop + 46f
                    canvas.drawText("1. باقي الفاتورة (بعد المدفوع ${invoiceWithItems.paidCapped.stripTrailingZeros().toPlainString()} ج.م)", rightX - 10f, sy, metaBoldPaint)
                    canvas.drawText("${invoiceWithItems.invoiceRemaining.stripTrailingZeros().toPlainString()} ج.م", xLeft + 12f, sy, valPaint)
                    sy += 20f
                    canvas.drawText("2. المسحوبات الإضافية (+)", rightX - 10f, sy, metaBoldPaint)
                    canvas.drawText("+ ${invoiceWithItems.withdrawalsTotal.stripTrailingZeros().toPlainString()} ج.م", xLeft + 12f, sy, valPaint)
                    sy += 20f
                    canvas.drawText("3. يُخصم المرتجع (-)", rightX - 10f, sy, metaBoldPaint)
                    val redValPaint = Paint(valPaint).apply { color = RED_ACCENT }
                    canvas.drawText("- ${invoiceWithItems.returnsTotal.stripTrailingZeros().toPlainString()} ج.م", xLeft + 12f, sy, redValPaint)
                    sy += 12f

                    // Final bar
                    val bal = invoiceWithItems.finalSettlementBalance
                    val balLabel = when {
                        bal > BigDecimal.ZERO -> "الباقي النهائي (على العميل)"
                        bal < BigDecimal.ZERO -> "الباقي النهائي (فائض للعميل)"
                        else -> "الباقي النهائي (الحساب خالص)"
                    }
                    canvas.drawRect(xLeft, sy, xRight, boxTop + boxH, Paint().apply { color = ROYAL_BLUE })
                    val finalRightPaint = Paint(totalLabelPaint).apply { textAlign = Paint.Align.RIGHT }
                    val finalLeftPaint = Paint(totalLabelPaint).apply { textAlign = Paint.Align.LEFT; textSize = 13f }
                    canvas.drawText(balLabel, rightX - 12f, sy + 19f, finalRightPaint)
                    canvas.drawText("${bal.abs().stripTrailingZeros().toPlainString()} ج.م", xLeft + 12f, sy + 19f, finalLeftPaint)
                    y = boxTop + boxH + 14f
                }
            }

            document.finishPage(page)
            FileOutputStream(file).use { fos ->
                document.writeTo(fos)
            }
            document.close()
            file
        }
    }

    /**
     * يحوّل الفاتورة إلى صورة PNG عالية الجودة (غير قابلة للتعديل) للمشاركة المباشرة على واتساب.
     */
    fun generateInvoiceImage(
        context: Context,
        invoiceWithItems: InvoiceWithItems,
        mode: InvoicePrintMode = InvoicePrintMode.FULL_SETTLEMENT
    ): Result<File> {
        return runCatching {
            val pdfFile = generateInvoicePdf(context, invoiceWithItems, mode).getOrThrow()
            val outDir = File(context.cacheDir, "invoice_images").apply {
                if (!exists()) mkdirs()
            }
            val pngFile = File(outDir, "${mode.filePrefix}_${System.currentTimeMillis()}.png")

            val pfd = ParcelFileDescriptor.open(pdfFile, ParcelFileDescriptor.MODE_READ_ONLY)
            val renderer = PdfRenderer(pfd)
            try {
                val pageCount = renderer.pageCount.coerceAtLeast(1)
                val targetWidth = 1190
                val pageBitmaps = mutableListOf<Bitmap>()
                var totalHeight = 0

                for (i in 0 until pageCount) {
                    val page = renderer.openPage(i)
                    val targetHeight = (targetWidth.toFloat() * page.height / page.width).toInt()
                    val bmp = Bitmap.createBitmap(targetWidth, targetHeight, Bitmap.Config.ARGB_8888)
                    val c = Canvas(bmp)
                    c.drawColor(Color.WHITE)
                    page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_PRINT)
                    page.close()
                    pageBitmaps.add(bmp)
                    totalHeight += targetHeight
                }

                val finalBitmap = if (pageBitmaps.size == 1) {
                    pageBitmaps.first()
                } else {
                    val combined = Bitmap.createBitmap(targetWidth, totalHeight, Bitmap.Config.ARGB_8888)
                    val c = Canvas(combined)
                    c.drawColor(Color.WHITE)
                    var top = 0f
                    pageBitmaps.forEach { b ->
                        c.drawBitmap(b, 0f, top, null)
                        top += b.height
                        b.recycle()
                    }
                    combined
                }

                FileOutputStream(pngFile).use { fos ->
                    finalBitmap.compress(Bitmap.CompressFormat.PNG, 100, fos)
                }
                finalBitmap.recycle()
            } finally {
                renderer.close()
                pfd.close()
            }
            pngFile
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
