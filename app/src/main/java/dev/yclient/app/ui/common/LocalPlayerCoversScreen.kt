package dev.yclient.app.ui.common

import androidx.compose.runtime.compositionLocalOf

/** Полноэкранный плеер полностью закрывает экраны вкладок: тяжёлые анимации под ним можно остановить. */
val LocalPlayerCoversScreen = compositionLocalOf { false }
