package com.plumbingstore.app.util

import android.content.Context
import android.content.Intent
import com.plumbingstore.app.data.local.InvoiceWithItems
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object ThermalReceiptPrinter {

    fun formatReceiptText(invoiceWithItems: InvoiceWithItems): String {
        val dateText = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US)
            .format(Date(invoiceWithItems.invoice.createdAt))

        return buildString {
            appendLine("================================")
            appendLine("   دليل السباكة والصحي")
            appendLine("   فاتورة #${invoiceWithItems.invoice.id}")
            appendLine("   $dateText")
            invoiceWithItems.invoice.customerName?.takeIf { it.isNotBlank() }?.let {
                appendLine("   العميل: $it")
            }
            appendLine("--------------------------------")
            for (item in invoiceWithItems.items) {
                val qty = item.quantity.toString().removeSuffix(".0")
                val unit = item.unitFinalPrice.stripTrailingZeros().toPlainString()
                val total = item.lineTotal.stripTrailingZeros().toPlainString()
                appendLine(item.productName)
                appendLine("  $qty x $unit = $total ج.م")
            }
            appendLine("--------------------------------")
            appendLine("الإجمالي: ${invoiceWithItems.invoice.totalAmount.stripTrailingZeros().toPlainString()} ج.م")
            appendLine("================================")
        }
    }

    fun shareToThermalPrinterApp(context: Context, invoiceWithItems: InvoiceWithItems) {
        val text = formatReceiptText(invoiceWithItems)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, text)
        }
        context.startActivity(Intent.createChooser(intent, "طباعة / مشاركة إيصال الفاتورة"))
    }
}
