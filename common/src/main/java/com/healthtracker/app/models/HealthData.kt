// common/src/main/java/com/healthtracker/app/models/HealthData.kt
package com.healthtracker.app.models

import java.time.Instant

/**
 * Sağlık verilerini temsil eden veri sınıfları
 * Watch ve Mobile app arasında paylaşılır
 */

// Ana sağlık verisi modeli
data class HealthData(
    val timestamp: Long = System.currentTimeMillis(),
    val heartRate: HeartRateData? = null,
    val spO2: SpO2Data? = null,
    val skinTemperature: SkinTemperatureData? = null,
    val deviceId: String = "",
    val userId: String = "user_001"  // Prototip için sabit
)

// Kalp hızı verisi
data class HeartRateData(
    val bpm: Int,                    // Dakikadaki atış sayısı
    val accuracy: Accuracy = Accuracy.UNKNOWN,
    val ibiList: List<Int> = emptyList(),  // Inter-beat intervals (ms)
    val timestamp: Long = System.currentTimeMillis()
) {
    fun isValid(): Boolean = bpm in 30..220
}

// Kan oksijen seviyesi verisi
data class SpO2Data(
    val percentage: Float,            // % olarak SpO2 değeri
    val accuracy: Accuracy = Accuracy.UNKNOWN,
    val confidence: Float = 0f,       // Ölçüm güvenilirliği (0-1)
    val timestamp: Long = System.currentTimeMillis()
) {
    fun isValid(): Boolean = percentage in 70f..100f
    fun getStatus(): SpO2Status = when {
        percentage >= 95 -> SpO2Status.NORMAL
        percentage >= 90 -> SpO2Status.LOW
        else -> SpO2Status.CRITICAL
    }
}

// Cilt sıcaklığı verisi
data class SkinTemperatureData(
    val celsius: Float,               // Derece Celsius
    val fahrenheit: Float = celsiusToFahrenheit(celsius),
    val accuracy: Accuracy = Accuracy.UNKNOWN,
    val locationOnBody: BodyLocation = BodyLocation.WRIST,
    val timestamp: Long = System.currentTimeMillis()
) {
    companion object {
        fun celsiusToFahrenheit(celsius: Float): Float = (celsius * 9/5) + 32
    }
    
    fun isValid(): Boolean = celsius in 25f..42f  // Normal cilt sıcaklığı aralığı
    
    fun getStatus(): TemperatureStatus = when {
        celsius < 32 -> TemperatureStatus.LOW
        celsius > 37 -> TemperatureStatus.HIGH
        else -> TemperatureStatus.NORMAL
    }
}

// Doğruluk seviyeleri
enum class Accuracy {
    HIGH,
    MEDIUM,
    LOW,
    UNKNOWN
}

// SpO2 durumları
enum class SpO2Status {
    NORMAL,    // >= 95%
    LOW,       // 90-94%
    CRITICAL   // < 90%
}

// Sıcaklık durumları
enum class TemperatureStatus {
    LOW,
    NORMAL,
    HIGH
}

// Vücut konumları
enum class BodyLocation {
    WRIST,
    CHEST,
    FINGER,
    FOREHEAD,
    OTHER
}

// Toplu veri paketi (batch transfer için)
data class HealthDataBatch(
    val dataList: List<HealthData>,
    val startTime: Long,
    val endTime: Long,
    val deviceId: String,
    val batchId: String = generateBatchId()
) {
    companion object {
        fun generateBatchId(): String = "batch_${System.currentTimeMillis()}"
    }
    
    fun toJson(): String {
        return com.google.gson.Gson().toJson(this)
    }
    
    fun size(): Int = dataList.size
}

// Ölçüm durumu
data class MeasurementStatus(
    val isHeartRateActive: Boolean = false,
    val isSpO2Active: Boolean = false,
    val isTemperatureActive: Boolean = false,
    val lastHeartRateTime: Long? = null,
    val lastSpO2Time: Long? = null,
    val lastTemperatureTime: Long? = null,
    val errorMessage: String? = null
) {
    fun isAnyActive(): Boolean = 
        isHeartRateActive || isSpO2Active || isTemperatureActive
}

// İletişim mesajları için sabitler
object MessagePaths {
    const val HEALTH_DATA_PATH = "/health_data"
    const val HEALTH_DATA_BATCH_PATH = "/health_data_batch"
    const val START_MEASUREMENT = "/start_measurement"
    const val STOP_MEASUREMENT = "/stop_measurement"
    const val REQUEST_STATUS = "/request_status"
    const val MEASUREMENT_STATUS = "/measurement_status"
    const val ERROR_MESSAGE = "/error_message"
}

// Hata mesajları
object ErrorMessages {
    const val SENSOR_NOT_AVAILABLE = "Sensör kullanılamıyor"
    const val PERMISSION_DENIED = "İzin reddedildi"
    const val BLUETOOTH_NOT_CONNECTED = "Bluetooth bağlantısı yok"
    const val MEASUREMENT_FAILED = "Ölçüm başarısız"
    const val DATA_SYNC_FAILED = "Veri senkronizasyonu başarısız"
}

// JSON dönüşüm extension fonksiyonları
fun HealthData.toJson(): String = com.google.gson.Gson().toJson(this)
fun String.toHealthData(): HealthData? = try {
    com.google.gson.Gson().fromJson(this, HealthData::class.java)
} catch (e: Exception) {
    null
}

fun MeasurementStatus.toJson(): String = com.google.gson.Gson().toJson(this)
fun String.toMeasurementStatus(): MeasurementStatus? = try {
    com.google.gson.Gson().fromJson(this, MeasurementStatus::class.java)
} catch (e: Exception) {
    null
}
