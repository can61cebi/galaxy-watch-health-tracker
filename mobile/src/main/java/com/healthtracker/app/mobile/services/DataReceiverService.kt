// mobile/src/main/java/com/healthtracker/app/mobile/services/DataReceiverService.kt
package com.healthtracker.app.mobile.services

import android.content.Context
import android.util.Log
import com.google.android.gms.wearable.*
import com.healthtracker.app.models.*
import com.healthtracker.app.mobile.data.HealthDatabase
import com.healthtracker.app.mobile.data.HealthDataEntity
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.tasks.await
import java.nio.charset.StandardCharsets

/**
 * Watch'tan gelen verileri dinleyen ve işleyen servis
 */
class DataReceiverService(private val context: Context) : 
    MessageClient.OnMessageReceivedListener,
    DataClient.OnDataChangedListener {
    
    companion object {
        private const val TAG = "DataReceiverService"
        const val CAPABILITY_WEAR_APP = "health_tracker_wear_app"
    }
    
    private val messageClient: MessageClient = Wearable.getMessageClient(context)
    private val dataClient: DataClient = Wearable.getDataClient(context)
    private val capabilityClient: CapabilityClient = Wearable.getCapabilityClient(context)
    private val nodeClient: NodeClient = Wearable.getNodeClient(context)
    
    // Database
    private val database = HealthDatabase.getDatabase(context)
    private val healthDataDao = database.healthDataDao()
    
    // State flows
    private val _latestHeartRate = MutableStateFlow<HeartRateData?>(null)
    val latestHeartRate: StateFlow<HeartRateData?> = _latestHeartRate
    
    private val _latestSpO2 = MutableStateFlow<SpO2Data?>(null)
    val latestSpO2: StateFlow<SpO2Data?> = _latestSpO2
    
    private val _latestTemperature = MutableStateFlow<SkinTemperatureData?>(null)
    val latestTemperature: StateFlow<SkinTemperatureData?> = _latestTemperature
    
    private val _connectionState = MutableStateFlow(ConnectionState.DISCONNECTED)
    val connectionState: StateFlow<ConnectionState> = _connectionState
    
    private val _measurementStatus = MutableStateFlow<MeasurementStatus?>(null)
    val measurementStatus: StateFlow<MeasurementStatus?> = _measurementStatus
    
    // Watch node ID
    private var watchNodeId: String? = null

    // Connection monitoring
    private var connectionMonitorJob: kotlinx.coroutines.Job? = null

    init {
        // Register listeners
        messageClient.addListener(this)
        dataClient.addListener(this)

        // Find watch node
        findWatchNode()

        // Start connection monitoring
        startConnectionMonitoring()
    }

    /**
     * Sürekli bağlantı durumunu kontrol et
     */
    private fun startConnectionMonitoring() {
        connectionMonitorJob = GlobalScope.launch {
            while (true) {
                try {
                    findWatchNode()
                    kotlinx.coroutines.delay(15000) // Her 15 saniyede bir kontrol et
                } catch (e: Exception) {
                    Log.e(TAG, "Bağlantı izleme hatası: ${e.message}")
                }
            }
        }
    }
    
    /**
     * Watch cihazını bul
     */
    private fun findWatchNode() {
        GlobalScope.launch {
            try {
                // Önce direkt connected nodes ile dene (daha güvenilir)
                val nodes = nodeClient.connectedNodes.await()
                if (nodes.isNotEmpty()) {
                    watchNodeId = nodes.firstOrNull()?.id
                    _connectionState.value = if (watchNodeId != null) {
                        ConnectionState.CONNECTED
                    } else {
                        ConnectionState.DISCONNECTED
                    }
                    Log.d(TAG, "Watch node güncellendi: $watchNodeId")
                } else {
                    // Capability ile dene
                    val capabilityInfo = capabilityClient.getCapability(
                        CAPABILITY_WEAR_APP,
                        CapabilityClient.FILTER_REACHABLE
                    ).await()

                    updateWatchNode(capabilityInfo.nodes)
                }
            } catch (e: Exception) {
                Log.e(TAG, "Watch node bulunamadı: ${e.message}")
                _connectionState.value = ConnectionState.DISCONNECTED
            }
        }
    }
    
    private fun updateWatchNode(nodes: Set<Node>) {
        watchNodeId = nodes.firstOrNull { it.isNearby }?.id ?: nodes.firstOrNull()?.id
        _connectionState.value = if (watchNodeId != null) {
            ConnectionState.CONNECTED
        } else {
            ConnectionState.DISCONNECTED
        }
        Log.d(TAG, "Watch node güncellendi: $watchNodeId")
    }
    
    /**
     * Watch'tan gelen mesajları işle
     */
    override fun onMessageReceived(messageEvent: MessageEvent) {
        when (messageEvent.path) {
            MessagePaths.HEALTH_DATA_PATH -> {
                handleHealthData(messageEvent.data)
            }
            MessagePaths.HEALTH_DATA_BATCH_PATH -> {
                handleHealthDataBatch(messageEvent.data)
            }
            MessagePaths.MEASUREMENT_STATUS -> {
                handleMeasurementStatus(messageEvent.data)
            }
            MessagePaths.ERROR_MESSAGE -> {
                handleErrorMessage(messageEvent.data)
            }
        }
    }
    
    /**
     * Tekil sağlık verisini işle
     */
    private fun handleHealthData(data: ByteArray) {
        try {
            val json = String(data, StandardCharsets.UTF_8)
            val healthData = json.toHealthData()
            
            healthData?.let {
                // State'leri güncelle
                it.heartRate?.let { hr -> _latestHeartRate.value = hr }
                it.spO2?.let { sp -> _latestSpO2.value = sp }
                it.skinTemperature?.let { temp -> _latestTemperature.value = temp }
                
                // Database'e kaydet
                saveToDatabase(it)
                
                // Callback
                onDataReceived?.invoke(it)
                
                Log.d(TAG, "Sağlık verisi alındı: HR=${it.heartRate?.bpm}, " +
                        "SpO2=${it.spO2?.percentage}, Temp=${it.skinTemperature?.celsius}")
            }
        } catch (e: Exception) {
            Log.e(TAG, "Veri işleme hatası: ${e.message}")
        }
    }
    
    /**
     * Batch sağlık verisini işle
     */
    private fun handleHealthDataBatch(data: ByteArray) {
        try {
            val json = String(data, StandardCharsets.UTF_8)
            val batch = com.google.gson.Gson().fromJson(json, HealthDataBatch::class.java)
            
            batch.dataList.forEach { healthData ->
                handleHealthData(healthData.toJson().toByteArray())
            }
            
            Log.d(TAG, "Batch veri alındı: ${batch.dataList.size} kayıt")
        } catch (e: Exception) {
            Log.e(TAG, "Batch işleme hatası: ${e.message}")
        }
    }
    
    /**
     * Ölçüm durumunu işle
     */
    private fun handleMeasurementStatus(data: ByteArray) {
        try {
            val json = String(data, StandardCharsets.UTF_8)
            val status = json.toMeasurementStatus()
            _measurementStatus.value = status
            Log.d(TAG, "Ölçüm durumu güncellendi: $status")
        } catch (e: Exception) {
            Log.e(TAG, "Durum işleme hatası: ${e.message}")
        }
    }
    
    /**
     * Hata mesajını işle
     */
    private fun handleErrorMessage(data: ByteArray) {
        val message = String(data, StandardCharsets.UTF_8)
        Log.e(TAG, "Watch'tan hata mesajı: $message")
        onErrorReceived?.invoke(message)
    }
    
    /**
     * Data değişikliklerini dinle
     */
    override fun onDataChanged(dataEvents: DataEventBuffer) {
        dataEvents.forEach { event ->
            if (event.type == DataEvent.TYPE_CHANGED) {
                val dataItem = event.dataItem
                when (dataItem.uri.path) {
                    MessagePaths.HEALTH_DATA_BATCH_PATH -> {
                        val dataMap = DataMapItem.fromDataItem(dataItem).dataMap
                        val batchJson = dataMap.getString("batch_data")
                        batchJson?.let {
                            handleHealthDataBatch(it.toByteArray())
                        }
                    }
                }
            }
        }
    }
    
    /**
     * Database'e kaydet
     */
    private fun saveToDatabase(healthData: HealthData) {
        GlobalScope.launch {
            try {
                val entity = HealthDataEntity(
                    timestamp = healthData.timestamp,
                    heartRate = healthData.heartRate?.bpm,
                    heartRateAccuracy = healthData.heartRate?.accuracy?.name,
                    spO2 = healthData.spO2?.percentage,
                    spO2Accuracy = healthData.spO2?.accuracy?.name,
                    skinTemperature = healthData.skinTemperature?.celsius,
                    temperatureAccuracy = healthData.skinTemperature?.accuracy?.name,
                    deviceId = healthData.deviceId,
                    userId = healthData.userId
                )
                healthDataDao.insert(entity)
                Log.d(TAG, "Veri database'e kaydedildi")
            } catch (e: Exception) {
                Log.e(TAG, "Database kayıt hatası: ${e.message}")
            }
        }
    }
    
    /**
     * Watch'a komut gönder
     */
    suspend fun sendCommand(command: Command): Boolean {
        return try {
            val nodeId = watchNodeId
            if (nodeId == null) {
                Log.e(TAG, "Watch bağlı değil")
                return false
            }
            
            val path = when (command) {
                Command.START_MEASUREMENT -> MessagePaths.START_MEASUREMENT
                Command.STOP_MEASUREMENT -> MessagePaths.STOP_MEASUREMENT
                Command.REQUEST_STATUS -> MessagePaths.REQUEST_STATUS
            }
            
            messageClient.sendMessage(
                nodeId,
                path,
                ByteArray(0)
            ).await()
            
            Log.d(TAG, "Komut gönderildi: $command")
            true
        } catch (e: Exception) {
            Log.e(TAG, "Komut gönderme hatası: ${e.message}")
            false
        }
    }
    
    /**
     * Son verileri getir
     */
    suspend fun getRecentData(limit: Int = 100): List<HealthDataEntity> {
        return withContext(Dispatchers.IO) {
            healthDataDao.getRecentData(limit)
        }
    }
    
    /**
     * Belirli tarih aralığındaki verileri getir
     */
    suspend fun getDataBetween(startTime: Long, endTime: Long): List<HealthDataEntity> {
        return withContext(Dispatchers.IO) {
            healthDataDao.getDataBetween(startTime, endTime)
        }
    }
    
    /**
     * Ortalama değerleri hesapla
     */
    suspend fun getAverageValues(startTime: Long, endTime: Long): AverageValues {
        return withContext(Dispatchers.IO) {
            AverageValues(
                avgHeartRate = healthDataDao.getAverageHeartRate(startTime, endTime) ?: 0.0,
                avgSpO2 = healthDataDao.getAverageSpO2(startTime, endTime) ?: 0.0,
                avgTemperature = healthDataDao.getAverageTemperature(startTime, endTime) ?: 0.0
            )
        }
    }
    
    // Callbacks
    var onDataReceived: ((HealthData) -> Unit)? = null
    var onErrorReceived: ((String) -> Unit)? = null
    
    /**
     * Servisi temizle
     */
    fun cleanup() {
        connectionMonitorJob?.cancel()
        messageClient.removeListener(this)
        dataClient.removeListener(this)
    }
    
    // Bağlantı durumları
    enum class ConnectionState {
        CONNECTED,
        DISCONNECTED,
        CONNECTING
    }
    
    // Komutlar
    enum class Command {
        START_MEASUREMENT,
        STOP_MEASUREMENT,
        REQUEST_STATUS
    }
    
    // Ortalama değerler
    data class AverageValues(
        val avgHeartRate: Double,
        val avgSpO2: Double,
        val avgTemperature: Double
    )
}

/**
 * WearableListenerService - Sistem tarafından yönetilen listener
 */
class WearableMessageListenerService : WearableListenerService() {
    
    private lateinit var dataReceiverService: DataReceiverService
    
    override fun onCreate() {
        super.onCreate()
        dataReceiverService = DataReceiverService(this)
    }
    
    override fun onMessageReceived(messageEvent: MessageEvent) {
        super.onMessageReceived(messageEvent)
        dataReceiverService.onMessageReceived(messageEvent)
    }
    
    override fun onDataChanged(dataEvents: DataEventBuffer) {
        super.onDataChanged(dataEvents)
        dataReceiverService.onDataChanged(dataEvents)
    }
    
    override fun onCapabilityChanged(capabilityInfo: CapabilityInfo) {
        super.onCapabilityChanged(capabilityInfo)
        // Capability değişikliklerini işle
    }
}
