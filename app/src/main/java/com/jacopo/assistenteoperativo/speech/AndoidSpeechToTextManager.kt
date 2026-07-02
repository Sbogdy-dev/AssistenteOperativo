package com.jacopo.assistenteoperativo.speech

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.util.Log
import java.util.Locale

/**
 * Gestore del riconoscimento vocale (Speech-to-Text).
 * Ascolta l'audio dal microfono e lo converte in stringhe di testo.
 */
class AndroidSpeechToTextManager(
    private val context: Context,
    private val onResultCallback: (String) -> Unit,
    private val onErrorCallback: (String) -> Unit
) : RecognitionListener {

    private var speechRecognizer: SpeechRecognizer? = null
    private val recognizerIntent: Intent

    init {
        // Crea l'istanza del sistema di riconoscimento nativo
        speechRecognizer = SpeechRecognizer.createSpeechRecognizer(context)
        speechRecognizer?.setRecognitionListener(this)

        // Configura i parametri di ascolto (Intenti di sistema)
        recognizerIntent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.ITALIAN.toString())
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, false)
        }
    }

    /**
     * Avvia l'ascolto dal microfono.
     */
    fun startListening() {
        try {
            speechRecognizer?.startListening(recognizerIntent)
            Log.d("STT_MANAGER", "Ascolto avviato...")
        } catch (e: Exception) {
            onErrorCallback("Impossibile avviare l'ascolto: ${e.localizedMessage}")
        }
    }

    /**
     * Interrompe l'ascolto manualmente.
     */
    fun stopListening() {
        speechRecognizer?.stopListening()
        Log.d("STT_MANAGER", "Ascolto interrotto.")
    }

    /**
     * Rilascia le risorse del microfono alla chiusura dell'app.
     */
    fun destroy() {
        speechRecognizer?.destroy()
        speechRecognizer = null
    }

    // --- Implementazione dei metodi dell'interfaccia RecognitionListener ---

    override fun onReadyForSpeech(params: Bundle?) {
        Log.d("STT_MANAGER", "Il microfono è pronto, parla ora.")
    }

    override fun onBeginningOfSpeech() {
        Log.d("STT_MANAGER", "L'utente ha iniziato a parlare.")
    }

    override fun onRmsChanged(rmsdB: Float) {}

    override fun onBufferReceived(buffer: ByteArray?) {}

    override fun onEndOfSpeech() {
        Log.d("STT_MANAGER", "L'utente ha smesso di parlare.")
    }

    override fun onError(error: Int) {
        val errorMessage = when (error) {
            SpeechRecognizer.ERROR_AUDIO -> "Errore di registrazione audio."
            SpeechRecognizer.ERROR_CLIENT -> "Errore lato client."
            SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Permessi microfono mancanti!"
            SpeechRecognizer.ERROR_NETWORK -> "Errore di rete (connessione assente)."
            SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "Timeout di rete."
            SpeechRecognizer.ERROR_NO_MATCH -> "Non ho capito cosa hai detto, riprova."
            SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "Il motore di riconoscimento è occupato."
            SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "Nessun input vocale rilevato."
            else -> "Errore sconosciuto nel riconoscimento vocale."
        }
        Log.e("STT_MANAGER", "Errore STT: $errorMessage ($error)")
        onErrorCallback(errorMessage)
    }

    override fun onResults(results: Bundle?) {
        val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
        if (!matches.isNullOrEmpty()) {
            val textResult = matches[0]
            Log.d("STT_MANAGER", "Testo riconosciuto: $textResult")
            onResultCallback(textResult)
        }
    }

    override fun onPartialResults(partialResults: Bundle?) {}

    override fun onEvent(eventType: Int, params: Bundle?) {}
}