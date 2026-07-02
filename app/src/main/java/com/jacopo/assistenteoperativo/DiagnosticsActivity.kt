package com.jacopo.assistenteoperativo

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.jacopo.assistenteoperativo.device.DeviceDiagnosticsManager
import com.jacopo.assistenteoperativo.device.DiagnosticsMetrics
import kotlinx.coroutines.delay

class DiagnosticsActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val diagnosticsManager = DeviceDiagnosticsManager(this)

        setContent {
            MaterialTheme {
                DiagnosticsScreen(
                    diagnosticsManager = diagnosticsManager,
                    onBackClick = { finish() }
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DiagnosticsScreen(diagnosticsManager: DeviceDiagnosticsManager, onBackClick: () -> Unit) {
    var metrics by remember { mutableStateOf<DiagnosticsMetrics?>(null) }

    LaunchedEffect(Unit) {
        while (true) {
            metrics = diagnosticsManager.getMetrics()
            delay(2000)
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Diagnostica Avanzata") },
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
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            metrics?.let { m ->
                InfoCard("Batteria", "${m.batteryPercentage}%")
                InfoCard("RAM Disponibile", "${String.format("%.2f", m.availableRamGb)} GB")
                InfoCard("RAM Totale", "${String.format("%.2f", m.totalRamGb)} GB")
                InfoCard("Archiviazione Libera", "${String.format("%.2f", m.availableStorageGb)} GB")
                InfoCard("Archiviazione Totale", "${String.format("%.2f", m.totalStorageGb)} GB")
                
                Spacer(modifier = Modifier.height(8.dp))
                Text("Stato Sensori", style = MaterialTheme.typography.titleMedium)
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        SensorStatusItem("GPS (Localizzazione)", m.isGpsEnabled)
                        SensorStatusItem("Accelerometro (Movimento)", m.hasAccelerometer)
                        SensorStatusItem("Sensore Prossimità", m.isProximitySensorActive)
                    }
                }
            } ?: Box(modifier = Modifier.fillMaxSize()) {
                CircularProgressIndicator(modifier = Modifier.padding(16.dp))
            }
        }
    }
}

@Composable
fun SensorStatusItem(name: String, isActive: Boolean) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(name, style = MaterialTheme.typography.bodyMedium)
        Text(
            if (isActive) "Attivo/Presente" else "Non attivo/Assente",
            style = MaterialTheme.typography.bodyMedium,
            color = if (isActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
        )
    }
}

@Composable
fun InfoCard(label: String, value: String) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .padding(16.dp)
                .fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(label, style = MaterialTheme.typography.bodyLarge)
            Text(value, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.primary)
        }
    }
}