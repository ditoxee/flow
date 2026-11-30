package dev.yclient.app.ui.search

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.yclient.app.core.domain.MusicCatalog
import dev.yclient.app.core.domain.Track
import dev.yclient.app.core.usecases.TrackMatching
import dev.yclient.app.data.youtube.YouTubeCatalog
import dev.yclient.app.ui.common.LoadState
import java.io.IOException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Все результаты одного источника по запросу. Яндекс отдаёт выдачу страницами и догружается при прокрутке;
 * YouTube Music без входа отдаёт одну страницу.
 */
class SourceResultsViewModel(
    private val request: SourceRequest,
    private val catalog: MusicCatalog,
    private val youTube: YouTubeCatalog,
) : ViewModel() {
    /** Источник и запрос экрана. */
    data class SourceRequest(val source: SearchSource, val query: String)

    private val mutableState = MutableStateFlow<LoadState<List<Track>>>(LoadState.Loading)
    private val mutableHasMore = MutableStateFlow(request.source == SearchSource.YANDEX)
    private var nextPage = 0
    private var job: Job? = null

    /** Результаты. */
    val state: StateFlow<LoadState<List<Track>>> = mutableState.asStateFlow()

    /** Есть ли ещё страницы. */
    val hasMore: StateFlow<Boolean> = mutableHasMore.asStateFlow()

    init {
        load()
    }

    /** Загружает первую страницу заново. */
    fun load() {
        job?.cancel()
        nextPage = 0
        mutableState.value = LoadState.Loading
        job = viewModelScope.launch { loadPage() }
    }

    /** Догружает следующую страницу, если она есть и ничего не грузится. */
    fun loadMore() {
        if (job?.isActive == true || !mutableHasMore.value || mutableState.value !is LoadState.Loaded) return
        job = viewModelScope.launch { loadPage() }
    }

    private suspend fun loadPage() {
        val loaded = (mutableState.value as? LoadState.Loaded<List<Track>>)?.value.orEmpty()
        try {
            val page = fetch(nextPage)
            val known = loaded.map { it.id }.toHashSet()
            val fresh = page.filter { it.id !in known }
            // Первая страница пересортирована так же, как в общем поиске: порядок строк не прыгает при переходе.
            val sorted = if (nextPage == 0) TrackMatching.rank(request.query, fresh) else fresh
            nextPage += 1
            mutableHasMore.value = request.source == SearchSource.YANDEX && fresh.isNotEmpty()
            mutableState.value = LoadState.Loaded(loaded + sorted)
        } catch (failed: IOException) {
            if (loaded.isEmpty()) mutableState.value = LoadState.Failed(failed.message.orEmpty()) else mutableHasMore.value = false
        }
    }

    private suspend fun fetch(page: Int): List<Track> =
        when (request.source) {
            SearchSource.YANDEX -> catalog.searchTracks(request.query, page)
            SearchSource.YOUTUBE -> youTube.searchTracks(request.query)
        }
}
