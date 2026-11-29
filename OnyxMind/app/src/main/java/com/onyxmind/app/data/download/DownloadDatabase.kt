package com.onyxmind.app.data.download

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
import com.onyxmind.app.domain.model.DownloadErrorCode
import com.onyxmind.app.domain.model.DownloadStatus
import com.onyxmind.app.domain.model.ModelDownload
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "model_downloads")
data class DownloadEntity(
    @PrimaryKey val modelId: String,
    val status: String,
    val temporaryFilePath: String?,
    val expectedBytes: Long,
    val downloadedBytes: Long,
    val bytesPerSecond: Long?,
    val estimatedRemainingSeconds: Long?,
    val cancellationRequested: Boolean,
    val errorCode: String?,
    val requiredStorageBytes: Long?,
    val availableStorageBytes: Long?,
    val createdAtEpochMillis: Long,
    val updatedAtEpochMillis: Long,
)

@Dao
interface DownloadDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: DownloadEntity)

    @Query("SELECT * FROM model_downloads WHERE modelId = :modelId")
    fun observe(modelId: String): Flow<DownloadEntity?>

    @Query("SELECT * FROM model_downloads WHERE modelId = :modelId")
    suspend fun get(modelId: String): DownloadEntity?

    @Query(
        "SELECT * FROM model_downloads " +
            "WHERE status IN ('Queued', 'Downloading', 'Verifying') " +
            "ORDER BY updatedAtEpochMillis DESC LIMIT 1",
    )
    fun observeActive(): Flow<DownloadEntity?>

    @Query(
        "SELECT * FROM model_downloads " +
            "WHERE status IN ('Queued', 'Downloading', 'Verifying') " +
            "ORDER BY updatedAtEpochMillis DESC LIMIT 1",
    )
    suspend fun getActive(): DownloadEntity?

    @Query(
        "SELECT * FROM model_downloads WHERE " +
            "status IN ('Queued', 'Downloading', 'Verifying') OR temporaryFilePath IS NOT NULL",
    )
    suspend fun getUnfinished(): List<DownloadEntity>

    @Query(
        "UPDATE model_downloads SET status = 'Downloading', updatedAtEpochMillis = :now " +
            "WHERE modelId = :modelId AND status = 'Queued' AND cancellationRequested = 0",
    )
    suspend fun markDownloading(modelId: String, now: Long): Int

    @Query(
        "UPDATE model_downloads SET downloadedBytes = :downloadedBytes, " +
            "bytesPerSecond = :bytesPerSecond, estimatedRemainingSeconds = :etaSeconds, " +
            "requiredStorageBytes = :requiredStorageBytes, " +
            "availableStorageBytes = :availableStorageBytes, updatedAtEpochMillis = :now " +
            "WHERE modelId = :modelId AND status = 'Downloading' AND cancellationRequested = 0",
    )
    suspend fun updateProgress(
        modelId: String,
        downloadedBytes: Long,
        bytesPerSecond: Long?,
        etaSeconds: Long?,
        requiredStorageBytes: Long,
        availableStorageBytes: Long?,
        now: Long,
    )

    @Query(
        "UPDATE model_downloads SET status = 'Verifying', downloadedBytes = :expectedBytes, " +
            "bytesPerSecond = NULL, estimatedRemainingSeconds = NULL, updatedAtEpochMillis = :now " +
            "WHERE modelId = :modelId AND status = 'Downloading' AND cancellationRequested = 0",
    )
    suspend fun markVerifying(modelId: String, expectedBytes: Long, now: Long): Int

    @Query(
        "UPDATE model_downloads SET status = 'Available', temporaryFilePath = NULL, " +
            "downloadedBytes = expectedBytes, bytesPerSecond = NULL, " +
            "estimatedRemainingSeconds = NULL, cancellationRequested = 0, errorCode = NULL, " +
            "updatedAtEpochMillis = :now WHERE modelId = :modelId",
    )
    suspend fun markAvailable(modelId: String, now: Long)

    @Query(
        "UPDATE model_downloads SET cancellationRequested = 1, " +
            "bytesPerSecond = NULL, estimatedRemainingSeconds = NULL, updatedAtEpochMillis = :now " +
            "WHERE modelId = :modelId AND status IN ('Queued', 'Downloading', 'Verifying') " +
            "AND cancellationRequested = 0",
    )
    suspend fun requestCancellation(modelId: String, now: Long): Int

    @Query(
        "UPDATE model_downloads SET status = 'Cancelled', cancellationRequested = 1, " +
            "temporaryFilePath = NULL, downloadedBytes = 0, bytesPerSecond = NULL, " +
            "estimatedRemainingSeconds = NULL, updatedAtEpochMillis = :now " +
            "WHERE modelId = :modelId AND status IN ('Queued', 'Downloading', 'Verifying') " +
            "AND cancellationRequested = 1",
    )
    suspend fun finishCancellation(modelId: String, now: Long): Int

    @Query(
        "UPDATE model_downloads SET status = 'Failed', " +
            "errorCode = :errorCode, requiredStorageBytes = :requiredStorageBytes, " +
            "availableStorageBytes = :availableStorageBytes, bytesPerSecond = NULL, " +
            "estimatedRemainingSeconds = NULL, updatedAtEpochMillis = :now " +
            "WHERE modelId = :modelId AND status != 'Available'",
    )
    suspend fun markFailed(
        modelId: String,
        errorCode: String,
        requiredStorageBytes: Long?,
        availableStorageBytes: Long?,
        now: Long,
    )

    @Query(
        "UPDATE model_downloads SET temporaryFilePath = NULL " +
            "WHERE modelId = :modelId AND status != 'Available'",
    )
    suspend fun clearTemporaryFile(modelId: String)
}

@Database(entities = [DownloadEntity::class], version = 1, exportSchema = false)
abstract class OnyxMindDatabase : RoomDatabase() {
    abstract fun downloadDao(): DownloadDao

    companion object {
        fun create(context: Context): OnyxMindDatabase = Room.databaseBuilder(
            context.applicationContext,
            OnyxMindDatabase::class.java,
            "onyx_mind.db",
        ).build()
    }
}

fun DownloadEntity.toDomain(): ModelDownload = ModelDownload(
    modelId = modelId,
    status = DownloadStatus.valueOf(status),
    expectedBytes = expectedBytes,
    downloadedBytes = downloadedBytes,
    bytesPerSecond = bytesPerSecond,
    estimatedRemainingSeconds = estimatedRemainingSeconds,
    cancellationRequested = cancellationRequested,
    errorCode = errorCode?.let(DownloadErrorCode::valueOf),
    requiredStorageBytes = requiredStorageBytes,
    availableStorageBytes = availableStorageBytes,
    updatedAtEpochMillis = updatedAtEpochMillis,
)
