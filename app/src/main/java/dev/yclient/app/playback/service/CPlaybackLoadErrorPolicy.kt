package dev.yclient.app.playback.service

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.upstream.DefaultLoadErrorHandlingPolicy
import androidx.media3.exoplayer.upstream.LoadErrorHandlingPolicy.LoadErrorInfo
import dev.yclient.app.playback.engine.EPlaybackFailure

/** Не задерживает сообщение об ошибке, которую повтор запроса не исправит. */
@OptIn(UnstableApi::class)
class CPlaybackLoadErrorPolicy : DefaultLoadErrorHandlingPolicy() {
    override fun getRetryDelayMsFor(loadErrorInfo: LoadErrorInfo): Long =
        if (EPlaybackFailure.from(loadErrorInfo.exception).canRetry) super.getRetryDelayMsFor(loadErrorInfo) else C.TIME_UNSET
}
