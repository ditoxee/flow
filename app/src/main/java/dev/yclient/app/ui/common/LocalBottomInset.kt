package dev.yclient.app.ui.common

import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.unit.Dp

/**
 * Высота плавающей панели (мини-плеер + вкладки + системный отступ). Экраны заходят под панель,
 * а прокручиваемые списки добавляют этот отступ снизу, чтобы последний элемент не прятался.
 */
val LocalBottomInset = compositionLocalOf { Dp(0f) }
