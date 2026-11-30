package dev.yclient.app.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.yclient.app.core.domain.AlbumSummary
import dev.yclient.app.core.domain.MusicCatalog
import dev.yclient.app.ui.common.LoadState
import java.io.IOException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** Загружает полку рекомендаций главной. */
class HomeViewModel(private val catalog: MusicCatalog) : ViewModel() {
    private val mutableShelf = MutableStateFlow<LoadState<List<AlbumSummary>>>(LoadState.Loading)

    /** Альбомы полки. */
    val shelf: StateFlow<LoadState<List<AlbumSummary>>> = mutableShelf.asStateFlow()

    init {
        load()
    }

    /** Загружает (или перезагружает) полку. */
    fun load() {
        mutableShelf.value = LoadState.Loading
        viewModelScope.launch {
            mutableShelf.value =
                try {
                    LoadState.Loaded(catalog.recommendedAlbums(SHELF_SIZE))
                } catch (failed: IOException) {
                    LoadState.Failed(failed.message.orEmpty())
                }
        }
    }

    private companion object {
        /** Сколько карточек на полке. */
        const val SHELF_SIZE = 16
    }
}
