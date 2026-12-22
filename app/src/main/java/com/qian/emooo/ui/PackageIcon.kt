package com.qian.emooo.ui

import android.graphics.BitmapFactory
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.qian.emooo.data.AppStore
import com.qian.emooo.sim.drawGraphic
import com.qian.emooo.sim.graphicPalette
import com.qian.emooo.sim.loadGraphicFile
import ui.feice.mochi.icons.MochiIonicon
import ui.feice.mochi.shape.MochiRoundedRectangle
import ui.feice.mochi.theme.MochiTheme

/**
 * 包图标：manifest.icon 指向 media/ 下的 SVG 或位图。
 * 没有图标或读取失败时用品类默认图标，保证列表和详情仍然整齐。
 */
@Composable
fun PackageIcon(
    store: AppStore,
    packId: String,
    iconPath: String?,
    iconSize: Dp = 44.dp,
    modifier: Modifier = Modifier,
) {
    val cs = MochiTheme.colorScheme
    val palette = remember(cs) { graphicPalette(cs) }
    val file = remember(packId, iconPath) {
        if (iconPath.isNullOrBlank()) null else store.mediaFile(packId, iconPath)
    }
    val isSvg = iconPath?.lowercase()?.endsWith(".svg") == true
    val graphic = remember(file?.absolutePath, palette, isSvg) {
        if (file != null && isSvg) loadGraphicFile(file, palette) else null
    }
    val bitmap = remember(file?.absolutePath, isSvg) {
        if (file != null && !isSvg) {
            runCatching { BitmapFactory.decodeFile(file.absolutePath)?.asImageBitmap() }.getOrNull()
        } else null
    }
    val shape = MochiRoundedRectangle(12.dp)
    Box(
        modifier.size(iconSize).clip(shape).background(cs.surfaceContainerHigh),
        contentAlignment = Alignment.Center,
    ) {
        when {
            graphic != null -> {
                val textMeasurer = rememberTextMeasurer()
                Canvas(Modifier.fillMaxSize()) {
                    drawGraphic(
                        graphic = graphic,
                        bounds = Rect(0f, 0f, size.width, size.height),
                        cs = cs,
                        textMeasurer = textMeasurer,
                    )
                }
            }
            bitmap != null -> Image(
                bitmap = bitmap,
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
            )
            else -> MochiIonicon("school", size = iconSize * 0.55f, tint = cs.primary, contentDescription = null)
        }
    }
}
