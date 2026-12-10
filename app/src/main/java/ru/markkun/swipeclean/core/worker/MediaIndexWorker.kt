package ru.markkun.swipeclean.core.worker

import android.content.Context
import androidx.core.net.toUri
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import ru.markkun.swipeclean.core.database.MediaCategory
import ru.markkun.swipeclean.core.domain.SmartJunkScorer
import ru.markkun.swipeclean.core.duplicates.VisualFingerprintAnalyzer
import ru.markkun.swipeclean.core.ml.MlKitMediaAnalyzer
import ru.markkun.swipeclean.core.ml.ThumbnailLoader
import ru.markkun.swipeclean.di.SwipeCleanApplication

class MediaIndexWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result = withContext(Dispatchers.Default) {
        val appContainer = (applicationContext as SwipeCleanApplication).appContainer
        val repository = appContainer.repository

        try {
            MlKitMediaAnalyzer(applicationContext.contentResolver).use { analyzer ->
                while (!isStopped) {
                    val batch = repository.getPendingMlBatch(BATCH_SIZE)
                    if (batch.isEmpty()) break

                    for (entity in batch) {
                        if (isStopped) break

                        val bitmap = ThumbnailLoader.loadThumbnail(
                            contentResolver = applicationContext.contentResolver,
                            uri = entity.contentUri.toUri(),
                            maxDimensionPx = MAX_THUMBNAIL_DIMENSION_PX,
                        )
                        try {
                            val analyzedAt = System.currentTimeMillis()
                            val needsMl = entity.mlAnalyzedAt == null
                            val needsFingerprint = entity.dHash == null || entity.blurScore == null
                            val needsText = entity.recognizedText == null

                            val fingerprint = if (bitmap != null && needsFingerprint) {
                                VisualFingerprintAnalyzer.analyze(bitmap)
                            } else {
                                null
                            }
                            val resolvedDHash = fingerprint?.dHash ?: entity.dHash ?: 0L
                            val resolvedBlurScore = fingerprint?.blurScore ?: entity.blurScore ?: 0f

                            if (needsMl) {
                                val analysis = if (bitmap != null) analyzer.analyzeBitmap(bitmap) else null
                                if (analysis != null) {
                                    val updatedCategory = if (
                                        analysis.isDocumentLike &&
                                        entity.category == MediaCategory.OTHER
                                    ) {
                                        MediaCategory.STUDY_TEXT
                                    } else {
                                        entity.category
                                    }

                                    val scoredEntity = entity.copy(
                                        textCharCount = analysis.textCharCount,
                                        textBlockCount = analysis.textBlockCount,
                                        hasFace = analysis.hasFace,
                                        isDocumentLike = analysis.isDocumentLike,
                                        category = updatedCategory,
                                    )
                                    val scoreResult = SmartJunkScorer.score(
                                        entity = scoredEntity,
                                        nowMillis = analyzedAt,
                                    )

                                    repository.updateMlAndFingerprintAnalysis(
                                        mediaId = entity.mediaId,
                                        textCharCount = analysis.textCharCount,
                                        textBlockCount = analysis.textBlockCount,
                                        hasFace = analysis.hasFace,
                                        isDocumentLike = analysis.isDocumentLike,
                                        category = updatedCategory,
                                        junkScore = scoreResult.score,
                                        mlAnalyzedAt = analyzedAt,
                                        dHash = resolvedDHash,
                                        blurScore = resolvedBlurScore,
                                        recognizedText = analysis.recognizedText,
                                    )
                                } else {
                                    val scoreResult = SmartJunkScorer.score(
                                        entity = entity,
                                        nowMillis = analyzedAt,
                                    )
                                    repository.updateMlAndFingerprintAnalysis(
                                        mediaId = entity.mediaId,
                                        textCharCount = entity.textCharCount,
                                        textBlockCount = entity.textBlockCount,
                                        hasFace = entity.hasFace,
                                        isDocumentLike = entity.isDocumentLike,
                                        category = entity.category,
                                        junkScore = scoreResult.score,
                                        mlAnalyzedAt = analyzedAt,
                                        dHash = resolvedDHash,
                                        blurScore = resolvedBlurScore,
                                        recognizedText = entity.recognizedText ?: "",
                                    )
                                }
                            } else if (needsFingerprint || needsText) {
                                val resolvedText = when {
                                    !needsText -> entity.recognizedText.orEmpty()
                                    entity.hasFace -> ""
                                    bitmap != null -> analyzer.extractTextOnly(bitmap) ?: ""
                                    else -> ""
                                }
                                repository.updateBackfillFields(
                                    mediaId = entity.mediaId,
                                    dHash = resolvedDHash,
                                    blurScore = resolvedBlurScore,
                                    recognizedText = resolvedText,
                                )
                            }
                        } finally {
                            if (bitmap != null && !bitmap.isRecycled) {
                                bitmap.recycle()
                            }
                        }
                    }
                }
            }
            Result.success()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Throwable) {
            Result.retry()
        }
    }

    companion object {
        const val BATCH_SIZE = 25
        const val MAX_THUMBNAIL_DIMENSION_PX = 512
    }
}
