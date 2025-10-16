// mobile/src/main/java/com/healthtracker/app/mobile/data/HealthDatabase.kt
package com.healthtracker.app.mobile.data

import android.content.Context
import androidx.room.*
import kotlinx.coroutines.flow.Flow

/**
 * Sağlık verisi Entity
 */
@Entity(tableName = "health_data")
data class HealthDataEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    
    @ColumnInfo(name = "timestamp")
    val timestamp: Long,
    
    @ColumnInfo(name = "heart_rate")
    val heartRate: Int? = null,
    
    @ColumnInfo(name = "heart_rate_accuracy")
    val heartRateAccuracy: String? = null,
    
    @ColumnInfo(name = "spo2")
    val spO2: Float? = null,
    
    @ColumnInfo(name = "spo2_accuracy")
    val spO2Accuracy: String? = null,
    
    @ColumnInfo(name = "skin_temperature")
    val skinTemperature: Float? = null,
    
    @ColumnInfo(name = "temperature_accuracy")
    val temperatureAccuracy: String? = null,
    
    @ColumnInfo(name = "device_id")
    val deviceId: String = "",
    
    @ColumnInfo(name = "user_id")
    val userId: String = "",
    
    @ColumnInfo(name = "created_at")
    val createdAt: Long = System.currentTimeMillis()
)

/**
 * Data Access Object
 */
@Dao
interface HealthDataDao {
    
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(healthData: HealthDataEntity)
    
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(healthDataList: List<HealthDataEntity>)
    
    @Update
    suspend fun update(healthData: HealthDataEntity)
    
    @Delete
    suspend fun delete(healthData: HealthDataEntity)
    
    @Query("DELETE FROM health_data")
    suspend fun deleteAll()
    
    @Query("SELECT * FROM health_data ORDER BY timestamp DESC LIMIT :limit")
    suspend fun getRecentData(limit: Int): List<HealthDataEntity>
    
    @Query("SELECT * FROM health_data WHERE timestamp BETWEEN :startTime AND :endTime ORDER BY timestamp DESC")
    suspend fun getDataBetween(startTime: Long, endTime: Long): List<HealthDataEntity>
    
    @Query("SELECT * FROM health_data WHERE DATE(timestamp/1000, 'unixepoch') = DATE('now') ORDER BY timestamp DESC")
    suspend fun getTodayData(): List<HealthDataEntity>
    
    @Query("SELECT * FROM health_data ORDER BY timestamp DESC LIMIT :limit")
    fun getRecentDataFlow(limit: Int): Flow<List<HealthDataEntity>>
    
    @Query("SELECT * FROM health_data WHERE timestamp > :since ORDER BY timestamp DESC")
    fun getDataSinceFlow(since: Long): Flow<List<HealthDataEntity>>
    
    // İstatistikler
    @Query("SELECT AVG(heart_rate) FROM health_data WHERE timestamp BETWEEN :startTime AND :endTime")
    suspend fun getAverageHeartRate(startTime: Long, endTime: Long): Double?
    
    @Query("SELECT MIN(heart_rate) FROM health_data WHERE timestamp BETWEEN :startTime AND :endTime")
    suspend fun getMinHeartRate(startTime: Long, endTime: Long): Int?
    
    @Query("SELECT MAX(heart_rate) FROM health_data WHERE timestamp BETWEEN :startTime AND :endTime")
    suspend fun getMaxHeartRate(startTime: Long, endTime: Long): Int?
    
    @Query("SELECT AVG(spo2) FROM health_data WHERE timestamp BETWEEN :startTime AND :endTime")
    suspend fun getAverageSpO2(startTime: Long, endTime: Long): Double?
    
    @Query("SELECT AVG(skin_temperature) FROM health_data WHERE timestamp BETWEEN :startTime AND :endTime")
    suspend fun getAverageTemperature(startTime: Long, endTime: Long): Double?
    
    @Query("SELECT COUNT(*) FROM health_data")
    suspend fun getDataCount(): Int
    
    @Query("SELECT COUNT(*) FROM health_data WHERE timestamp > :since")
    suspend fun getDataCountSince(since: Long): Int
    
    // Son değerler
    @Query("SELECT * FROM health_data WHERE heart_rate IS NOT NULL ORDER BY timestamp DESC LIMIT 1")
    suspend fun getLastHeartRateData(): HealthDataEntity?
    
    @Query("SELECT * FROM health_data WHERE spo2 IS NOT NULL ORDER BY timestamp DESC LIMIT 1")
    suspend fun getLastSpO2Data(): HealthDataEntity?
    
    @Query("SELECT * FROM health_data WHERE skin_temperature IS NOT NULL ORDER BY timestamp DESC LIMIT 1")
    suspend fun getLastTemperatureData(): HealthDataEntity?
}

/**
 * Room Database
 */
@Database(
    entities = [HealthDataEntity::class],
    version = 1,
    exportSchema = true
)
abstract class HealthDatabase : RoomDatabase() {

    abstract fun healthDataDao(): HealthDataDao

    companion object {
        private const val DATABASE_NAME = "health_database"

        @Volatile
        private var INSTANCE: HealthDatabase? = null

        fun getDatabase(context: Context): HealthDatabase {
            // Double-checked locking pattern for thread-safe singleton
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: buildDatabase(context).also { INSTANCE = it }
            }
        }

        private fun buildDatabase(context: Context): HealthDatabase {
            return Room.databaseBuilder(
                context.applicationContext,
                HealthDatabase::class.java,
                DATABASE_NAME
            )
            .fallbackToDestructiveMigration()
            .build()
        }

        /**
         * Test amaçlı veya cache temizlemek için database instance'ını sıfırla
         */
        @androidx.annotation.VisibleForTesting
        fun clearInstance() {
            INSTANCE = null
        }
    }
}

/**
 * Repository Pattern
 */
class HealthDataRepository(private val healthDataDao: HealthDataDao) {
    
    suspend fun insert(healthData: HealthDataEntity) = healthDataDao.insert(healthData)
    
    suspend fun getRecentData(limit: Int) = healthDataDao.getRecentData(limit)
    
    suspend fun getDataBetween(startTime: Long, endTime: Long) = 
        healthDataDao.getDataBetween(startTime, endTime)
    
    suspend fun getTodayData() = healthDataDao.getTodayData()
    
    fun getRecentDataFlow(limit: Int) = healthDataDao.getRecentDataFlow(limit)
    
    fun getDataSinceFlow(since: Long) = healthDataDao.getDataSinceFlow(since)
    
    suspend fun getStatistics(startTime: Long, endTime: Long) = HealthStatistics(
        avgHeartRate = healthDataDao.getAverageHeartRate(startTime, endTime) ?: 0.0,
        minHeartRate = healthDataDao.getMinHeartRate(startTime, endTime) ?: 0,
        maxHeartRate = healthDataDao.getMaxHeartRate(startTime, endTime) ?: 0,
        avgSpO2 = healthDataDao.getAverageSpO2(startTime, endTime) ?: 0.0,
        avgTemperature = healthDataDao.getAverageTemperature(startTime, endTime) ?: 0.0,
        dataCount = healthDataDao.getDataCountSince(startTime)
    )
    
    suspend fun getLastValues() = LastHealthValues(
        lastHeartRate = healthDataDao.getLastHeartRateData(),
        lastSpO2 = healthDataDao.getLastSpO2Data(),
        lastTemperature = healthDataDao.getLastTemperatureData()
    )
    
    suspend fun deleteAll() = healthDataDao.deleteAll()
}

/**
 * Sağlık istatistikleri
 */
data class HealthStatistics(
    val avgHeartRate: Double,
    val minHeartRate: Int,
    val maxHeartRate: Int,
    val avgSpO2: Double,
    val avgTemperature: Double,
    val dataCount: Int
)

/**
 * Son değerler
 */
data class LastHealthValues(
    val lastHeartRate: HealthDataEntity?,
    val lastSpO2: HealthDataEntity?,
    val lastTemperature: HealthDataEntity?
)
