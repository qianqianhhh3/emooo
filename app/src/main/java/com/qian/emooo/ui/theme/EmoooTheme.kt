package com.qian.emooo.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import ui.feice.mochi.basic.MochiTabBarColors
import ui.feice.mochi.basic.MochiTabBarDefaults
import ui.feice.mochi.theme.ColorSchemeMode
import ui.feice.mochi.theme.MochiTheme
import ui.feice.mochi.theme.PaletteStyle
import ui.feice.mochi.theme.ThemeController

/**
 * 易模品牌色板：只在这里出现唯一的种子色，页面不再硬编码颜色。
 * 所有界面颜色由 mochi 的 Material 3 tonal 算法从种子派生，并自动跟随系统浅色/深色。
 */
object EmoooPalette {
    /** 青黛绿：教育、专注、长时间阅读不刺眼。 */
    val Seed = Color(0xFF2B6A5A)
}

/** 应用唯一主题入口：TonalSpot 让 primary / secondary / tertiary 保持同一色相家族，避免 Expressive 带来的跳色。 */
@Composable
fun EmoooTheme(content: @Composable () -> Unit) {
    val controller = remember {
        ThemeController(
            colorSchemeMode = ColorSchemeMode.System,
            keyColor = EmoooPalette.Seed,
            paletteStyle = PaletteStyle.TonalSpot,
            contrastLevel = 0.0,
        )
    }
    MochiTheme(controller = controller, content = content)
}

/**
 * 底部标签栏规范：选中块使用主色容器，选中图标/文字使用 onPrimaryContainer；
 * 未选中项使用 onSurfaceVariant；不采用 mochi 默认的 secondaryContainer，避免与品牌主色分离。
 */
@Composable
fun emoeoTabBarColors(): MochiTabBarColors {
    val cs = MochiTheme.colorScheme
    val light = cs.surface.luminance() > 0.5f
    if (light) {
        // 浅色模式：白色底栏 + 稍深的品牌绿选中块
        return MochiTabBarDefaults.colors(
            container = Color.White,
            indicator = Color(0xFF1F5A4B),
            selectedContent = Color.White,
            content = Color(0xFF5A7A6F),
            shadow = cs.shadow,
        )
    }
    return MochiTabBarDefaults.colors(
        container = cs.surfaceContainerHigh,
        indicator = cs.primaryContainer,
        selectedContent = cs.onPrimaryContainer,
        content = cs.onSurfaceVariant,
        shadow = cs.shadow,
    )
}
