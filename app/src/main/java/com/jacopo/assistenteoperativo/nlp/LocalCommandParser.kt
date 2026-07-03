package com.jacopo.assistenteoperativo.nlp

import java.util.Locale

/**
 * Implementazione locale del parser NLP basata su pattern matching flessibile.
 */
class LocalCommandParser : CommandParser {

    override fun parseCommand(text: String): CommandIntent {
        val cleanedText = text.lowercase(Locale.getDefault()).trim()

        return when {
            isSaluto(cleanedText) -> {
                CommandIntent(IntentType.SALUTO, text)
            }
            isDiagnostica(cleanedText) -> {
                when {
                    cleanedText.contains("avanzata") || cleanedText.contains("dettaglio") ->
                        CommandIntent(IntentType.DIAGNOSTICA_AVANZATA, text)
                    else ->
                        CommandIntent(IntentType.DIAGNOSTICA, text)
                }
            }
            isTorcia(cleanedText) -> {
                val action = if (cleanedText.contains("spegni") || cleanedText.contains("disattiva")) "OFF" else "ON"
                CommandIntent(IntentType.TORCIA, text, mapOf("action" to action))
            }
            isVolume(cleanedText) -> {
                val action = when {
                    cleanedText.contains("alza") || cleanedText.contains("aumenta") -> "UP"
                    cleanedText.contains("abbassa") || cleanedText.contains("diminuisci") -> "DOWN"
                    else -> "TOGGLE"
                }
                CommandIntent(IntentType.VOLUME, text, mapOf("action" to action))
            }
            isOra(cleanedText) -> {
                CommandIntent(IntentType.ORA, text)
            }
            isRicerca(cleanedText) -> {
                val query = extractTarget(cleanedText, listOf("cerca il documento", "cerca il file", "cerca", "trova"))
                CommandIntent(IntentType.CERCA_FILE, text, mapOf("query" to query))
            }
            // Gestione generica: se la frase inizia con "apri" o "avvia", passiamo tutto al dispatcher
            cleanedText.startsWith("apri") || cleanedText.startsWith("avvia") -> {
                val targetApp = extractTarget(cleanedText, listOf("apri", "avvia"))

                when {
                    targetApp.contains("impostazioni") || targetApp.contains("settings") -> 
                        CommandIntent(IntentType.APRI_IMPOSTAZIONI, text)
                    targetApp.contains("torcia") || targetApp.contains("luce") ->
                        CommandIntent(IntentType.TORCIA, text, mapOf("action" to "ON"))
                    else -> 
                        CommandIntent(IntentType.APRI_APP, text, mapOf("target" to targetApp))
                }
            }
            else -> {
                CommandIntent(IntentType.SCONOSCIUTO, text)
            }
        }
    }

    /**
     * Determina la categoria per il salvataggio nel database.
     */
    fun determineCategory(intent: CommandIntent): String {
        return when (intent.type) {
            IntentType.DIAGNOSTICA, IntentType.DIAGNOSTICA_AVANZATA -> "DIAGNOSTIC"
            IntentType.APRI_APP -> "TASK"
            IntentType.TORCIA, IntentType.VOLUME, IntentType.ORA -> "SYSTEM"
            else -> "SYSTEM"
        }
    }

    /**
     * Suggerisce azioni basate sul contesto (Requirement 11).
     */
    fun getProactiveSuggestions(lastCommand: String, metrics: com.jacopo.assistenteoperativo.device.DiagnosticsMetrics?): List<String> {
        val suggestions = mutableListOf<String>()
        
        // Suggerimenti basati sullo stato hardware
        metrics?.let {
            if (it.batteryPercentage < 20) suggestions.add("Attiva risparmio energetico")
            if (it.availableRamGb < 0.5) suggestions.add("Ottimizza memoria")
        }

        // Suggerimenti basati sull'ultimo comando
        if (lastCommand.contains("apri")) suggestions.add("Cronologia comandi")
        if (lastCommand.contains("torcia")) suggestions.add("Fine emergenza")
        
        if (suggestions.isEmpty()) {
            suggestions.add("Che ore sono")
            suggestions.add("Stato sistema")
        }
        
        return suggestions.take(3)
    }

    private fun isSaluto(text: String): Boolean {
        return text.contains("ciao") || text.contains("buongiorno") || text.contains("salve")
    }

    private fun isDiagnostica(text: String): Boolean {
        return text.contains("diagnostica") || text.contains("hardware") || text.contains("stato")
    }

    private fun isTorcia(text: String): Boolean {
        return text.contains("torcia") || text.contains("luce") || text.contains("flash")
    }

    private fun isVolume(text: String): Boolean {
        return text.contains("volume") || text.contains("suono")
    }

    private fun isRicerca(text: String): Boolean {
        return text.contains("cerca") || text.contains("trova")
    }

    private fun isOra(text: String): Boolean {
        return text.contains("ora") || text.contains("ore") || text.contains("tempo")
    }

    private fun extractTarget(text: String, keywords: List<String>): String {
        var result = text
        for (keyword in keywords) {
            if (result.startsWith(keyword)) {
                result = result.substring(keyword.length)
            }
        }
        return result.trim()
    }
}