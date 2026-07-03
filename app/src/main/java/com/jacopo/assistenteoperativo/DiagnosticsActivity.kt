package com.jacopo.assistenteoperativo

import android.app.NotificationManager
import android.app.UiModeManager
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.jacopo.assistenteoperativo.device.DeviceDiagnosticsManager
import com.jacopo.assistenteoperativo.device.DiagnosticsMetrics
import com.jacopo.assistenteoperativo.engine.ActionDispatcher
import com.jacopo.assistenteoperativo.device.SettingsManager
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class DiagnosticsActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val diagnosticsManager = DeviceDiagnosticsManager(this)
        val settingsManager = SettingsManager(this)
        val actionDispatcher = ActionDispatcher(this, settingsManager)

        setContent {
            MaterialTheme(
                colorScheme = darkColorScheme(
                    primary = Color(0xFF64B5F6),
                    secondary = Color(0xFF81C784),
                    background = Color(0xFF121212),
                    surface = Color(0xFF1E1E1E)
                )
            ) {
                DiagnosticsScreen(
                    diagnosticsManager = diagnosticsManager,
                    actionDispatcher = actionDispatcher,
                    onBackClick = { 
                        // Corretto: Torna alla MainActivity (Home) invece di chiudere l'app
                        val intent = Intent(this, MainActivity::class.java)
                        intent.addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)
                        startActivity(intent)
                        finish() 
                    }
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun DiagnosticsScreen(
    diagnosticsManager: DeviceDiagnosticsManager, 
    actionDispatcher: ActionDispatcher,
    onBackClick: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var metrics by remember { mutableStateOf<DiagnosticsMetrics?>(null) }
    
    var isFlashlightOn by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        while (true) {
            metrics = diagnosticsManager.getMetrics()
            delay(2000)
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Controlli Sistema") },
                navigationIcon = {
                    IconButton(onClick = onBackClick) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Indietro")
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(16.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(24.dp)
        ) {
            Text("Pannello Rapido", style = MaterialTheme.typography.titleLarge, color = Color.White)
            
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                maxItemsInEachRow = 3,
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // GPS - Ground point
                SystemWidget(
                    icon = Icons.Default.LocationOn,
                    isActive = metrics?.isGpsEnabled ?: false,
                    onClick = { 
                        // GPS non può essere cambiato programmaticamente da app di terze parti (Android 4.4+)
                        context.startActivity(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS)) 
                    }
                )
                
                // Flashlight - Torch (DIRETTO)
                SystemWidget(
                    icon = Icons.Default.FlashlightOn,
                    isActive = isFlashlightOn,
                    onClick = { 
                        isFlashlightOn = !isFlashlightOn
                        scope.launch {
                            actionDispatcher.dispatch(com.jacopo.assistenteoperativo.nlp.CommandIntent(
                                com.jacopo.assistenteoperativo.nlp.IntentType.TORCIA, 
                                "", 
                                mapOf("action" to if (isFlashlightOn) "ON" else "OFF")
                            ))
                        }
                    }
                )
                
                // Airplane Mode
                SystemWidget(
                    icon = Icons.Default.AirplanemodeActive,
                    isActive = Settings.Global.getInt(context.contentResolver, Settings.Global.AIRPLANE_MODE_ON, 0) != 0,
                    onClick = { context.startActivity(Intent(Settings.ACTION_AIRPLANE_MODE_SETTINGS)) }
                )
                
                // Do Not Disturb (DIRETTO se ha i permessi)
                val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                val isDndActive = notificationManager.currentInterruptionFilter != NotificationManager.INTERRUPTION_FILTER_ALL
                SystemWidget(
                    icon = Icons.Default.Brightness3,
                    isActive = isDndActive,
                    onClick = { 
                        if (notificationManager.isNotificationPolicyAccessGranted) {
                            val newFilter = if (isDndActive) NotificationManager.INTERRUPTION_FILTER_ALL else NotificationManager.INTERRUPTION_FILTER_PRIORITY
                            notificationManager.setInterruptionFilter(newFilter)
                        } else {
                            context.startActivity(Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS))
                        }
                    }
                )
                
                // Comfort Vision
                SystemWidget(
                    icon = Icons.Default.Visibility,
                    isActive = false,
                    onClick = { context.startActivity(Intent(Settings.ACTION_DISPLAY_SETTINGS)) }
                )
                
                // Dark Mode (DIRETTO)
                val isDark = (context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
                SystemWidget(
                    icon = Icons.Default.Brightness6,
                    isActive = isDark,
                    onClick = { 
                        val uiModeManager = context.getSystemService(Context.UI_MODE_SERVICE) as UiModeManager
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                           context.startActivity(Intent(Settings.ACTION_DISPLAY_SETTINGS))
                        } else {
                           uiModeManager.nightMode = if (isDark) UiModeManager.MODE_NIGHT_NO else UiModeManager.MODE_NIGHT_YES
                        }
                    }
                )
            }

            Spacer(modifier = Modifier.height(16.dp))
            Text("Statistiche Hardware", style = MaterialTheme.typography.titleMedium, color = Color.Gray)
            
            metrics?.let { m ->
                InfoCard("Batteria", "${m.batteryPercentage}%")
                // Rimesso lo Storage come richiesto
                InfoCard("Spazio Libero", "${String.format("%.2f", m.availableStorageGb)} GB")
                InfoCard("Spazio Totale", "${String.format("%.2f", m.totalStorageGb)} GB")
                InfoCard("RAM Libera", "${String.format("%.2f", m.availableRamGb)} GB")
            }
        }
    }
}

@Composable
fun SystemWidget(icon: ImageVector, isActive: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .size(80.dp)
            .clip(CircleShape)
            .background(if (isActive) Color(0xFF2196F3) else Color(0xFF424242))
            .clickable { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = Color.White,
            modifier = Modifier.size(32.dp)
        )
    }
}

@Composable
fun InfoCard(label: String, value: String) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = Color.White.copy(alpha = 0.05f))
    ) {
        Row(
            modifier = Modifier.padding(16.dp).fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(label, style = MaterialTheme.typography.bodyLarge, color = Color.White)
            Text(value, style = MaterialTheme.typography.bodyLarge, color = Color(0xFF64B5F6))
        }
    }
}