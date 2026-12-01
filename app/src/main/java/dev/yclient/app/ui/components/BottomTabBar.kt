package dev.yclient.app.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import dev.yclient.app.app.MainTab
import dev.yclient.app.ui.theme.LocalAccentColor
import dev.yclient.app.ui.theme.YColors
import dev.yclient.app.ui.theme.YDimens
import dev.yclient.app.ui.theme.YMotion
import dev.yclient.app.ui.theme.YShape
import dev.yclient.app.ui.theme.YType
import dev.yclient.app.ui.theme.softShadow

/** Кегль подписи выбранной вкладки. */
private const val LABEL_SIZE_SP = 13

/** Плавающая стеклянная панель. Только выбранная вкладка раскрывается в капсулу с подписью. */
@Composable
fun BottomTabBar(selected: MainTab?, onSelect: (MainTab) -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .height(YDimens.TabBarHeight)
                .softShadow(YDimens.TabBarHeight / 2)
                .clip(YShape.TabBar)
                .background(YColors.Glass)
                .selectableGroup()
                .padding(horizontal = YDimens.Grid),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        MainTab.entries.forEach { tab -> TabItem(tab, isSelected = tab == selected, onClick = { onSelect(tab) }) }
    }
}

@Composable
private fun TabItem(tab: MainTab, isSelected: Boolean, onClick: () -> Unit) {
    val accent = LocalAccentColor.current
    val background by animateColorAsState(if (isSelected) accent else Color.Transparent, YMotion.standard(), label = "tabBackground")
    val content by animateColorAsState(if (isSelected) YColors.OnAccent else YColors.InkSecondary, YMotion.standard(), label = "tabContent")
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) YMotion.PRESSED_SCALE else 1f, YMotion.quick(), label = "tabPress")
    val label = stringResource(tab.label)
    Row(
        modifier =
            Modifier
                .scale(scale)
                .height(YDimens.TabPillHeight)
                .clip(YShape.Pill)
                .background(background)
                .selectable(isSelected, interactionSource = interaction, indication = null, role = Role.Tab, onClick = onClick)
                .padding(horizontal = YDimens.TabPillPadding),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(painterResource(tab.icon), contentDescription = if (isSelected) null else label, tint = content, modifier = Modifier.size(YDimens.Icon))
        AnimatedVisibility(
            visible = isSelected,
            enter = expandHorizontally(YMotion.standard()) + fadeIn(YMotion.standard()),
            exit = shrinkHorizontally(YMotion.standard()) + fadeOut(YMotion.quick()),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Spacer(Modifier.width(YDimens.Grid))
                Text(label, style = YType.TabLabel.copy(fontSize = LABEL_SIZE_SP.sp, fontWeight = FontWeight.SemiBold), color = content, maxLines = 1)
            }
        }
    }
}
