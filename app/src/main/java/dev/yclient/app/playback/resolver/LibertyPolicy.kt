package dev.yclient.app.playback.resolver

import kotlin.math.abs

/** Правила, когда брать поток из YM Liberty DB. */
object LibertyPolicy {
    /** Допустимое расхождение длительности оригинала и официального трека. */
    const val DURATION_TOLERANCE_MS = 3_000L

    /**
     * Можно ли пробовать Liberty для трека.
     *
     * @param enabled тумблер в настройках.
     * @param losslessRequested запрошен FLAC: база отдаёт только MP3, поэтому её пропускаем.
     * @param forceOfficial трек уже отвергнут проверкой длительности или явно запрошен официальный поток.
     */
    fun canUseLiberty(enabled: Boolean, losslessRequested: Boolean, forceOfficial: Boolean): Boolean =
        enabled && !losslessRequested && !forceOfficial

    /**
     * Длительность оригинала не совпадает с официальной больше чем на [toleranceMs].
     * Неизвестная длительность (≤ 0) расхождением не считается: сравнивать не с чем.
     */
    fun isDurationMismatch(expectedMs: Long, actualMs: Long, toleranceMs: Long = DURATION_TOLERANCE_MS): Boolean {
        if (expectedMs <= 0L || actualMs <= 0L) return false
        return abs(expectedMs - actualMs) > toleranceMs
    }
}
