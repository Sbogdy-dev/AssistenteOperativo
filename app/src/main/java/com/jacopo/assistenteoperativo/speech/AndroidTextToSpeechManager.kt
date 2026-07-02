package com.jacopo.assistenteoperativo.speech

import android.content.Context
import android.speech.tts.TextToSpeech
import android.util.Log
import java.util.Locale

/**
 * Gestore della sintesi vocale (Text-to-Speech) del dispositivo.
 * Converte le stringhe di testo in risposte vocali udibili.
 */
class AndroidTextToSpeechManager(private val context: Context) : TextToSpeech.OnInitListener {

    private var tts: TextToSpeech? = null
    private var isInitialized = false

    init {
        // Inizializza il motore TTS nativo di Android
        tts = TextToSpeech(context, this)
    }

    /**
     * Questo metodo viene chiamato automaticamente da Android quando il motore TTS ha finito di configurarsi.
     */
    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            // Imposta la lingua italiana per l'assistente
            val result = tts?.setLanguage(Locale.ITALIAN)

            if (result == TextToSpeech.LANG_MISSING_DATA || result == TextToSpeech.LANG_NOT_SUPPORTED) {
                Log.e("TTS_MANAGER", "Lingua italiana non supportata o dati mancanti.")
            } else {
                isInitialized = true
                Log.d("TTS_MANAGER", "Motore Text-to-Speech inizializzato con successo in lingua italiana.")
            }
        } else {
            Log.e("TTS_MANAGER", "Inizializzazione del Text-to-Speech fallita.")
        }
    }

    /**
     * Riproduce vocalmente il testo passato come parametro.
     */
    fun speak(text: String) {
        if (isInitialized && !text.isNull_or_blank()) {
            // TextToSpeech.QUEUE_FLUSH interrompe un'eventuale frase precedente e pronuncia subito la nuova
            tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "UtteranceID")
        } else {
            Log.w("TTS_MANAGER", "Impossibile riprodurre l'audio: motore non pronto o testo vuoto.")
        }
    }

    /**
     * Rilascia le risorse hardware occupate dal sintetizzatore vocale.
     * Da chiamare quando l'app si chiude.
     */
    fun shutdown() {
        tts?.stop()
        tts?.shutdown()
        isInitialized = false
        Log.d("TTS_MANAGER", "Risorse Text-to-Speech rilasciate.")
    }
}

// Funzione di utilità interna per verificare stringhe vuote
private fun String?.isNull_or_blank(): Boolean {
    return this == null || this.trim().isEmpty()
}