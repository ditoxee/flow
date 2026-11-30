package dev.yclient.app.ui.search

import dev.yclient.app.core.domain.Track
import dev.yclient.app.core.domain.SArtist
import dev.yclient.app.ui.common.LoadState

/** Результаты поиска по источникам: каждый грузится и падает независимо. */
data class SearchResults(
    val yandex: LoadState<List<Track>> = LoadState.Loading,
    val youTube: LoadState<List<Track>> = LoadState.Loading,
    val yandexArtists: List<SArtist> = emptyList(),
    val youTubeArtists: List<SArtist> = emptyList(),
)
