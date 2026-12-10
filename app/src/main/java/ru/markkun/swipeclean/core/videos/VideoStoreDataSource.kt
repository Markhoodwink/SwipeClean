package ru.markkun.swipeclean.core.videos

import android.content.ContentResolver
import android.content.ContentUris
import android.provider.MediaStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import ru.markkun.swipeclean.core.mediastore.MediaDateResolver

/**
 * Загружает список видеофайлов из системного MediaStore и сортирует их по убыванию размера.
 */
class VideoStoreDataSource(
    private val contentResolver: ContentResolver,
    private val defaultBucketName: String,
) {

    suspend fun loadVideos(): List<VideoItem> = withContext(Dispatchers.IO) {
        val projection = arrayOf(
            MediaStore.Video.Media._ID,
            MediaStore.Video.Media.BUCKET_DISPLAY_NAME,
            MediaStore.Video.Media.DATE_TAKEN,
            MediaStore.Video.Media.DATE_ADDED,
            MediaStore.Video.Media.SIZE,
            MediaStore.Video.Media.DURATION,
            MediaStore.Video.Media.MIME_TYPE,
            MediaStore.Video.Media.DISPLAY_NAME,
        )

        val selection =
            "${MediaStore.MediaColumns.IS_TRASHED} = 0 AND ${MediaStore.MediaColumns.IS_PENDING} = 0"
        val sortOrder = "${MediaStore.Video.Media.SIZE} DESC"

        val result = ArrayList<VideoItem>()

        contentResolver.query(
            MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
            projection,
            selection,
            null,
            sortOrder,
        )?.use { cursor ->
            val idColumn = cursor.getColumnIndexOrThrow(MediaStore.Video.Media._ID)
            val bucketColumn = cursor.getColumnIndex(MediaStore.Video.Media.BUCKET_DISPLAY_NAME)
            val dateTakenColumn = cursor.getColumnIndex(MediaStore.Video.Media.DATE_TAKEN)
            val dateAddedColumn = cursor.getColumnIndex(MediaStore.Video.Media.DATE_ADDED)
            val sizeColumn = cursor.getColumnIndex(MediaStore.Video.Media.SIZE)
            val durationColumn = cursor.getColumnIndex(MediaStore.Video.Media.DURATION)
            val mimeTypeColumn = cursor.getColumnIndex(MediaStore.Video.Media.MIME_TYPE)
            val nameColumn = cursor.getColumnIndex(MediaStore.Video.Media.DISPLAY_NAME)

            while (cursor.moveToNext()) {
                val mediaId = cursor.getLong(idColumn)
                val displayName = if (nameColumn >= 0 && !cursor.isNull(nameColumn)) {
                    cursor.getString(nameColumn) ?: ""
                } else {
                    ""
                }
                val bucketName = if (bucketColumn >= 0 && !cursor.isNull(bucketColumn)) {
                    cursor.getString(bucketColumn)?.takeIf { it.isNotBlank() } ?: defaultBucketName
                } else {
                    defaultBucketName
                }
                val rawDateTaken = if (dateTakenColumn >= 0 && !cursor.isNull(dateTakenColumn)) {
                    cursor.getLong(dateTakenColumn)
                } else {
                    null
                }
                val rawDateAdded = if (dateAddedColumn >= 0 && !cursor.isNull(dateAddedColumn)) {
                    cursor.getLong(dateAddedColumn)
                } else {
                    null
                }
                val sizeBytes = if (sizeColumn >= 0 && !cursor.isNull(sizeColumn)) {
                    cursor.getLong(sizeColumn).coerceAtLeast(0L)
                } else {
                    0L
                }
                val durationMillis = if (durationColumn >= 0 && !cursor.isNull(durationColumn)) {
                    cursor.getLong(durationColumn).coerceAtLeast(0L)
                } else {
                    0L
                }
                val mimeType = if (mimeTypeColumn >= 0 && !cursor.isNull(mimeTypeColumn)) {
                    cursor.getString(mimeTypeColumn) ?: ""
                } else {
                    ""
                }

                val effectiveDate = MediaDateResolver.resolveEffectiveDateMillis(
                    dateTakenMillis = rawDateTaken,
                    dateAddedSeconds = rawDateAdded,
                )
                val contentUri = ContentUris.withAppendedId(
                    MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
                    mediaId,
                )

                result.add(
                    VideoItem(
                        mediaId = mediaId,
                        contentUri = contentUri,
                        displayName = displayName,
                        bucketName = bucketName,
                        dateTakenMillis = effectiveDate,
                        sizeBytes = sizeBytes,
                        durationMillis = durationMillis,
                        mimeType = mimeType,
                    ),
                )
            }
        }

        result.sortWith(
            compareByDescending<VideoItem> { it.sizeBytes }
                .thenByDescending { it.dateTakenMillis }
                .thenByDescending { it.mediaId },
        )
        result
    }
}
