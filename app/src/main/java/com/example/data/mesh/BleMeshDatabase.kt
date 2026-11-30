package com.example.data.mesh

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import kotlinx.coroutines.flow.Flow

@Entity(
    tableName = "ble_mesh_messages",
    indices = [Index(value = ["msgKey"], unique = true)]
)
data class SavedMeshMessageEntity(
    @androidx.room.PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val msgKey: String,
    val senderId: String,
    val senderCallsign: String,
    val body: String,
    val isOutgoing: Boolean,
    val isSos: Boolean,
    val rssiDbm: Int,
    val distanceMeters: Float,
    val ttlRemaining: Int,
    val phyMode: String,
    val savedWhileBothTabOpen: Boolean,
    val timestampMs: Long = System.currentTimeMillis()
)

@Dao
interface BleMeshMessageDao {
    @Query("SELECT * FROM ble_mesh_messages ORDER BY timestampMs DESC")
    fun getAllMessages(): Flow<List<SavedMeshMessageEntity>>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertMessage(entity: SavedMeshMessageEntity): Long

    @Query("DELETE FROM ble_mesh_messages WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM ble_mesh_messages")
    suspend fun clearAll()
}

@Database(entities = [SavedMeshMessageEntity::class], version = 1, exportSchema = false)
abstract class OmniSenseMeshDatabase : RoomDatabase() {
    abstract fun meshMessageDao(): BleMeshMessageDao

    companion object {
        @Volatile
        private var INSTANCE: OmniSenseMeshDatabase? = null

        fun getInstance(context: Context): OmniSenseMeshDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    OmniSenseMeshDatabase::class.java,
                    "omnisense_ble_mesh.db"
                ).build().also { INSTANCE = it }
            }
        }
    }
}

class BleMeshRepository(private val dao: BleMeshMessageDao) {
    val savedMessages: Flow<List<SavedMeshMessageEntity>> = dao.getAllMessages()

    suspend fun saveMessage(message: SavedMeshMessageEntity): Long = dao.insertMessage(message)

    suspend fun deleteById(id: Long) = dao.deleteById(id)

    suspend fun clearAll() = dao.clearAll()
}
