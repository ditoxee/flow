package dev.yclient.app.ui.search

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.yclient.app.core.domain.MusicCatalog
import dev.yclient.app.core.domain.Track
import dev.yclient.app.core.usecases.TrackMatching
import dev.yclient.app.data.youtube.YouTubeCatalog
import dev.yclient.app.data.youtube.YouTubeMusicApi
import dev.yclient.app.data.yandex.YandexArtistCatalog
import dev.yclient.app.core.domain.SArtist
import dev.yclient.app.ui.common.LoadState
import java.io.IOException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Поиск треков в Яндекс Музыке и YouTube Music с задержкой ввода: запрос уходит,
 * когда пользователь перестал печатать. Источники ищут параллельно, каждый показывается по готовности;
 * выдача каждого пересортирована по близости к запросу.
 */
@OptIn(FlowPreview::class, ExperimentalCoroutinesApi::class)
class SearchViewModel(
    private val catalog: MusicCatalog,
    private val youTube: YouTubeCatalog,
    private val yandexArtists: YandexArtistCatalog,
    private val youTubeMusic: YouTubeMusicApi,
) : ViewModel() {
    private val mutableQuery = MutableStateFlow("")
    private val retries = MutableStateFlow(0)

    /** Текст в поле поиска. */
    val query: StateFlow<String> = mutableQuery.asStateFlow()

    /** Результаты; null — запрос пустой. */
    val results: StateFlow<SearchResults?> =
        combine(
            mutableQuery.debounce(DEBOUNCE_MS).map { it.trim() }.distinctUntilChanged(),
            retries,
        ) { text, _ -> text }
            .flatMapLatest { text -> search(text) }
            // Eagerly, а не WhileSubscribed: после ухода на другую вкладку подписка обрывалась, и при возврате
            // тот же запрос уходил заново — выдача мигала и перестраивалась. Результаты живут, пока жив экран поиска.
            .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    /** Обновляет текст запроса. */
    fun onQueryChange(text: String) {
        mutableQuery.value = text
    }

    /** Повтор после ошибки. */
    fun retry() {
        retries.value += 1
    }

    private fun search(text: String): Flow<SearchResults?> =
        channelFlow {
            if (text.isEmpty()) {
                send(null)
                return@channelFlow
            }
            val state = MutableStateFlow(SearchResults())
            launch {
                val tracks = load(text) { catalog.searchTracks(text) }
                state.update { it.copy(yandex = tracks) }
            }
            launch {
                val tracks = load(text) { youTube.searchTracks(text) }
                state.update { it.copy(youTube = tracks) }
            }
            launch {
                val artists = loadArtists { yandexArtists.search(text) }
                state.update { it.copy(yandexArtists = artists) }
            }
            launch {
                val artists = loadArtists { youTubeMusic.searchArtists(text) }
                state.update { it.copy(youTubeArtists = artists) }
            }
            state.collect { send(it) }
        }

    private suspend fun load(text: String, request: suspend () -> List<Track>): LoadState<List<Track>> =
        try {
            LoadState.Loaded(TrackMatching.rank(text, request()))
        } catch (failed: IOException) {
            LoadState.Failed(failed.message.orEmpty())
        }

    private suspend fun loadArtists(request: suspend () -> List<SArtist>): List<SArtist> =
        try {
            request()
        } catch (failed: IOException) {
            android.util.Log.w("Glow", "Не удалось загрузить исполнителей: ${failed.javaClass.simpleName}")
            emptyList()
        }

    private companion object {
        /** Пауза после последнего символа перед запросом. */
        const val DEBOUNCE_MS = 400L
    }
}
