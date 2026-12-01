package dev.yclient.app.data.settings

/**
 * Пользовательские настройки.
 *
 * @property libertyEnabled замена треков версиями из каталога оригиналов.
 * @property coverAccentEnabled цвет акцентных элементов из обложки.
 * @property themeMode светлая, тёмная или как в системе.
 */
data class AppSettings(
    val libertyEnabled: Boolean = true,
    val coverAccentEnabled: Boolean = false,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
)
