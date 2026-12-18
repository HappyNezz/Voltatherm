package com.example.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "telemetry_records")
data class TelemetryRecordEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val timestampMillis: Long,
    val tempCelsius: Float,
    val batteryPercent: Int,
    val voltageMilliVolts: Int,
    val currentMilliAmps: Int?,
    val healthName: String,
    val chargingStatusName: String,
)

@Entity(tableName = "alert_events")
data class AlertEventEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val timestampMillis: Long,
    val categoryName: String,
    val severityName: String,
    val title: String,
    val message: String,
    val valueSnapshot: String,
)

@Dao
interface TelemetryDao {
    @Query("SELECT * FROM telemetry_records ORDER BY timestampMillis DESC LIMIT 120")
    fun observeRecentRecords(): Flow<List<TelemetryRecordEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertRecord(record: TelemetryRecordEntity)

    @Query("DELETE FROM telemetry_records WHERE id NOT IN (SELECT id FROM telemetry_records ORDER BY timestampMillis DESC LIMIT 300)")
    suspend fun trimOldRecords()

    @Query("DELETE FROM telemetry_records")
    suspend fun clearAllRecords()

    @Query("SELECT * FROM alert_events ORDER BY timestampMillis DESC LIMIT 100")
    fun observeAlertEvents(): Flow<List<AlertEventEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAlertEvent(event: AlertEventEntity)

    @Query("DELETE FROM alert_events WHERE id NOT IN (SELECT id FROM alert_events ORDER BY timestampMillis DESC LIMIT 150)")
    suspend fun trimOldAlertEvents()

    @Query("DELETE FROM alert_events")
    suspend fun clearAllAlertEvents()
}

@Database(
    entities = [TelemetryRecordEntity::class, AlertEventEntity::class],
    version = 1,
    exportSchema = false,
)
abstract class VoltThermDatabase : RoomDatabase() {
    abstract fun telemetryDao(): TelemetryDao

    companion object {
        @Volatile
        private var instance: VoltThermDatabase? = null

        fun getInstance(context: Context): VoltThermDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    VoltThermDatabase::class.java,
                    "volttherm_telemetry.db",
                ).build().also { instance = it }
            }
        }
    }
}
