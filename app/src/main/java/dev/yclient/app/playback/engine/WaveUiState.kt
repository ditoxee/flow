package dev.yclient.app.playback.engine

/**
 * Состояние волны для экранов.
 *
 * @property isActive в плеере сейчас очередь волны.
 * @property isLoading идёт запрос первой порции.
 * @property errorDetail описание последней ошибки запуска или null.
 * @property armedTrackId трек, после которого начнётся подготовленная волна.
 */
data class WaveUiState(
    val isActive: Boolean = false,
    val isLoading: Boolean = false,
    val errorDetail: String? = null,
    val armedTrackId: String? = null,
    val isPersonalActive: Boolean = false,
)
