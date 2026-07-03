package com.jacopo.assistenteoperativo

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.view.inputmethod.InputMethodManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.compose.setContent
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.jacopo.assistenteoperativo.device.DeviceDiagnosticsManager
import com.jacopo.assistenteoperativo.device.DiagnosticsMetrics
import com.jacopo.assistenteoperativo.device.SettingsManager
import com.jacopo.assistenteoperativo.device.ShakeDetector
import com.jacopo.assistenteoperativo.engine.ActionDispatcher
import com.jacopo.assistenteoperativo.engine.RoutineManager
import com.jacopo.assistenteoperativo.memory.InteractionDao
import com.jacopo.assistenteoperativo.memory.InteractionEntity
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
    private var shakeDetector: ShakeDetector? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val database = AppDatabase.getDatabase(applicationContext)
        val interactionDao = database.interactionDao()

        settingsManager = SettingsManager(this)
        ttsManager = AndroidTextToSpeechManager(this)
        diagnosticsManager = DeviceDiagnosticsManager(this)
        actionDispatcher = ActionDispatcher(this, settingsManager)
        routineManager = RoutineManager(actionDispatcher)

        shakeDetector = ShakeDetector(this) {
            val intent = Intent(this, MainActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                putExtra("FOCUS_INPUT", true)
            }
            startActivity(intent)
        }

        setContent {
            MaterialTheme(
                colorScheme = darkColorScheme(
                    primary = Color(0xFF64B5F6),
                    secondary = Color(0xFF81C784),
                    background = Color(0xFF121212),
                    surface = Color(0xFF1E1E1E)
                )
            ) {
                MainScreen(
                    interactionDao = interactionDao,
                    ttsManager = ttsManager,
                    diagnosticsManager = diagnosticsManager,
                    actionDispatcher = actionDispatcher,
                    routineManager = routineManager,
                    settingsManager = settingsManager,
                    commandParser = commandParser,
                    shouldFocus = intent.getBooleanExtra("FOCUS_INPUT", false)
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        shakeDetector?.start()
    }

    override fun onPause() {
        super.onPause()
        shakeDetector?.stop()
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
    commandParser: LocalCommandParser,
    shouldFocus: Boolean
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    
    var comandoUtente by remember { mutableStateOf("") }
    var rispostaAssistente by remember { mutableStateOf("") }
    var isListening by remember { mutableStateOf(false) }
    var diagnostics by remember { mutableStateOf<DiagnosticsMetrics?>(null) }
    
    val focusRequester = remember { FocusRequester() }
    var isOptimizing by remember { mutableStateOf(false) }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        if (permissions[Manifest.permission.RECORD_AUDIO] == false) {
            Toast.makeText(context, "Permesso microfono richiesto", Toast.LENGTH_SHORT).show()
        }
    }

    val sttManager = remember {
        AndroidSpeechToTextManager(
            context = context,
            onResultCallback = { text ->
                isListening = false
                comandoUtente = text
                
                scope.launch {
                    val intent = commandParser.parseCommand(text)
                    val category = commandParser.determineCategory(intent)
                    val routineResult = routineManager.executeRoutineIfMatch(text)
                    var resultMessage = ""
                    
                    if (routineResult != null) {
                        resultMessage = routineResult
                    } else {
                        if (intent.type == IntentType.DIAGNOSTICA_AVANZATA) {
                            context.startActivity(Intent(context, DiagnosticsActivity::class.java))
                            resultMessage = "Apertura diagnostica avanzata."
                        } else if (intent.type == IntentType.DIAGNOSTICA) {
                            val metrics = diagnosticsManager.getMetrics()
                            diagnostics = metrics
                            resultMessage = "Sistema monitorato."
                        } else {
                            resultMessage = actionDispatcher.dispatch(intent)
                        }
                    }
                    
                    if (resultMessage.isEmpty()) resultMessage = "Comando eseguito."
                    rispostaAssistente = resultMessage
                    // ttsManager.speak(resultMessage)

                    interactionDao.insertInteraction(
                        InteractionEntity(command = text, response = resultMessage, category = category)
                    )
                    comandoUtente = ""
                }
            },
            onErrorCallback = { error ->
                isListening = false
                rispostaAssistente = "Errore: $error"
            }
        )
    }

    LaunchedEffect(Unit) {
        while (true) {
            diagnostics = diagnosticsManager.getMetrics()
            delay(5000)
        }
    }

    LaunchedEffect(shouldFocus) {
        if (shouldFocus) {
            focusRequester.requestFocus()
            val imm = context.getSystemService(InputMethodManager::class.java)
            imm?.showSoftInput(null, InputMethodManager.SHOW_IMPLICIT)
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(Color(0xFF121212), Color(0xFF0D47A1))
                )
            )
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(20.dp)
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Spacer(modifier = Modifier.height(30.dp))
            
            SystemStatusCard(diagnostics)

            Spacer(modifier = Modifier.height(24.dp))

            OutlinedTextField(
                value = comandoUtente,
                onValueChange = { comandoUtente = it },
                placeholder = { Text("What should we do today?", color = Color.Gray) },
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(focusRequester)
                    .background(Color.White.copy(alpha = 0.05f), RoundedCornerShape(20.dp)),
                shape = RoundedCornerShape(20.dp),
                trailingIcon = {
                    IconButton(onClick = {
                        if (comandoUtente.isNotBlank()) {
                            val text = comandoUtente
                            scope.launch {
                                val intent = commandParser.parseCommand(text)
                                val category = commandParser.determineCategory(intent)
                                val routineResult = routineManager.executeRoutineIfMatch(text)
                                val res = routineResult ?: actionDispatcher.dispatch(intent)
                                rispostaAssistente = res
                                ttsManager.speak(res)
                                interactionDao.insertInteraction(
                                    InteractionEntity(command = text, response = res, category = category)
                                )
                                comandoUtente = ""
                            }
                        }
                    }) {
                        Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Send", tint = Color.Cyan)
                    }
                },
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = Color.Cyan,
                    unfocusedBorderColor = Color.White.copy(alpha = 0.2f)
                )
            )

            Spacer(modifier = Modifier.height(24.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                OSActionButton("System", Icons.Default.Assessment) {
                    context.startActivity(Intent(context, DiagnosticsActivity::class.java))
                }
                OSActionButton("History", Icons.Default.History) {
                    context.startActivity(Intent(context, HistoryActivity::class.java))
                }
                OSActionButton("Emergency", Icons.Default.Warning) {
                    scope.launch {
                        val res = routineManager.executeRoutineIfMatch("emergenza")
                        if (res != null) {
                            rispostaAssistente = res
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(24.dp))

            if (rispostaAssistente.isNotEmpty()) {
                Card(
                    colors = CardDefaults.cardColors(containerColor = Color.Cyan.copy(alpha = 0.1f)),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = rispostaAssistente,
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color.Cyan,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            }
            
            Spacer(modifier = Modifier.height(100.dp))
        }

        val scale by animateFloatAsState(if (isOptimizing) 1.5f else 1f, animationSpec = tween(500))
        
        Box(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(bottom = 100.dp, end = 20.dp)
        ) {
            FloatingActionButton(
                onClick = {
                    scope.launch {
                        isOptimizing = true
                        System.gc() 
                        delay(1000)
                        isOptimizing = false
                        rispostaAssistente = "Sistema Ottimizzato. Memoria liberata."
                    }
                },
                containerColor = Color(0xFF00C853),
                modifier = Modifier.scale(scale)
            ) {
                Icon(Icons.Default.Speed, contentDescription = "Optimize", tint = Color.White)
            }
        }

        LargeFloatingActionButton(
            onClick = {
                if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
                    if (isListening) {
                        sttManager.stopListening()
                        isListening = false
                    } else {
                        sttManager.startListening()
                        isListening = true
                        rispostaAssistente = "Listening..."
                    }
                } else {
                    permissionLauncher.launch(arrayOf(Manifest.permission.RECORD_AUDIO))
                }
            },
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 32.dp),
            containerColor = if (isListening) Color.Red else Color.Cyan
        ) {
            Icon(
                imageVector = if (isListening) Icons.Default.GraphicEq else Icons.Default.Mic,
                contentDescription = "Voice",
                modifier = Modifier.size(36.dp),
                tint = Color.Black
            )
        }
    }
}

@Composable
fun SystemStatusCard(metrics: DiagnosticsMetrics?) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = Color.White.copy(alpha = 0.05f)),
        shape = RoundedCornerShape(24.dp)
    ) {
        Column(modifier = Modifier.padding(20.dp)) {
            Text("SYSTEM STATUS", style = MaterialTheme.typography.labelSmall, color = Color.Gray, letterSpacing = 2.sp)
            Spacer(modifier = Modifier.height(16.dp))
            
            if (metrics != null) {
                StatusItem("BATTERY", "${metrics.batteryPercentage}%", metrics.batteryPercentage / 100f, 
                    if (metrics.batteryPercentage > 20) Color.Green else Color.Red)
                StatusItem("RAM", "${String.format("%.1f", metrics.availableRamGb)}G Free", 
                    (metrics.availableRamGb / metrics.totalRamGb).toFloat(), Color.Cyan)
                StatusItem("STORAGE", "${String.format("%.1f", metrics.availableStorageGb)}G Free", 
                    (metrics.availableStorageGb / metrics.totalStorageGb).toFloat(), Color.Magenta)
            } else {
                CircularProgressIndicator(color = Color.Cyan)
            }
        }
    }
}

@Composable
fun StatusItem(label: String, value: String, progress: Float, color: Color) {
    Column(modifier = Modifier.padding(vertical = 8.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, style = MaterialTheme.typography.labelMedium, color = Color.White)
            Text(value, style = MaterialTheme.typography.labelSmall, color = color)
        }
        Spacer(modifier = Modifier.height(4.dp))
        LinearProgressIndicator(
            progress = { progress },
            modifier = Modifier.fillMaxWidth().height(6.dp).clip(CircleShape),
            color = color,
            trackColor = Color.White.copy(alpha = 0.1f)
        )
    }
}

@Composable
fun OSActionButton(label: String, icon: androidx.compose.ui.graphics.vector.ImageVector, onClick: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        FilledIconButton(
            onClick = onClick,
            modifier = Modifier.size(60.dp),
            colors = IconButtonDefaults.filledIconButtonColors(containerColor = Color.White.copy(alpha = 0.1f))
        ) {
            Icon(icon, contentDescription = label, tint = Color.White)
        }
        Spacer(modifier = Modifier.height(4.dp))
        Text(label, style = MaterialTheme.typography.labelSmall, color = Color.Gray)
    }
}