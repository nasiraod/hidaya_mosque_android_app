package com.example.hidaya_mosque

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.text.format.DateFormat
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.glance.appwidget.updateAll
import com.example.hidaya_mosque.ui.theme.Hidaya_mosqueTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        
        // Start background worker
        PrayerUpdateWorker.enqueuePeriodicWork(this)

        setContent {
            Hidaya_mosqueTheme {
                Scaffold(
                    modifier = Modifier.fillMaxSize()
                ) { innerPadding ->
                    PrayerTimesScreen(modifier = Modifier.padding(innerPadding))
                }
            }
        }
    }
}

@Composable
fun PrayerTimesScreen(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val parser = remember { PrayerTimesParser() }
    val repository = remember { PrayerRepository(context) }
    
    var prayerTimesState by remember { mutableStateOf<PrayerTimesToday?>(repository.getCachedPrayerTimes()) }
    var isLoading by remember { mutableStateOf(false) }
    var currentTime by remember { mutableStateOf(LocalTime.now()) }
    var isNotificationEnabled by remember { mutableStateOf(repository.isNotificationEnabled()) }

    val is24HourFormat = DateFormat.is24HourFormat(context)
    val displayFormatter = if (is24HourFormat) {
        DateTimeFormatter.ofPattern("HH:mm", Locale.getDefault())
    } else {
        DateTimeFormatter.ofPattern("h:mm a", Locale.getDefault())
    }

    // Permission launcher for Android 13+
    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        if (isGranted) {
            repository.setNotificationEnabled(true)
            isNotificationEnabled = true
            context.startForegroundService(Intent(context, PrayerForegroundService::class.java))
        }
    }

    fun toggleNotification(enabled: Boolean) {
        if (enabled) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                if (ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) {
                    repository.setNotificationEnabled(true)
                    isNotificationEnabled = true
                    context.startForegroundService(Intent(context, PrayerForegroundService::class.java))
                } else {
                    permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
            } else {
                repository.setNotificationEnabled(true)
                isNotificationEnabled = true
                context.startForegroundService(Intent(context, PrayerForegroundService::class.java))
            }
        } else {
            repository.setNotificationEnabled(false)
            isNotificationEnabled = false
            context.stopService(Intent(context, PrayerForegroundService::class.java))
        }
    }

    fun refreshData() {
        scope.launch {
            isLoading = true
            val newData = parser.fetchPrayerTimes()
            if (newData.prayerTimes.isNotEmpty()) {
                repository.savePrayerTimes(newData)
                prayerTimesState = newData
                PrayerWidget().updateAll(context)
            }
            isLoading = false
        }
    }

    LaunchedEffect(Unit) {
        val today = LocalDate.now().toString()
        if (prayerTimesState == null || prayerTimesState?.prayerTimes?.isEmpty() == true) {
            refreshData()
        } else if (prayerTimesState?.fetchedDate != today) {
            refreshData()
        }
        
        // Ensure service is running if enabled
        if (isNotificationEnabled) {
            context.startForegroundService(Intent(context, PrayerForegroundService::class.java))
        }
    }

    LaunchedEffect(Unit) {
        while (true) {
            currentTime = LocalTime.now()
            delay(1000)
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        if (isLoading && prayerTimesState == null) {
            Column(
                modifier = Modifier.fillMaxSize(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                CircularProgressIndicator()
                Text("Fetching prayer times...", modifier = Modifier.padding(top = 16.dp))
            }
        } else {
            val data = prayerTimesState
            if (data != null && data.prayerTimes.isNotEmpty()) {
                val parseFormatter = DateTimeFormatter.ofPattern("h:mm a", Locale.ENGLISH)
                
                val azanTargets = data.prayerTimes.mapNotNull { prayer ->
                    try {
                        val azanTime = LocalTime.parse(prayer.azan.uppercase(), parseFormatter)
                        "${prayer.name} (Azan)" to azanTime
                    } catch (e: Exception) { null }
                }.sortedBy { it.second }

                val iqamaTargets = data.prayerTimes.mapNotNull { prayer ->
                    try {
                        if (prayer.iqama != "-" && prayer.iqama != prayer.azan) {
                            val iqamaTime = LocalTime.parse(prayer.iqama.uppercase(), parseFormatter)
                            "${prayer.name} (Iqama)" to iqamaTime
                        } else null
                    } catch (e: Exception) { null }
                }.sortedBy { it.second }

                val nextAzan = azanTargets.firstOrNull { it.second.isAfter(currentTime) } ?: azanTargets.first()
                val nextIqama = iqamaTargets.firstOrNull { it.second.isAfter(currentTime) } ?: iqamaTargets.first()

                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Hidaya Mosque",
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold
                        )
                        IconButton(onClick = { refreshData() }, enabled = !isLoading) {
                            if (isLoading) CircularProgressIndicator(modifier = Modifier.size(24.dp))
                            else Icon(Icons.Default.Refresh, contentDescription = "Refresh")
                        }
                    }
                    
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column {
                            data.lastUpdated?.let {
                                Text(
                                    text = "Retrieved: $it",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.outline
                                )
                            }
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("Notification", style = MaterialTheme.typography.labelMedium)
                            Switch(
                                checked = isNotificationEnabled,
                                onCheckedChange = { toggleNotification(it) },
                                modifier = Modifier.scale(0.7f)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))
                    
                    val azanSeconds = java.time.Duration.between(currentTime, nextAzan.second).seconds.let { if (it < 0) it + 86400 else it }
                    val azanCountdown = String.format("%02d:%02d:%02d", azanSeconds / 3600, (azanSeconds % 3600) / 60, azanSeconds % 60)
                    Text(
                        text = "Next: ${nextAzan.first} in $azanCountdown",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.primary
                    )

                    val iqamaSeconds = java.time.Duration.between(currentTime, nextIqama.second).seconds.let { if (it < 0) it + 86400 else it }
                    val iqamaCountdown = String.format("%02d:%02d:%02d", iqamaSeconds / 3600, (iqamaSeconds % 3600) / 60, iqamaSeconds % 60)
                    Text(
                        text = "Next: ${nextIqama.first} in $iqamaCountdown",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.secondary
                    )

                    Spacer(modifier = Modifier.height(16.dp))

                    LazyColumn {
                        item {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text("Prayer", fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                                Text("Azan", fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                                Text("Iqama", fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                            }
                        }
                        items(data.prayerTimes) { prayer ->
                            val azanFormatted = try {
                                LocalTime.parse(prayer.azan.uppercase(), parseFormatter).format(displayFormatter)
                            } catch (e: Exception) { prayer.azan }
                            
                            val iqamaFormatted = if (prayer.iqama == "-") "-" else {
                                try {
                                    LocalTime.parse(prayer.iqama.uppercase(), parseFormatter).format(displayFormatter)
                                } catch (e: Exception) { prayer.iqama }
                            }

                            Card(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 4.dp)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .padding(16.dp)
                                        .fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(prayer.name, modifier = Modifier.weight(1f))
                                    Text(azanFormatted, modifier = Modifier.weight(1f))
                                    Text(iqamaFormatted, modifier = Modifier.weight(1f))
                                }
                            }
                        }
                    }
                }
            } else {
                Column(
                    modifier = Modifier.fillMaxSize(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Text("No cached data found.")
                    Button(onClick = { refreshData() }, enabled = !isLoading, modifier = Modifier.padding(top = 16.dp)) {
                        Text(if (isLoading) "Fetching..." else "Download Data")
                    }
                }
            }
        }
    }
}
