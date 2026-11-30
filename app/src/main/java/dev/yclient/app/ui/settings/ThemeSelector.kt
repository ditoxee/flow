package dev.yclient.app.ui.settings

import androidx.annotation.StringRes
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import dev.yclient.app.R
import dev.yclient.app.data.settings.ThemeMode
import dev.yclient.app.ui.theme.YColors
import dev.yclient.app.ui.theme.YDimens
import dev.yclient.app.ui.theme.YMotion
import dev.yclient.app.ui.theme.YShape
import dev.yclient.app.ui.theme.YType

/** Выбор темы: три пилюли «Системная», «Светлая», «Тёмная». */
@Composable
fun ThemeSelector(selected: ThemeMode, onSelect: (ThemeMode) -> Unit) {
    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = YDimens.ScreenPadding, vertical = YDimens.Grid * 1.5f)) {
        Text(stringResource(R.string.settings_theme_title), style = YType.RowTitle)
        Spacer(Modifier.height(YDimens.Grid))
        Row(horizontalArrangement = Arrangement.spacedBy(YDimens.Grid)) {
            ThemeMode.entries.forEach { mode ->
                ThemeOption(label(mode), isSelected = mode == selected, onClick = { onSelect(mode) }, modifier = Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun ThemeOption(@StringRes text: Int, isSelected: Boolean, onClick: () -> Unit, modifier: Modifier) {
    val background by animateColorAsState(if (isSelected) YColors.Accent else YColors.Placeholder, YMotion.standard(), label = "themeBg")
    val content by animateColorAsState(if (isSelected) YColors.OnAccent else YColors.Ink, YMotion.standard(), label = "themeText")
    Box(
        modifier = modifier.height(YDimens.PillHeight).clickable(onClick = onClick).clip(YShape.Pill).background(background),
        contentAlignment = Alignment.Center,
    ) {
        Text(stringResource(text), style = YType.Button, color = content)
    }
}

@StringRes
private fun label(mode: ThemeMode): Int =
    when (mode) {
        ThemeMode.SYSTEM -> R.string.theme_system
        ThemeMode.LIGHT -> R.string.theme_light
        ThemeMode.DARK -> R.string.theme_dark
    }
