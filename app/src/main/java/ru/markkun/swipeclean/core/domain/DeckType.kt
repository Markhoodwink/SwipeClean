package ru.markkun.swipeclean.core.domain

enum class DeckType(val routeArg: String) {
    CAMERA_OLD("camera_old"),
    EXPIRED_TTL("expired_ttl"),
    SCREENSHOTS("screenshots"),
    MESSENGERS("messengers"),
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
