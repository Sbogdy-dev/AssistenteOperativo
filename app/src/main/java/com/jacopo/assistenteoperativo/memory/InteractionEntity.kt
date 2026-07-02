package com.jacopo.assistenteoperativo.memory

import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * Rappresenta una riga all'interno della tabella "cronologia_interazioni".
 */
@Entity(tableName = "cronologia_interazioni")
data class InteractionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val timestamp: Long,
    val comandoUtente: String,
    val rispostaAssistente: String,
    val intentoRiconosciuto: String
)