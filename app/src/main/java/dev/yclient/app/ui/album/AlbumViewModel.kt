package dev.yclient.app.ui.album

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.yclient.app.core.domain.Album
import dev.yclient.app.core.domain.MusicCatalog
import dev.yclient.app.ui.common.LoadState
import java.io.IOException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** Загружает альбом с треками. */
class AlbumViewModel(
    private val catalog: MusicCatalog,
    private val albumId: String,
) : ViewModel() {
    private val mutableState = MutableStateFlow<LoadState<Album>>(LoadState.Loading)

    /** Состояние экрана альбома. */
    val state: StateFlow<LoadState<Album>> = mutableState.asStateFlow()

    init {
        load()
    }

    /** Загружает (или перезагружает) альбом. */
    fun load() {
        if (albumId.isBlank()) {
            mutableState.value = LoadState.Failed("album id is empty")
            return
        }
        mutableState.value = LoadState.Loading
        viewModelScope.launch {
            mutableState.value =
                try {
                    LoadState.Loaded(catalog.album(albumId))
                } catch (failed: IOException) {
                    LoadState.Failed(failed.message.orEmpty())
                }
        }
    }
}
