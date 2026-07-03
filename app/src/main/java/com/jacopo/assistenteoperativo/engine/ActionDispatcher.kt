package com.jacopo.assistenteoperativo.engine

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.net.Uri
import android.provider.Settings
import com.jacopo.assistenteoperativo.device.FileManager
import com.jacopo.assistenteoperativo.device.SettingsManager
import com.jacopo.assistenteoperativo.nlp.CommandIntent
import com.jacopo.assistenteoperativo.nlp.IntentType
import kotlinx.coroutines.delay
import java.util.Locale

/**
 * Responsabile del dispacciamento e dell'esecuzione fisica delle azioni sul sistema operativo.
 */
class ActionDispatcher(private val context: Context, private val settingsManager: SettingsManager) {
    private val fileManager = FileManager(context)

    suspend fun dispatch(intent: CommandIntent): String {
        return when (intent.type) {
            IntentType.APRI_APP -> {
                val targets = intent.arguments["target"] ?: ""
                // Gestione Multi-App: Separa i nomi se divisi da virgola o " e "
                val appList = if (targets.contains(",")) {
                    targets.split(",").map { it.trim() }
                } else if (targets.contains(" e ")) {
                    targets.split(" e ").map { it.trim() }
                } else {
                    listOf(targets)
                }

                val results = mutableListOf<String>()
                for (app in appList) {
                    if (settingsManager.safetyLockEnabled && (app.contains("banca") || app.contains("wallet"))) {
                        results.add("Accesso negato a $app: Blocco di sicurezza attivo.")
                    } else {
                        results.add(openApplication(app))
                    }
                    if (appList.size > 1) delay(1000) // Pausa tra le aperture
                }
                results.joinToString("\n")
            }
            IntentType.APRI_IMPOSTAZIONI -> openSettings()
            IntentType.TORCIA -> toggleFlashlight(intent.arguments["action"] ?: "ON")
            IntentType.VOLUME -> adjustVolume(intent.arguments["action"] ?: "UP")
            IntentType.CERCA_FILE -> searchFile(intent.arguments["query"] ?: "")
            IntentType.ORA -> getCurrentTime()
            else -> "Non ho capito il comando, puoi riprovare?"
        }
    }

    private fun getCurrentTime(): String {
        val sdf = java.text.SimpleDateFormat("HH:mm", java.util.Locale.getDefault())
        return "Sono le ore ${sdf.format(java.util.Date())}"
    }

    private fun searchFile(query: String): String {
        if (query.isEmpty()) return "Cosa devo cercare?"
        val files = fileManager.searchFiles(query)
        val maxResults = settingsManager.maxSearchFilesResults
        val filteredFiles = files.take(maxResults)
        
        return if (filteredFiles.isEmpty()) {
            "Non ho trovato file che corrispondono a: $query"
        } else {
            "Ho trovato: ${filteredFiles.joinToString(", ")}"
        }
    }

    private fun toggleFlashlight(action: String): String {
        return try {
            val cameraManager = context.getSystemService(Context.CAMERA_SERVICE) as CameraManager
            val cameraIdList = cameraManager.cameraIdList
            if (cameraIdList.isEmpty()) return "Nessuna torcia trovata sul dispositivo."
            
            val cameraId = cameraIdList[0]
            val status = action == "ON"
            cameraManager.setTorchMode(cameraId, status)
            if (status) "Torcia attivata con successo." else "Torcia disattivata."
        } catch (e: Exception) {
            "Errore nel controllo della torcia: ${e.localizedMessage}"
        }
    }

    private fun adjustVolume(action: String): String {
        val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        return when (action) {
            "UP" -> {
                audioManager.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_RAISE, AudioManager.FLAG_SHOW_UI)
                "Volume alzato."
            }
            "DOWN" -> {
                audioManager.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_LOWER, AudioManager.FLAG_SHOW_UI)
                "Volume abbassato."
            }
            else -> "Regolazione volume."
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
                val installedApps = pm.getInstalledApplications(0)
                var foundPackage: String? = null
                var officialAppName = target

                // Scorciatoia per "telefono" o "tastierino"
                if (appName == "telefono" || appName == "tastierino" || appName == "dialer") {
                    val dialIntent = Intent(Intent.ACTION_DIAL).apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    context.startActivity(dialIntent)
                    return "Apertura del tastierino numerico."
                }

                for (app in installedApps) {
                    val label = pm.getApplicationLabel(app).toString().lowercase(Locale.getDefault())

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