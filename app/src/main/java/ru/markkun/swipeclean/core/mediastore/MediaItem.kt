package ru.markkun.swipeclean.core.mediastore

import android.net.Uri

data class MediaItem(
    val mediaId: Long,
    val contentUri: Uri,
    val displayName: String,
    val bucketName: String,
    val dateTakenMillis: Long,
    val sizeBytes: Long,
)
