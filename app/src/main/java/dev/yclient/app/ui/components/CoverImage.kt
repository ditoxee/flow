package dev.yclient.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import coil3.compose.AsyncImage
import dev.yclient.app.R
import dev.yclient.app.ui.theme.YColors
import dev.yclient.app.ui.theme.softShadow

/** Обложка со скруглением и (по желанию) мягкой тенью. Размер задаёт [modifier]. */
@Composable
fun CoverImage(
    url: String?,
    cornerRadius: Dp,
    modifier: Modifier = Modifier,
    withShadow: Boolean = true,
) {
    val shape = RoundedCornerShape(cornerRadius)
    val shadowed = if (withShadow) modifier.softShadow(cornerRadius) else modifier
    Box(modifier = shadowed.clip(shape).background(YColors.Placeholder)) {
        AsyncImage(
            model = url,
            contentDescription = stringResource(R.string.cd_cover),
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
        )
    }
}
