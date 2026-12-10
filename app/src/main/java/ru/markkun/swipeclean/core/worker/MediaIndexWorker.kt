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
import ru.markkun.swipeclean.core.ml.MlKitMediaAnalyzer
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

                        val analysis = analyzer.analyze(entity.contentUri.toUri())
                        val analyzedAt = System.currentTimeMillis()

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

                            repository.updateMlAnalysis(
                                mediaId = entity.mediaId,
                                textCharCount = analysis.textCharCount,
                                textBlockCount = analysis.textBlockCount,
                                hasFace = analysis.hasFace,
                                isDocumentLike = analysis.isDocumentLike,
                                category = updatedCategory,
                                junkScore = scoreResult.score,
                                mlAnalyzedAt = analyzedAt,
                            )
                        } else {
                            val scoreResult = SmartJunkScorer.score(
                                entity = entity,
                                nowMillis = analyzedAt,
                            )
                            repository.updateMlAnalysis(
                                mediaId = entity.mediaId,
                                textCharCount = entity.textCharCount,
                                textBlockCount = entity.textBlockCount,
                                hasFace = entity.hasFace,
                                isDocumentLike = entity.isDocumentLike,
                                category = entity.category,
                                junkScore = scoreResult.score,
                                mlAnalyzedAt = analyzedAt,
                            )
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
    }
}
