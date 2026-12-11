package com.example.roadsignai

import android.content.Context
import android.speech.tts.TextToSpeech
import android.util.Log
import java.util.Locale

class SignSpeaker(context: Context) {
    private var tts: TextToSpeech? = null
    private var ready = false

    init {
        tts = TextToSpeech(context.applicationContext) { status ->
            Log.d("SignSpeaker", "Статус инициализации TTS: $status (0 = SUCCESS, -1 = ERROR)")
            if (status == TextToSpeech.SUCCESS) {
                val result = tts?.setLanguage(Locale("ru", "RU"))
                Log.d("SignSpeaker", "Результат установки языка: $result")
                ready = result != TextToSpeech.LANG_MISSING_DATA &&
                        result != TextToSpeech.LANG_NOT_SUPPORTED
                Log.d("SignSpeaker", "Готов ли говорить: $ready")
            }
        }
    }

    fun speak(text: String) {
        Log.d("SignSpeaker", "Вызов speak(), ready = $ready")
        if (ready) {
            tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "sign")
        } else {
            Log.e("SignSpeaker", "TTS не готов! Нет языка или движка.")
        }
    }

    fun shutdown() {
        tts?.stop()
        tts?.shutdown()
    }
}