package dev.yclient.app.ui.hotlist

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.yclient.app.data.yandex.CYandexChart
import dev.yclient.app.ui.common.LoadState
import java.io.IOException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** Отвечает за один запрос чарта и состояние повтора. */
class CHotlistViewModel(private val c_Chart: CYandexChart) : ViewModel() {
    private val c_State = MutableStateFlow<LoadState<List<CYandexChart.SEntry>>>(LoadState.Loading)
    private var c_Loading: Job? = null

    val state = c_State.asStateFlow()

    init {
        load()
    }

    /** Повторяет загрузку чарта после ошибки. */
    fun load() {
        if (c_Loading?.isActive == true) return
        c_State.value = LoadState.Loading
        c_Loading = viewModelScope.launch {
            c_State.value = try {
                LoadState.Loaded(c_Chart.tracks())
            } catch (failure: IOException) {
                LoadState.Failed(failure.message.orEmpty())
            }
        }
    }
}
