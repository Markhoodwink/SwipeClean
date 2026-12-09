package ru.markkun.swipeclean.core.database

import androidx.room.TypeConverter

enum class MediaCategory {
    STUDY_TEXT,
    SCREENSHOT,
    MESSENGER,
    OTHER,
}

enum class UserStatus {
    UNSEEN,
    KEEP,
    TRASH_QUEUE,
    SNOOZED,
}

class MediaConverters {
    @TypeConverter
    fun fromMediaCategory(value: MediaCategory): String = value.name

    @TypeConverter
    fun toMediaCategory(value: String): MediaCategory =
        MediaCategory.entries.firstOrNull { it.name == value } ?: MediaCategory.OTHER

    @TypeConverter
    fun fromUserStatus(value: UserStatus): String = value.name

    @TypeConverter
    fun toUserStatus(value: String): UserStatus =
        UserStatus.entries.firstOrNull { it.name == value } ?: UserStatus.UNSEEN
}
