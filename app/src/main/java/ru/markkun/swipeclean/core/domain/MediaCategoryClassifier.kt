package ru.markkun.swipeclean.core.domain

import ru.markkun.swipeclean.core.database.MediaCategory
import java.util.Locale

object MediaCategoryClassifier {

    private val screenshotKeywords = listOf(
        "screenshot",
        "скриншот",
        "screen capture",
        "screencapture",
        "снимки экрана",
    )

    private val messengerKeywords = listOf(
        "telegram",
        "whatsapp",
        "viber",
        "vk",
        "messenger",
        "discord",
        "signal",
        "messages",
    )

    private val cameraKeywords = listOf(
        "camera",
        "dcim",
        "камера",
        "open camera",
        "opencamera",
        "gcam",
        "100andro",
        "100media",
    )

    fun classify(bucketName: String): MediaCategory {
        val normalized = bucketName.trim().lowercase(Locale.ROOT)
        if (screenshotKeywords.any { normalized.contains(it) }) {
            return MediaCategory.SCREENSHOT
        }
        if (messengerKeywords.any { normalized.contains(it) }) {
            return MediaCategory.MESSENGER
        }
        return MediaCategory.OTHER
    }

    fun isCameraBucket(bucketName: String): Boolean {
        if (classify(bucketName) != MediaCategory.OTHER) {
            return false
        }
        val normalized = bucketName.trim().lowercase(Locale.ROOT)
        return cameraKeywords.any { normalized.contains(it) }
    }
}
