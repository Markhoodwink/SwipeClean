package ru.markkun.swipeclean.core.search

import ru.markkun.swipeclean.core.database.MediaIndexEntity

/**
 * Search hit combining the indexed media item with a contextual text snippet.
 */
data class SearchResultItem(
    val entity: MediaIndexEntity,
    val snippet: String,
    val isKept: Boolean,
)
