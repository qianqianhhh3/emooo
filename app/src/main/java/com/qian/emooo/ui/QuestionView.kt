package com.qian.emooo.ui

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.qian.emooo.data.AppStore
import com.qian.emooo.model.Question
import com.qian.emooo.model.QuestionOption
import com.qian.emooo.model.TruthRow
import ui.feice.mochi.basic.MochiButton
import ui.feice.mochi.basic.MochiButtonStyle
import ui.feice.mochi.basic.MochiTextField
import ui.feice.mochi.basic.Text
import ui.feice.mochi.icons.MochiIonicon
import ui.feice.mochi.list.MochiListRow
import ui.feice.mochi.list.MochiListSection
import ui.feice.mochi.shape.MochiCapsule
import ui.feice.mochi.shape.MochiRoundedRectangle
import ui.feice.mochi.theme.MochiTheme
import kotlin.math.min

fun initialAnswer(q: Question): Any? = when (q.type) {
    "multiple" -> emptySet<String>()
    "boolean" -> null
    "fill", "code-fill" -> {
        val n = when (val a = q.answer) {
            is List<*> -> a.size.coerceAtLeast(1)
            null -> 1
            else -> 1
        }
        List(n) { "" }
    }
    "numeric", "short", "code" -> ""
    "sort" -> q.sortItems.map { it.id }
    "truth" -> List(q.truthRows.size) { List(q.truthColumns.size) { "" } }
    else -> null
}

@Composable
fun QuestionView(
    q: Question,
    answer: Any?,
    onAnswer: (Any?) -> Unit,
    store: AppStore,
    enabled: Boolean = true,
    showStem: Boolean = true,
) {
    val cs = MochiTheme.colorScheme
    Column(Modifier.fillMaxWidth()) {
        // 图片/媒体
        for (m in q.media) {
            if (m.type == "image") PackageImage(store, m.src, m.alt, Modifier.padding(bottom = 8.dp))
        }
        if (showStem) {
            AppText(q.stem, style = MochiTheme.textStyles.titleMedium)
            Spacer(Modifier.height(10.dp))
        }
        when (q.type) {
            "single", "identify", "boolean" -> {
                val options = if (q.type == "boolean") listOf(QuestionOption("true", "正确"), QuestionOption("false", "错误"))
                else q.options
                val selected = when (val a = answer) {
                    is Boolean -> a.toString()
                    else -> a?.toString()
                }
                MochiListSection {
                    for (o in options) {
                        MochiListRow(
                            title = o.text,
                            checked = selected == o.id,
                            enabled = enabled,
                            onClick = { if (enabled) onAnswer(o.id) },
                        )
                    }
                }
            }
            "multiple" -> {
                val selected = (answer as? Collection<*>)?.map { it.toString() }?.toSet() ?: emptySet()
                MochiListSection {
                    for (o in q.options) {
                        MochiListRow(
                            title = o.text,
                            checked = o.id in selected,
                            enabled = enabled,
                            onClick = {
                                if (enabled) onAnswer(if (o.id in selected) selected - o.id else selected + o.id)
                            },
                        )
                    }
                }
            }
            "fill", "code-fill" -> {
                if (q.type == "code-fill" && !q.template.isNullOrBlank()) {
                    CodeBlock(q.template!!)
                    Spacer(Modifier.height(8.dp))
                }
                val n = when (val a = q.answer) { is List<*> -> a.size.coerceAtLeast(1); else -> 1 }
                val current = (answer as? List<*>)?.map { it?.toString().orEmpty() }?.toMutableList() ?: MutableList(n) { "" }
                while (current.size < n) current.add("")
                for (i in 0 until n) {
                    if (n > 1) Text("第 ${i + 1} 空", style = MochiTheme.textStyles.labelLarge, color = cs.onSurfaceVariant)
                    MochiTextField(
                        value = current.getOrElse(i) { "" },
                        onValueChange = { v ->
                            val next = current.toMutableList()
                            while (next.size <= i) next.add("")
                            next[i] = v
                            onAnswer(next)
                        },
                        enabled = enabled,
                        modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
                        placeholder = "填写答案",
                    )
                }
            }
            "numeric" -> MochiTextField(
                value = answer?.toString().orEmpty(), onValueChange = { onAnswer(it) }, enabled = enabled,
                modifier = Modifier.fillMaxWidth(), placeholder = "输入数值",
            )
            "short", "code" -> MochiTextField(
                value = answer?.toString().orEmpty(), onValueChange = { onAnswer(it) }, enabled = enabled,
                modifier = Modifier.fillMaxWidth(), placeholder = "输入答案", singleLine = false, maxLines = 6,
                textStyle = MochiTheme.textStyles.bodyMedium.copy(
                    fontFamily = if (q.type == "code") FontFamily.Monospace else FontFamily.Default,
                ),
            )
            "sort" -> {
                val ids = (answer as? List<*>)?.map { it.toString() } ?: q.sortItems.map { it.id }
                val itemMap = q.sortItems.associateBy { it.id }
                for ((i, id) in ids.withIndex()) {
                    val item = itemMap[id]
                    Row(
                        Modifier.fillMaxWidth().padding(bottom = 8.dp).clip(MochiRoundedRectangle(16.dp))
                            .background(cs.surfaceContainerLow).padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("${i + 1}. ${item?.text ?: id}", modifier = Modifier.weight(1f), style = MochiTheme.textStyles.bodyMedium)
                        MochiButton(
                            onClick = {
                                if (i > 0) {
                                    val next = ids.toMutableList(); val t = next[i]; next[i] = next[i - 1]; next[i - 1] = t
                                    onAnswer(next)
                                }
                            }, enabled = enabled && i > 0, style = MochiButtonStyle.Text, minHeight = 36.dp,
                        ) { MochiIonicon("arrow-up", size = 18.dp, contentDescription = "上移") }
                        MochiButton(
                            onClick = {
                                if (i < ids.lastIndex) {
                                    val next = ids.toMutableList(); val t = next[i]; next[i] = next[i + 1]; next[i + 1] = t
                                    onAnswer(next)
                                }
                            }, enabled = enabled && i < ids.lastIndex, style = MochiButtonStyle.Text, minHeight = 36.dp,
                        ) { MochiIonicon("arrow-down", size = 18.dp, contentDescription = "下移") }
                    }
                }
            }
            "truth" -> {
                val cols = q.truthColumns
                val rows = q.truthRows
                val current = (answer as? List<*>)?.map { row -> (row as? List<*>)?.map { it?.toString().orEmpty() } ?: emptyList() }
                    ?: List(rows.size) { List(cols.size) { "" } }
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())) {
                    Column {
                        Row(Modifier.padding(bottom = 4.dp)) {
                            Text("", modifier = Modifier.width(84.dp))
                            for (c in cols) Text(c, modifier = Modifier.width(96.dp), style = MochiTheme.textStyles.labelLarge, color = cs.onSurfaceVariant)
                        }
                        for ((ri, row) in rows.withIndex()) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(row.label, modifier = Modifier.width(84.dp), style = MochiTheme.textStyles.bodyMedium)
                                for (ci in cols.indices) {
                                    val cell = current.getOrNull(ri)?.getOrNull(ci).orEmpty()
                                    MochiTextField(
                                        value = cell,
                                        onValueChange = { v ->
                                            val next = current.map { it.toMutableList() }.toMutableList()
                                            while (next.size <= ri) next.add(MutableList(cols.size) { "" })
                                            while (next[ri].size <= ci) next[ri].add("")
                                            next[ri][ci] = v
                                            onAnswer(next)
                                        },
                                        enabled = enabled,
                                        modifier = Modifier.width(92.dp).padding(end = 4.dp),
                                        singleLine = true,
                                        placeholder = "0/1",
                                    )
                                }
                            }
                        }
                    }
                }
            }
            "hotspot" -> {
                val image = q.media.firstOrNull { it.type == "image" }
                val bitmap = remember(image?.src) { image?.let { loadBitmap(store, it.src) } }
                if (bitmap != null) {
                    val selected = answer?.toString()
                    HotspotImage(bitmap, q.regions.map { r -> r.id to r }, selected, enabled) { onAnswer(it) }
                } else {
                    AppText("该题需要一张图片，但当前包没有提供可用图片。", color = cs.error, style = MochiTheme.textStyles.footnote)
                }
            }
            else -> AppText("暂不支持题型 ${q.type}", color = cs.error)
        }
    }
}


@Composable
fun PackageImage(store: AppStore, src: String, alt: String, modifier: Modifier = Modifier) {
    val bitmap = remember(src) { loadBitmap(store, src) }
    if (bitmap == null) {
        AppText("图片未找到：$src", color = MochiTheme.colorScheme.error, style = MochiTheme.textStyles.footnote, modifier = modifier)
        return
    }
    Column(modifier) {
        Image(
            bitmap = bitmap, contentDescription = alt,
            modifier = Modifier.fillMaxWidth().aspectRatio(bitmap.width.toFloat() / bitmap.height.toFloat())
                .clip(MochiRoundedRectangle(18.dp)),
            contentScale = ContentScale.Fit,
        )
        if (alt.isNotBlank()) Text(alt, style = MochiTheme.textStyles.footnote, color = MochiTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp))
    }
}

@Composable
private fun CodeBlock(text: String) {
    Box(
        Modifier.fillMaxWidth().clip(MochiRoundedRectangle(16.dp)).background(MochiTheme.colorScheme.surfaceContainerLowest).padding(12.dp),
    ) {
        Text(text, style = MochiTheme.textStyles.bodySmall.copy(fontFamily = FontFamily.Monospace, fontSize = 13.sp))
    }
}

private fun loadBitmap(store: AppStore, src: String): ImageBitmap? {
    val file = store.mediaFile(src) ?: return null
    return runCatching { BitmapFactory.decodeFile(file.absolutePath)?.asImageBitmap() }.getOrNull()
}

@Composable
private fun HotspotImage(
    bitmap: ImageBitmap,
    regions: List<Pair<String, com.qian.emooo.model.HotRegion>>,
    selected: String?,
    enabled: Boolean,
    onSelect: (String) -> Unit,
) {
    val cs = MochiTheme.colorScheme
    val aspect = bitmap.width.toFloat() / bitmap.height.toFloat()
    BoxWithConstraints(Modifier.fillMaxWidth().padding(vertical = 4.dp), contentAlignment = Alignment.Center) {
        val maxW = maxWidth
        val maxH = 330.dp
        val width: Dp = min(maxW.value.toDouble(), (maxH.value * aspect).toDouble()).toFloat().dp
        val height: Dp = (width.value / aspect).dp
        Box(Modifier.size(width, height)) {
            Image(bitmap = bitmap, contentDescription = "题目图片", modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
            for ((id, r) in regions) {
                val x = (r.x.coerceIn(0f, 1f) * width.value).dp
                val y = (r.y.coerceIn(0f, 1f) * height.value).dp
                val w = (r.w.coerceIn(0.01f, 1f) * width.value).dp
                val h = (r.h.coerceIn(0.01f, 1f) * height.value).dp
                Box(
                    Modifier.offset(x, y).size(w, h)
                        .clip(MochiRoundedRectangle(8.dp))
                        .background(if (selected == id) cs.primary.copy(alpha = 0.35f) else Color.Transparent)
                        .border(1.dp, if (selected == id) cs.primary else cs.outline, MochiRoundedRectangle(8.dp))
                        .clickable(enabled = enabled) { onSelect(id) },
                    contentAlignment = Alignment.Center,
                ) {
                    if (selected == id) Text("已选", style = MochiTheme.textStyles.labelSmall, color = cs.onPrimaryContainer)
                }
            }
        }
    }
}
