package dev.yclient.app.data.settings

/** Режим темы из настроек. */
enum class ThemeMode {
    /** Как в системе (по умолчанию). */
    SYSTEM,

    /** Всегда светлая. */
    LIGHT,

    /** Всегда тёмная (инверсия: фон — акцент, акцент — белый). */
    DARK,
    ;

    /** Нужна ли тёмная тема при системном режиме [systemDark]. */
    fun isDark(systemDark: Boolean): Boolean =
        when (this) {
            SYSTEM -> systemDark
            LIGHT -> false
            DARK -> true
        }

    companion object {
        /**
         * Режим из сохранённой строки.
         *
         * @return [SYSTEM] для null и незнакомых значений (например, после понижения версии).
         */
        fun fromStored(value: String?): ThemeMode = entries.firstOrNull { it.name == value } ?: SYSTEM
    }
}
