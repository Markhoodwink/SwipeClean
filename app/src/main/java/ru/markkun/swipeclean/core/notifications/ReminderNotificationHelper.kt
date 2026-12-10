package ru.markkun.swipeclean.core.notifications

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import kotlin.math.abs
import ru.markkun.swipeclean.MainActivity
import ru.markkun.swipeclean.core.format.FileSizeFormatter
import ru.markkun.swipeclean.core.format.MediaDateFormatter

object ReminderMessageFormatter {

    fun format(photoCount: Int, bytes: Long, thresholdDays: Int): Pair<String, String> {
        return if (photoCount > 0) {
            val title = "Пора быстро почистить галерею"
            val body = "Накопилось ${formatPhotoCount(photoCount)} для разбора (~${FileSizeFormatter.format(bytes)})"
            title to body
        } else {
            val title = "Галерея в порядке"
            val body = "Сейчас нет фото для разбора (порог — ${MediaDateFormatter.formatDays(thresholdDays.toLong())})."
            title to body
        }
    }

    fun formatFileCount(count: Int): String {
        val absCount = abs(count)
        val mod100 = absCount % 100
        val mod10 = absCount % 10
        val unit = when {
            mod100 in 11..14 -> "файлов"
            mod10 == 1 -> "файл"
            mod10 in 2..4 -> "файла"
            else -> "файлов"
        }
        return "$count $unit"
    }

    private fun formatPhotoCount(count: Int): String = "$count фото"
}

object ReminderNotificationHelper {

    const val CHANNEL_ID = "swipeclean_weekly_reminder"
    const val NOTIFICATION_ID = 4001

    private const val CHANNEL_NAME = "Еженедельные напоминания"
    private const val CHANNEL_DESCRIPTION = "Спокойное напоминание раз в неделю разобрать накопившиеся фото"

    fun ensureChannel(context: Context) {
        val notificationManager = context.getSystemService(NotificationManager::class.java) ?: return
        val channel = NotificationChannel(
            CHANNEL_ID,
            CHANNEL_NAME,
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = CHANNEL_DESCRIPTION
            setShowBadge(false)
            enableVibration(false)
            setSound(null, null)
        }
        notificationManager.createNotificationChannel(channel)
    }

    fun hasNotificationPermission(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            return true
        }
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.POST_NOTIFICATIONS,
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun postReminder(
        context: Context,
        photoCount: Int,
        bytes: Long,
        thresholdDays: Int,
    ): Boolean {
        if (!hasNotificationPermission(context)) {
            return false
        }
        ensureChannel(context)

        val (title, body) = ReminderMessageFormatter.format(
            photoCount = photoCount,
            bytes = bytes,
            thresholdDays = thresholdDays,
        )
        val launchIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            NOTIFICATION_ID,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_menu_gallery)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setContentIntent(pendingIntent)
            .setAutoCancel(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()

        return try {
            NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, notification)
            true
        } catch (_: SecurityException) {
            false
        }
    }
}
