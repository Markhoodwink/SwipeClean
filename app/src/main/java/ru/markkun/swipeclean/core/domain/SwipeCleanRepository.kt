package ru.markkun.swipeclean.core.domain

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import ru.markkun.swipeclean.core.database.MediaCategory
import ru.markkun.swipeclean.core.database.MediaIndexDao
import ru.markkun.swipeclean.core.database.MediaIndexEntity
import ru.markkun.swipeclean.core.database.UserStatus
import ru.markkun.swipeclean.core.mediastore.MediaStoreDataSource

object DeckRules {

    const val CAMERA_OLD_THRESHOLD_MILLIS = 7L * 24L * 60L * 60L * 1000L
    const val SQLITE_CHUNK_SIZE = 500

    fun filterForDeck(
        items: List<MediaIndexEntity>,
        deckType: DeckType,
        nowMillis: Long,
    ): List<MediaIndexEntity> {
        return when (deckType) {
            DeckType.CAMERA_OLD -> {
                val cutoffMillis = nowMillis - CAMERA_OLD_THRESHOLD_MILLIS
                items.filter { item ->
                    item.userStatus == UserStatus.UNSEEN &&
                        MediaCategoryClassifier.isCameraBucket(item.bucketName) &&
                        item.dateTaken <= cutoffMillis
                }.sortedWith(compareBy<MediaIndexEntity>({ it.dateTaken }, { it.mediaId }))
            }
            DeckType.SCREENSHOTS -> {
                items.filter { item ->
                    item.userStatus == UserStatus.UNSEEN &&
                        item.category == MediaCategory.SCREENSHOT
                }.sortedWith(compareBy({ it.dateTaken }, { it.mediaId }))
            }
            DeckType.MESSENGERS -> {
                items.filter { item ->
                    item.userStatus == UserStatus.UNSEEN &&
                        item.category == MediaCategory.MESSENGER
                }.sortedWith(compareBy({ it.dateTaken }, { it.mediaId }))
            }
            DeckType.EXPIRED_TTL -> {
                items.filter { item ->
                    item.userStatus == UserStatus.SNOOZED &&
                        item.snoozeUntil != null &&
                        item.snoozeUntil <= nowMillis
                }.sortedWith(
                    compareBy<MediaIndexEntity>(
                        { it.snoozeUntil ?: Long.MAX_VALUE },
                        { it.dateTaken },
                        { it.mediaId },
                    ),
                )
            }
        }
    }

    fun buildDeckSummaries(
        items: List<MediaIndexEntity>,
        nowMillis: Long,
    ): List<DeckSummary> {
        return DeckType.entries.map { deckType ->
            val filtered = filterForDeck(items, deckType, nowMillis)
            DeckSummary(
                deckType = deckType,
                count = filtered.size,
                totalSizeBytes = filtered.sumOf { it.sizeBytes },
            )
        }
    }

    fun buildGalleryStats(items: List<MediaIndexEntity>): GalleryStats {
        var totalSizeBytes = 0L
        var keptCount = 0
        var snoozedCount = 0
        var trashQueueCount = 0
        var trashQueueSizeBytes = 0L

        items.forEach { item ->
            totalSizeBytes += item.sizeBytes
            when (item.userStatus) {
                UserStatus.KEEP -> keptCount++
                UserStatus.SNOOZED -> snoozedCount++
                UserStatus.TRASH_QUEUE -> {
                    trashQueueCount++
                    trashQueueSizeBytes += item.sizeBytes
                }
                UserStatus.UNSEEN -> Unit
            }
        }

        return GalleryStats(
            totalCount = items.size,
            totalSizeBytes = totalSizeBytes,
            keptCount = keptCount,
            snoozedCount = snoozedCount,
            trashQueueCount = trashQueueCount,
            trashQueueSizeBytes = trashQueueSizeBytes,
        )
    }

    fun computeStaleIdChunks(
        existingRoomIds: Collection<Long>,
        activeMediaStoreIds: Collection<Long>,
        chunkSize: Int = SQLITE_CHUNK_SIZE,
    ): List<List<Long>> {
        require(chunkSize > 0) { "chunkSize must be positive" }
        val activeSet = if (activeMediaStoreIds is Set<Long>) {
            activeMediaStoreIds
        } else {
            activeMediaStoreIds.toHashSet()
        }
        val staleIds = existingRoomIds.filter { it !in activeSet }
        return staleIds.chunked(chunkSize)
    }
}

class SwipeCleanRepository(
    private val mediaStoreDataSource: MediaStoreDataSource,
    private val mediaIndexDao: MediaIndexDao,
    private val nowMillisProvider: () -> Long = { System.currentTimeMillis() },
) {

    suspend fun syncWithMediaStore(): Int = withContext(Dispatchers.IO) {
        val storeItems = mediaStoreDataSource.loadImages()
        val existing = mediaIndexDao.getAllSnapshot().associateBy { it.mediaId }
        val syncTimeMillis = nowMillisProvider()

        val newItems = ArrayList<MediaIndexEntity>()
        val updatedItems = ArrayList<MediaIndexEntity>()
        val activeIds = ArrayList<Long>(storeItems.size)

        storeItems.forEach { storeItem ->
            activeIds.add(storeItem.mediaId)
            val classifiedCategory = MediaCategoryClassifier.classify(storeItem.bucketName)
            val contentUriString = storeItem.contentUri.toString()
            val existingEntity = existing[storeItem.mediaId]

            if (existingEntity == null) {
                newItems.add(
                    MediaIndexEntity(
                        mediaId = storeItem.mediaId,
                        contentUri = contentUriString,
                        bucketName = storeItem.bucketName,
                        dateTaken = storeItem.dateTakenMillis,
                        sizeBytes = storeItem.sizeBytes,
                        category = classifiedCategory,
                        userStatus = UserStatus.UNSEEN,
                        snoozeUntil = null,
                        indexedAt = syncTimeMillis,
                    ),
                )
            } else {
                val effectiveCategory = if (existingEntity.category == MediaCategory.STUDY_TEXT) {
                    MediaCategory.STUDY_TEXT
                } else {
                    classifiedCategory
                }
                val metadataChanged = existingEntity.contentUri != contentUriString ||
                    existingEntity.bucketName != storeItem.bucketName ||
                    existingEntity.dateTaken != storeItem.dateTakenMillis ||
                    existingEntity.sizeBytes != storeItem.sizeBytes ||
                    existingEntity.category != effectiveCategory

                if (metadataChanged) {
                    updatedItems.add(
                        existingEntity.copy(
                            contentUri = contentUriString,
                            bucketName = storeItem.bucketName,
                            dateTaken = storeItem.dateTakenMillis,
                            sizeBytes = storeItem.sizeBytes,
                            category = effectiveCategory,
                        ),
                    )
                }
            }
        }

        val staleIds = DeckRules.computeStaleIdChunks(
            existingRoomIds = existing.keys,
            activeMediaStoreIds = activeIds,
        ).flatten()

        mediaIndexDao.syncNonDestructive(
            newItems = newItems,
            updatedItems = updatedItems,
            staleIds = staleIds,
        )

        storeItems.size
    }

    fun observeDeckSummaries(
        nowMillisProvider: () -> Long = this.nowMillisProvider,
    ): Flow<List<DeckSummary>> =
        mediaIndexDao.observeAll().map { items ->
            DeckRules.buildDeckSummaries(items, nowMillisProvider())
        }

    fun observeDeckItems(
        deckType: DeckType,
        nowMillis: Long = nowMillisProvider(),
    ): Flow<List<MediaIndexEntity>> =
        mediaIndexDao.observeAll().map { items ->
            DeckRules.filterForDeck(items, deckType, nowMillis)
        }

    fun observeTrashQueue(): Flow<List<MediaIndexEntity>> =
        mediaIndexDao.observeByStatus(UserStatus.TRASH_QUEUE)

    fun observeGalleryStats(): Flow<GalleryStats> =
        mediaIndexDao.observeAll().map { items ->
            DeckRules.buildGalleryStats(items)
        }

    suspend fun markKeep(mediaId: Long) {
        mediaIndexDao.updateUserStatus(mediaId, UserStatus.KEEP, null)
    }

    suspend fun markTrashQueue(mediaId: Long) {
        mediaIndexDao.updateUserStatus(mediaId, UserStatus.TRASH_QUEUE, null)
    }

    suspend fun markSnoozed(mediaId: Long, snoozeUntilMillis: Long) {
        mediaIndexDao.updateUserStatus(mediaId, UserStatus.SNOOZED, snoozeUntilMillis)
    }

    suspend fun restoreStatus(
        mediaId: Long,
        previousStatus: UserStatus,
        previousSnoozeUntil: Long?,
    ) {
        mediaIndexDao.updateUserStatus(mediaId, previousStatus, previousSnoozeUntil)
    }

    suspend fun clearTrashQueue() {
        mediaIndexDao.clearTrashQueue()
    }

    suspend fun onTrashConfirmed(mediaIds: Collection<Long>) {
        if (mediaIds.isNotEmpty()) {
            mediaIndexDao.deleteByIdsChunked(mediaIds.toList())
        }
    }
}
