package dev.yclient.app.ui.artist

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.yclient.app.R
import dev.yclient.app.core.domain.EArtistSource
import dev.yclient.app.core.domain.SArtist
import dev.yclient.app.ui.components.CoverImage
import dev.yclient.app.ui.search.SearchSource
import dev.yclient.app.ui.theme.YDimens
import dev.yclient.app.ui.theme.YType

/** Горизонтальный ряд артистов перед треками поиска. */
@Composable
fun ArtistShelf(artists: List<SArtist>, onOpenArtist: (SArtist) -> Unit) {
    Text(stringResource(R.string.artist_section), style = YType.SectionTitle,
        modifier = Modifier.padding(horizontal = YDimens.ScreenPadding, vertical = YDimens.Grid))
    LazyRow(
        contentPadding = PaddingValues(horizontal = YDimens.ScreenPadding),
        horizontalArrangement = Arrangement.spacedBy(YDimens.Grid * 2),
    ) {
        items(artists, key = { "${it.source}:${it.id}" }) { artist ->
            Column(Modifier.width(96.dp).clickable { onOpenArtist(artist) }.padding(vertical = YDimens.Grid),
                horizontalAlignment = Alignment.CenterHorizontally) {
                CoverImage(artist.coverUrl, 48.dp, Modifier.size(80.dp), withShadow = false)
                Text(artist.name, style = YType.RowTitle, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = YDimens.Grid))
                val source = if (artist.source == EArtistSource.YANDEX) SearchSource.YANDEX else SearchSource.YOUTUBE
                Text(stringResource(source.title), style = YType.Meta, maxLines = 1)
            }
        }
    }
}
