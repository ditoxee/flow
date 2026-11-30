package dev.yclient.app.ui.home

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import dev.yclient.app.core.domain.AlbumSummary
import dev.yclient.app.ui.components.CoverImage
import dev.yclient.app.ui.theme.YDimens
import dev.yclient.app.ui.theme.YShape
import dev.yclient.app.ui.theme.YType

/** Высота полки учитывает две строки подписи под обложкой. */
internal val AlbumShelfHeight = YDimens.ShelfCard + YDimens.Grid * 6

/** Горизонтальный ряд обложек из избранного аккаунта. */
@Composable
fun AlbumShelf(albums: List<AlbumSummary>, onOpenAlbum: (String) -> Unit) {
    LazyRow(
        modifier = Modifier.fillMaxWidth().height(AlbumShelfHeight),
        contentPadding = PaddingValues(horizontal = YDimens.ScreenPadding),
        horizontalArrangement = Arrangement.spacedBy(YDimens.ShelfSpacing),
    ) {
        items(albums, key = { it.id }) { album ->
            Column(
                modifier = Modifier.width(YDimens.ShelfCard).clip(YShape.CoverSmall).clickable { onOpenAlbum(album.id) },
                verticalArrangement = Arrangement.spacedBy(YDimens.Grid / 2),
            ) {
                CoverImage(album.coverUrl, YDimens.CoverSmallRadius, Modifier.size(YDimens.ShelfCard))
                Text(album.title, style = YType.CardTitle, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(album.artistLine, style = YType.Meta, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}
