package com.jacopo.assistenteoperativo

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.jacopo.assistenteoperativo.memory.InteractionEntity
import com.jacopo.assistenteoperativo.memory.InteractionDao
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.*

class HistoryActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val database = AppDatabase.getDatabase(applicationContext)
        val interactionDao = database.interactionDao()

        setContent {
            MaterialTheme(
                colorScheme = darkColorScheme(
                    primary = Color(0xFF64B5F6),
                    secondary = Color(0xFF81C784),
                    background = Color(0xFF121212),
                    surface = Color(0xFF1E1E1E)
                )
            ) {
                HistoryScreen(
                    interactionDao = interactionDao,
                    onBackClick = { 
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HistoryScreen(interactionDao: InteractionDao, onBackClick: () -> Unit) {
    val interactions by interactionDao.getAllInteractions().collectAsState(initial = emptyList())
    val scope = rememberCoroutineScope()
    val context = LocalContext.current

    var selectedCategory by remember { mutableStateOf("ALL") }
    val categories = listOf("ALL", "SYSTEM", "NOTE", "DIAGNOSTIC", "TASK")

    val filteredInteractions = remember(interactions, selectedCategory) {
        if (selectedCategory == "ALL") interactions 
        else interactions.filter { it.category == selectedCategory }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Cronologia OS") },
                navigationIcon = {
                    IconButton(onClick = onBackClick) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    IconButton(onClick = {
                        scope.launch {
                            exportHistoryToText(context, interactions)
                        }
                    }) {
                        Icon(Icons.Default.FileDownload, contentDescription = "Export")
                    }
                    TextButton(onClick = {
                        scope.launch { interactionDao.deleteAllInteractions() }
                    }) {
                        Text("Clear", color = MaterialTheme.colorScheme.error)
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(modifier = Modifier.padding(innerPadding)) {
            ScrollableTabRow(
                selectedTabIndex = categories.indexOf(selectedCategory),
                edgePadding = 16.dp,
                containerColor = MaterialTheme.colorScheme.surface,
                contentColor = MaterialTheme.colorScheme.primary
            ) {
                categories.forEach { category ->
                    Tab(
                        selected = selectedCategory == category,
                        onClick = { selectedCategory = category },
                        text = { Text(category) }
                    )
                }
            }

            if (filteredInteractions.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text("Nessun record in questa categoria", style = MaterialTheme.typography.bodyLarge)
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(filteredInteractions) { interaction ->
                        HistoryCard(interaction = interaction)
                    }
                }
            }
        }
    }
}

@Composable
fun HistoryCard(interaction: InteractionEntity) {
    val sdf = SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault())
    val dateString = sdf.format(Date(interaction.timestamp))

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(text = dateString, style = MaterialTheme.typography.labelSmall, color = Color.Gray)
                if (interaction.isPinned) {
                    Icon(Icons.Default.PushPin, contentDescription = "Pinned", modifier = Modifier.size(12.dp), tint = Color.Yellow)
                }
            }
            Text(text = "[${interaction.category}]", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.secondary)
            Spacer(modifier = Modifier.height(4.dp))
            Text(text = "Comando: ${interaction.command}", style = MaterialTheme.typography.bodyLarge)
            Text(text = "Risposta: ${interaction.response}", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
        }
    }
}

private suspend fun exportHistoryToText(context: Context, interactions: List<InteractionEntity>) {
    withContext(Dispatchers.IO) {
        try {
            val fileName = "History_OS_${System.currentTimeMillis()}.txt"
            val file = File(context.getExternalFilesDir(null), fileName)
            val content = StringBuilder()
            
            content.append("ASSISTENTE OPERATIVO - LOG CRONOLOGIA\n")
            content.append("Generato il: ${Date()}\n")
            content.append("-------------------------------------------\n\n")
            
            interactions.forEach {
                content.append("Data: ${Date(it.timestamp)}\n")
                content.append("Categoria: ${it.category}\n")
                content.append("Comando: ${it.command}\n")
                content.append("Risposta: ${it.response}\n")
                content.append("-------------------------------------------\n")
            }
            
            file.writeText(content.toString())
            
            withContext(Dispatchers.Main) {
                Toast.makeText(context, "Log esportato in: ${file.absolutePath}", Toast.LENGTH_LONG).show()
            }
        } catch (e: Exception) {
            withContext(Dispatchers.Main) {
                Toast.makeText(context, "Errore durante l'esportazione: ${e.message}", Toast.LENGTH_SHORT).show()
            }
        }
    }
}