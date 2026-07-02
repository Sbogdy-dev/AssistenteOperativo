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
                CommandIntent(IntentType.DIAGNOSTICA, text) // Nota: Se avevi un typo nell'enum mantieni IntentType.DIAGNOSTICA
            }
            // Gestione generica: se la frase inizia con "apri" o "avvia", passiamo tutto al dispatcher
            cleanedText.startsWith("apri") || cleanedText.startsWith("avvia") -> {
                val targetApp = extractTarget(cleanedText, listOf("apri", "avvia"))

                if (targetApp.contains("impostazioni") || targetApp.contains("settings")) {
                    CommandIntent(IntentType.APRI_IMPOSTAZIONI, text)
                } else {
                    CommandIntent(IntentType.APRI_APP, text, mapOf("target" to targetApp))
                }
            }
            else -> {
                CommandIntent(IntentType.SCONOSCIUTO, text)
            }
        }
    }

    private fun isSaluto(text: String): Boolean {
        return text.contains("ciao") || text.contains("buongiorno") || text.contains("salve")
    }

    private fun isDiagnostica(text: String): Boolean {
        return text.contains("diagnostica") || text.contains("hardware") || text.contains("stato")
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