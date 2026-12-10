package ru.markkun.swipeclean.core.domain

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import ru.markkun.swipeclean.core.database.BucketCount
import ru.markkun.swipeclean.core.database.IndexingCounts
import ru.markkun.swipeclean.core.database.MediaCategory
import ru.markkun.swipeclean.core.database.MediaIndexDao
import ru.markkun.swipeclean.core.database.MediaIndexEntity
import ru.markkun.swipeclean.core.database.UserStatus
import ru.markkun.swipeclean.core.duplicates.DuplicateSeries
import ru.markkun.swipeclean.core.duplicates.DuplicateSeriesGrouper
import ru.markkun.swipeclean.core.mediastore.MediaStoreDataSource
import ru.markkun.swipeclean.core.search.FtsQuerySanitizer
import ru.markkun.swipeclean.core.settings.AppSettings
import ru.markkun.swipeclean.core.settings.SettingsRepository

data class ActionableReminderStats(
    val photoCount: Int,
    val totalBytes: Long,
)

object DeckRules {

    const val CAMERA_OLD_THRESHOLD_MILLIS = 7L * 24L * 60L * 60L * 1000L
    const val SQLITE_CHUNK_SIZE = 500

    private val newestFirstComparator =
        compareByDescending<MediaIndexEntity> { it.dateTaken }
            .thenByDescending { it.mediaId }

    fun computeBurstCameraIds(items: List<MediaIndexEntity>): Set<Long> {
        val cameraItems = items
            .filter { MediaCategoryClassifier.isCameraBucket(it.bucketName) }
            .sortedWith(compareBy<MediaIndexEntity>({ it.dateTaken }, { it.mediaId }))
        if (cameraItems.size < 2) return emptySet()

        val burstIds = HashSet<Long>()
        for (i in 1 until cameraItems.size) {
            val prev = cameraItems[i - 1]
            val curr = cameraItems[i]
            if (curr.dateTaken - prev.dateTaken <= SmartJunkScorer.BURST_WINDOW_MILLIS) {
                burstIds.add(prev.mediaId)
                burstIds.add(curr.mediaId)
            }
        }
        return burstIds
    }

    fun filterIncludedBuckets(
        items: List<MediaIndexEntity>,
        excludedBuckets: Set<String>,
    ): List<MediaIndexEntity> {
        if (excludedBuckets.isEmpty()) return items
        val normalizedExcluded = excludedBuckets.map { AppSettings.normalizeBucketName(it) }.toHashSet()
        return items.filter { AppSettings.normalizeBucketName(it.bucketName) !in normalizedExcluded }
    }

    fun filterDeckItemsUi(
        items: List<MediaIndexEntity>,
        deckType: DeckType,
        nowMillis: Long,
        ageThresholdDays: Int = AppSettings.DEFAULT_AGE_THRESHOLD_DAYS,
        excludedBuckets: Set<String> = emptySet(),
    ): List<DeckItemUi> {
        val visibleItems = filterIncludedBuckets(items, excludedBuckets)
        val burstIds = computeBurstCameraIds(visibleItems)
        return filterDeckItemsUi(visibleItems, deckType, nowMillis, burstIds, ageThresholdDays)
    }

    private fun filterDeckItemsUi(
        items: List<MediaIndexEntity>,
        deckType: DeckType,
        nowMillis: Long,
        burstIds: Set<Long>,
        ageThresholdDays: Int,
    ): List<DeckItemUi> {
        val sanitizedDays = AppSettings.sanitizeAgeThresholdDays(ageThresholdDays)
        val oldCutoffMillis = nowMillis - sanitizedDays.toLong() * AppSettings.MILLIS_PER_DAY
        return when (deckType) {
            DeckType.SMART_FEED -> {
                items.asSequence()
                    .filter { item -> item.userStatus == UserStatus.UNSEEN && !item.hasFace }
                    .map { item -> item.toDeckItemUi(nowMillis, burstIds) }
                    .filter { it.smartScore >= SmartJunkScorer.SMART_FEED_MIN_SCORE }
                    .sortedWith(
                        compareByDescending<DeckItemUi> { it.smartScore }
                            .thenByDescending { it.entity.dateTaken }
                            .thenByDescending { it.entity.mediaId },
                    )
                    .toList()
            }
            DeckType.RECENT_WEEK -> {
                items.filter { item ->
                    item.userStatus == UserStatus.UNSEEN &&
                        item.dateTaken > oldCutoffMillis
                }.sortedWith(newestFirstComparator)
                    .map { it.toDeckItemUi(nowMillis, burstIds) }
            }
            DeckType.STUDY_TEXT -> {
                items.filter { item ->
                    item.userStatus == UserStatus.UNSEEN &&
                        !item.hasFace &&
                        item.category != MediaCategory.SCREENSHOT &&
                        (item.category == MediaCategory.STUDY_TEXT || item.isDocumentLike)
                }.sortedWith(newestFirstComparator)
                    .map { it.toDeckItemUi(nowMillis, burstIds) }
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
                ).map { it.toDeckItemUi(nowMillis, burstIds, overrideReasonLabel = "Истёк срок") }
            }
            DeckType.SCREENSHOTS -> {
                items.filter { item ->
                    item.userStatus == UserStatus.UNSEEN &&
                        item.category == MediaCategory.SCREENSHOT
                }.sortedWith(newestFirstComparator)
                    .map { it.toDeckItemUi(nowMillis, burstIds) }
            }
            DeckType.MESSENGERS -> {
                items.filter { item ->
                    item.userStatus == UserStatus.UNSEEN &&
                        item.category == MediaCategory.MESSENGER
                }.sortedWith(newestFirstComparator)
                    .map { it.toDeckItemUi(nowMillis, burstIds) }
            }
            DeckType.CAMERA_OLD -> {
                items.filter { item ->
                    item.userStatus == UserStatus.UNSEEN &&
                        MediaCategoryClassifier.isCameraBucket(item.bucketName) &&
                        item.dateTaken <= oldCutoffMillis
                }.sortedWith(compareBy<MediaIndexEntity>({ it.dateTaken }, { it.mediaId }))
                    .map { it.toDeckItemUi(nowMillis, burstIds) }
            }
        }
    }

    fun filterForDeck(
        items: List<MediaIndexEntity>,
        deckType: DeckType,
        nowMillis: Long,
        ageThresholdDays: Int = AppSettings.DEFAULT_AGE_THRESHOLD_DAYS,
        excludedBuckets: Set<String> = emptySet(),
    ): List<MediaIndexEntity> {
        return filterDeckItemsUi(
            items = items,
            deckType = deckType,
            nowMillis = nowMillis,
            ageThresholdDays = ageThresholdDays,
            excludedBuckets = excludedBuckets,
        ).map { it.entity }
    }

    fun buildDeckSummaries(
        items: List<MediaIndexEntity>,
        nowMillis: Long,
        ageThresholdDays: Int = AppSettings.DEFAULT_AGE_THRESHOLD_DAYS,
        excludedBuckets: Set<String> = emptySet(),
    ): List<DeckSummary> {
        val visibleItems = filterIncludedBuckets(items, excludedBuckets)
        val burstIds = computeBurstCameraIds(visibleItems)
        return DeckType.entries.map { deckType ->
            val filtered = filterDeckItemsUi(visibleItems, deckType, nowMillis, burstIds, ageThresholdDays)
            DeckSummary(
                deckType = deckType,
                count = filtered.size,
                totalSizeBytes = filtered.sumOf { it.entity.sizeBytes },
            )
        }
    }

    private fun MediaIndexEntity.toDeckItemUi(
        nowMillis: Long,
        burstIds: Set<Long>,
        overrideReasonLabel: String? = null,
    ): DeckItemUi {
        val result = SmartJunkScorer.score(
            entity = this,
            nowMillis = nowMillis,
            isPartOfBurst = mediaId in burstIds,
        )
        return DeckItemUi(
            entity = this,
            smartScore = result.score,
            smartReasonLabel = overrideReasonLabel ?: result.reasonLabel,
        )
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
    private val settingsRepository: SettingsRepository? = null,
    private val nowMillisProvider: () -> Long = { System.currentTimeMillis() },
) {
    private val settingsFlow: Flow<AppSettings> =
        settingsRepository?.settings ?: MutableStateFlow(AppSettings())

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
        combine(mediaIndexDao.observeAll(), settingsFlow) { items, settings ->
            DeckRules.buildDeckSummaries(items, nowMillisProvider(), settings.ageThresholdDays, settings.excludedBuckets)
        }

    fun observeDeckItemsUi(deckType: DeckType, nowMillis: Long = nowMillisProvider()): Flow<List<DeckItemUi>> =
        combine(mediaIndexDao.observeAll(), settingsFlow) { items, settings ->
            DeckRules.filterDeckItemsUi(items, deckType, nowMillis, settings.ageThresholdDays, settings.excludedBuckets)
        }

    fun observeDeckItems(deckType: DeckType, nowMillis: Long = nowMillisProvider()): Flow<List<MediaIndexEntity>> =
        combine(mediaIndexDao.observeAll(), settingsFlow) { items, settings ->
            DeckRules.filterForDeck(items, deckType, nowMillis, settings.ageThresholdDays, settings.excludedBuckets)
        }

    fun observeIndexingProgress(): Flow<IndexingCounts> =
        mediaIndexDao.observeIndexingProgress()

    fun observeDuplicateSeries(): Flow<List<DuplicateSeries>> =
        combine(mediaIndexDao.observeAll(), settingsFlow) { items, settings ->
            val visibleItems = DeckRules.filterIncludedBuckets(items, settings.excludedBuckets)
            DuplicateSeriesGrouper.group(visibleItems)
        }

    fun observeBucketCounts(): Flow<List<BucketCount>> =
        mediaIndexDao.observeBucketCounts()

    fun searchNotes(rawQuery: String, onlyKept: Boolean): Flow<List<MediaIndexEntity>> {
        if (rawQuery.isBlank()) return mediaIndexDao.observeNotesWithText(onlyKept)
        val ftsQuery = FtsQuerySanitizer.buildFtsMatchQuery(rawQuery) ?: return flowOf(emptyList())
        return mediaIndexDao.searchNotesFts(ftsQuery, onlyKept)
    }

    suspend fun resetKeepStatuses(): Int = withContext(Dispatchers.IO) {
        mediaIndexDao.resetKeepStatuses()
    }

    suspend fun resetMlIndex() = withContext(Dispatchers.IO) {
        mediaIndexDao.resetMlIndex()
    }

    suspend fun getActionableReminderStats(settings: AppSettings): ActionableReminderStats =
        withContext(Dispatchers.IO) {
            val nowMillis = nowMillisProvider()
            val cutoffMillis = nowMillis - settings.ageThresholdMillis
            val items = mediaIndexDao.observeAll().first()
            val visible = DeckRules.filterIncludedBuckets(items, settings.excludedBuckets)
            val smartIds = DeckRules.filterForDeck(
                items = visible,
                deckType = DeckType.SMART_FEED,
                nowMillis = nowMillis,
                ageThresholdDays = settings.ageThresholdDays,
            ).mapTo(HashSet()) { it.mediaId }

            val actionable = visible.filter { item ->
                item.userStatus == UserStatus.UNSEEN && (
                    item.mediaId in smartIds ||
                        (item.dateTaken <= cutoffMillis && (
                            item.category == MediaCategory.STUDY_TEXT ||
                                item.isDocumentLike ||
                                item.category == MediaCategory.SCREENSHOT
                            ))
                    )
            }
            ActionableReminderStats(
                photoCount = actionable.size,
                totalBytes = actionable.sumOf { it.sizeBytes },
            )
        }

    suspend fun getPendingMlBatch(limit: Int): List<MediaIndexEntity> =
        withContext(Dispatchers.IO) { mediaIndexDao.getPendingMlBatch(limit) }

    suspend fun updateMlAnalysis(
        mediaId: Long,
        textCharCount: Int,
        textBlockCount: Int,
        hasFace: Boolean,
        isDocumentLike: Boolean,
        category: MediaCategory,
        junkScore: Int,
        mlAnalyzedAt: Long,
    ) = withContext(Dispatchers.IO) {
        mediaIndexDao.updateMlAnalysis(
            mediaId, textCharCount, textBlockCount, hasFace, isDocumentLike, category, junkScore, mlAnalyzedAt,
        )
    }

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
    ) = withContext(Dispatchers.IO) {
        mediaIndexDao.updateMlAndFingerprintAnalysis(
            mediaId, textCharCount, textBlockCount, hasFace, isDocumentLike,
            category, junkScore, mlAnalyzedAt, dHash, blurScore, recognizedText,
        )
    }

    suspend fun updateBackfillFields(mediaId: Long, dHash: Long, blurScore: Float, recognizedText: String) =
        withContext(Dispatchers.IO) { mediaIndexDao.updateBackfillFields(mediaId, dHash, blurScore, recognizedText) }

    suspend fun updateVisualFingerprint(mediaId: Long, dHash: Long, blurScore: Float) =
        withContext(Dispatchers.IO) { mediaIndexDao.updateVisualFingerprint(mediaId, dHash, blurScore) }

    suspend fun applySeriesDecision(keepIds: List<Long>, trashIds: List<Long>) =
        withContext(Dispatchers.IO) { mediaIndexDao.applySeriesDecision(keepIds, trashIds) }

    suspend fun restoreSeriesToUnseen(mediaIds: List<Long>) =
        withContext(Dispatchers.IO) { mediaIndexDao.restoreSeriesToUnseen(mediaIds) }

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
