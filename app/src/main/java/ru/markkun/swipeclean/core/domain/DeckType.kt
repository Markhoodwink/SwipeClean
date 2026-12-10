package ru.markkun.swipeclean.core.domain

enum class DeckType(val routeArg: String) {
    SMART_FEED("smart_feed"),
    RECENT_WEEK("recent_week"),
    STUDY_TEXT("study_text"),
    EXPIRED_TTL("expired_ttl"),
    SCREENSHOTS("screenshots"),
    MESSENGERS("messengers"),
    CAMERA_OLD("camera_old"),
    ;

    companion object {
        fun fromRouteArg(value: String?): DeckType? {
            if (value.isNullOrBlank()) return null
            val trimmed = value.trim()
            return entries.firstOrNull { deck ->
                deck.routeArg.equals(trimmed, ignoreCase = true) ||
                    deck.name.equals(trimmed, ignoreCase = true)
            }
        }
    }
}
