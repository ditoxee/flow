package dev.yclient.app.ui.theme

import androidx.compose.runtime.compositionLocalOf

/**
 * Палитра текущей темы; её читают токены [YColors].
 * Не static: акцент анимируется, и перерисовываться должны только читатели, а не всё дерево.
 */
val LocalYPalette = compositionLocalOf { YPalette.light() }
