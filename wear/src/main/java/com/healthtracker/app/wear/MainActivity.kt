// wear/src/main/java/com/healthtracker/app/wear/MainActivity.kt
package com.healthtracker.app.wear

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import androidx.wear.compose.material.*
import com.google.accompanist.permissions.*
import com.healthtracker.app.models.*
import com.healthtracker.app.wear.services.*
import com.healthtracker.app.wear.ui.theme.HealthTrackerTheme
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import java.text.SimpleDateFormat
import java.util.*

class MainActivity : ComponentActivity() {
    
    companion object {
        private const val TAG = "WearMainActivity"
    }
    
    private lateinit var healthServicesManager: HealthServicesManager
    private lateinit var communicationService: DataCommunicationService
    
    // State variables
    private val heartRateState = mutableStateOf<HeartRateData?>(null)
    private val spO2State = mutableStateOf<SpO2Data?>(null)
    private val temperatureState = mutableStateOf<SkinTemperatureData?>(null)
    private val connectionState = mutableStateOf(DataCommunicationService.ConnectionState.DISCONNECTED)
    private val measurementActive = mutableStateOf(false)
    private val errorMessage = mutableStateOf<String?>(null)
    
    // Coroutine jobs
    private var measurementJob: Job? = null
    
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        
        // Initialize services
        healthServicesManager = HealthServicesManager(this)
        communicationService = DataCommunicationService(this)
        
        // Setup command listener
        communicationService.onCommandReceived = { command ->
            handleCommand(command)
        }
        
        // Monitor connection state
        lifecycleScope.launch {
            communicationService.connectionState.collect { state ->
                connectionState.value = state
            }
        }
        
        // Check and request permissions
        checkPermissions()
        
        // Set UI
        setContent {
            HealthTrackerTheme {
                WearApp()
            }
        }
    }
    
    private fun checkPermissions() {
        val requiredPermissions = arrayOf(
            Manifest.permission.BODY_SENSORS,
            Manifest.permission.ACTIVITY_RECOGNITION,
            Manifest.permission.ACCESS_FINE_LOCATION  // Bazı sensörler için gerekebilir
        )
        
        val permissionsToRequest = requiredPermissions.filter {
            ContextCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED
        }
        
        if (permissionsToRequest.isNotEmpty()) {
            requestPermissionLauncher.launch(permissionsToRequest.toTypedArray())
        } else {
            // İzinler verilmiş, ölçüme hazır
            checkCapabilities()
        }
    }
    
    private val requestPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        val allGranted = permissions.all { it.value }
        if (allGranted) {
            checkCapabilities()
        } else {
            errorMessage.value = "İzinler verilmedi. Uygulama düzgün çalışmayabilir."
        }
    }
    
    private fun checkCapabilities() {
        lifecycleScope.launch {
            val hasHeartRate = healthServicesManager.hasHeartRateCapability()
            val hasSpO2 = healthServicesManager.hasSpO2Capability()
            val hasTemp = healthServicesManager.hasSkinTemperatureCapability()
            
            Log.d(TAG, "Kapasiteler - HR: $hasHeartRate, SpO2: $hasSpO2, Temp: $hasTemp")
            
            if (!hasHeartRate && !hasSpO2 && !hasTemp) {
                // Health Services desteklemiyorsa, alternatif sensör yöntemini kullan
                Log.w(TAG, "Health Services özellikleri sınırlı, alternatif yöntem kullanılacak")
            }
            
            // Mevcut veri tiplerini listele (debug için)
            val availableTypes = healthServicesManager.listAvailableDataTypes()
            Log.d(TAG, "Mevcut veri tipleri: $availableTypes")
        }
    }
    
    private fun startMeasurement() {
        if (measurementActive.value) return
        
        measurementActive.value = true
        errorMessage.value = null
        
        measurementJob = lifecycleScope.launch {
            try {
                // Sadece gerçek heart rate ölçümü başlat
                launch {
                    healthServicesManager.startHeartRateMeasurement().collect { heartRate ->
                        heartRateState.value = heartRate
                        communicationService.bufferHealthData(
                            HealthData(heartRate = heartRate, deviceId = android.os.Build.MODEL)
                        )
                    }
                }

                // SpO2 ve Temperature için Samsung SDK gerekiyor
                // Simülasyon kaldırıldı - sadece gerçek veriler gösteriliyor

                // Düzenli durum güncellemesi gönder
                launch {
                    while (measurementActive.value) {
                        delay(5000) // 5 saniyede bir
                        sendCurrentStatus()
                    }
                }

            } catch (e: Exception) {
                Log.e(TAG, "Ölçüm hatası: ${e.message}")
                errorMessage.value = "Ölçüm başlatılamadı: ${e.message}"
                measurementActive.value = false
            }
        }
    }
    
    private fun stopMeasurement() {
        measurementActive.value = false
        measurementJob?.cancel()
        measurementJob = null
        
        lifecycleScope.launch {
            healthServicesManager.stopAllMeasurements()
            sendCurrentStatus()
        }
    }
    
    private fun handleCommand(command: DataCommunicationService.Command) {
        when (command) {
            DataCommunicationService.Command.START_MEASUREMENT -> startMeasurement()
            DataCommunicationService.Command.STOP_MEASUREMENT -> stopMeasurement()
            DataCommunicationService.Command.REQUEST_STATUS -> {
                lifecycleScope.launch { sendCurrentStatus() }
            }
        }
    }
    
    private suspend fun sendCurrentStatus() {
        val status = MeasurementStatus(
            isHeartRateActive = measurementActive.value,
            isSpO2Active = false, // Samsung SDK gerekiyor
            isTemperatureActive = false, // Samsung SDK gerekiyor
            lastHeartRateTime = heartRateState.value?.timestamp,
            lastSpO2Time = null,
            lastTemperatureTime = null,
            errorMessage = errorMessage.value
        )
        communicationService.sendMeasurementStatus(status)
    }
    
    @OptIn(ExperimentalPermissionsApi::class)
    @Composable
    fun WearApp() {
        val listState = rememberScalingLazyListState()
        
        Scaffold(
            timeText = {
                TimeText()
            },
            vignette = {
                Vignette(vignettePosition = VignettePosition.TopAndBottom)
            },
            positionIndicator = {
                PositionIndicator(scalingLazyListState = listState)
            }
        ) {
            ScalingLazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colors.background),
                contentPadding = PaddingValues(
                    top = 40.dp,
                    start = 8.dp,
                    end = 8.dp,
                    bottom = 40.dp
                ),
                verticalArrangement = Arrangement.spacedBy(4.dp),
                state = listState
            ) {
                // Başlık
                item {
                    Text(
                        text = "Sağlık İzleme",
                        modifier = Modifier.fillMaxWidth(),
                        textAlign = TextAlign.Center,
                        color = MaterialTheme.colors.primary,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
                
                // Bağlantı durumu
                item {
                    ConnectionStatusCard(connectionState.value)
                }
                
                // Kalp hızı kartı
                item {
                    HealthDataCard(
                        title = "❤️ Kalp Hızı",
                        value = heartRateState.value?.let { "${it.bpm} bpm" } ?: "--",
                        status = heartRateState.value?.let { 
                            if (it.isValid()) "Normal" else "Geçersiz" 
                        } ?: "Bekleniyor",
                        backgroundColor = if (heartRateState.value != null) 
                            Color(0xFFFF6B6B) else Color.Gray
                    )
                }
                
                // SpO2 kartı - Samsung SDK gerekiyor
                item {
                    Card(
                        onClick = {},
                        modifier = Modifier.fillMaxWidth(),
                        backgroundPainter = CardDefaults.cardBackgroundPainter(
                            startBackgroundColor = Color.Gray.copy(alpha = 0.5f),
                            endBackgroundColor = Color.Gray.copy(alpha = 0.2f)
                        )
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = "🫁 Oksijen",
                                fontSize = 12.sp,
                                color = Color.White,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "Samsung SDK",
                                fontSize = 10.sp,
                                color = Color.White.copy(alpha = 0.7f)
                            )
                            Text(
                                text = "gerekiyor",
                                fontSize = 10.sp,
                                color = Color.White.copy(alpha = 0.7f)
                            )
                        }
                    }
                }

                // Sıcaklık kartı - Samsung SDK gerekiyor
                item {
                    Card(
                        onClick = {},
                        modifier = Modifier.fillMaxWidth(),
                        backgroundPainter = CardDefaults.cardBackgroundPainter(
                            startBackgroundColor = Color.Gray.copy(alpha = 0.5f),
                            endBackgroundColor = Color.Gray.copy(alpha = 0.2f)
                        )
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = "🌡️ Sıcaklık",
                                fontSize = 12.sp,
                                color = Color.White,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "Samsung SDK",
                                fontSize = 10.sp,
                                color = Color.White.copy(alpha = 0.7f)
                            )
                            Text(
                                text = "gerekiyor",
                                fontSize = 10.sp,
                                color = Color.White.copy(alpha = 0.7f)
                            )
                        }
                    }
                }
                
                // Kontrol butonları
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        CompactChip(
                            onClick = { 
                                if (measurementActive.value) stopMeasurement() 
                                else startMeasurement() 
                            },
                            label = {
                                Text(
                                    text = if (measurementActive.value) "Durdur" else "Başlat",
                                    fontSize = 12.sp
                                )
                            },
                            colors = ChipDefaults.chipColors(
                                backgroundColor = if (measurementActive.value) 
                                    Color.Red else Color.Green
                            )
                        )
                    }
                }
                
                // Hata mesajı
                errorMessage.value?.let { error ->
                    item {
                        Card(
                            onClick = {},
                            modifier = Modifier.fillMaxWidth(),
                            backgroundPainter = CardDefaults.cardBackgroundPainter(
                                startBackgroundColor = Color(0xFFB71C1C),
                                endBackgroundColor = Color(0xFF880E4F)
                            )
                        ) {
                            Text(
                                text = error,
                                modifier = Modifier.padding(8.dp),
                                fontSize = 10.sp,
                                color = Color.White,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }
                
                // Son güncelleme zamanı
                item {
                    val time = remember { SimpleDateFormat("HH:mm:ss", Locale.getDefault()) }
                    Text(
                        text = "Son: ${time.format(Date())}",
                        modifier = Modifier.fillMaxWidth(),
                        textAlign = TextAlign.Center,
                        fontSize = 10.sp,
                        color = Color.Gray
                    )
                }
            }
        }
    }
    
    @Composable
    fun ConnectionStatusCard(state: DataCommunicationService.ConnectionState) {
        Card(
            onClick = {},
            modifier = Modifier.fillMaxWidth(),
            backgroundPainter = CardDefaults.cardBackgroundPainter(
                startBackgroundColor = when(state) {
                    DataCommunicationService.ConnectionState.CONNECTED -> Color(0xFF2E7D32)
                    DataCommunicationService.ConnectionState.CONNECTING -> Color(0xFFF57C00)
                    DataCommunicationService.ConnectionState.DISCONNECTED -> Color(0xFFB71C1C)
                },
                endBackgroundColor = MaterialTheme.colors.surface
            )
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(8.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = when(state) {
                        DataCommunicationService.ConnectionState.CONNECTED -> "📱 Bağlı"
                        DataCommunicationService.ConnectionState.CONNECTING -> "🔄 Bağlanıyor"
                        DataCommunicationService.ConnectionState.DISCONNECTED -> "❌ Bağlı Değil"
                    },
                    fontSize = 12.sp,
                    color = Color.White
                )
            }
        }
    }
    
    @Composable
    fun HealthDataCard(
        title: String,
        value: String,
        status: String,
        backgroundColor: Color
    ) {
        Card(
            onClick = {},
            modifier = Modifier.fillMaxWidth(),
            backgroundPainter = CardDefaults.cardBackgroundPainter(
                startBackgroundColor = backgroundColor.copy(alpha = 0.7f),
                endBackgroundColor = backgroundColor.copy(alpha = 0.3f)
            )
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(12.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = title,
                    fontSize = 12.sp,
                    color = Color.White,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = value,
                    fontSize = 20.sp,
                    color = Color.White,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = status,
                    fontSize = 10.sp,
                    color = Color.White.copy(alpha = 0.8f)
                )
            }
        }
    }
    
    override fun onDestroy() {
        stopMeasurement()
        communicationService.cleanup()
        super.onDestroy()
    }
}
