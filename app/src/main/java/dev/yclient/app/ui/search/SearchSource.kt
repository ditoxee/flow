package dev.yclient.app.ui.search

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import dev.yclient.app.R

/** Источник результатов поиска: заголовок раздела и его значок. */
enum class SearchSource(@StringRes val title: Int, @DrawableRes val icon: Int) {
    YANDEX(R.string.search_section_yandex, R.drawable.ic_source_yandex),
    YOUTUBE(R.string.search_section_youtube, R.drawable.ic_source_youtube),
}
