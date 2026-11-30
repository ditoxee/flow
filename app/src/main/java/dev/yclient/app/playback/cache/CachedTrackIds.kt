package dev.yclient.app.playback.cache

import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.cache.Cache
import dev.yclient.app.core.domain.CachedAudio
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * id треков, которые лежат в кэше прослушанного целиком и сыграют без сети: по ним списки рисуют значок офлайна.
 * Пересчитывается по [triggers] (смена трека: предыдущий как раз докачался до конца).
 */
@OptIn(UnstableApi::class)
class CachedTrackIds(
    private val cache: () -> Cache,
    private val index: CachedAudio,
    private val scope: CoroutineScope,
    triggers: Flow<Any?>,
) {
    private val mutableIds = MutableStateFlow<Set<String>>(emptySet())

    /** id треков без «:альбома»; у YouTube — «yt:{videoId}». */
    val ids: StateFlow<Set<String>> = mutableIds.asStateFlow()

    init {
        scope.launch { triggers.collect { refresh() } }
    }

    /** Пересчитать в фоне. */
    fun refresh() {
        scope.launch(Dispatchers.IO) {
            // Ключ кэша — «{id}:{источник}» (см. PlaybackCacheKeys): id идёт до последнего двоеточия.
            mutableIds.value = cache().keys.filter(index::isFullyCached).map { it.substringBeforeLast(':') }.toSet()
        }
    }
}
