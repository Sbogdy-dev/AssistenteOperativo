package com.jacopo.assistenteoperativo.memory

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query

@Dao
interface InteractionDao {

    /**
     * Salva una nuova interazione nel database.
     */
    @Insert
    suspend fun insertInteraction(interaction: InteractionEntity)

    /**
     * Recupera le ultime 50 interazioni ordinate dalla più recente.
     */
    @Query("SELECT * FROM cronologia_interazioni ORDER BY timestamp DESC LIMIT 50")
    suspend fun getAllHistory(): List<InteractionEntity>

    /**
     * Cancella l'intera cronologia.
     */
    @Query("DELETE FROM cronologia_interazioni")
    suspend fun clearHistory()
}