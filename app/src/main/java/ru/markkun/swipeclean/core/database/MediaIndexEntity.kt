package ru.markkun.swipeclean.core.database

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "media_index")
data class MediaIndexEntity(
    @PrimaryKey
    val mediaId: Long,
    val contentUri: String,
    val bucketName: String,
    val dateTaken: Long,
    val sizeBytes: Long,
    val dHash: Long? = null,
    val blurScore: Float? = null,
    val textCharCount: Int = 0,
    val textBlockCount: Int = 0,
    val hasFace: Boolean = false,
    val category: MediaCategory = MediaCategory.OTHER,
    val userStatus: UserStatus = UserStatus.UNSEEN,
    val snoozeUntil: Long? = null,
    val indexedAt: Long,
    val mlAnalyzedAt: Long? = null,
    val isDocumentLike: Boolean = false,
    val junkScore: Int = 0,
    val recognizedText: String? = null,
)
