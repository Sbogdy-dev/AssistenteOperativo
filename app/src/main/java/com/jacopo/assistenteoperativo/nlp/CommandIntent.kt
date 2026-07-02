package com.jacopo.assistenteoperativo.nlp

/**
 * Rappresenta la tipologia di intento riconosciuto dall'assistente.
 */
enum class IntentType {
    SALUTO,
    DIAGNOSTICA,
    DIAGNOSTICA_AVANZATA,
    APRI_APP,
    APRI_IMPOSTAZIONI,
    TORCIA,
    VOLUME,
    CERCA_FILE,
    ORA,
    SCONOSCIUTO
}

/**
 * Modello dati che racchiude l'intento identificato e gli eventuali parametri estratti dal testo.
 */
data class CommandIntent(
    val type: IntentType,
    val rawText: String,
    val arguments: Map<String, String> = emptyMap()
)