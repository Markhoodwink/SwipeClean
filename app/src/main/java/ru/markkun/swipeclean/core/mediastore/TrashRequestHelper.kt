package ru.markkun.swipeclean.core.mediastore

import android.content.ContentResolver
import android.net.Uri
import android.provider.MediaStore
import androidx.activity.result.IntentSenderRequest

object TrashRequestHelper {

    fun createTrashIntentSenderRequest(
        contentResolver: ContentResolver,
        uris: List<Uri>,
    ): IntentSenderRequest {
        require(uris.isNotEmpty()) { "Список URI для перемещения в корзину не должен быть пустым" }
        val pendingIntent = MediaStore.createTrashRequest(contentResolver, uris, true)
        return IntentSenderRequest.Builder(pendingIntent.intentSender).build()
    }
}
