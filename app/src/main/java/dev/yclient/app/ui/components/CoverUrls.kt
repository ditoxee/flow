package dev.yclient.app.ui.components

/**
 * Размеры обложек под место на экране. В списках миниатюра 44 dp, а каталоги отдают 400–544 px:
 * сотни таких картинок при прокрутке медиатеки — лишний трафик и декодирование на главном цикле Coil.
 */
object CoverUrls {
    /** Сторона миниатюры для строк списков, px: 44 dp на xxxhdpi ≈ 176 px, берём ближайший размер Яндекса. */
    private const val THUMBNAIL_PX = 200

    private val yandexSize = Regex("""/\d+x\d+$""")
    private val googleSize = Regex("""=w\d+-h\d+""")

    /** Ссылка на миниатюру той же обложки; незнакомые адреса возвращаются как есть. */
    fun thumbnail(url: String?): String? =
        when {
            url == null -> null
            url.contains("avatars.yandex.net") -> yandexSize.replace(url, "/${THUMBNAIL_PX}x$THUMBNAIL_PX")
            url.contains("googleusercontent.com") -> googleSize.replace(url, "=w$THUMBNAIL_PX-h$THUMBNAIL_PX")
            else -> url
        }
}
