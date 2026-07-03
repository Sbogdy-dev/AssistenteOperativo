package com.jacopo.assistenteoperativo.memory

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "interactions")
data class InteractionEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val command: String,
    val response: String,
    val category: String = "SYSTEM",
    val isPinned: Boolean = false,
    val timestamp: Long = System.currentTimeMillis()
)