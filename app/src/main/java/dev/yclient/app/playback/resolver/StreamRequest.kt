package dev.yclient.app.playback.resolver

/**
 * Запрос потока для трека.
 *
 * @property forceOfficial Liberty не используется (например, после провала проверки длительности).
 */
data class StreamRequest(val trackId: String, val forceOfficial: Boolean)
