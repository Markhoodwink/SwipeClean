package ru.markkun.swipeclean.core.database

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
interface MediaIndexDao {

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIgnoreAll(items: List<MediaIndexEntity>)

    @Query(
        "UPDATE media_index " +
            "SET contentUri = :contentUri, " +
            "bucketName = :bucketName, " +
            "dateTaken = :dateTaken, " +
            "sizeBytes = :sizeBytes, " +
            "category = CASE WHEN category = 'STUDY_TEXT' THEN category ELSE :category END " +
            "WHERE mediaId = :mediaId",
    )
    suspend fun updateMetadata(
        mediaId: Long,
        contentUri: String,
        bucketName: String,
        dateTaken: Long,
        sizeBytes: Long,
        category: MediaCategory,
    )

    @Query("SELECT * FROM media_index ORDER BY dateTaken DESC")
    fun observeAll(): Flow<List<MediaIndexEntity>>

    @Query("SELECT * FROM media_index WHERE userStatus = :status ORDER BY dateTaken ASC")
    fun observeByStatus(status: UserStatus): Flow<List<MediaIndexEntity>>

    @Query("SELECT * FROM media_index")
    suspend fun getAllSnapshot(): List<MediaIndexEntity>

    @Query("SELECT mediaId FROM media_index")
    suspend fun getAllMediaIds(): List<Long>

    @Query("UPDATE media_index SET userStatus = :status, snoozeUntil = :snoozeUntil WHERE mediaId = :mediaId")
    suspend fun updateUserStatus(mediaId: Long, status: UserStatus, snoozeUntil: Long?)

    @Query("UPDATE media_index SET userStatus = 'UNSEEN', snoozeUntil = NULL WHERE userStatus = 'TRASH_QUEUE'")
    suspend fun clearTrashQueue()

    @Query("DELETE FROM media_index WHERE mediaId IN (:ids)")
    suspend fun deleteByIds(ids: List<Long>)

    @Transaction
    suspend fun deleteByIdsChunked(ids: List<Long>) {
        ids.chunked(SQLITE_MAX_BIND_PARAMS).forEach { chunk ->
            deleteByIds(chunk)
        }
    }

    @Transaction
    suspend fun deleteMissingIds(activeIds: List<Long>) {
        val activeSet = activeIds.toHashSet()
        val staleIds = getAllMediaIds().filter { it !in activeSet }
        deleteByIdsChunked(staleIds)
    }

    @Transaction
    suspend fun syncNonDestructive(
        newItems: List<MediaIndexEntity>,
        updatedItems: List<MediaIndexEntity>,
        staleIds: List<Long>,
    ) {
        newItems.chunked(SQLITE_MAX_BIND_PARAMS).forEach { chunk ->
            insertIgnoreAll(chunk)
        }
        updatedItems.forEach { item ->
            updateMetadata(
                mediaId = item.mediaId,
                contentUri = item.contentUri,
                bucketName = item.bucketName,
                dateTaken = item.dateTaken,
                sizeBytes = item.sizeBytes,
                category = item.category,
            )
        }
        deleteByIdsChunked(staleIds)
    }

    @Query("SELECT COUNT(*) FROM media_index")
    suspend fun countAll(): Int

    @Query("SELECT COUNT(*) FROM media_index")
    fun observeCount(): Flow<Int>

    private companion object {
        const val SQLITE_MAX_BIND_PARAMS = 500
    }
}
