package com.plumbingstore.app.util

import java.util.concurrent.atomic.AtomicLong

data class QuickListDraftItem(
    val id: Long = QuickListParser.nextId(),
    val name: String = "",
    val size: String = "",
    val listPriceText: String = "",
    val wholesalePriceText: String = ""
)

object QuickListParser {

    private val idCounter = AtomicLong(1L)

    fun nextId(): Long = idCounter.getAndIncrement()

    fun parseInput(rawText: String): List<QuickListDraftItem> {
        val cleaned = ArabicVoicePlumbingNormalizer.normalizeDigits(rawText).trim()
        if (cleaned.isBlank()) return emptyList()

        val lines = cleaned
            .split('\n', ';', '؛')
            .map { it.trim() }
            .filter { it.isNotBlank() }

        return lines.mapNotNull { parseSingleLine(it) }
    }

    private fun parseSingleLine(line: String): QuickListDraftItem? {
        var working = line
            .replace("جنيه", " ")
            .replace("ج.م", " ")
            .replace("مصري", " ")
            .replace(Regex("\\s+"), " ")
            .trim()

        if (working.isBlank()) return null

        var wholesalePrice = ""
        var listPrice = ""

        val wholesaleRegex = Regex("(?:سعر\\s+)?(?:ال)?جمل[ةه]\\s*[:\\-]?\\s*(\\d+(?:[.,]\\d+)?)")
        wholesaleRegex.find(working)?.let { match ->
            wholesalePrice = match.groupValues[1].replace(',', '.')
            working = working.removeRange(match.range).trim()
        }

        val listRegex = Regex("(?:سعر\\s+)?(?:ال)?(?:قطع[ةه]|لست[ةه]|قطاعي)\\s*[:\\-]?\\s*(\\d+(?:[.,]\\d+)?)")
        listRegex.find(working)?.let { match ->
            listPrice = match.groupValues[1].replace(',', '.')
            working = working.removeRange(match.range).trim()
        }

        var size = ""
        val sizePatterns = listOf(
            Regex("(\\d+(?:[./]\\d+)?\\s*(?:ملي|مللي|مم|بوص[ةه]|سم|متر))"),
            Regex("((?:نص|نصف|ربع|تلات\\s*تربع|ثلاثة\\s*أرباع)\\s*بوص[ةه])")
        )
        for (pattern in sizePatterns) {
            val match = pattern.find(working)
            if (match != null) {
                size = match.groupValues[1].trim()
                working = working.removeRange(match.range).trim()
                break
            }
        }

        if (listPrice.isBlank() && wholesalePrice.isBlank()) {
            val twoPricesAtEnd = Regex("(\\d+(?:[.,]\\d+)?)\\s*[/\\-|،,\\s]+\\s*(\\d+(?:[.,]\\d+)?)\\s*$")
            val singlePriceAtEnd = Regex("(?:بـ?\\s*)?(\\d+(?:[.,]\\d+)?)\\s*$")

            val twoMatch = twoPricesAtEnd.find(working)
            if (twoMatch != null) {
                listPrice = twoMatch.groupValues[1].replace(',', '.')
                wholesalePrice = twoMatch.groupValues[2].replace(',', '.')
                working = working.removeRange(twoMatch.range).trim()
            } else {
                val oneMatch = singlePriceAtEnd.find(working)
                if (oneMatch != null) {
                    listPrice = oneMatch.groupValues[1].replace(',', '.')
                    working = working.removeRange(oneMatch.range).trim()
                }
            }
        } else if (listPrice.isBlank()) {
            val singlePriceAtEnd = Regex("(?:بـ?\\s*)?(\\d+(?:[.,]\\d+)?)\\s*$")
            singlePriceAtEnd.find(working)?.let { oneMatch ->
                listPrice = oneMatch.groupValues[1].replace(',', '.')
                working = working.removeRange(oneMatch.range).trim()
            }
        }

        val finalName = working
            .trim(' ', '-', '/', '،', ',', ':')
            .replace(Regex("\\s+"), " ")

        if (finalName.isBlank() && listPrice.isBlank() && wholesalePrice.isBlank()) {
            return null
        }

        return QuickListDraftItem(
            name = finalName.ifBlank { line },
            size = size,
            listPriceText = listPrice,
            wholesalePriceText = wholesalePrice
        )
    }
}
