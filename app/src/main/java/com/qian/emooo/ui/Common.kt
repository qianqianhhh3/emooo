package com.qian.emooo.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.Spacer
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import ui.feice.mochi.basic.MochiButton
import ui.feice.mochi.basic.MochiButtonStyle
import ui.feice.mochi.basic.MochiChip
import ui.feice.mochi.basic.MochiEmptyState
import ui.feice.mochi.basic.MochiProgressBar
import ui.feice.mochi.basic.Text
import ui.feice.mochi.icons.MochiIonicon
import ui.feice.mochi.list.MochiListCard
import ui.feice.mochi.list.MochiListSectionHeader
import ui.feice.mochi.navigation.MochiBackButton
import ui.feice.mochi.navigation.MochiTitleBar
import ui.feice.mochi.theme.MochiTheme

@Composable
fun AppText(
    text: String,
    modifier: Modifier = Modifier,
    style: TextStyle = MochiTheme.textStyles.bodyMedium,
    color: Color = MochiTheme.colorScheme.onBackground,
    maxLines: Int = Int.MAX_VALUE,
    overflow: TextOverflow = TextOverflow.Clip,
    textAlign: TextAlign? = null,
) {
    Text(
        text = text,
        modifier = modifier,
        color = color,
        style = if (textAlign != null) style.copy(textAlign = textAlign) else style,
        maxLines = maxLines,
        overflow = overflow,
    )
}

/** 卡片统一走 mochi 的 MochiListCard；需要点击时由外层接 clickable。 */
@Composable
fun AppCard(
    modifier: Modifier = Modifier,
    padding: Int = 16,
    onClick: (() -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    val clickable = if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier
    MochiListCard(modifier = modifier.fillMaxWidth().then(clickable)) {
        Column(Modifier.padding(padding.dp)) { content() }
    }
}

/** mochi 的 MochiTitleBar + MochiBackButton，状态栏留白由标题栏自身处理。 */
@Composable
fun TopBar(title: String, onBack: (() -> Unit)? = null, subtitle: String? = null, actions: (@Composable RowScope.() -> Unit)? = null) {
    MochiTitleBar(
        title = title,
        subtitle = subtitle,
        // 不传 onClick：由 MochiNavHost / MochiNavigator 接管返回，系统预测性返回手势才能跟手预览。
        navigationIcon = if (onBack != null) {
            { MochiBackButton() }
        } else null,
        actions = actions,
    )
}

@Composable
fun PrimaryButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    MochiButton(onClick = onClick, modifier = modifier, enabled = enabled, style = MochiButtonStyle.Filled, minHeight = 48.dp) {
        Text(text, maxLines = 2)
    }
}

@Composable
fun SecondaryButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    MochiButton(onClick = onClick, modifier = modifier, enabled = enabled, style = MochiButtonStyle.Tonal, minHeight = 46.dp) {
        Text(text, maxLines = 2)
    }
}

@Composable
fun OutlinedButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    MochiButton(onClick = onClick, modifier = modifier, enabled = enabled, style = MochiButtonStyle.Outlined, minHeight = 44.dp) {
        Text(text, maxLines = 2)
    }
}

@Composable
fun Pill(text: String, selected: Boolean = false, onClick: (() -> Unit)? = null, modifier: Modifier = Modifier) {
    MochiChip(
        label = text,
        selected = selected,
        onClick = onClick ?: {},
        enabled = onClick != null,
        modifier = modifier,
    )
}

@Composable
fun ProgressLine(progress: Float, modifier: Modifier = Modifier) {
    MochiProgressBar(progress = progress, modifier = modifier.fillMaxWidth())
}

/** mochi 的 MochiEmptyState。 */
@Composable
fun EmptyState(icon: String, title: String, message: String, action: String? = null, onAction: (() -> Unit)? = null) {
    MochiEmptyState(
        title = title,
        message = message,
        modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
        icon = { MochiIonicon(icon, size = 44.dp, contentDescription = null) },
        action = if (action != null && onAction != null) {
            { PrimaryButton(action, onAction) }
        } else null,
    )
}

@Composable
fun SectionLabel(text: String, modifier: Modifier = Modifier) {
    MochiListSectionHeader(text = text, modifier = modifier.padding(horizontal = 4.dp, vertical = 4.dp))
}
