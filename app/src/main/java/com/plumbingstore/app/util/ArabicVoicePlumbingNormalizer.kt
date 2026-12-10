package com.plumbingstore.app.util

object ArabicVoicePlumbingNormalizer {

    private val arabicDigits = mapOf(
        '٠' to '0', '١' to '1', '٢' to '2', '٣' to '3', '٤' to '4',
        '٥' to '5', '٦' to '6', '٧' to '7', '٨' to '8', '٩' to '9',
        '۰' to '0', '۱' to '1', '۲' to '2', '۳' to '3', '۴' to '4',
        '۵' to '5', '۶' to '6', '۷' to '7', '۸' to '8', '۹' to '9'
    )

    private val diacriticsRegex = Regex("[\u064B-\u065F\u0670\u0640]")

    fun normalizeDigits(input: String): String {
        if (input.isEmpty()) return input
        val sb = StringBuilder(input.length)
        for (ch in input) {
            sb.append(arabicDigits[ch] ?: ch)
        }
        return sb.toString()
    }

    fun normalizeText(input: String?): String {
        if (input.isNullOrBlank()) return ""
        var text = normalizeDigits(input.lowercase().trim())
        text = diacriticsRegex.replace(text, "")
        text = text
            .replace('أ', 'ا')
            .replace('إ', 'ا')
            .replace('آ', 'ا')
            .replace('ة', 'ه')
            .replace('ى', 'ي')
            .replace('ؤ', 'و')
            .replace('ئ', 'ي')
            .replace("نص بوصه", "1/2")
            .replace("نصف بوصه", "1/2")
            .replace("تلات تربع", "3/4")
            .replace("ثلاثه ارباع", "3/4")
            .replace("ربع بوصه", "1/4")
            .replace("مللي", "ملي")
            .replace(Regex("[^\\p{L}\\p{N}./ ]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
        return text
    }

    fun tokenize(input: String?): List<String> {
        val normalized = normalizeText(input)
        if (normalized.isBlank()) return emptyList()
        return normalized.split(' ').filter { it.isNotBlank() }
    }
}
