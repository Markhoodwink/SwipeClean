package ru.markkun.swipeclean.core.database

import androidx.room.Entity
import androidx.room.Fts4
import androidx.room.FtsOptions

@Fts4(
    contentEntity = MediaIndexEntity::class,
    tokenizer = FtsOptions.TOKENIZER_UNICODE61,
)
@Entity(tableName = "media_text_fts")
data class MediaTextFtsEntity(
    val recognizedText: String?,
    val bucketName: String,
)
