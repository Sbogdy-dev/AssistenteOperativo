package com.jacopo.assistenteoperativo.engine

import com.jacopo.assistenteoperativo.nlp.CommandIntent
import com.jacopo.assistenteoperativo.nlp.IntentType

/**
 * Gestisce le routine e le macro (Requirement 10).
 * Permette di mappare una singola parola chiave a una serie di azioni.
 */
class RoutineManager(private val actionDispatcher: ActionDispatcher) {

    private val routines = mapOf(
        "modalità casa" to listOf(
            CommandIntent(IntentType.VOLUME, "alza volume", mapOf("action" to "UP")),
            CommandIntent(IntentType.APRI_APP, "apri browser", mapOf("target" to "browser"))
        ),
        "modalità lavoro" to listOf(
            CommandIntent(IntentType.VOLUME, "abbassa volume", mapOf("action" to "DOWN")),
            CommandIntent(IntentType.APRI_IMPOSTAZIONI, "apri impostazioni")
        ),
        "emergenza" to listOf(
            CommandIntent(IntentType.TORCIA, "accendi torcia", mapOf("action" to "ON")),
            CommandIntent(IntentType.VOLUME, "volume massimo", mapOf("action" to "UP"))
        ),
        "fine emergenza" to listOf(
            CommandIntent(IntentType.TORCIA, "spegni torcia", mapOf("action" to "OFF"))
        )
    )

    /**
     * Verifica se il testo corrisponde a una routine e la esegue.
     * Ritorna il feedback aggregato o null se non è una routine.
     */
    fun executeRoutineIfMatch(text: String): String? {
        val normalizedText = text.lowercase().trim()
        val routineIntents = routines[normalizedText] ?: return null

        val results = mutableListOf<String>()
        results.add("Eseguo routine: $normalizedText")
        
        for (intent in routineIntents) {
            val result = actionDispatcher.dispatch(intent)
            if (result.isNotEmpty()) results.add(result)
        }
        
        return results.joinToString("\n")
    }
    
    fun getAvailableRoutines(): List<String> = routines.keys.toList()
}