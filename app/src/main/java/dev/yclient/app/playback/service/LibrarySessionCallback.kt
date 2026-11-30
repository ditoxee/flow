package dev.yclient.app.playback.service

import android.os.Bundle
import androidx.media3.common.MediaItem
import androidx.media3.session.LibraryResult
import androidx.media3.session.MediaConstants
import androidx.media3.session.MediaLibraryService.LibraryParams
import androidx.media3.session.MediaLibraryService.MediaLibrarySession
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSession.MediaItemsWithStartPosition
import androidx.media3.session.SessionError
import com.google.common.collect.ImmutableList
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import dev.yclient.app.core.domain.Track
import dev.yclient.app.playback.auto.AutoLibrary
import dev.yclient.app.playback.auto.AutoMediaIds
import dev.yclient.app.playback.engine.MediaItemFactory
import dev.yclient.app.playback.resolver.TrackUri
import java.io.IOException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.guava.future

/**
 * Колбэк сессии: дерево медиатеки для Android Auto и запуск того, что выбрали в машине.
 * Приложение на телефоне ставит готовые треки, они проходят как раньше через [onAddMediaItems].
 *
 * @param startWave запускает «Мою волну» и отдаёт её первую порцию треков.
 */
class LibrarySessionCallback(
    private val library: AutoLibrary,
    private val startWave: suspend () -> List<Track>,
    private val scope: CoroutineScope,
) : MediaLibrarySession.Callback {
    override fun onGetLibraryRoot(
        session: MediaLibrarySession,
        browser: MediaSession.ControllerInfo,
        params: LibraryParams?,
    ): ListenableFuture<LibraryResult<MediaItem>> = Futures.immediateFuture(LibraryResult.ofItem(library.root(), rootParams()))

    override fun onGetChildren(
        session: MediaLibrarySession,
        browser: MediaSession.ControllerInfo,
        parentId: String,
        page: Int,
        pageSize: Int,
        params: LibraryParams?,
    ): ListenableFuture<LibraryResult<ImmutableList<MediaItem>>> =
        scope.future {
            try {
                LibraryResult.ofItemList(pageOf(library.children(parentId), page, pageSize), params)
            } catch (failed: IOException) {
                LibraryResult.ofError(SessionError.ERROR_IO)
            }
        }

    override fun onSearch(
        session: MediaLibrarySession,
        browser: MediaSession.ControllerInfo,
        query: String,
        params: LibraryParams?,
    ): ListenableFuture<LibraryResult<Void>> =
        scope.future {
            val found = library.search(query)
            session.notifySearchResultChanged(browser, query, found.size, params)
            LibraryResult.ofVoid()
        }

    override fun onGetItem(
        session: MediaLibrarySession,
        browser: MediaSession.ControllerInfo,
        mediaId: String,
    ): ListenableFuture<LibraryResult<MediaItem>> =
        scope.future {
            try {
                library.item(mediaId)?.let { LibraryResult.ofItem(it, null) }
                    ?: LibraryResult.ofError(SessionError.ERROR_BAD_VALUE)
            } catch (failure: IOException) {
                LibraryResult.ofError(SessionError.ERROR_IO)
            }
        }

    override fun onGetSearchResult(
        session: MediaLibrarySession,
        browser: MediaSession.ControllerInfo,
        query: String,
        page: Int,
        pageSize: Int,
        params: LibraryParams?,
    ): ListenableFuture<LibraryResult<ImmutableList<MediaItem>>> =
        scope.future { LibraryResult.ofItemList(pageOf(library.searchItems(library.search(query)), page, pageSize), params) }

    override fun onSetMediaItems(
        mediaSession: MediaSession,
        controller: MediaSession.ControllerInfo,
        mediaItems: MutableList<MediaItem>,
        startIndex: Int,
        startPositionMs: Long,
    ): ListenableFuture<MediaItemsWithStartPosition> {
        val single = mediaItems.singleOrNull()
        val searchQuery = single?.requestMetadata?.searchQuery
        return when {
            // Готовые треки из приложения: прежний путь через onAddMediaItems.
            mediaItems.all { TrackUri.isValidTrackId(it.mediaId) } ->
                super.onSetMediaItems(mediaSession, controller, mediaItems, startIndex, startPositionMs)
            single?.mediaId == AutoMediaIds.WAVE -> scope.future { queue(startWave(), 0) }
            single != null && AutoMediaIds.parseTrackInList(single.mediaId) != null -> scope.future { listQueue(single.mediaId) }
            // «Окей, Google, включи … в YClient»: играем найденное, начиная с лучшего совпадения.
            !searchQuery.isNullOrBlank() -> scope.future { queue(library.search(searchQuery), 0) }
            else -> Futures.immediateFailedFuture(UnsupportedOperationException("Unknown media request"))
        }
    }

    override fun onAddMediaItems(
        mediaSession: MediaSession,
        controller: MediaSession.ControllerInfo,
        mediaItems: MutableList<MediaItem>,
    ): ListenableFuture<MutableList<MediaItem>> {
        // Uri от контроллера не доверяем: адрес потока строится заново из проверенного mediaId.
        val accepted = mediaItems.mapNotNull(MediaItemFactory::withStreamUri).toMutableList()
        return Futures.immediateFuture(accepted)
    }

    private suspend fun listQueue(mediaId: String): MediaItemsWithStartPosition {
        val found = library.queueFor(mediaId) ?: throw IOException("Track is no longer in the list: $mediaId")
        return queue(found.tracks, found.startIndex)
    }

    private fun queue(tracks: List<Track>, startIndex: Int): MediaItemsWithStartPosition {
        if (tracks.isEmpty()) throw IOException("Nothing to play")
        return MediaItemsWithStartPosition(tracks.map(MediaItemFactory::fromTrack), startIndex, 0L)
    }

    // Вкладки — списком, альбомы — плиткой, треки — строками; поиск голосом и с клавиатуры машины включён.
    private fun rootParams(): LibraryParams {
        val extras =
            Bundle().apply {
                putInt(MediaConstants.EXTRAS_KEY_CONTENT_STYLE_BROWSABLE, MediaConstants.EXTRAS_VALUE_CONTENT_STYLE_LIST_ITEM)
                putInt(MediaConstants.EXTRAS_KEY_CONTENT_STYLE_PLAYABLE, MediaConstants.EXTRAS_VALUE_CONTENT_STYLE_LIST_ITEM)
                putBoolean(SEARCH_SUPPORTED, true)
            }
        return LibraryParams.Builder().setExtras(extras).build()
    }

    private fun pageOf(items: List<MediaItem>, page: Int, pageSize: Int): ImmutableList<MediaItem> {
        if (page < 0 || pageSize <= 0) return ImmutableList.copyOf(items)
        val from = page.toLong() * pageSize
        if (from >= items.size) return ImmutableList.of()
        return ImmutableList.copyOf(items.subList(from.toInt(), minOf(items.size.toLong(), from + pageSize).toInt()))
    }

    private companion object {
        /** Ключ корня браузера: Android Auto показывает поиск, только если он есть. */
        const val SEARCH_SUPPORTED = "android.media.browse.SEARCH_SUPPORTED"
    }
}
