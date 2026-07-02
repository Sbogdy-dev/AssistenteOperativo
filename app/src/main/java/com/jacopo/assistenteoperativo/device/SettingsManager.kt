package com.jacopo.assistenteoperativo.device

import android.content.Context
import android.content.SharedPreferences

/**
 * Gestisce le preferenze dell'utente e i vincoli operativi (Requirement 5 & 6).
 */
class SettingsManager(context: Context) {
    private val prefs: SharedPreferences = context.getSharedPreferences("assistente_prefs", Context.MODE_PRIVATE)

    var isVoiceFeedbackEnabled: Boolean
        get() = prefs.getBoolean("voice_feedback", true)
        set(value) = prefs.edit().putBoolean("voice_feedback", value).apply()

    var isDiagnosticAutoUpdateEnabled: Boolean
        get() = prefs.getBoolean("diag_auto_update", true)
        set(value) = prefs.edit().putBoolean("diag_auto_update", value).apply()

    var maxSearchFilesResults: Int
        get() = prefs.getInt("max_search_results", 5)
        set(value) = prefs.edit().putInt("max_search_results", value).apply()

    /**
     * Vincolo di sicurezza: impedisce l'apertura di certe app sensibili se attivato.
     */
    var safetyLockEnabled: Boolean
        get() = prefs.getBoolean("safety_lock", false)
        set(value) = prefs.edit().putBoolean("safety_lock", value).apply()
}