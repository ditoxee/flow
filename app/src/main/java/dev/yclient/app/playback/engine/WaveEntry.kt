package dev.yclient.app.playback.engine

import dev.yclient.app.core.domain.Track

/** Трек волны вместе с порцией, из которой он пришёл (batchId нужен для обратной связи). */
data class WaveEntry(
    val track: Track,
    val batchId: String,
)
