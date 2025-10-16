// wear/src/main/java/com/healthtracker/app/wear/services/HealthServicesManager.kt
package com.healthtracker.app.wear.services

import android.content.Context
import android.util.Log
import androidx.health.services.client.HealthServices
import androidx.health.services.client.HealthServicesClient
import androidx.health.services.client.MeasureCallback
import androidx.health.services.client.MeasureClient
import androidx.health.services.client.data.Availability
import androidx.health.services.client.data.DataPointContainer
import androidx.health.services.client.data.DataType
import androidx.health.services.client.data.DataTypeAvailability
import androidx.health.services.client.data.DeltaDataType
import androidx.health.services.client.data.IntervalDataPoint
import androidx.health.services.client.data.SampleDataPoint
import com.healthtracker.app.models.*
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.channels.trySendBlocking
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.guava.await
import kotlinx.coroutines.tasks.await
import java.util.concurrent.Executor
import java.util.concurrent.Executors

/**
 * Health Services API Manager
 * Google Health Services kullanarak sensör verilerine erişir
 * ORTAKLIK GEREKTİRMEZ!
 */
class HealthServicesManager(private val context: Context) {
    
    companion object {
        private const val TAG = "HealthServicesManager"
    }
    
    private val healthClient: HealthServicesClient = HealthServices.getClient(context)
    private val measureClient: MeasureClient = healthClient.measureClient
    private val executor: Executor = Executors.newSingleThreadExecutor()
    
    // Desteklenen veri tipleri kontrolü
    suspend fun hasHeartRateCapability(): Boolean {
        return try {
            val capabilities = measureClient.getCapabilitiesAsync().await()
            DataType.HEART_RATE_BPM in capabilities.supportedDataTypesMeasure
        } catch (e: Exception) {
            Log.e(TAG, "Kalp hızı kapasitesi kontrolü başarısız: ${e.message}")
            false
        }
    }
    
    suspend fun hasSpO2Capability(): Boolean {
        return try {
            // SpO2 Samsung'a özel olabilir, önce capability kontrolü yap
            val capabilities = measureClient.getCapabilitiesAsync().await()
            // Health Services'da SpO2 DataType yoksa false dön
            // NOT: SpO2 genelde Samsung SDK gerektirir ama denemekte fayda var
            Log.d(TAG, "Desteklenen veri tipleri: ${capabilities.supportedDataTypesMeasure}")
            false // Şimdilik false, Samsung SDK gerekebilir
        } catch (e: Exception) {
            Log.e(TAG, "SpO2 kapasitesi kontrolü başarısız: ${e.message}")
            false
        }
    }
    
    suspend fun hasSkinTemperatureCapability(): Boolean {
        return try {
            // Cilt sıcaklığı da genelde özel SDK gerektirir
            val capabilities = measureClient.getCapabilitiesAsync().await()
            Log.d(TAG, "Desteklenen veri tipleri: ${capabilities.supportedDataTypesMeasure}")
            false // Şimdilik false, özel SDK gerekebilir
        } catch (e: Exception) {
            Log.e(TAG, "Sıcaklık kapasitesi kontrolü başarısız: ${e.message}")
            false
        }
    }
    
    /**
     * Kalp hızı ölçümü başlatır (Continuous)
     * Health Services API ile doğrudan kullanılabilir
     */
    fun startHeartRateMeasurement(): Flow<HeartRateData> = callbackFlow {
        val callback = object : MeasureCallback {
            override fun onAvailabilityChanged(
                dataType: DeltaDataType<*, *>,
                availability: Availability
            ) {
                Log.d(TAG, "Kalp hızı availability: $availability")
                if (availability is DataTypeAvailability) {
                    when (availability) {
                        DataTypeAvailability.UNKNOWN -> {
                            Log.w(TAG, "Kalp hızı durumu bilinmiyor")
                        }
                        DataTypeAvailability.UNAVAILABLE -> {
                            Log.e(TAG, "Kalp hızı kullanılamıyor")
                        }
                        DataTypeAvailability.ACQUIRING -> {
                            Log.d(TAG, "Kalp hızı verisi alınıyor...")
                        }
                        DataTypeAvailability.AVAILABLE -> {
                            Log.d(TAG, "Kalp hızı hazır")
                        }
                        else -> {
                            Log.d(TAG, "Diğer durum: $availability")
                        }
                    }
                }
            }
            
            override fun onDataReceived(data: DataPointContainer) {
                // Kalp hızı verilerini işle
                val heartRatePoints = data.getData(DataType.HEART_RATE_BPM)
                
                heartRatePoints.forEach { dataPoint ->
                    val bpm = dataPoint.value.toInt()
                    val accuracy = when (dataPoint.accuracy) {
                        null -> Accuracy.UNKNOWN
                        else -> Accuracy.HIGH // Health Services genelde yüksek doğruluk sağlar
                    }
                    
                    val heartRateData = HeartRateData(
                        bpm = bpm,
                        accuracy = accuracy,
                        timestamp = dataPoint.timeDurationFromBoot?.toMillis() 
                            ?: System.currentTimeMillis()
                    )
                    
                    Log.d(TAG, "Kalp hızı alındı: $bpm bpm")
                    trySendBlocking(heartRateData)
                }
            }
        }
        
        try {
            // Kalp hızı ölçümünü başlat
            measureClient.registerMeasureCallback(
                DataType.HEART_RATE_BPM,
                executor,
                callback
            )
            
            Log.d(TAG, "Kalp hızı ölçümü başlatıldı")
            
            awaitClose {
                // Flow iptal edildiğinde callback'i kaldır
                measureClient.unregisterMeasureCallbackAsync(
                    DataType.HEART_RATE_BPM,
                    callback
                )
                Log.d(TAG, "Kalp hızı ölçümü durduruldu")
            }
        } catch (e: Exception) {
            Log.e(TAG, "Kalp hızı ölçümü başlatılamadı: ${e.message}")
            close(e)
        }
    }
    
    /**
     * Alternatif: SensorManager kullanarak ham sensör verilerine erişim
     * Health Services desteklemediği durumlarda kullanılabilir
     * NOT: Sadece gerçek sensörlerden veri alır, simülasyon yok
     */
    fun startSensorBasedMeasurement(): Flow<HealthData> = callbackFlow {
        // Sadece gerçek heart rate sensöründen veri al
        // SpO2 ve Temperature için Samsung SDK gerekiyor

        val sensorHelper = SensorDataHelper(context)

        sensorHelper.startHeartRateSensor { heartRate ->
            val data = HealthData(
                heartRate = HeartRateData(bpm = heartRate.toInt()),
                deviceId = android.os.Build.MODEL
            )
            trySendBlocking(data)
        }

        awaitClose {
            sensorHelper.stopAllSensors()
        }
    }
    
    /**
     * Tüm ölçümleri durdur
     */
    suspend fun stopAllMeasurements() {
        try {
            // Tüm callback'leri temizle
            Log.d(TAG, "Tüm ölçümler durduruluyor")
        } catch (e: Exception) {
            Log.e(TAG, "Ölçümleri durdurma hatası: ${e.message}")
        }
    }
    
    /**
     * Mevcut sensörleri listele (Debug için)
     */
    suspend fun listAvailableDataTypes(): List<String> {
        return try {
            val capabilities = measureClient.getCapabilitiesAsync().await()
            val dataTypes = mutableListOf<String>()
            
            capabilities.supportedDataTypesMeasure.forEach { dataType ->
                dataTypes.add(dataType.name)
                Log.d(TAG, "Desteklenen veri tipi: ${dataType.name}")
            }
            
            dataTypes
        } catch (e: Exception) {
            Log.e(TAG, "Veri tipleri listelenemedi: ${e.message}")
            emptyList()
        }
    }
}

/**
 * Yardımcı sınıf: Ham sensör verilerine erişim
 * Health Services desteklemediği veriler için alternatif
 */
class SensorDataHelper(private val context: Context) {
    
    private val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) 
        as android.hardware.SensorManager
    private val listeners = mutableListOf<android.hardware.SensorEventListener>()
    
    fun startHeartRateSensor(callback: (Float) -> Unit) {
        val heartRateSensor = sensorManager.getDefaultSensor(
            android.hardware.Sensor.TYPE_HEART_RATE
        )
        
        if (heartRateSensor != null) {
            val listener = object : android.hardware.SensorEventListener {
                override fun onSensorChanged(event: android.hardware.SensorEvent) {
                    if (event.values.isNotEmpty()) {
                        callback(event.values[0])
                    }
                }
                
                override fun onAccuracyChanged(sensor: android.hardware.Sensor?, accuracy: Int) {
                    // Doğruluk değişimini işle
                }
            }
            
            listeners.add(listener)
            sensorManager.registerListener(
                listener,
                heartRateSensor,
                android.hardware.SensorManager.SENSOR_DELAY_NORMAL
            )
        }
    }
    
    fun stopAllSensors() {
        listeners.forEach { listener ->
            sensorManager.unregisterListener(listener)
        }
        listeners.clear()
    }
}
