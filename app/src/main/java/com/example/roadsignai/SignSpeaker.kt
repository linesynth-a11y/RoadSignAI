package com.example.roadsignai

import android.content.Context
import android.speech.tts.TextToSpeech
import android.util.Log
import java.util.Locale

class SignSpeaker(context: Context) {
    private var tts: TextToSpeech? = null
    private var ready = false
    private var isRussianLang = true // Запоминаем текущий язык

    init {
        tts = TextToSpeech(context.applicationContext) { status ->
            if (status == TextToSpeech.SUCCESS) {
                applyLanguage() // Применяем язык, когда движок готов
            }
        }
    }

    fun setLanguage(isRussian: Boolean) {
        isRussianLang = isRussian
        applyLanguage()
    }

    private fun applyLanguage() {
        val result = tts?.setLanguage(if (isRussianLang) Locale("ru", "RU") else Locale.US)
        ready = result != TextToSpeech.LANG_MISSING_DATA && result != TextToSpeech.LANG_NOT_SUPPORTED
        if (!ready) {
            Log.e("SignSpeaker", "Ошибка языка TTS. Код: $result")
        }
    }

    fun speak(text: String) {
        if (ready) {
            tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "sign")
        }
    }

    fun shutdown() {
        ready = false
        tts?.stop()
        tts?.shutdown()
    }
}