package dev.yclient.app.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.yclient.app.app.MainTab
import dev.yclient.app.ui.theme.YColors
import dev.yclient.app.ui.theme.YDimens
import dev.yclient.app.ui.theme.YMotion
import dev.yclient.app.ui.theme.YShape
import dev.yclient.app.ui.theme.YType

private val TabIconWidth = 44.dp
private val TabIconHeight = 29.dp

/** Нижняя навигация остаётся на одном месте при смене вкладки. */
@Composable
fun BottomTabBar(selected: MainTab?, onSelect: (MainTab) -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier.fillMaxWidth().height(YDimens.TabBarHeight)
            .clip(YShape.Panel).background(YColors.Glass).border(1.dp, YColors.Edge, YShape.Panel)
            .selectableGroup().padding(horizontal = YDimens.Grid / 2),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        MainTab.entries.forEach { tab ->
            TabItem(tab, isSelected = tab == selected, onClick = { onSelect(tab) }, modifier = Modifier.weight(1f))
        }
    }
}

@Composable
private fun TabItem(tab: MainTab, isSelected: Boolean, onClick: () -> Unit, modifier: Modifier) {
    val background by animateColorAsState(if (isSelected) YColors.Selected else Color.Transparent, YMotion.quick(), label = "tabBackground")
    val ink = if (isSelected) YColors.Ink else YColors.InkSecondary
    Column(
        modifier = modifier.height(YDimens.IconButton).clip(YShape.RowCard)
            .selectable(selected = isSelected, role = Role.Tab, onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box(
            modifier = Modifier.width(TabIconWidth).height(TabIconHeight).background(background, YShape.Pill),
            contentAlignment = Alignment.Center,
        ) {
            Icon(painterResource(tab.icon), contentDescription = null, tint = ink, modifier = Modifier.size(YDimens.PillIcon))
        }
        Text(stringResource(tab.label), style = YType.TabLabel, color = ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}
