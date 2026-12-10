package ru.markkun.swipeclean.feature.search

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import ru.markkun.swipeclean.core.database.UserStatus
import ru.markkun.swipeclean.core.domain.SwipeCleanRepository
import ru.markkun.swipeclean.core.search.FtsQuerySanitizer
import ru.markkun.swipeclean.core.search.SearchResultItem
import ru.markkun.swipeclean.di.AppContainer

/**
 * Manages debounced FTS4 search queries, filter state, and note preview modal state.
 */
@OptIn(FlowPreview::class, ExperimentalCoroutinesApi::class)
class NoteSearchViewModel(
    private val repository: SwipeCleanRepository,
) : ViewModel() {

    private val queryFlow = MutableStateFlow("")
    private val onlyKeptFlow = MutableStateFlow(false)

    private val _uiState = MutableStateFlow(NoteSearchUiState(isSearching = true))
    val uiState: StateFlow<NoteSearchUiState> = _uiState.asStateFlow()

    private val _events = MutableSharedFlow<NoteSearchEvent>(extraBufferCapacity = 8)
    val events: SharedFlow<NoteSearchEvent> = _events.asSharedFlow()

    init {
        viewModelScope.launch {
            combine(
                queryFlow.debounce(SEARCH_DEBOUNCE_MS),
                onlyKeptFlow,
            ) { query, onlyKept ->
                query to onlyKept
            }.flatMapLatest { (query, onlyKept) ->
                repository.searchNotes(query, onlyKept).map { entities ->
                    entities.map { entity ->
                        SearchResultItem(
                            entity = entity,
                            snippet = FtsQuerySanitizer.extractSnippet(
                                fullText = entity.recognizedText.orEmpty(),
                                query = query,
                            ),
                            isKept = entity.userStatus == UserStatus.KEEP,
                        )
                    }
                }
            }.collect { items ->
                _uiState.update { state ->
                    state.copy(
                        results = items,
                        isSearching = false,
                    )
                }
            }
        }
    }

    fun onQueryChanged(newQuery: String) {
        queryFlow.value = newQuery
        _uiState.update { it.copy(query = newQuery, isSearching = true) }
    }

    fun setOnlyKept(onlyKept: Boolean) {
        onlyKeptFlow.value = onlyKept
        _uiState.update { it.copy(onlyKept = onlyKept, isSearching = true) }
    }

    fun openPreview(item: SearchResultItem) {
        _uiState.update { it.copy(selectedPreview = item) }
    }

    fun dismissPreview() {
        _uiState.update { it.copy(selectedPreview = null) }
    }

    fun notifyTextCopied() {
        _events.tryEmit(NoteSearchEvent.ShowTextCopied)
    }

    fun notifyOpenGalleryFailed() {
        _events.tryEmit(NoteSearchEvent.ShowOpenGalleryFailed)
    }

    companion object {
        private const val SEARCH_DEBOUNCE_MS = 180L

        fun factory(appContainer: AppContainer): ViewModelProvider.Factory {
            return object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return NoteSearchViewModel(repository = appContainer.repository) as T
                }
            }
        }
    }
}
