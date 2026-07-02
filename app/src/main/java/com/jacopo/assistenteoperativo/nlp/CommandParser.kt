package com.jacopo.assistenteoperativo.nlp

/**
 * Interfaccia per il modulo di elaborazione del linguaggio naturale (NLP).
 * Permette di slegare la logica di business dal motore AI specifico.
 */
interface CommandParser {
    /**
     * Analizza una stringa di testo e restituisce l'intento rilevato.
     */
    fun parseCommand(text: String): CommandIntent
}