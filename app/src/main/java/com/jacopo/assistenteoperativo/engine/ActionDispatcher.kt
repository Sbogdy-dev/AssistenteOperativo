package com.jacopo.assistenteoperativo.engine

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import com.jacopo.assistenteoperativo.nlp.CommandIntent
import com.jacopo.assistenteoperativo.nlp.IntentType
import java.util.Locale

/**
 * Responsabile del dispacciamento e dell'esecuzione fisica delle azioni sul sistema operativo.
 */
class ActionDispatcher(private val context: Context) {

    fun dispatch(intent: CommandIntent): String {
        return when (intent.type) {
            IntentType.APRI_APP -> openApplication(intent.arguments["target"] ?: "")
            IntentType.APRI_IMPOSTAZIONI -> openSettings()
            else -> ""
        }
    }

    private fun openApplication(target: String): String {
        val appName = target.lowercase(Locale.getDefault()).trim()

        return when {
            // Se chiedi un video mantiene la scorciatoia hardware diretta
            appName.contains("video") || appName.contains("registra") -> {
                val videoIntent = Intent(android.provider.MediaStore.INTENT_ACTION_VIDEO_CAMERA).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(videoIntent)
                "Apertura della videocamera in corso."
            }

            // Se chiedi il browser internet generico
            appName == "browser" || appName == "internet" -> {
                val browserIntent = Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com")).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(browserIntent)
                "Apertura del browser web."
            }

            // ALGORITMO DI RICERCA UNIVERSALE: Cerca qualsiasi app installata sul telefono
            else -> {
                val pm = context.packageManager
                // Grazie al nuovo permesso, questo elenco ora conterrà il 100% delle tue app
                val installedApps = pm.getInstalledApplications(0)
                var foundPackage: String? = null
                var officialAppName = target

                for (app in installedApps) {
                    val label = pm.getApplicationLabel(app).toString().lowercase(Locale.getDefault())

                    // Controllo intelligente: corrispondenza se il nome detto è contenuto nel nome dell'app o viceversa
                    if (label.isNotEmpty() && (label.contains(appName) || appName.contains(label))) {
                        foundPackage = app.packageName
                        officialAppName = pm.getApplicationLabel(app).toString()
                        break
                    }
                }

                if (foundPackage != null) {
                    val launchIntent = pm.getLaunchIntentForPackage(foundPackage)
                    if (launchIntent != null) {
                        launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        context.startActivity(launchIntent)
                        "Apertura di $officialAppName in corso."
                    } else {
                        "Ho trovato $officialAppName ma non posso avviarla direttamente."
                    }
                } else {
                    "Non ho trovato nessuna applicazione chiamata $target sul tuo dispositivo."
                }
            }
        }
    }

    private fun openSettings(): String {
        val settingsIntent = Intent(Settings.ACTION_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(settingsIntent)
        return "Apertura delle impostazioni di sistema."
    }
}