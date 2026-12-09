package ru.markkun.swipeclean.core.mediastore

import android.content.ContentResolver
import android.content.ContentUris
import android.provider.MediaStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class MediaStoreDataSource(
    private val contentResolver: ContentResolver,
    private val defaultBucketName: String,
) {

    suspend fun loadImages(): List<MediaItem> = withContext(Dispatchers.IO) {
        val projection = arrayOf(
            MediaStore.Images.Media._ID,
            MediaStore.Images.Media.DISPLAY_NAME,
            MediaStore.Images.Media.BUCKET_DISPLAY_NAME,
            MediaStore.Images.Media.DATE_TAKEN,
            MediaStore.Images.Media.DATE_ADDED,
            MediaStore.Images.Media.SIZE,
        )

        val selection =
            "${MediaStore.MediaColumns.IS_TRASHED} = 0 AND ${MediaStore.MediaColumns.IS_PENDING} = 0"
        val sortOrder = "${MediaStore.Images.Media.DATE_ADDED} DESC"

        val result = ArrayList<MediaItem>()

        contentResolver.query(
            MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
            projection,
            selection,
            null,
            sortOrder,
        )?.use { cursor ->
            val idColumn = cursor.getColumnIndexOrThrow(MediaStore.Images.Media._ID)
            val nameColumn = cursor.getColumnIndex(MediaStore.Images.Media.DISPLAY_NAME)
            val bucketColumn = cursor.getColumnIndex(MediaStore.Images.Media.BUCKET_DISPLAY_NAME)
            val dateTakenColumn = cursor.getColumnIndex(MediaStore.Images.Media.DATE_TAKEN)
            val dateAddedColumn = cursor.getColumnIndex(MediaStore.Images.Media.DATE_ADDED)
            val sizeColumn = cursor.getColumnIndex(MediaStore.Images.Media.SIZE)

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

                val effectiveDate = MediaDateResolver.resolveEffectiveDateMillis(
                    dateTakenMillis = rawDateTaken,
                    dateAddedSeconds = rawDateAdded,
                )
                val contentUri = ContentUris.withAppendedId(
                    MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                    mediaId,
                )

                result.add(
                    MediaItem(
                        mediaId = mediaId,
                        contentUri = contentUri,
                        displayName = displayName,
                        bucketName = bucketName,
                        dateTakenMillis = effectiveDate,
                        sizeBytes = sizeBytes,
                    ),
                )
            }
        }

        result.sortByDescending { it.dateTakenMillis }
        result
    }
}
