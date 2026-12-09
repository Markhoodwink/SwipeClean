package ru.markkun.swipeclean.core.database

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface MediaIndexDao {

    @Upsert
    suspend fun upsertAll(items: List<MediaIndexEntity>)

    @Query("SELECT * FROM media_index ORDER BY dateTaken DESC")
    fun observeAll(): Flow<List<MediaIndexEntity>>

    @Query("SELECT mediaId FROM media_index")
    suspend fun getAllMediaIds(): List<Long>

    @Query("DELETE FROM media_index WHERE mediaId IN (:ids)")
    suspend fun deleteByIds(ids: List<Long>)

    @Transaction
    suspend fun deleteMissingIds(activeIds: List<Long>) {
        val activeSet = activeIds.toHashSet()
        val staleIds = getAllMediaIds().filter { it !in activeSet }
        staleIds.chunked(SQLITE_MAX_BIND_PARAMS).forEach { chunk ->
            deleteByIds(chunk)
        }
    }

    @Query("SELECT COUNT(*) FROM media_index")
    suspend fun countAll(): Int

    @Query("SELECT COUNT(*) FROM media_index")
    fun observeCount(): Flow<Int>

    private companion object {
        const val SQLITE_MAX_BIND_PARAMS = 500
    }
}
