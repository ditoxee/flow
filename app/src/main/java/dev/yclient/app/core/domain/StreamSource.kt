package dev.yclient.app.core.domain

/** Откуда взят поток трека. */
enum class StreamSource {
    /** Подписанная ссылка Яндекса (download-info → get-mp3). */
    OFFICIAL,

    /** Оригинальная версия из списка YM Liberty DB. */
    LIBERTY,

    /** Прямая ссылка googlevideo, полученная через InnerTube. */
    YOUTUBE,

    /** Файл, скачанный для офлайн-воспроизведения. */
    OFFLINE,
}
