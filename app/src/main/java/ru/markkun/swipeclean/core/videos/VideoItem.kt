package ru.markkun.swipeclean.core.videos

import android.net.Uri

/**
 * Представляет видеофайл из MediaStore для просмотра и очистки по размеру.
 */
data class VideoItem(
    val mediaId: Long,
    val contentUri: Uri,
    val displayName: String,
    val bucketName: String,
    val dateTakenMillis: Long,
    val sizeBytes: Long,
    val durationMillis: Long,
    val mimeType: String,
)
