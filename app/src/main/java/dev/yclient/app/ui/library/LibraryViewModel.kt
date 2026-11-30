package dev.yclient.app.ui.library

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.yclient.app.core.domain.LikedTracks
import dev.yclient.app.core.domain.MusicCatalog
import dev.yclient.app.core.domain.Track
import dev.yclient.app.core.usecases.TrackLikes
import dev.yclient.app.core.usecases.TrackMatching
import dev.yclient.app.ui.common.LoadState
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * «Мне нравится» постранично; список следует за лайками из [TrackLikes].
 * Поиск по медиатеке догружает все страницы: искать только в загруженном — значит не найти половину.
 */
class LibraryViewModel(
    private val catalog: MusicCatalog,
    private val likes: TrackLikes,
) : ViewModel() {
    private val mutableState = MutableStateFlow<LoadState<LibraryList>>(LoadState.Loading)
    private val mutablePageError = MutableStateFlow<String?>(null)
    private var pageJob: Job? = null
    private var allPagesJob: Job? = null
    private val recentlyRemoved = mutableMapOf<String, LibraryList.Removed>()

    /** Список и счётчик. */
    val state: StateFlow<LoadState<LibraryList>> = mutableState.asStateFlow()

    /** Ошибка догрузки страницы (первая страница показывается через [state]). */
    val pageError: StateFlow<String?> = mutablePageError.asStateFlow()

    private val mutableQuery = MutableStateFlow("")

    /** Текст поиска по медиатеке. */
    val query: StateFlow<String> = mutableQuery.asStateFlow()

    /** Лайки под запрос; null — запроса нет и показывается обычный список. */
    @OptIn(FlowPreview::class)
    val filtered: StateFlow<List<Track>?> =
        combine(mutableState, mutableQuery.debounce(FILTER_DEBOUNCE_MS)) { state, text ->
            if (text.isBlank()) null else (state as? LoadState.Loaded<LibraryList>)?.value?.tracks?.filter { TrackMatching.matches(it, text) }
        }.flowOn(Dispatchers.Default)
            .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    /** Обновляет запрос; первый символ запускает догрузку всей медиатеки. */
    fun onQueryChange(text: String) {
        mutableQuery.value = text
        if (text.isNotBlank()) loadAllPages()
    }

    init {
        load()
        viewModelScope.launch { likes.state.collect(::syncWithLikes) }
    }

    /** Загружает (или перезагружает) список с первой страницы. */
    fun load() {
        pageJob?.cancel()
        mutableState.value = LoadState.Loading
        pageJob =
            viewModelScope.launch {
                try {
                    val first = LibraryList(catalog.likedTrackIds())
                    mutableState.value = LoadState.Loaded(loadPage(first))
                } catch (failed: IOException) {
                    mutableState.value = LoadState.Failed(failed.message.orEmpty())
                }
            }
    }

    /** Видна строка [lastVisibleIndex]: при приближении к концу догружает страницу. */
    fun onRowVisible(lastVisibleIndex: Int) {
        val list = loadedList() ?: return
        if (pageJob?.isActive == true || !list.shouldLoadMore(lastVisibleIndex, PREFETCH_ROWS)) return
        pageJob = viewModelScope.launch { loadNextPage() }
    }

    /** Повтор после ошибки догрузки. */
    fun retryPage() {
        mutablePageError.value = null
        onRowVisible(Int.MAX_VALUE)
    }

    // Страницы идут через тот же pageJob, что и прокрутка: две загрузки одной страницы не бывает.
    private fun loadAllPages() {
        if (allPagesJob?.isActive == true) return
        allPagesJob =
            viewModelScope.launch {
                while (true) {
                    pageJob?.join()
                    if (loadedList()?.hasMore != true || mutablePageError.value != null) break
                    val next = viewModelScope.launch { loadNextPage() }
                    pageJob = next
                    next.join()
                }
            }
    }

    private suspend fun loadNextPage() {
        val list = loadedList() ?: return
        try {
            val next = loadPage(list)
            // Пока шёл запрос, лайки могли измениться: снятые убираем, уже добавленные в начало переносим.
            val liked = likes.state.value
            val synced = if (liked.isLoaded) next.withLikes(liked.ids).first else next
            val prepended = loadedList()?.tracks.orEmpty().filter { it.id !in next.ids }
            mutableState.value = LoadState.Loaded(synced.withPrepended(prepended))
        } catch (failed: IOException) {
            mutablePageError.value = failed.message.orEmpty()
        }
    }

    private suspend fun loadPage(list: LibraryList): LibraryList {
        val requested = list.nextPageIds(PAGE_SIZE)
        return list.withPage(requested, catalog.tracks(requested))
    }

    private suspend fun syncWithLikes(liked: LikedTracks) {
        val list = loadedList() ?: return
        if (!liked.isLoaded) return
        recentlyRemoved += list.removedBy(liked.ids)
        val (kept, allAdded) = list.withLikes(liked.ids)
        // Лайк, возвращённый кнопкой «Вернуть», встаёт на прежнее место, а не в начало как новый.
        val (restored, added) = allAdded.partition { it in recentlyRemoved }
        val withRestored = restored.fold(kept) { current, id -> current.withReinserted(id, recentlyRemoved.getValue(id)) }
        restored.forEach(recentlyRemoved::remove)
        if (recentlyRemoved.size > MAX_REMEMBERED_REMOVALS) recentlyRemoved.clear()
        mutableState.value = LoadState.Loaded(withRestored)
        if (added.isEmpty()) return
        try {
            val fresh = catalog.tracks(added)
            mutableState.value = LoadState.Loaded((loadedList() ?: kept).withPrepended(fresh))
        } catch (failed: IOException) {
            mutablePageError.value = failed.message.orEmpty()
        }
    }

    private fun loadedList(): LibraryList? = (mutableState.value as? LoadState.Loaded<LibraryList>)?.value

    private companion object {
        /** Треков на страницу: один POST /tracks. */
        const val PAGE_SIZE = 100

        /** За сколько строк до конца загруженного начинаем следующую страницу. */
        const val PREFETCH_ROWS = 20

        /** Сколько снятых лайков помним ради «Вернуть»: окно отмены короткое, больше не нужно. */
        const val MAX_REMEMBERED_REMOVALS = 50

        /** Пауза ввода перед фильтрацией: тысяча треков на каждый символ — лишняя работа. */
        const val FILTER_DEBOUNCE_MS = 150L
    }
}
