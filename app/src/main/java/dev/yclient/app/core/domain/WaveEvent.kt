package dev.yclient.app.core.domain

/** Событие обратной связи для станции волны. */
enum class WaveEvent {
    /** Пользователь запустил станцию. */
    RADIO_STARTED,

    /** Трек начал играть. */
    TRACK_STARTED,

    /** Трек доигран почти до конца. */
    TRACK_FINISHED,

    /** Трек пропущен. */
    SKIP,
}
