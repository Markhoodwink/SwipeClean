package ru.markkun.swipeclean.feature.search

import ru.markkun.swipeclean.core.search.SearchResultItem

/**
 * UI state for the note text search screen.
 */
data class NoteSearchUiState(
    val query: String = "",
    val onlyKept: Boolean = false,
    val isSearching: Boolean = false,
    val results: List<SearchResultItem> = emptyList(),
    val selectedPreview: SearchResultItem? = null,
)

/**
 * One-shot UI events emitted by [NoteSearchViewModel].
 */
sealed interface NoteSearchEvent {
    data object ShowTextCopied : NoteSearchEvent
    data object ShowOpenGalleryFailed : NoteSearchEvent
}
