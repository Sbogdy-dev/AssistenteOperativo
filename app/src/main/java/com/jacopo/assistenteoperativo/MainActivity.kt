package com.jacopo.assistenteoperativo

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import com.jacopo.assistenteoperativo.device.DeviceDiagnosticsManager
import com.jacopo.assistenteoperativo.device.DiagnosticsMetrics
import com.jacopo.assistenteoperativo.engine.ActionDispatcher
import com.jacopo.assistenteoperativo.memory.AppDatabase
import com.jacopo.assistenteoperativo.memory.InteractionEntity
import com.jacopo.assistenteoperativo.nlp.CommandParser
import com.jacopo.assistenteoperativo.nlp.IntentType
import com.jacopo.assistenteoperativo.nlp.LocalCommandParser
import com.jacopo.assistenteoperativo.speech.AndroidSpeechToTextManager
import com.jacopo.assistenteoperativo.speech.AndroidTextToSpeechManager
import com.jacopo.assistenteoperativo.ui.theme.AssistenteOperativoTheme
import kotlinx.coroutines.launch
import java.util.Locale

class MainActivity : ComponentActivity() {

    private lateinit var ttsManager: AndroidTextToSpeechManager
    private lateinit var sttManager: AndroidSpeechToTextManager
    private lateinit var nlpEngine: CommandParser
    private lateinit var diagnosticsManager: DeviceDiagnosticsManager
    private lateinit var actionDispatcher: ActionDispatcher
    private lateinit var database: AppDatabase

    private var recognizedTextState = mutableStateOf("Premi il pulsante e parla...")
    private var assistantResponseState = mutableStateOf("In attesa di comandi...")
    private var isListeningState = mutableStateOf(false)
    private var currentMetricsState = mutableStateOf<DiagnosticsMetrics?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        database = AppDatabase.getDatabase(this)
        ttsManager = AndroidTextToSpeechManager(this)
        nlpEngine = LocalCommandParser()
        diagnosticsManager = DeviceDiagnosticsManager(this)
        actionDispatcher = ActionDispatcher(this)

        currentMetricsState.value = diagnosticsManager.getMetrics()

        sttManager = AndroidSpeechToTextManager(
            context = this,
            onResultCallback = { testo ->
                recognizedTextState.value = "Hai detto: \"$testo\""
                isListeningState.value = false

                val intent = nlpEngine.parseCommand(testo)
                val metrics = diagnosticsManager.getMetrics()
                currentMetricsState.value = metrics

                var rispostaVoce = when (intent.type) {
                    IntentType.SALUTO -> "Ciao Jacopo! Sono il tuo assistente operativo pronto all'azione."
                    IntentType.DIAGNOSTICA -> {
                        val bat = metrics.batteryPercentage
                        val ramLibera = String.format(Locale.US, "%.1f", metrics.availableRamGb)
                        "Diagnostica completata. La batteria è al $bat percento e hai $ramLibera gigabyte di memoria RAM libera."
                    }
                    IntentType.APRI_APP, IntentType.APRI_IMPOSTAZIONI -> {
                        actionDispatcher.dispatch(intent)
                    }
                    IntentType.SCONOSCIUTO -> "Comando non riconosciuto. Puoi chiedermi la diagnostica o di aprire un'applicazione."
                }

                if (rispostaVoce.isEmpty()) {
                    rispostaVoce = "Operazione eseguita."
                }

                assistantResponseState.value = rispostaVoce
                ttsManager.speak(rispostaVoce)

                lifecycleScope.launch {
                    val interazione = InteractionEntity(
                        timestamp = System.currentTimeMillis(),
                        comandoUtente = testo,
                        rispostaAssistente = rispostaVoce,
                        intentoRiconosciuto = intent.type.name
                    )
                    database.interactionDao().insertInteraction(interazione)
                }
            },
            onErrorCallback = { errore ->
                recognizedTextState.value = "Errore: $errore"
                isListeningState.value = false
                ttsManager.speak(errore)
            }
        )

        setContent {
            AssistenteOperativoTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    var hasPermission by remember {
                        mutableStateOf(
                            ContextCompat.checkSelfPermission(
                                this,
                                Manifest.permission.RECORD_AUDIO
                            ) == PackageManager.PERMISSION_GRANTED
                        )
                    }

                    val permissionLauncher = rememberLauncherForActivityResult(
                        contract = ActivityResultContracts.RequestPermission(),
                        onResult = { isGranted -> hasPermission = isGranted }
                    )

                    if (hasPermission) {
                        MainApplicationDashboard(
                            testoRiconosciuto = recognizedTextState.value,
                            rispostaAssistente = assistantResponseState.value,
                            inAscolto = isListeningState.value,
                            metrics = currentMetricsState.value,
                            onAscoltaClick = {
                                if (!isListeningState.value) {
                                    isListeningState.value = true
                                    recognizedTextState.value = "Ascoltando..."
                                    sttManager.startListening()
                                } else {
                                    isListeningState.value = false
                                    sttManager.stopListening()
                                }
                            },
                            onRefreshMetricsClick = {
                                currentMetricsState.value = diagnosticsManager.getMetrics()
                            }
                        )
                    } else {
                        RequestPermissionScreen(onGrantRequest = {
                            permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                        })
                    }
                }
            }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        ttsManager.shutdown()
        sttManager.destroy()
    }
}

@Composable
fun MainApplicationDashboard(
    testoRiconosciuto: String,
    rispostaAssistente: String,
    inAscolto: Boolean,
    metrics: DiagnosticsMetrics?,
    onAscoltaClick: () -> Unit,
    onRefreshMetricsClick: () -> Unit
) {
    val context = LocalContext.current

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.SpaceBetween,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 12.dp),
            shape = RoundedCornerShape(12.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(
                    text = "DASHBOARD DIAGNOSTICA",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.padding(bottom = 8.dp)
                )
                if (metrics != null) {
                    Text(text = "Batteria: ${metrics.batteryPercentage}%")
                    Text(text = "RAM Disponibile: ${String.format(Locale.US, "%.2f", metrics.availableRamGb)} GB / ${String.format(Locale.US, "%.2f", metrics.totalRamGb)} GB")
                    Text(text = "Storage Disponibile: ${String.format(Locale.US, "%.1f", metrics.availableStorageGb)} GB / ${String.format(Locale.US, "%.1f", metrics.totalStorageGb)} GB")
                } else {
                    Text(text = "Caricamento metriche hardware...")
                }

                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                    horizontalArrangement = Arrangement.End
                ) {
                    Button(onClick = onRefreshMetricsClick) {
                        Text(text = "Aggiorna Dati", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }

        Button(
            onClick = {
                val intent = Intent(context, HistoryActivity::class.java)
                context.startActivity(intent)
            },
            colors = ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.secondaryContainer,
                contentColor = MaterialTheme.colorScheme.onSecondaryContainer
            ),
            modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp)
        ) {
            Text("Vedi Cronologia Comandi (Room)")
        }

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.Center
        ) {
            Text(
                text = testoRiconosciuto,
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.padding(bottom = 8.dp)
            )

            Text(
                text = rispostaAssistente,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(horizontal = 8.dp)
            )
        }

        Button(
            onClick = onAscoltaClick,
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp)
                .padding(bottom = 8.dp)
        ) {
            Text(text = if (inAscolto) "Ferma Ascolto" else "Avvia Ascolto")
        }
    }
}

@Composable
fun RequestPermissionScreen(onGrantRequest: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = "L'assistente richiede l'accesso al microfono per comprendere i comandi vocali.",
            modifier = Modifier.padding(bottom = 16.dp)
        )
        Button(onClick = onGrantRequest) {
            Text(text = "Concedi Permesso")
        }
    }
}