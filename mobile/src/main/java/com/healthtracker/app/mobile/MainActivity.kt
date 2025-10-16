// mobile/src/main/java/com/healthtracker/app/mobile/MainActivity.kt
package com.healthtracker.app.mobile

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import com.healthtracker.app.mobile.data.*
import com.healthtracker.app.mobile.services.DataReceiverService
import com.healthtracker.app.mobile.ui.theme.HealthTrackerTheme
import com.healthtracker.app.models.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import java.text.SimpleDateFormat
import java.util.*

class MainActivity : ComponentActivity() {
    
    private lateinit var dataReceiverService: DataReceiverService
    private lateinit var repository: HealthDataRepository
    
    // State variables
    private val connectionState = mutableStateOf(DataReceiverService.ConnectionState.DISCONNECTED)
    private val latestHeartRate = mutableStateOf<HeartRateData?>(null)
    private val latestSpO2 = mutableStateOf<SpO2Data?>(null)
    private val latestTemperature = mutableStateOf<SkinTemperatureData?>(null)
    private val measurementStatus = mutableStateOf<MeasurementStatus?>(null)
    private val recentDataList = mutableStateOf<List<HealthDataEntity>>(emptyList())
    private val statistics = mutableStateOf<HealthStatistics?>(null)
    
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        
        // Initialize services
        dataReceiverService = DataReceiverService(this)
        val database = HealthDatabase.getDatabase(this)
        repository = HealthDataRepository(database.healthDataDao())
        
        // Setup callbacks
        setupCallbacks()
        
        // Collect states
        collectStates()
        
        // Check permissions
        checkPermissions()
        
        // Load initial data
        loadInitialData()
        
        // Set UI
        setContent {
            HealthTrackerTheme {
                MainScreen()
            }
        }
    }
    
    private fun setupCallbacks() {
        dataReceiverService.onDataReceived = { healthData ->
            // Update UI states
            healthData.heartRate?.let { latestHeartRate.value = it }
            healthData.spO2?.let { latestSpO2.value = it }
            healthData.skinTemperature?.let { latestTemperature.value = it }
            
            // Refresh data list
            loadRecentData()
            updateStatistics()
        }
        
        dataReceiverService.onErrorReceived = { error ->
            runOnUiThread {
                Toast.makeText(this, "Hata: $error", Toast.LENGTH_LONG).show()
            }
        }
    }
    
    private fun collectStates() {
        lifecycleScope.launch {
            // Connection state
            dataReceiverService.connectionState.collect { state ->
                connectionState.value = state
            }
        }
        
        lifecycleScope.launch {
            // Latest values
            dataReceiverService.latestHeartRate.collect { hr ->
                latestHeartRate.value = hr
            }
        }
        
        lifecycleScope.launch {
            dataReceiverService.latestSpO2.collect { sp ->
                latestSpO2.value = sp
            }
        }
        
        lifecycleScope.launch {
            dataReceiverService.latestTemperature.collect { temp ->
                latestTemperature.value = temp
            }
        }
        
        lifecycleScope.launch {
            dataReceiverService.measurementStatus.collect { status ->
                measurementStatus.value = status
            }
        }
    }
    
    private fun checkPermissions() {
        val requiredPermissions = arrayOf(
            Manifest.permission.BLUETOOTH,
            Manifest.permission.BLUETOOTH_ADMIN,
            Manifest.permission.BLUETOOTH_CONNECT,
            Manifest.permission.POST_NOTIFICATIONS  // Android 13+
        )
        
        val permissionsToRequest = requiredPermissions.filter {
            ContextCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED
        }
        
        if (permissionsToRequest.isNotEmpty()) {
            requestPermissionLauncher.launch(permissionsToRequest.toTypedArray())
        }
    }
    
    private val requestPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        val allGranted = permissions.all { it.value }
        if (!allGranted) {
            Toast.makeText(this, "Bluetooth izinleri gerekli", Toast.LENGTH_LONG).show()
        }
    }
    
    private fun loadInitialData() {
        loadRecentData()
        updateStatistics()
    }
    
    private fun loadRecentData() {
        lifecycleScope.launch {
            recentDataList.value = repository.getRecentData(50)
        }
    }
    
    private fun updateStatistics() {
        lifecycleScope.launch {
            val endTime = System.currentTimeMillis()
            val startTime = endTime - (24 * 60 * 60 * 1000) // Son 24 saat
            statistics.value = repository.getStatistics(startTime, endTime)
        }
    }
    
    private fun startMeasurement() {
        lifecycleScope.launch {
            val success = dataReceiverService.sendCommand(DataReceiverService.Command.START_MEASUREMENT)
            if (!success) {
                Toast.makeText(this@MainActivity, "Komut gönderilemedi", Toast.LENGTH_SHORT).show()
            } else {
                // Komut gönderildikten sonra güncel durumu iste
                delay(500) // Kısa bir bekleme
                requestStatus()
            }
        }
    }

    private fun stopMeasurement() {
        lifecycleScope.launch {
            val success = dataReceiverService.sendCommand(DataReceiverService.Command.STOP_MEASUREMENT)
            if (success) {
                // Komut gönderildikten sonra güncel durumu iste
                delay(500) // Kısa bir bekleme
                requestStatus()
            }
        }
    }
    
    private fun requestStatus() {
        lifecycleScope.launch {
            dataReceiverService.sendCommand(DataReceiverService.Command.REQUEST_STATUS)
        }
    }
    
    @OptIn(ExperimentalMaterial3Api::class)
    @Composable
    fun MainScreen() {
        val scrollState = rememberScrollState()
        
        Scaffold(
            topBar = {
                TopAppBar(
                    title = { 
                        Text(
                            "Sağlık İzleme",
                            fontWeight = FontWeight.Bold
                        )
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        titleContentColor = MaterialTheme.colorScheme.onPrimaryContainer
                    ),
                    actions = {
                        IconButton(onClick = { requestStatus() }) {
                            Icon(Icons.Default.Refresh, "Yenile")
                        }
                        IconButton(onClick = { /* Ayarlar */ }) {
                            Icon(Icons.Default.Settings, "Ayarlar")
                        }
                    }
                )
            },
            floatingActionButton = {
                ExtendedFloatingActionButton(
                    onClick = {
                        if (measurementStatus.value?.isAnyActive() == true) {
                            stopMeasurement()
                        } else {
                            startMeasurement()
                        }
                    },
                    containerColor = if (measurementStatus.value?.isAnyActive() == true) 
                        Color.Red else MaterialTheme.colorScheme.primary,
                    contentColor = Color.White
                ) {
                    Icon(
                        imageVector = if (measurementStatus.value?.isAnyActive() == true)
                            Icons.Default.Stop else Icons.Default.PlayArrow,
                        contentDescription = null
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = if (measurementStatus.value?.isAnyActive() == true)
                            "Durdur" else "Başlat"
                    )
                }
            }
        ) { paddingValues ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(paddingValues)
                    .verticalScroll(scrollState)
            ) {
                // Connection Status
                ConnectionStatusCard()
                
                // Real-time Values
                CurrentValuesSection()
                
                // Statistics
                StatisticsSection()
                
                // Recent Data List
                RecentDataSection()
            }
        }
    }
    
    @Composable
    fun ConnectionStatusCard() {
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            colors = CardDefaults.cardColors(
                containerColor = when (connectionState.value) {
                    DataReceiverService.ConnectionState.CONNECTED -> Color(0xFF4CAF50)
                    DataReceiverService.ConnectionState.CONNECTING -> Color(0xFFFFC107)
                    DataReceiverService.ConnectionState.DISCONNECTED -> Color(0xFFF44336)
                }
            )
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.Watch,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(24.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = when (connectionState.value) {
                            DataReceiverService.ConnectionState.CONNECTED -> "Saat Bağlı"
                            DataReceiverService.ConnectionState.CONNECTING -> "Bağlanıyor..."
                            DataReceiverService.ConnectionState.DISCONNECTED -> "Bağlı Değil"
                        },
                        color = Color.White,
                        fontWeight = FontWeight.Bold
                    )
                }
                
                if (measurementStatus.value?.isAnyActive() == true) {
                    Badge(
                        containerColor = Color.White,
                        contentColor = Color(0xFF4CAF50)
                    ) {
                        Text("AKTİF")
                    }
                }
            }
        }
    }
    
    @Composable
    fun CurrentValuesSection() {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            // Heart Rate Card
            ValueCard(
                title = "Kalp Hızı",
                value = latestHeartRate.value?.bpm?.toString() ?: "--",
                unit = "bpm",
                icon = Icons.Default.Favorite,
                color = Color(0xFFE91E63),
                modifier = Modifier.weight(1f)
            )
            
            Spacer(Modifier.width(8.dp))
            
            // SpO2 Card - Samsung SDK gerekiyor
            Card(
                modifier = Modifier
                    .weight(1f)
                    .padding(vertical = 8.dp),
                colors = CardDefaults.cardColors(
                    containerColor = Color.Gray.copy(alpha = 0.1f)
                ),
                border = BorderStroke(1.dp, Color.Gray.copy(alpha = 0.3f))
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(
                        imageVector = Icons.Default.Air,
                        contentDescription = null,
                        tint = Color.Gray,
                        modifier = Modifier.size(24.dp)
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "Oksijen",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "Samsung SDK",
                        fontSize = 10.sp,
                        color = Color.Gray,
                        textAlign = TextAlign.Center
                    )
                    Text(
                        text = "gerekiyor",
                        fontSize = 10.sp,
                        color = Color.Gray,
                        textAlign = TextAlign.Center
                    )
                }
            }

            Spacer(Modifier.width(8.dp))

            // Temperature Card - Samsung SDK gerekiyor
            Card(
                modifier = Modifier
                    .weight(1f)
                    .padding(vertical = 8.dp),
                colors = CardDefaults.cardColors(
                    containerColor = Color.Gray.copy(alpha = 0.1f)
                ),
                border = BorderStroke(1.dp, Color.Gray.copy(alpha = 0.3f))
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(
                        imageVector = Icons.Default.Thermostat,
                        contentDescription = null,
                        tint = Color.Gray,
                        modifier = Modifier.size(24.dp)
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "Sıcaklık",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "Samsung SDK",
                        fontSize = 10.sp,
                        color = Color.Gray,
                        textAlign = TextAlign.Center
                    )
                    Text(
                        text = "gerekiyor",
                        fontSize = 10.sp,
                        color = Color.Gray,
                        textAlign = TextAlign.Center
                    )
                }
            }
        }
    }
    
    @Composable
    fun ValueCard(
        title: String,
        value: String,
        unit: String,
        icon: ImageVector,
        color: Color,
        modifier: Modifier = Modifier
    ) {
        Card(
            modifier = modifier
                .padding(vertical = 8.dp),
            colors = CardDefaults.cardColors(
                containerColor = color.copy(alpha = 0.1f)
            ),
            border = BorderStroke(1.dp, color.copy(alpha = 0.3f))
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(12.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = color,
                    modifier = Modifier.size(24.dp)
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = title,
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(4.dp))
                Row(
                    verticalAlignment = Alignment.Bottom
                ) {
                    Text(
                        text = value,
                        fontSize = 24.sp,
                        fontWeight = FontWeight.Bold,
                        color = color
                    )
                    Text(
                        text = unit,
                        fontSize = 14.sp,
                        color = color.copy(alpha = 0.7f),
                        modifier = Modifier.padding(bottom = 2.dp, start = 2.dp)
                    )
                }
            }
        }
    }
    
    @Composable
    fun StatisticsSection() {
        statistics.value?.let { stats ->
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.secondaryContainer
                )
            ) {
                Column(
                    modifier = Modifier.padding(16.dp)
                ) {
                    Text(
                        text = "24 Saatlik İstatistikler",
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp,
                        color = MaterialTheme.colorScheme.onSecondaryContainer
                    )
                    
                    Spacer(Modifier.height(12.dp))
                    
                    // Stats Grid
                    Row(Modifier.fillMaxWidth()) {
                        StatItem(
                            label = "Ort. Kalp",
                            value = String.format("%.0f", stats.avgHeartRate),
                            modifier = Modifier.weight(1f)
                        )
                        StatItem(
                            label = "Min/Max",
                            value = "${stats.minHeartRate}/${stats.maxHeartRate}",
                            modifier = Modifier.weight(1f)
                        )
                        StatItem(
                            label = "Veri Sayısı",
                            value = stats.dataCount.toString(),
                            modifier = Modifier.weight(1f)
                        )
                    }
                    
                    Spacer(Modifier.height(8.dp))
                    
                    Row(Modifier.fillMaxWidth()) {
                        StatItem(
                            label = "Ort. SpO2",
                            value = String.format("%.1f%%", stats.avgSpO2),
                            modifier = Modifier.weight(1f)
                        )
                        StatItem(
                            label = "Ort. Sıcaklık",
                            value = String.format("%.1f°C", stats.avgTemperature),
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }
    }
    
    @Composable
    fun StatItem(
        label: String,
        value: String,
        modifier: Modifier = Modifier
    ) {
        Column(
            modifier = modifier,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = label,
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = value,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSecondaryContainer
            )
        }
    }
    
    @Composable
    fun RecentDataSection() {
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
                .height(300.dp),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surface
            )
        ) {
            Column(
                modifier = Modifier.padding(16.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Son Ölçümler",
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp
                    )
                    TextButton(onClick = { loadRecentData() }) {
                        Text("Yenile")
                    }
                }
                
                Spacer(Modifier.height(8.dp))
                
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    items(recentDataList.value) { data ->
                        DataListItem(data)
                    }
                }
            }
        }
    }
    
    @Composable
    fun DataListItem(data: HealthDataEntity) {
        val dateFormat = SimpleDateFormat("HH:mm:ss", Locale.getDefault())
        
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceVariant
            )
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = dateFormat.format(Date(data.timestamp)),
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                
                Row(
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    data.heartRate?.let {
                        DataChip("❤️ $it", Color(0xFFE91E63))
                    }
                    data.spO2?.let {
                        DataChip("🫁 ${it.toInt()}%", Color(0xFF03A9F4))
                    }
                    data.skinTemperature?.let {
                        DataChip("🌡️ ${String.format("%.1f", it)}°", Color(0xFFFF9800))
                    }
                }
            }
        }
    }
    
    @Composable
    fun DataChip(text: String, color: Color) {
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = color.copy(alpha = 0.2f),
            border = BorderStroke(1.dp, color.copy(alpha = 0.5f))
        ) {
            Text(
                text = text,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                fontSize = 11.sp,
                color = color
            )
        }
    }
    
    override fun onDestroy() {
        dataReceiverService.cleanup()
        super.onDestroy()
    }
}
