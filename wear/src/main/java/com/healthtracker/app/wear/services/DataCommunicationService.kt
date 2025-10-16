// wear/src/main/java/com/healthtracker/app/wear/services/DataCommunicationService.kt
package com.healthtracker.app.wear.services

import android.content.Context
import android.util.Log
import com.google.android.gms.tasks.Task
import com.google.android.gms.tasks.Tasks
import com.google.android.gms.wearable.*
import com.healthtracker.app.models.*
import kotlinx.coroutines.GlobalScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import java.nio.charset.StandardCharsets

/**
 * Wearable Data Layer API kullanarak telefon ile iletişim
 * MessageClient ve DataClient kullanır
 */
class DataCommunicationService(private val context: Context) : 
    MessageClient.OnMessageReceivedListener,
    DataClient.OnDataChangedListener {
    
    companion object {
        private const val TAG = "DataCommService"
        private const val CAPABILITY_PHONE_APP = "health_tracker_phone_app"
        private const val DATA_BUFFER_SIZE = 10  // Batch gönderim için buffer boyutu
    }
    
    private val messageClient: MessageClient = Wearable.getMessageClient(context)
    private val dataClient: DataClient = Wearable.getDataClient(context)
    private val capabilityClient: CapabilityClient = Wearable.getCapabilityClient(context)
    private val nodeClient: NodeClient = Wearable.getNodeClient(context)

    // Bağlantı durumu
    private val _connectionState = MutableStateFlow(ConnectionState.DISCONNECTED)
    val connectionState: StateFlow<ConnectionState> = _connectionState

    // Telefon node ID'si
    private var phoneNodeId: String? = null

    // Veri buffer'ı (batch gönderim için)
    private val dataBuffer = mutableListOf<HealthData>()

    // Connection monitoring
    private var connectionMonitorJob: kotlinx.coroutines.Job? = null

    init {
        // Listener'ları kaydet
        messageClient.addListener(this)
        dataClient.addListener(this)

        // Başlangıçta telefon node'unu bul
        findPhoneNode()

        // Sürekli bağlantı kontrolü
        startConnectionMonitoring()
    }

    /**
     * Sürekli bağlantı durumunu kontrol et
     */
    private fun startConnectionMonitoring() {
        connectionMonitorJob = GlobalScope.launch {
            while (true) {
                try {
                    findPhoneNode()
                    kotlinx.coroutines.delay(15000) // Her 15 saniyede bir kontrol et
                } catch (e: Exception) {
                    Log.e(TAG, "Bağlantı izleme hatası: ${e.message}")
                }
            }
        }
    }
    
    /**
     * Telefon cihazını bul
     */
    private fun findPhoneNode() {
        GlobalScope.launch {
            try {
                // Önce capability ile dene
                val capabilityInfo = capabilityClient.getCapability(
                    CAPABILITY_PHONE_APP,
                    CapabilityClient.FILTER_REACHABLE
                ).await()

                if (capabilityInfo.nodes.isNotEmpty()) {
                    updatePhoneNode(capabilityInfo.nodes)
                } else {
                    // Capability başarısız olursa direkt connected nodes'u kullan
                    val nodes = nodeClient.connectedNodes.await()
                    phoneNodeId = nodes.firstOrNull()?.id
                    _connectionState.value = if (phoneNodeId != null) {
                        ConnectionState.CONNECTED
                    } else {
                        ConnectionState.DISCONNECTED
                    }
                    Log.d(TAG, "Telefon node güncellendi (fallback): $phoneNodeId")
                }
            } catch (e: Exception) {
                Log.e(TAG, "Telefon node bulma hatası: ${e.message}")
                _connectionState.value = ConnectionState.DISCONNECTED
            }
        }
    }

    private fun updatePhoneNode(nodes: Set<Node>) {
        phoneNodeId = pickBestNodeId(nodes)
        _connectionState.value = if (phoneNodeId != null) {
            ConnectionState.CONNECTED
        } else {
            ConnectionState.DISCONNECTED
        }
        Log.d(TAG, "Telefon node güncellendi: $phoneNodeId")
    }

    private fun pickBestNodeId(nodes: Set<Node>): String? {
        // En yakın veya en güvenilir node'u seç
        return nodes.firstOrNull { it.isNearby }?.id ?: nodes.firstOrNull()?.id
    }
    
    /**
     * Tek bir sağlık verisini gönder
     */
    suspend fun sendHealthData(data: HealthData): Boolean {
        return try {
            val nodeId = phoneNodeId ?: findConnectedNodes()
            
            if (nodeId == null) {
                Log.e(TAG, "Bağlı telefon bulunamadı")
                _connectionState.value = ConnectionState.DISCONNECTED
                return false
            }
            
            val jsonData = data.toJson()
            val result = messageClient.sendMessage(
                nodeId,
                MessagePaths.HEALTH_DATA_PATH,
                jsonData.toByteArray(StandardCharsets.UTF_8)
            ).await()
            
            Log.d(TAG, "Veri gönderildi: $result")
            true
        } catch (e: Exception) {
            Log.e(TAG, "Veri gönderme hatası: ${e.message}")
            false
        }
    }
    
    /**
     * Batch olarak veri gönder (daha verimli)
     */
    suspend fun sendHealthDataBatch(dataList: List<HealthData>): Boolean {
        return try {
            if (dataList.isEmpty()) return true
            
            val nodeId = phoneNodeId ?: findConnectedNodes()
            if (nodeId == null) {
                Log.e(TAG, "Bağlı telefon bulunamadı")
                return false
            }
            
            val batch = HealthDataBatch(
                dataList = dataList,
                startTime = dataList.first().timestamp,
                endTime = dataList.last().timestamp,
                deviceId = android.os.Build.MODEL
            )
            
            val jsonData = batch.toJson()
            
            // Büyük veri için DataClient kullan
            if (jsonData.length > 100 * 1024) { // 100KB'dan büyükse
                return sendLargeData(batch)
            }
            
            // Küçük veri için MessageClient kullan
            val result = messageClient.sendMessage(
                nodeId,
                MessagePaths.HEALTH_DATA_BATCH_PATH,
                jsonData.toByteArray(StandardCharsets.UTF_8)
            ).await()
            
            Log.d(TAG, "Batch gönderildi: ${dataList.size} veri")
            true
        } catch (e: Exception) {
            Log.e(TAG, "Batch gönderme hatası: ${e.message}")
            false
        }
    }
    
    /**
     * Büyük veri için DataClient kullan
     */
    private suspend fun sendLargeData(batch: HealthDataBatch): Boolean {
        return try {
            val putDataReq = PutDataMapRequest.create(MessagePaths.HEALTH_DATA_BATCH_PATH).apply {
                dataMap.putString("batch_data", batch.toJson())
                dataMap.putLong("timestamp", System.currentTimeMillis())
            }.asPutDataRequest().setUrgent()
            
            val result = dataClient.putDataItem(putDataReq).await()
            Log.d(TAG, "Büyük veri gönderildi: ${batch.size()} kayıt")
            true
        } catch (e: Exception) {
            Log.e(TAG, "Büyük veri gönderme hatası: ${e.message}")
            false
        }
    }
    
    /**
     * Buffer'a veri ekle ve gerekirse gönder
     */
    fun bufferHealthData(data: HealthData) {
        synchronized(dataBuffer) {
            dataBuffer.add(data)
            
            // Buffer dolduğunda otomatik gönder
            if (dataBuffer.size >= DATA_BUFFER_SIZE) {
                flushBuffer()
            }
        }
    }
    
    /**
     * Buffer'ı temizle ve verileri gönder
     */
    private fun flushBuffer() {
        synchronized(dataBuffer) {
            if (dataBuffer.isNotEmpty()) {
                val dataToSend = dataBuffer.toList()
                dataBuffer.clear()
                
                // Coroutine içinde gönder
                kotlinx.coroutines.GlobalScope.launch {
                    sendHealthDataBatch(dataToSend)
                }
            }
        }
    }
    
    /**
     * Bağlı node'ları bul
     */
    private suspend fun findConnectedNodes(): String? {
        return try {
            val nodes = nodeClient.connectedNodes.await()
            nodes.firstOrNull()?.id
        } catch (e: Exception) {
            Log.e(TAG, "Node bulma hatası: ${e.message}")
            null
        }
    }
    
    /**
     * Ölçüm durumunu gönder
     */
    suspend fun sendMeasurementStatus(status: MeasurementStatus): Boolean {
        return try {
            val nodeId = phoneNodeId ?: findConnectedNodes()
            if (nodeId == null) return false
            
            val result = messageClient.sendMessage(
                nodeId,
                MessagePaths.MEASUREMENT_STATUS,
                status.toJson().toByteArray(StandardCharsets.UTF_8)
            ).await()
            
            true
        } catch (e: Exception) {
            Log.e(TAG, "Durum gönderme hatası: ${e.message}")
            false
        }
    }
    
    /**
     * Telefondan gelen mesajları dinle
     */
    override fun onMessageReceived(messageEvent: MessageEvent) {
        when (messageEvent.path) {
            MessagePaths.START_MEASUREMENT -> {
                Log.d(TAG, "Ölçüm başlatma isteği alındı")
                // MainActivity'ye bildir
                onCommandReceived?.invoke(Command.START_MEASUREMENT)
            }
            MessagePaths.STOP_MEASUREMENT -> {
                Log.d(TAG, "Ölçüm durdurma isteği alındı")
                onCommandReceived?.invoke(Command.STOP_MEASUREMENT)
            }
            MessagePaths.REQUEST_STATUS -> {
                Log.d(TAG, "Durum isteği alındı")
                onCommandReceived?.invoke(Command.REQUEST_STATUS)
            }
        }
    }
    
    /**
     * Data değişikliklerini dinle
     */
    override fun onDataChanged(dataEvents: DataEventBuffer) {
        dataEvents.forEach { event ->
            if (event.type == DataEvent.TYPE_CHANGED) {
                val dataItem = event.dataItem
                Log.d(TAG, "Data değişikliği: ${dataItem.uri}")
            }
        }
    }
    
    // Komut callback'i
    var onCommandReceived: ((Command) -> Unit)? = null
    
    /**
     * Servisi temizle
     */
    fun cleanup() {
        flushBuffer()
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
}

/**
 * Arka plan servisi - sürekli veri toplama için
 */
class HealthMonitoringService : android.app.Service() {
    
    private lateinit var healthServicesManager: HealthServicesManager
    private lateinit var communicationService: DataCommunicationService
    private var monitoringJob: kotlinx.coroutines.Job? = null
    
    override fun onCreate() {
        super.onCreate()
        healthServicesManager = HealthServicesManager(this)
        communicationService = DataCommunicationService(this)
        startForegroundService()
    }
    
    private fun startForegroundService() {
        val notification = createNotification()
        startForeground(1, notification)
    }
    
    private fun createNotification(): android.app.Notification {
        val channelId = "health_monitoring"
        
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
            val channel = android.app.NotificationChannel(
                channelId,
                "Sağlık İzleme",
                android.app.NotificationManager.IMPORTANCE_LOW
            )
            val notificationManager = getSystemService(android.app.NotificationManager::class.java)
            notificationManager.createNotificationChannel(channel)
        }
        
        return android.app.Notification.Builder(this, channelId)
            .setContentTitle("Sağlık İzleme Aktif")
            .setContentText("Verileriniz toplanıyor...")
            .setSmallIcon(android.R.drawable.ic_menu_info_details)
            .build()
    }
    
    private fun startMonitoring() {
        monitoringJob = kotlinx.coroutines.GlobalScope.launch {
            healthServicesManager.startSensorBasedMeasurement().collect { data ->
                communicationService.bufferHealthData(data)
            }
        }
    }
    
    override fun onBind(intent: android.content.Intent?): android.os.IBinder? = null
    
    override fun onDestroy() {
        monitoringJob?.cancel()
        communicationService.cleanup()
        super.onDestroy()
    }
}
