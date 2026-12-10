package ru.markkun.swipeclean.core.domain

import ru.markkun.swipeclean.core.database.MediaCategory
import ru.markkun.swipeclean.core.database.MediaIndexEntity

data class SmartScoreResult(
    val score: Int,
    val reasonLabel: String,
)

object SmartJunkScorer {

    const val SMART_FEED_MIN_SCORE = 40
    const val THREE_DAYS_MILLIS = 3L * 24L * 60L * 60L * 1000L
    const val SEVEN_DAYS_MILLIS = 7L * 24L * 60L * 60L * 1000L
    const val THIRTY_DAYS_MILLIS = 30L * 24L * 60L * 60L * 1000L
    const val HEAVY_FILE_BYTES = 3L * 1024L * 1024L
    const val BURST_WINDOW_MILLIS = 60_000L

    fun score(
        entity: MediaIndexEntity,
        nowMillis: Long,
        isPartOfBurst: Boolean = false,
    ): SmartScoreResult {
        if (entity.hasFace) {
            return SmartScoreResult(
                score = 0,
                reasonLabel = "Фото с людьми",
            )
        }

        val ageMillis = (nowMillis - entity.dateTaken).coerceAtLeast(0L)
        val hasSignificantText = entity.textBlockCount >= 3 || entity.textCharCount >= 30
        val isStudyOrText = entity.category == MediaCategory.STUDY_TEXT ||
            entity.isDocumentLike ||
            hasSignificantText

        var rawScore = 0
        if (isStudyOrText) {
            rawScore += 50
        }
        if (ageMillis <= THREE_DAYS_MILLIS &&
            (entity.category == MediaCategory.STUDY_TEXT ||
                entity.category == MediaCategory.SCREENSHOT ||
                entity.isDocumentLike)
        ) {
            rawScore += 20
        }
        if (entity.category == MediaCategory.SCREENSHOT) {
            rawScore += 30
        }
        if (entity.category == MediaCategory.MESSENGER) {
            rawScore += 25
        }
        if (isPartOfBurst) {
            rawScore += 15
        }
        if (ageMillis >= THIRTY_DAYS_MILLIS) {
            rawScore += 15
        } else if (ageMillis >= SEVEN_DAYS_MILLIS) {
            rawScore += 10
        }
        if (entity.sizeBytes >= HEAVY_FILE_BYTES) {
            rawScore += 10
        }

        val clampedScore = rawScore.coerceIn(0, 100)
        val reasonLabel = when {
            isStudyOrText && hasSignificantText -> "Текст без лиц"
            isStudyOrText -> "Документ или экран"
            entity.category == MediaCategory.SCREENSHOT && ageMillis <= THREE_DAYS_MILLIS -> "Свежий скриншот"
            entity.category == MediaCategory.SCREENSHOT -> "Скриншот"
            isPartOfBurst -> "Серия кадров"
            entity.category == MediaCategory.MESSENGER -> "Мессенджер"
            ageMillis >= SEVEN_DAYS_MILLIS -> "Старое фото"
            entity.sizeBytes >= HEAVY_FILE_BYTES -> "Крупный файл"
            else -> "Снимок"
        }

        return SmartScoreResult(
            score = clampedScore,
            reasonLabel = reasonLabel,
        )
    }
}
