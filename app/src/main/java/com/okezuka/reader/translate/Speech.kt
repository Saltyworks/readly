package com.okezuka.reader.translate

import android.content.Context
import android.speech.tts.TextToSpeech
import java.util.Locale

/** Pronunciation through the phone's own text-to-speech engine (free, offline when voices are installed). */
object Speech {
    private var tts: TextToSpeech? = null
    private var ready = false

    fun init(ctx: Context) {
        tts = TextToSpeech(ctx.applicationContext) { status -> ready = status == TextToSpeech.SUCCESS }
    }

    fun speak(text: String, lang: String, slow: Boolean = false) {
        val t = tts ?: return
        if (!ready) return
        val tag = when (lang) { "iw" -> "he"; "zh-CN" -> "zh-CN"; "zh-TW" -> "zh-TW"; "jw" -> "jv"; "" -> "en"; else -> lang }
        t.language = Locale.forLanguageTag(tag)
        t.setSpeechRate(if (slow) 0.7f else 0.95f)
        t.speak(text, TextToSpeech.QUEUE_FLUSH, null, "okezuka")
    }
}
