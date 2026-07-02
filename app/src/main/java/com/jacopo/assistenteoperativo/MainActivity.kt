package com.jacopo.assistenteoperativo

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Assessment
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.jacopo.assistenteoperativo.device.DeviceDiagnosticsManager
import com.jacopo.assistenteoperativo.device.DiagnosticsMetrics
import com.jacopo.assistenteoperativo.device.SettingsManager
import com.jacopo.assistenteoperativo.engine.ActionDispatcher
import com.jacopo.assistenteoperativo.engine.RoutineManager
import com.jacopo.assistenteoperativo.nlp.IntentType
import com.jacopo.assistenteoperativo.nlp.LocalCommandParser
import com.jacopo.assistenteoperativo.speech.AndroidSpeechToTextManager
import com.jacopo.assistenteoperativo.speech.AndroidTextToSpeechManager
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private lateinit var ttsManager: AndroidTextToSpeechManager
    private lateinit var diagnosticsManager: DeviceDiagnosticsManager
    private lateinit var actionDispatcher: ActionDispatcher
    private lateinit var routineManager: RoutineManager
    private lateinit var settingsManager: SettingsManager
    private val commandParser = LocalCommandParser()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val database = AppDatabase.getDatabase(applicationContext)
        val interactionDao = database.interactionDao()

        settingsManager = SettingsManager(this)
        ttsManager = AndroidTextToSpeechManager(this)
        diagnosticsManager = DeviceDiagnosticsManager(this)
        actionDispatcher = ActionDispatcher(this, settingsManager)
        routineManager = RoutineManager(actionDispatcher)

        setContent {
            MaterialTheme {
                MainScreen(
                    interactionDao = interactionDao,
                    ttsManager = ttsManager,
                    diagnosticsManager = diagnosticsManager,
                    actionDispatcher = actionDispatcher,
                    routineManager = routineManager,
                    settingsManager = settingsManager,
                    commandParser = commandParser
                )
            }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        ttsManager.shutdown()
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainScreen(
    interactionDao: InteractionDao,
    ttsManager: AndroidTextToSpeechManager,
    diagnosticsManager: DeviceDiagnosticsManager,
    actionDispatcher: ActionDispatcher,
    routineManager: RoutineManager,
    settingsManager: SettingsManager,
    commandParser: LocalCommandParser
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var comandoUtente by remember { mutableStateOf("") }
    var rispostaAssistente by remember { mutableStateOf("") }
    var isListening by remember { mutableStateOf(false) }
    var diagnostics by remember { mutableStateOf<DiagnosticsMetrics?>(null) }
    
    // Stati per le impostazioni sincronizzati con SharedPreferences
    var voiceEnabled by remember { mutableStateOf(settingsManager.isVoiceFeedbackEnabled) }
    var safetyLocked by remember { mutableStateOf(settingsManager.safetyLockEnabled) }

    // Launcher per il permesso del microfono e storage
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        val micGranted = permissions[Manifest.permission.RECORD_AUDIO] ?: false
        if (!micGranted) {
            Toast.makeText(context, "Permesso microfono negato", Toast.LENGTH_SHORT).show()
        }
    }

    // Manager STT
    val sttManager = remember {
        AndroidSpeechToTextManager(
            context = context,
            onResultCallback = { text ->
                isListening = false
                comandoUtente = text
                
                // 1. Controllo se è una routine (Requirement 10)
                val routineResult = routineManager.executeRoutineIfMatch(text)
                
                var resultMessage = ""
                if (routineResult != null) {
                    resultMessage = routineResult
                } else {
                    // 2. Altrimenti procedo con il parsing standard
                    val intent = commandParser.parseCommand(text)
                    
                    if (intent.type == IntentType.DIAGNOSTICA_AVANZATA) {
                        context.startActivity(Intent(context, DiagnosticsActivity::class.java))
                        resultMessage = "Apertura diagnostica avanzata in corso."
                    } else if (intent.type == IntentType.DIAGNOSTICA) {
                        val metrics = diagnosticsManager.getMetrics()
                        diagnostics = metrics
                        resultMessage = "Ecco lo stato del tuo dispositivo: Batteria al ${metrics.batteryPercentage} percento, " +
                                "${String.format("%.1f", metrics.availableRamGb)} GB di RAM disponibili."
                    } else {
                        // Per la ricerca file, verifichiamo i permessi
                        if (intent.type == IntentType.CERCA_FILE) {
                            val hasPermission = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
                                ContextCompat.checkSelfPermission(context, Manifest.permission.READ_MEDIA_IMAGES) == PackageManager.PERMISSION_GRANTED
                            } else {
                                ContextCompat.checkSelfPermission(context, Manifest.permission.READ_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED
                            }
                            
                            if (!hasPermission) {
                                val permissionsToRequest = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
                                    arrayOf(Manifest.permission.READ_MEDIA_IMAGES, Manifest.permission.READ_MEDIA_VIDEO, Manifest.permission.READ_MEDIA_AUDIO)
                                } else {
                                    arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
                                }
                                permissionLauncher.launch(permissionsToRequest)
                                resultMessage = "Ho bisogno del permesso per cercare i file. Per favore, accettalo e riprova."
                            } else {
                                resultMessage = actionDispatcher.dispatch(intent)
                            }
                        } else {
                            resultMessage = actionDispatcher.dispatch(intent)
                        }

                        if (resultMessage.isEmpty()) {
                            resultMessage = "Non sono sicuro di come aiutarti con: $text"
                        }
                    }
                }

                rispostaAssistente = resultMessage
                
                if (voiceEnabled) {
                    ttsManager.speak(resultMessage)
                }

                scope.launch {
                    interactionDao.insertInteraction(
                        InteractionEntity(command = text, response = resultMessage)
                    )
                }
            },
            onErrorCallback = { error ->
                isListening = false
                rispostaAssistente = "Errore: $error"
                ttsManager.speak(error)
            }
        )
    }

    // Aggiornamento periodico diagnostica
    LaunchedEffect(settingsManager.isDiagnosticAutoUpdateEnabled) {
        if (settingsManager.isDiagnosticAutoUpdateEnabled) {
            while (true) {
                diagnostics = diagnosticsManager.getMetrics()
                delay(5000) // Aggiorna ogni 5 secondi
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Assistente Operativo") },
                actions = {
                    IconButton(onClick = {
                        try {
                            val intent = Intent(context, DiagnosticsActivity::class.java)
                            context.startActivity(intent)
                        } catch (e: Exception) {
                            Toast.makeText(context, "Errore diagnostica: ${e.message}", Toast.LENGTH_SHORT).show()
                        }
                    }) {
                        Icon(Icons.Default.Assessment, contentDescription = "Diagnostica")
                    }
                    IconButton(onClick = {
                        try {
                            val intent = Intent(context, HistoryActivity::class.java)
                            context.startActivity(intent)
                        } catch (e: Exception) {
                            Toast.makeText(context, "Errore cronologia: ${e.message}", Toast.LENGTH_SHORT).show()
                        }
                    }) {
                        Icon(Icons.Default.History, contentDescription = "Cronologia")
                    }
                }
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = {
                    if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) 
                        == PackageManager.PERMISSION_GRANTED) {
                        if (isListening) {
                            sttManager.stopListening()
                            isListening = false
                        } else {
                            sttManager.startListening()
                            isListening = true
                            rispostaAssistente = "Ti ascolto..."
                        }
                    } else {
                        permissionLauncher.launch(arrayOf(Manifest.permission.RECORD_AUDIO))
                    }
                },
                containerColor = if (isListening) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.primaryContainer
            ) {
                Icon(
                    imageVector = if (isListening) Icons.Default.Stop else Icons.Default.Mic,
                    contentDescription = "Ascolta"
                )
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(16.dp)
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Dashboard Diagnostica
            DiagnosticsDashboard(diagnostics)

            Spacer(modifier = Modifier.height(16.dp))

            // Impostazioni Rapide
            QuickSettingsRow(
                voiceEnabled = voiceEnabled,
                onVoiceToggle = {
                    voiceEnabled = it
                    settingsManager.isVoiceFeedbackEnabled = it
                },
                safetyLocked = safetyLocked,
                onSafetyToggle = {
                    safetyLocked = it
                    settingsManager.safetyLockEnabled = it
                }
            )

            Spacer(modifier = Modifier.height(16.dp))

            // Sezione Routine Rapide
            RoutineQuickActions(routineManager) { routineText ->
                // Simula il risultato vocale per la routine cliccata
                val res = routineManager.executeRoutineIfMatch(routineText)
                if (res != null) {
                    comandoUtente = routineText
                    rispostaAssistente = res
                    ttsManager.speak(res)
                    scope.launch {
                        interactionDao.insertInteraction(
                            InteractionEntity(command = routineText, response = res)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Suggerimenti Proattivi (Requirement 11)
            ProactiveSuggestionsRow(
                suggestions = commandParser.getProactiveSuggestions(comandoUtente, diagnostics),
                onSuggestionClick = { suggestion ->
                    comandoUtente = suggestion
                    
                    val routineResult = routineManager.executeRoutineIfMatch(suggestion)
                    var res = ""
                    
                    if (routineResult != null) {
                        res = routineResult
                    } else {
                        val intent = commandParser.parseCommand(suggestion)
                        if (intent.type == IntentType.DIAGNOSTICA_AVANZATA) {
                            context.startActivity(Intent(context, DiagnosticsActivity::class.java))
                            res = "Apertura diagnostica avanzata."
                        } else if (intent.type == IntentType.DIAGNOSTICA) {
                            val metrics = diagnosticsManager.getMetrics()
                            diagnostics = metrics
                            res = "Batteria al ${metrics.batteryPercentage}% e RAM libera: ${String.format("%.1f", metrics.availableRamGb)} GB."
                        } else {
                            res = actionDispatcher.dispatch(intent)
                        }
                    }
                    
                    if (res.isEmpty()) res = "Comando eseguito."

                    rispostaAssistente = res
                    if (voiceEnabled) ttsManager.speak(res)
                    scope.launch {
                        interactionDao.insertInteraction(InteractionEntity(command = suggestion, response = res))
                    }
                }
            )

            Spacer(modifier = Modifier.height(16.dp))

            // Area Interazione
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(
                    containerColor = if (isListening) MaterialTheme.colorScheme.tertiaryContainer 
                                    else MaterialTheme.colorScheme.surfaceVariant
                )
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Stato:", style = MaterialTheme.typography.labelLarge)
                        if (isListening) {
                            Spacer(modifier = Modifier.width(8.dp))
                            CircularProgressIndicator(modifier = Modifier.size(12.dp), strokeWidth = 2.dp)
                        }
                    }
                    Text(
                        text = if (isListening) "Sto ascoltando la tua voce..." else if (comandoUtente.isEmpty()) "Nessun comando" else comandoUtente,
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.Bold
                    )
                    
                    HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
                    
                    Text("Risposta:", style = MaterialTheme.typography.labelLarge)
                    Text(
                        text = if (rispostaAssistente.isEmpty()) "In attesa di istruzioni..." else rispostaAssistente,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }
    }
}

@Composable
fun ProactiveSuggestionsRow(suggestions: List<String>, onSuggestionClick: (String) -> Unit) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Text("Suggerimenti Proattivi", style = MaterialTheme.typography.titleSmall)
        Spacer(modifier = Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            suggestions.forEach { suggestion ->
                AssistChip(
                    onClick = { onSuggestionClick(suggestion) },
                    label = { Text(suggestion) }
                )
            }
        }
    }
}

@Composable
fun RoutineQuickActions(routineManager: RoutineManager, onRoutineClick: (String) -> Unit) {
    val routines = routineManager.getAvailableRoutines()
    
    Column(modifier = Modifier.fillMaxWidth()) {
        Text("Routine Rapide", style = MaterialTheme.typography.titleSmall)
        Spacer(modifier = Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            routines.forEach { routine ->
                SuggestionChip(
                    onClick = { onRoutineClick(routine) },
                    label = { Text(routine.replaceFirstChar { it.uppercase() }) }
                )
            }
        }
    }
}

@Composable
fun DiagnosticsDashboard(metrics: DiagnosticsMetrics?) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        elevation = CardDefaults.cardElevation(defaultElevation = 4.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                "Stato Dispositivo",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.primary
            )
            Spacer(modifier = Modifier.height(12.dp))
            
            if (metrics != null) {
                DiagnosticItem("Batteria", "${metrics.batteryPercentage}%", metrics.batteryPercentage / 100f)
                DiagnosticItem("RAM", "${String.format("%.1f", metrics.availableRamGb)} / ${String.format("%.1f", metrics.totalRamGb)} GB", 
                    (metrics.availableRamGb / metrics.totalRamGb).toFloat())
                DiagnosticItem("Storage", "${String.format("%.1f", metrics.availableStorageGb)} / ${String.format("%.1f", metrics.totalStorageGb)} GB", 
                    (metrics.availableStorageGb / metrics.totalStorageGb).toFloat())
            } else {
                Text("Caricamento dati...")
            }
        }
    }
}

@Composable
fun QuickSettingsRow(
    voiceEnabled: Boolean,
    onVoiceToggle: (Boolean) -> Unit,
    safetyLocked: Boolean,
    onSafetyToggle: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceEvenly
    ) {
        FilterChip(
            selected = voiceEnabled,
            onClick = { onVoiceToggle(!voiceEnabled) },
            label = { Text("Feedback Vocale") },
            leadingIcon = if (voiceEnabled) {
                { Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(FilterChipDefaults.IconSize)) }
            } else null
        )
        FilterChip(
            selected = safetyLocked,
            onClick = { onSafetyToggle(!safetyLocked) },
            label = { Text("Blocco Sicurezza") },
            leadingIcon = if (safetyLocked) {
                { Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(FilterChipDefaults.IconSize)) }
            } else null
        )
    }
}

@Composable
fun DiagnosticItem(label: String, value: String, progress: Float) {
    Column(modifier = Modifier.padding(vertical = 4.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(label, style = MaterialTheme.typography.bodySmall)
            Text(value, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold)
        }
        LinearProgressIndicator(
            progress = { progress },
            modifier = Modifier
                .fillMaxWidth()
                .height(8.dp)
                .padding(top = 4.dp),
            color = if (progress < 0.2f) Color.Red else MaterialTheme.colorScheme.primary,
            trackColor = MaterialTheme.colorScheme.surfaceVariant,
        )
    }
}
