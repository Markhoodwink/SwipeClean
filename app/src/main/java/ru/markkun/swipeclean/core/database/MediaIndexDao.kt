package ru.markkun.swipeclean.core.database

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

data class IndexingCounts(
    val totalCount: Int = 0,
    val analyzedCount: Int = 0,
)

data class BucketCount(
    val bucketName: String,
    val photoCount: Int,
)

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

    @Query(
        "SELECT * FROM media_index " +
            "WHERE mlAnalyzedAt IS NULL OR dHash IS NULL OR blurScore IS NULL OR recognizedText IS NULL " +
            "ORDER BY dateTaken DESC LIMIT :limit",
    )
    suspend fun getPendingMlBatch(limit: Int): List<MediaIndexEntity>

    @Query(
        "UPDATE media_index " +
            "SET textCharCount = :textCharCount, " +
            "textBlockCount = :textBlockCount, " +
            "hasFace = :hasFace, " +
            "isDocumentLike = :isDocumentLike, " +
            "category = :category, " +
            "junkScore = :junkScore, " +
            "mlAnalyzedAt = :mlAnalyzedAt " +
            "WHERE mediaId = :mediaId",
    )
    suspend fun updateMlAnalysis(
        mediaId: Long,
        textCharCount: Int,
        textBlockCount: Int,
        hasFace: Boolean,
        isDocumentLike: Boolean,
        category: MediaCategory,
        junkScore: Int,
        mlAnalyzedAt: Long,
    )

    @Query(
        "UPDATE media_index " +
            "SET textCharCount = :textCharCount, " +
            "textBlockCount = :textBlockCount, " +
            "hasFace = :hasFace, " +
            "isDocumentLike = :isDocumentLike, " +
            "category = :category, " +
            "junkScore = :junkScore, " +
            "mlAnalyzedAt = :mlAnalyzedAt, " +
            "dHash = :dHash, " +
            "blurScore = :blurScore, " +
            "recognizedText = :recognizedText " +
            "WHERE mediaId = :mediaId",
    )
    suspend fun updateMlAndFingerprintAnalysis(
        mediaId: Long,
        textCharCount: Int,
        textBlockCount: Int,
        hasFace: Boolean,
        isDocumentLike: Boolean,
        category: MediaCategory,
        junkScore: Int,
        mlAnalyzedAt: Long,
        dHash: Long,
        blurScore: Float,
        recognizedText: String,
    )

    @Query(
        "UPDATE media_index " +
            "SET dHash = :dHash, blurScore = :blurScore, recognizedText = :recognizedText " +
            "WHERE mediaId = :mediaId",
    )
    suspend fun updateBackfillFields(
        mediaId: Long,
        dHash: Long,
        blurScore: Float,
        recognizedText: String,
    )

    @Query(
        "UPDATE media_index " +
            "SET dHash = :dHash, blurScore = :blurScore " +
            "WHERE mediaId = :mediaId",
    )
    suspend fun updateVisualFingerprint(
        mediaId: Long,
        dHash: Long,
        blurScore: Float,
    )

    @Query(
        "SELECT media_index.* FROM media_index " +
            "JOIN media_text_fts ON media_index.rowid = media_text_fts.rowid " +
            "WHERE media_text_fts MATCH :ftsQuery " +
            "AND (:onlyKept = 0 OR media_index.userStatus = 'KEEP') " +
            "ORDER BY media_index.dateTaken DESC LIMIT 100",
    )
    fun searchNotesFts(ftsQuery: String, onlyKept: Boolean): Flow<List<MediaIndexEntity>>

    @Query(
        "SELECT * FROM media_index " +
            "WHERE recognizedText IS NOT NULL AND recognizedText != '' " +
            "AND (:onlyKept = 0 OR userStatus = 'KEEP') " +
            "ORDER BY dateTaken DESC LIMIT 100",
    )
    fun observeNotesWithText(onlyKept: Boolean): Flow<List<MediaIndexEntity>>

    @Query(
        "SELECT bucketName, COUNT(*) AS photoCount FROM media_index " +
            "GROUP BY bucketName ORDER BY photoCount DESC, bucketName ASC",
    )
    fun observeBucketCounts(): Flow<List<BucketCount>>

    @Query("UPDATE media_index SET userStatus = 'UNSEEN' WHERE userStatus = 'KEEP'")
    suspend fun resetKeepStatuses(): Int

    @Query(
        "UPDATE media_index " +
            "SET mlAnalyzedAt = NULL, dHash = NULL, blurScore = NULL, recognizedText = NULL, " +
            "textCharCount = 0, textBlockCount = 0, hasFace = 0, isDocumentLike = 0, junkScore = 0",
    )
    suspend fun resetMlIndex()

    @Query(
        "UPDATE media_index " +
            "SET userStatus = :status, snoozeUntil = :snoozeUntil " +
            "WHERE mediaId IN (:mediaIds)",
    )
    suspend fun updateUserStatusBatch(
        mediaIds: List<Long>,
        status: UserStatus,
        snoozeUntil: Long?,
    )

    @Transaction
    suspend fun applySeriesDecision(
        keepIds: List<Long>,
        trashIds: List<Long>,
    ) {
        keepIds.chunked(SQLITE_MAX_BIND_PARAMS).forEach { chunk ->
            updateUserStatusBatch(chunk, UserStatus.KEEP, null)
        }
        trashIds.chunked(SQLITE_MAX_BIND_PARAMS).forEach { chunk ->
            updateUserStatusBatch(chunk, UserStatus.TRASH_QUEUE, null)
        }
    }

    @Transaction
    suspend fun restoreSeriesToUnseen(mediaIds: List<Long>) {
        mediaIds.chunked(SQLITE_MAX_BIND_PARAMS).forEach { chunk ->
            updateUserStatusBatch(chunk, UserStatus.UNSEEN, null)
        }
    }

    @Query(
        "SELECT COUNT(*) AS totalCount, " +
            "COALESCE(SUM(CASE WHEN mlAnalyzedAt IS NOT NULL AND dHash IS NOT NULL AND blurScore IS NOT NULL AND recognizedText IS NOT NULL THEN 1 ELSE 0 END), 0) AS analyzedCount " +
            "FROM media_index",
    )
    fun observeIndexingProgress(): Flow<IndexingCounts>

    private companion object {
        const val SQLITE_MAX_BIND_PARAMS = 500
    }
}
