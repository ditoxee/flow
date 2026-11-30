package dev.yclient.app.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf

/** Обложка, от которой берётся акцент. Экран с обложкой ставит её, остальные экраны дают чёрный. */
class AccentSource {
    /** URL обложки открытого экрана или null. */
    var coverUrl: String? by mutableStateOf(null)

    /** Обложка раскрытого плеера: важнее экрана под ним. */
    var playerCoverUrl: String? by mutableStateOf(null)

    /** Обложка, от которой сейчас берётся акцент. */
    val effectiveCoverUrl: String? get() = playerCoverUrl ?: coverUrl
}

/** Источник акцента главного экрана. */
val LocalAccentSource = staticCompositionLocalOf { AccentSource() }

/** Пока экран в композиции, акцент берётся из [coverUrl]. */
@Composable
fun AccentFromCover(coverUrl: String?) {
    val source = LocalAccentSource.current
    DisposableEffect(source, coverUrl) {
        source.coverUrl = coverUrl
        onDispose {
            // Уходящий экран не должен сбросить обложку, которую уже поставил новый.
            if (source.coverUrl == coverUrl) source.coverUrl = null
        }
    }
}
