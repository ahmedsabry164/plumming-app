package com.plumbingstore.app.util

import android.content.Intent
import android.speech.RecognizerIntent

object VoiceSearchManager {

    fun createVoiceIntent(prompt: String = "تحدث باسم الصنف أو المقاس..."): Intent {
        return Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(
                RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                RecognizerIntent.LANGUAGE_MODEL_FREE_FORM
            )
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "ar-EG")
            putExtra(RecognizerIntent.EXTRA_PROMPT, prompt)
        }
    }

    fun extractBestResult(data: Intent?): String? {
        return data
            ?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
            ?.firstOrNull()
            ?.trim()
            ?.ifBlank { null }
    }
}
