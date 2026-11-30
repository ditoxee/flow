package dev.yclient.app.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import dev.yclient.app.ui.theme.LocalAccentColor
import dev.yclient.app.ui.theme.YColors
import dev.yclient.app.ui.theme.YDimens
import dev.yclient.app.ui.theme.YType
import dev.yclient.app.ui.theme.softShadow

// clickable стоит первым: ScaleIndication сжимает всё, что после него, включая фон и тень.

/** Тёмная пилюля с акцентным фоном (Play). */
@Composable
fun FilledPillButton(
    text: String,
    @DrawableRes icon: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(YDimens.PillHeight / 2)
    PillContent(
        text = text,
        icon = icon,
        contentColor = YColors.OnAccent,
        modifier = modifier.clickable(onClick = onClick).clip(shape).background(LocalAccentColor.current),
    )
}

/** Светлая пилюля с мягкой тенью (Shuffle). */
@Composable
fun OutlinedPillButton(
    text: String,
    @DrawableRes icon: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(YDimens.PillHeight / 2)
    PillContent(
        text = text,
        icon = icon,
        contentColor = YColors.Ink,
        modifier =
            modifier
                .clickable(onClick = onClick)
                .softShadow(YDimens.PillHeight / 2)
                .clip(shape)
                .background(YColors.Surface),
    )
}

@Composable
private fun PillContent(text: String, @DrawableRes icon: Int, contentColor: Color, modifier: Modifier) {
    Row(
        modifier = modifier.height(YDimens.PillHeight),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(painterResource(icon), contentDescription = null, tint = contentColor, modifier = Modifier.size(YDimens.PillIcon))
        Spacer(Modifier.width(YDimens.Grid))
        Text(text, style = YType.Button, color = contentColor)
    }
}
