package com.plumbingstore.app.util

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Xml
import com.plumbingstore.app.data.repository.ImportProductRow
import org.xmlpull.v1.XmlPullParser
import java.io.BufferedReader
import java.io.InputStream
import java.io.InputStreamReader
import java.math.BigDecimal
import java.util.zip.ZipInputStream

data class ParsedSpreadsheet(
    val fileName: String,
    val headers: List<String>,
    val rows: List<List<String>>,
    val previewRows: List<List<String>>
)

data class ColumnMapping(
    val nameColumnIndex: Int? = null,
    val listPriceColumnIndex: Int? = null,
    val codeColumnIndex: Int? = null,
    val companyColumnIndex: Int? = null,
    val sizeColumnIndex: Int? = null,
    val wholesalePriceColumnIndex: Int? = null
) {
    val isValid: Boolean
        get() = nameColumnIndex != null && listPriceColumnIndex != null
}

object SpreadsheetImporter {

    fun parseUri(context: Context, uri: Uri): Result<ParsedSpreadsheet> {
        return runCatching {
            val fileName = resolveFileName(context, uri)
            val lowerName = fileName.lowercase()
            val mimeType = context.contentResolver.getType(uri)?.lowercase().orEmpty()

            val allRows = context.contentResolver.openInputStream(uri)?.use { inputStream ->
                when {
                    lowerName.endsWith(".xlsx") ||
                        mimeType.contains("spreadsheetml") ||
                        mimeType.contains("excel") -> parseXlsx(inputStream)

                    lowerName.endsWith(".csv") ||
                        mimeType.contains("csv") ||
                        mimeType.contains("text/") -> parseCsv(inputStream)

                    else -> {
                        val bytes = inputStream.readBytes()
                        if (bytes.size >= 2 && bytes[0] == 'P'.code.toByte() && bytes[1] == 'K'.code.toByte()) {
                            parseXlsx(bytes.inputStream())
                        } else {
                            parseCsv(bytes.inputStream())
                        }
                    }
                }
            } ?: error("تعذر فتح الملف المختار.")

            val nonEmptyRows = allRows.filter { row -> row.any { it.isNotBlank() } }
            if (nonEmptyRows.isEmpty()) {
                error("الملف فارغ ولا يحتوي على بيانات.")
            }

            val maxColumns = nonEmptyRows.maxOf { it.size }
            val normalizedRows = nonEmptyRows.map { row ->
                if (row.size < maxColumns) {
                    row + List(maxColumns - row.size) { "" }
                } else {
                    row
                }
            }

            val rawHeaders = normalizedRows.first()
            val headers = rawHeaders.mapIndexed { index, value ->
                value.trim().ifBlank { "عمود ${index + 1}" }
            }
            val dataRows = if (normalizedRows.size > 1) normalizedRows.drop(1) else emptyList()

            ParsedSpreadsheet(
                fileName = fileName,
                headers = headers,
                rows = dataRows,
                previewRows = dataRows.take(5)
            )
        }
    }

    fun suggestColumnMapping(headers: List<String>): ColumnMapping {
        var nameIdx: Int? = null
        var listPriceIdx: Int? = null
        var codeIdx: Int? = null
        var companyIdx: Int? = null
        var sizeIdx: Int? = null
        var wholesaleIdx: Int? = null

        headers.forEachIndexed { index, rawHeader ->
            val h = ArabicVoicePlumbingNormalizer.normalizeText(rawHeader)
            when {
                nameIdx == null && (
                    h.contains("اسم") || h.contains("صنف") || h.contains("بيان") ||
                        h.contains("منتج") || h.contains("وصف") || h.contains("name") || h.contains("item")
                    ) -> nameIdx = index

                wholesaleIdx == null && (
                    h.contains("جمل") || h.contains("شراء") || h.contains("تكلف") ||
                        h.contains("صافي") || h.contains("wholesale") || h.contains("net")
                    ) -> wholesaleIdx = index

                listPriceIdx == null && (
                    h.contains("لست") || h.contains("سعر") || h.contains("قائم") ||
                        h.contains("price") || h.contains("list")
                    ) -> listPriceIdx = index

                codeIdx == null && (
                    h.contains("كود") || h.contains("رقم") || h.contains("رمز") ||
                        h.contains("باركود") || h.contains("code") || h.contains("sku")
                    ) -> codeIdx = index

                companyIdx == null && (
                    h.contains("شرك") || h.contains("مارك") || h.contains("مصنع") ||
                        h.contains("براند") || h.contains("company") || h.contains("brand")
                    ) -> companyIdx = index

                sizeIdx == null && (
                    h.contains("مقاس") || h.contains("قطر") || h.contains("بوص") ||
                        h.contains("قياس") || h.contains("size")
                    ) -> sizeIdx = index
            }
        }

        return ColumnMapping(
            nameColumnIndex = nameIdx,
            listPriceColumnIndex = listPriceIdx,
            codeColumnIndex = codeIdx,
            companyColumnIndex = companyIdx,
            sizeColumnIndex = sizeIdx,
            wholesalePriceColumnIndex = wholesaleIdx
        )
    }

    fun mapToImportRows(
        spreadsheet: ParsedSpreadsheet,
        mapping: ColumnMapping,
        overrideCompanyName: String? = null
    ): List<ImportProductRow> {
        val nameCol = mapping.nameColumnIndex ?: return emptyList()
        val listPriceCol = mapping.listPriceColumnIndex ?: return emptyList()
        val cleanOverrideCompany = overrideCompanyName?.trim()?.ifBlank { null }

        return spreadsheet.rows.mapNotNull { row ->
            val name = row.getOrNull(nameCol)?.trim().orEmpty()
            val listPrice = parsePrice(row.getOrNull(listPriceCol))
            if (name.isBlank() || listPrice == null) {
                return@mapNotNull null
            }

            val code = mapping.codeColumnIndex?.let { row.getOrNull(it)?.trim()?.ifBlank { null } }
            val sheetCompany = mapping.companyColumnIndex?.let { row.getOrNull(it)?.trim()?.ifBlank { null } }
            val size = mapping.sizeColumnIndex?.let { row.getOrNull(it)?.trim()?.ifBlank { null } }
            val wholesalePrice = mapping.wholesalePriceColumnIndex?.let { parsePrice(row.getOrNull(it)) }

            ImportProductRow(
                name = name,
                code = code,
                companyName = cleanOverrideCompany ?: sheetCompany,
                size = size,
                listPrice = listPrice,
                wholesalePrice = wholesalePrice
            )
        }
    }

    fun parsePrice(raw: String?): BigDecimal? {
        if (raw.isNullOrBlank()) return null
        val normalized = ArabicVoicePlumbingNormalizer.normalizeDigits(raw)
            .replace("ج.م", "")
            .replace("جنيه", "")
            .replace("EGP", "", ignoreCase = true)
            .replace("٫", ".")
            .replace("٬", "")
            .replace(" ", "")
            .trim()

        if (normalized.isBlank()) return null

        val cleaned = when {
            normalized.contains(',') && normalized.contains('.') -> normalized.replace(",", "")
            normalized.count { it == ',' } == 1 && normalized.substringAfter(',').length <= 2 ->
                normalized.replace(',', '.')
            else -> normalized.replace(",", "")
        }.filter { it.isDigit() || it == '.' }

        if (cleaned.isBlank() || cleaned == ".") return null
        return cleaned.toBigDecimalOrNull()?.takeIf { it >= BigDecimal.ZERO }
    }

    private fun parseCsv(inputStream: InputStream): List<List<String>> {
        val reader = BufferedReader(InputStreamReader(inputStream, Charsets.UTF_8))
        val rawText = reader.readText().removePrefix("\uFEFF")
        if (rawText.isBlank()) return emptyList()

        val firstLine = rawText.lineSequence().firstOrNull { it.isNotBlank() }.orEmpty()
        val delimiter = detectDelimiter(firstLine)

        val rows = mutableListOf<List<String>>()
        val currentRow = mutableListOf<String>()
        val currentField = StringBuilder()
        var inQuotes = false
        var i = 0

        while (i < rawText.length) {
            val ch = rawText[i]
            when {
                ch == '"' -> {
                    if (inQuotes && i + 1 < rawText.length && rawText[i + 1] == '"') {
                        currentField.append('"')
                        i++
                    } else {
                        inQuotes = !inQuotes
                    }
                }
                ch == delimiter && !inQuotes -> {
                    currentRow.add(currentField.toString().trim())
                    currentField.clear()
                }
                (ch == '\n' || ch == '\r') && !inQuotes -> {
                    if (ch == '\r' && i + 1 < rawText.length && rawText[i + 1] == '\n') {
                        i++
                    }
                    currentRow.add(currentField.toString().trim())
                    currentField.clear()
                    rows.add(currentRow.toList())
                    currentRow.clear()
                }
                else -> currentField.append(ch)
            }
            i++
        }

        if (currentField.isNotEmpty() || currentRow.isNotEmpty()) {
            currentRow.add(currentField.toString().trim())
            rows.add(currentRow.toList())
        }

        return rows
    }

    private fun detectDelimiter(sampleLine: String): Char {
        var commaCount = 0
        var semicolonCount = 0
        var inQuotes = false
        for (ch in sampleLine) {
            when (ch) {
                '"' -> inQuotes = !inQuotes
                ',' -> if (!inQuotes) commaCount++
                ';' -> if (!inQuotes) semicolonCount++
            }
        }
        return if (semicolonCount > commaCount) ';' else ','
    }

    private fun parseXlsx(inputStream: InputStream): List<List<String>> {
        var sharedStringsBytes: ByteArray? = null
        var sheet1Bytes: ByteArray? = null
        var fallbackSheetBytes: ByteArray? = null

        ZipInputStream(inputStream).use { zip ->
            var entry = zip.nextEntry
            while (entry != null) {
                val name = entry.name
                when {
                    name.equals("xl/sharedStrings.xml", ignoreCase = true) -> {
                        sharedStringsBytes = zip.readBytes()
                    }
                    name.equals("xl/worksheets/sheet1.xml", ignoreCase = true) -> {
                        sheet1Bytes = zip.readBytes()
                    }
                    fallbackSheetBytes == null &&
                        name.startsWith("xl/worksheets/sheet", ignoreCase = true) &&
                        name.endsWith(".xml", ignoreCase = true) -> {
                        fallbackSheetBytes = zip.readBytes()
                    }
                }
                zip.closeEntry()
                entry = zip.nextEntry
            }
        }

        val targetSheetBytes = sheet1Bytes ?: fallbackSheetBytes
            ?: error("لم يتم العثور على ورقة بيانات صالحة داخل ملف Excel.")

        val sharedStrings = sharedStringsBytes?.let { parseSharedStrings(it) } ?: emptyList()
        return parseWorksheetXml(targetSheetBytes, sharedStrings)
    }

    private fun parseSharedStrings(xmlBytes: ByteArray): List<String> {
        val result = mutableListOf<String>()
        val parser = Xml.newPullParser()
        parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
        parser.setInput(xmlBytes.inputStream(), "UTF-8")

        var inSi = false
        var inText = false
        val currentText = StringBuilder()

        var eventType = parser.eventType
        while (eventType != XmlPullParser.END_DOCUMENT) {
            when (eventType) {
                XmlPullParser.START_TAG -> {
                    when (parser.name) {
                        "si" -> {
                            inSi = true
                            currentText.clear()
                        }
                        "t" -> if (inSi) inText = true
                    }
                }
                XmlPullParser.TEXT -> {
                    if (inSi && inText) {
                        currentText.append(parser.text.orEmpty())
                    }
                }
                XmlPullParser.END_TAG -> {
                    when (parser.name) {
                        "t" -> inText = false
                        "si" -> {
                            result.add(currentText.toString())
                            inSi = false
                        }
                    }
                }
            }
            eventType = parser.next()
        }
        return result
    }

    private fun parseWorksheetXml(
        xmlBytes: ByteArray,
        sharedStrings: List<String>
    ): List<List<String>> {
        val rows = mutableListOf<List<String>>()
        val parser = Xml.newPullParser()
        parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
        parser.setInput(xmlBytes.inputStream(), "UTF-8")

        var currentRowMap = mutableMapOf<Int, String>()
        var currentColIndex = -1
        var currentCellType: String? = null
        var inValueTag = false
        var inInlineTextTag = false
        val cellBuffer = StringBuilder()

        var eventType = parser.eventType
        while (eventType != XmlPullParser.END_DOCUMENT) {
            when (eventType) {
                XmlPullParser.START_TAG -> {
                    when (parser.name) {
                        "row" -> {
                            currentRowMap = mutableMapOf()
                        }
                        "c" -> {
                            val cellRef = parser.getAttributeValue(null, "r")
                            currentColIndex = if (!cellRef.isNullOrBlank()) {
                                columnLettersToIndex(cellRef)
                            } else {
                                (currentRowMap.keys.maxOrNull() ?: -1) + 1
                            }
                            currentCellType = parser.getAttributeValue(null, "t")
                            cellBuffer.clear()
                        }
                        "v" -> inValueTag = true
                        "t" -> if (currentCellType == "inlineStr") inInlineTextTag = true
                    }
                }
                XmlPullParser.TEXT -> {
                    if (inValueTag || inInlineTextTag) {
                        cellBuffer.append(parser.text.orEmpty())
                    }
                }
                XmlPullParser.END_TAG -> {
                    when (parser.name) {
                        "v" -> inValueTag = false
                        "t" -> inInlineTextTag = false
                        "c" -> {
                            if (currentColIndex >= 0) {
                                val rawVal = cellBuffer.toString().trim()
                                val finalVal = when (currentCellType) {
                                    "s" -> {
                                        val idx = rawVal.toIntOrNull()
                                        if (idx != null && idx in sharedStrings.indices) {
                                            sharedStrings[idx].trim()
                                        } else {
                                            ""
                                        }
                                    }
                                    "b" -> if (rawVal == "1") "TRUE" else "FALSE"
                                    else -> rawVal
                                }
                                currentRowMap[currentColIndex] = finalVal
                            }
                            currentColIndex = -1
                            currentCellType = null
                        }
                        "row" -> {
                            if (currentRowMap.isNotEmpty()) {
                                val maxCol = currentRowMap.keys.maxOrNull() ?: 0
                                val rowList = (0..maxCol).map { col ->
                                    currentRowMap[col].orEmpty()
                                }
                                rows.add(rowList)
                            }
                        }
                    }
                }
            }
            eventType = parser.next()
        }

        return rows
    }

    private fun columnLettersToIndex(cellRef: String): Int {
        var index = 0
        for (ch in cellRef) {
            if (ch.isLetter()) {
                index = index * 26 + (ch.uppercaseChar() - 'A' + 1)
            } else {
                break
            }
        }
        return (index - 1).coerceAtLeast(0)
    }

    private fun resolveFileName(context: Context, uri: Uri): String {
        context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
            val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (nameIdx >= 0 && cursor.moveToFirst()) {
                val name = cursor.getString(nameIdx)
                if (!name.isNullOrBlank()) return name
            }
        }
        return uri.lastPathSegment?.substringAfterLast('/') ?: "spreadsheet"
    }
}
