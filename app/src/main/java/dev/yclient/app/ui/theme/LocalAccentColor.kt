package dev.yclient.app.ui.theme

import androidx.compose.runtime.compositionLocalOf

/**
 * Текущий акцент (ТЗ, раздел 4.1): play/pause, кнопка Play, сыгранная волна, активная вкладка, эквалайзер.
 * Совпадает с [YPalette.accent] текущей палитры.
 */
val LocalAccentColor = compositionLocalOf { YPalette.INK }
