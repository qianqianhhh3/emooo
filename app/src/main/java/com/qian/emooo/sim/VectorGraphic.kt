package com.qian.emooo.sim

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.qian.emooo.data.AppStore
import com.qian.emooo.data.array
import com.qian.emooo.data.boolOr
import com.qian.emooo.data.numberOr
import com.qian.emooo.data.obj
import com.qian.emooo.data.objects
import com.qian.emooo.data.stringOr
import com.qian.emooo.data.stringOrNull
import com.caverock.androidsvg.SVG
import org.json.JSONArray
import org.json.JSONObject
import ui.feice.mochi.theme.MochiColorScheme
import kotlin.math.max
import kotlin.math.min

/**
 * 学习包提供的矢量图形。图形由包内 graphics 目录下的 JSON 文件（或内联对象）声明，
 * 应用只负责按 viewBox 缩放并在 Canvas 上绘制，不包含任何按类型写死的符号。
 */
sealed interface PackageGraphic

/** 旧的轻量矢量 JSON，保留兼容。 */
data class VectorGraphic(
    val width: Float,
    val height: Float,
    val shapes: List<VectorShape>,
) : PackageGraphic

/** 包内 SVG 图形（纯文本标准格式，普通大语言模型可直接生成）。 */
class SvgGraphic(val svg: SVG) : PackageGraphic

/** 按状态选图的图形集合：base/default/open/closed/selected/fault。 */
class StateGraphic(val variants: Map<String, PackageGraphic>) : PackageGraphic

data class VectorShape(
    val kind: String,
    val fill: String?,
    val stroke: String?,
    val strokeWidth: Float,
    val states: Set<String>,
    val path: Path? = null,
    val points: List<Offset> = emptyList(),
    val x: Float = 0f,
    val y: Float = 0f,
    val w: Float = 0f,
    val h: Float = 0f,
    val rx: Float = 0f,
    val cx: Float = 0f,
    val cy: Float = 0f,
    val r: Float = 0f,
    val text: String = "",
    val fontSize: Float = 10f,
    val bold: Boolean = false,
    val anchor: String = "middle",
)

/** 主题 token -> 具体颜色；SVG 里的 `var(--ink)` 在解析前替换成当前主题色。 */
fun graphicPalette(cs: MochiColorScheme): Map<String, String> = mapOf(
    "ink" to hexColor(cs.onSurface),
    "muted" to hexColor(cs.onSurfaceVariant),
    "primary" to hexColor(cs.primary),
    "secondary" to hexColor(cs.secondary),
    "tertiary" to hexColor(cs.tertiary),
    "error" to hexColor(cs.error),
    "surface" to hexColor(cs.surfaceContainerLowest),
    "container" to hexColor(cs.surfaceContainerHigh),
    "containerHigh" to hexColor(cs.surfaceContainerHighest),
    "outline" to hexColor(cs.outline),
    "outlineVariant" to hexColor(cs.outlineVariant),
    "onPrimary" to hexColor(cs.onPrimary),
    "onPrimaryContainer" to hexColor(cs.onPrimaryContainer),
    "primaryContainer" to hexColor(cs.primaryContainer),
    "onSecondary" to hexColor(cs.onSecondary),
    "onSecondaryContainer" to hexColor(cs.onSecondaryContainer),
    "secondaryContainer" to hexColor(cs.secondaryContainer),
    "tertiaryContainer" to hexColor(cs.tertiaryContainer),
    "onTertiaryContainer" to hexColor(cs.onTertiaryContainer),
    "surfaceVariant" to hexColor(cs.surfaceVariant),
    "onSurface" to hexColor(cs.onSurface),
    "onSurfaceVariant" to hexColor(cs.onSurfaceVariant),
    "errorContainer" to hexColor(cs.errorContainer),
    "onErrorContainer" to hexColor(cs.onErrorContainer),
)

private fun hexColor(color: Color): String =
    String.format("#%06X", 0xFFFFFF and color.toArgb())

/** 从包内 SVG/JSON 路径、内联对象或状态映射读取图形。 */
fun loadGraphic(store: AppStore?, value: Any?, palette: Map<String, String> = emptyMap()): PackageGraphic? = when (value) {
    is JSONObject -> parseGraphicValue(value, store, palette)
    is String -> if (value.isBlank()) null else store?.mediaFile(value)?.let { file ->
        val path = value.lowercase()
        if (path.endsWith(".svg")) {
            runCatching {
                val text = file.readText()
                    .replace(Regex("""var\(--([A-Za-z0-9_-]+)\)""")) { m -> palette[m.groupValues[1]] ?: "#000000" }
                SvgGraphic(SVG.getFromString(text))
            }.getOrNull()
        } else {
            runCatching { parseGraphicValue(JSONObject(file.readText()), store, palette) }.getOrNull()
        }
    }
    else -> null
}

/** 供包图标等 UI 直接读取某个包目录里的图形文件。 */
fun loadGraphicFile(file: java.io.File, palette: Map<String, String> = emptyMap()): PackageGraphic? {
    val text = runCatching { file.readText() }.getOrNull() ?: return null
    return if (file.name.lowercase().endsWith(".svg")) {
        runCatching {
            val replaced = text.replace(Regex("""var\(--([A-Za-z0-9_-]+)\)""")) { m -> palette[m.groupValues[1]] ?: "#000000" }
            SvgGraphic(SVG.getFromString(replaced))
        }.getOrNull()
    } else {
        runCatching { parseGraphic(JSONObject(text)) }.getOrNull()
    }
}

private fun parseGraphicValue(o: JSONObject, store: AppStore?, palette: Map<String, String>): PackageGraphic? {
    if (o.has("shapes") || o.has("viewBox")) return parseGraphic(o)
    val variants = LinkedHashMap<String, PackageGraphic>()
    for (key in listOf("base", "default", "open", "closed", "selected", "fault")) {
        if (o.has(key)) loadGraphic(store, o.opt(key), palette)?.let { variants[key] = it }
    }
    return if (variants.isEmpty()) null else StateGraphic(variants)
}

/** 读取 `symbols`：`{ "resistor": "media/graphics/resistor.svg", "switch": { "open": "...", "closed": "..." } }`。 */
fun loadSymbolMap(store: AppStore?, obj: JSONObject?, palette: Map<String, String> = emptyMap()): Map<String, PackageGraphic> {
    if (obj == null) return emptyMap()
    val out = LinkedHashMap<String, PackageGraphic>()
    for (key in obj.keys()) {
        loadGraphic(store, obj.opt(key), palette)?.let { out[key] = it }
    }
    return out
}

fun parseGraphic(o: JSONObject): VectorGraphic? {
    val vb = o.array("viewBox")
    val width = if (vb != null && vb.length() >= 3) vb.optDouble(2, 100.0).toFloat() else 100f
    val height = if (vb != null && vb.length() >= 4) vb.optDouble(3, 100.0).toFloat() else 100f
    if (width <= 0f || height <= 0f) return null
    val shapes = (o.array("shapes") ?: JSONArray()).objects().map { parseShape(it) }
    return VectorGraphic(width, height, shapes)
}

private fun parseShape(o: JSONObject): VectorShape {
    val kind = o.stringOr("type", "path").lowercase()
    val points = (o.array("points") ?: JSONArray()).objects().isEmpty().let {
        // points 既可能是 [[x,y], ...]，也可能是 [x,y,x,y,...]
        val arr = o.array("points") ?: return@let emptyList()
        val pairs = ArrayList<Offset>()
        if (arr.length() > 0 && arr.opt(0) is JSONArray) {
            for (i in 0 until arr.length()) {
                val p = arr.optJSONArray(i) ?: continue
                if (p.length() >= 2) pairs.add(Offset(p.optDouble(0, 0.0).toFloat(), p.optDouble(1, 0.0).toFloat()))
            }
        } else {
            var i = 0
            while (i + 1 < arr.length()) {
                pairs.add(Offset(arr.optDouble(i, 0.0).toFloat(), arr.optDouble(i + 1, 0.0).toFloat()))
                i += 2
            }
        }
        pairs
    }
    val state = o.stringOrNull("state")?.takeIf { it.isNotBlank() }
    return VectorShape(
        kind = kind,
        fill = o.stringOrNull("fill"),
        stroke = o.stringOrNull("stroke"),
        strokeWidth = o.numberOr("strokeWidth", 1.0).toFloat(),
        states = if (state != null) setOf(state) else emptySet(),
        path = if (kind == "path") parseSvgPath(o.stringOr("d")) else null,
        points = points,
        x = if (kind == "line") o.numberOr("x1", o.numberOr("x", 0.0)).toFloat() else o.numberOr("x", 0.0).toFloat(),
        y = if (kind == "line") o.numberOr("y1", o.numberOr("y", 0.0)).toFloat() else o.numberOr("y", 0.0).toFloat(),
        w = if (kind == "line") o.numberOr("x2", o.numberOr("x2", o.numberOr("w", 0.0))).toFloat() else o.numberOr("w", o.numberOr("width", 0.0)).toFloat(),
        h = if (kind == "line") o.numberOr("y2", o.numberOr("y2", o.numberOr("h", 0.0))).toFloat() else o.numberOr("h", o.numberOr("height", 0.0)).toFloat(),
        rx = o.numberOr("rx", 0.0).toFloat(),
        cx = o.numberOr("cx", 0.0).toFloat(),
        cy = o.numberOr("cy", 0.0).toFloat(),
        r = o.numberOr("r", 0.0).toFloat(),
        text = o.stringOr("text"),
        fontSize = o.numberOr("size", 10.0).toFloat(),
        bold = o.boolOr("bold", false) || o.stringOr("weight") == "bold",
        anchor = o.stringOr("anchor", "middle"),
    )
}

private fun parseSvgPath(d: String): Path? {
    if (d.isBlank()) return null
    val tokens = Regex("[MmLlHhVvCcSsQqTtZz]|[-+]?(?:\\d*\\.\\d+|\\d+\\.?)(?:[eE][-+]?\\d+)?").findAll(d).map { it.value }.toList()
    if (tokens.isEmpty()) return null
    val path = Path()
    var i = 0
    var cmd = ' '
    var cx = 0f
    var cy = 0f
    var sx = 0f
    var sy = 0f
    var lastCmd = ' '
    var lastCubicCtrl: Offset? = null
    var lastQuadCtrl: Offset? = null
    fun num(): Float = tokens.getOrNull(i++)?.toFloatOrNull() ?: 0f
    fun isCommand(t: String) = t.length == 1 && t[0].isLetter()
    while (i < tokens.size) {
        if (isCommand(tokens[i])) cmd = tokens[i++][0]
        val before = i
        when (cmd) {
            'M' -> { cx = num(); cy = num(); path.moveTo(cx, cy); sx = cx; sy = cy; cmd = 'L' }
            'm' -> { cx += num(); cy += num(); path.moveTo(cx, cy); sx = cx; sy = cy; cmd = 'l' }
            'L' -> { cx = num(); cy = num(); path.lineTo(cx, cy) }
            'l' -> { cx += num(); cy += num(); path.lineTo(cx, cy) }
            'H' -> { cx = num(); path.lineTo(cx, cy) }
            'h' -> { cx += num(); path.lineTo(cx, cy) }
            'V' -> { cy = num(); path.lineTo(cx, cy) }
            'v' -> { cy += num(); path.lineTo(cx, cy) }
            'C' -> {
                val c1 = Offset(num(), num()); val c2 = Offset(num(), num()); val end = Offset(num(), num())
                path.cubicTo(c1.x, c1.y, c2.x, c2.y, end.x, end.y)
                lastCubicCtrl = c2; cx = end.x; cy = end.y
            }
            'c' -> {
                val c1 = Offset(cx + num(), cy + num()); val c2 = Offset(cx + num(), cy + num()); val end = Offset(cx + num(), cy + num())
                path.cubicTo(c1.x, c1.y, c2.x, c2.y, end.x, end.y)
                lastCubicCtrl = c2; cx = end.x; cy = end.y
            }
            'S' -> {
                val c1 = if (lastCmd in "CcSs") Offset(2 * cx - (lastCubicCtrl?.x ?: cx), 2 * cy - (lastCubicCtrl?.y ?: cy)) else Offset(cx, cy)
                val c2 = Offset(num(), num()); val end = Offset(num(), num())
                path.cubicTo(c1.x, c1.y, c2.x, c2.y, end.x, end.y)
                lastCubicCtrl = c2; cx = end.x; cy = end.y
            }
            's' -> {
                val c1 = if (lastCmd in "CcSs") Offset(2 * cx - (lastCubicCtrl?.x ?: cx), 2 * cy - (lastCubicCtrl?.y ?: cy)) else Offset(cx, cy)
                val c2 = Offset(cx + num(), cy + num()); val end = Offset(cx + num(), cy + num())
                path.cubicTo(c1.x, c1.y, c2.x, c2.y, end.x, end.y)
                lastCubicCtrl = c2; cx = end.x; cy = end.y
            }
            'Q' -> {
                val c = Offset(num(), num()); val end = Offset(num(), num())
                path.quadraticTo(c.x, c.y, end.x, end.y)
                lastQuadCtrl = c; cx = end.x; cy = end.y
            }
            'q' -> {
                val c = Offset(cx + num(), cy + num()); val end = Offset(cx + num(), cy + num())
                path.quadraticTo(c.x, c.y, end.x, end.y)
                lastQuadCtrl = c; cx = end.x; cy = end.y
            }
            'T' -> {
                val c = if (lastCmd in "QqTt") Offset(2 * cx - (lastQuadCtrl?.x ?: cx), 2 * cy - (lastQuadCtrl?.y ?: cy)) else Offset(cx, cy)
                val end = Offset(num(), num())
                path.quadraticTo(c.x, c.y, end.x, end.y)
                lastQuadCtrl = c; cx = end.x; cy = end.y
            }
            't' -> {
                val c = if (lastCmd in "QqTt") Offset(2 * cx - (lastQuadCtrl?.x ?: cx), 2 * cy - (lastQuadCtrl?.y ?: cy)) else Offset(cx, cy)
                val end = Offset(cx + num(), cy + num())
                path.quadraticTo(c.x, c.y, end.x, end.y)
                lastQuadCtrl = c; cx = end.x; cy = end.y
            }
            'Z', 'z' -> { path.close(); cx = sx; cy = sy }
            else -> break
        }
        lastCmd = cmd
        if (i == before) {
            // 当前命令没有消费任何数值，跳过它，避免死循环
            if (!isCommand(tokens.getOrElse(i) { "Z" })) i++
        }
    }
    return path
}

private fun graphicColor(token: String?, cs: MochiColorScheme, fault: Boolean, stroke: Boolean): Color? {
    if (token.isNullOrBlank() || token == "none") return null
    if (fault && token in setOf("ink", "muted", "primary", "secondary")) return cs.error
    return when (token) {
        "ink" -> cs.onSurface
        "muted" -> cs.onSurfaceVariant
        "primary" -> cs.primary
        "secondary" -> cs.secondary
        "tertiary" -> cs.tertiary
        "error" -> cs.error
        "surface" -> cs.surfaceContainerLowest
        "container" -> cs.surfaceContainerHigh
        "containerHigh" -> cs.surfaceContainerHighest
        "outline" -> cs.outline
        "outlineVariant" -> cs.outlineVariant
        "onPrimary" -> cs.onPrimary
        "onPrimaryContainer" -> cs.onPrimaryContainer
        "primaryContainer" -> cs.primaryContainer
        "onSecondary" -> cs.onSecondary
        "onSecondaryContainer" -> cs.onSecondaryContainer
        "secondaryContainer" -> cs.secondaryContainer
        "tertiaryContainer" -> cs.tertiaryContainer
        "onTertiaryContainer" -> cs.onTertiaryContainer
        "surfaceVariant" -> cs.surfaceVariant
        "onSurface" -> cs.onSurface
        "onSurfaceVariant" -> cs.onSurfaceVariant
        "errorContainer" -> cs.errorContainer
        "onErrorContainer" -> cs.onErrorContainer
        else -> if (stroke) cs.onSurface else cs.surfaceContainerLowest
    }
}

/** 绘制包提供的图形：SVG 走 AndroidSVG，旧 JSON 走内置矢量绘制器。 */
fun DrawScope.drawGraphic(
    graphic: PackageGraphic,
    bounds: Rect,
    cs: MochiColorScheme,
    textMeasurer: TextMeasurer,
    states: Set<String> = emptySet(),
    fault: Boolean = false,
    rotation: Float = 0f,
) {
    val resolved = if (graphic is StateGraphic) {
        graphic.variants.entries.firstOrNull { it.key in states }?.value
            ?: graphic.variants["base"] ?: graphic.variants["default"] ?: graphic.variants.values.firstOrNull()
    } else graphic
    when (resolved) {
        is SvgGraphic -> drawSvgGraphic(resolved, bounds, rotation)
        is VectorGraphic -> drawVectorGraphic(resolved, bounds, cs, textMeasurer, states, fault)
        else -> Unit
    }
}

private fun DrawScope.drawSvgGraphic(graphic: SvgGraphic, bounds: Rect, rotation: Float) {
    if (bounds.width <= 0f || bounds.height <= 0f) return
    drawIntoCanvas { canvas ->
        val native = canvas.nativeCanvas
        val save = native.save()
        if (rotation != 0f) native.rotate(rotation, bounds.center.x, bounds.center.y)
        val dst = android.graphics.RectF(bounds.left, bounds.top, bounds.right, bounds.bottom)
        runCatching { graphic.svg.renderToCanvas(native, dst) }
        native.restoreToCount(save)
    }
}

/** 旧 JSON 矢量图形绘制：按 viewBox 等比缩放。 */
private fun DrawScope.drawVectorGraphic(
    graphic: VectorGraphic,
    bounds: Rect,
    cs: MochiColorScheme,
    textMeasurer: TextMeasurer,
    states: Set<String> = emptySet(),
    fault: Boolean = false,
) {
    if (bounds.width <= 0f || bounds.height <= 0f) return
    val scale = min(bounds.width / graphic.width, bounds.height / graphic.height)
    val tx = bounds.left + (bounds.width - graphic.width * scale) / 2f
    val ty = bounds.top + (bounds.height - graphic.height * scale) / 2f
    val active = graphic.shapes.filter { it.states.isEmpty() || it.states.any { s -> s in states } }
    withTransform({
        translate(tx, ty)
        scale(scale, scale, pivot = Offset.Zero)
    }) {
        for (s in active) {
            if (s.kind == "text") continue
            val fill = graphicColor(s.fill, cs, fault, stroke = false)
            val stroke = graphicColor(s.stroke ?: if (s.fill == null) "ink" else null, cs, fault, stroke = true)
            val sw = max(s.strokeWidth, 0.1f)
            when (s.kind) {
                "line" -> drawLine(
                    stroke ?: cs.onSurface,
                    Offset(s.x, s.y), Offset(s.w, s.h), strokeWidth = sw,
                )
                "rect", "roundrect" -> {
                    val topLeft = Offset(s.x, s.y)
                    val size = Size(s.w, s.h)
                    if (fill != null) drawRoundRect(fill, topLeft, size, CornerRadius(s.rx))
                    if (stroke != null) drawRoundRect(stroke, topLeft, size, CornerRadius(s.rx), style = Stroke(sw))
                }
                "circle" -> {
                    val c = Offset(s.cx, s.cy)
                    if (fill != null) drawCircle(fill, s.r, c)
                    if (stroke != null) drawCircle(stroke, s.r, c, style = Stroke(sw))
                }
                "ellipse" -> {
                    val c = Offset(s.cx, s.cy)
                    val size = Size(s.r * 2f, (if (s.h > 0f) s.h else s.r) * 2f)
                    val topLeft = Offset(c.x - size.width / 2f, c.y - size.height / 2f)
                    if (fill != null) drawOval(fill, topLeft, size)
                    if (stroke != null) drawOval(stroke, topLeft, size, style = Stroke(sw))
                }
                "polyline", "polygon" -> {
                    if (s.points.isNotEmpty()) {
                        val path = Path().apply {
                            moveTo(s.points.first().x, s.points.first().y)
                            for (p in s.points.drop(1)) lineTo(p.x, p.y)
                            if (s.kind == "polygon") close()
                        }
                        if (s.kind == "polygon" && fill != null) drawPath(path, fill)
                        if (stroke != null) drawPath(path, stroke, style = Stroke(sw))
                    }
                }
                "path" -> {
                    val p = s.path ?: continue
                    if (fill != null) drawPath(p, fill)
                    if (stroke != null) drawPath(p, stroke, style = Stroke(sw))
                }
            }
        }
    }
    for (s in active) {
        if (s.kind != "text") continue
        val color = graphicColor(s.fill ?: s.stroke ?: "ink", cs, fault, stroke = false) ?: cs.onSurface
        val layout = textMeasurer.measure(
            s.text,
            TextStyle(color = color, fontSize = (s.fontSize * scale / density).sp, fontWeight = if (s.bold) FontWeight.Bold else FontWeight.Normal),
        )
        val x = tx + s.x * scale
        val y = ty + s.y * scale
        val left = when (s.anchor) {
            "start" -> x
            "end" -> x - layout.size.width
            else -> x - layout.size.width / 2f
        }
        drawText(layout, topLeft = Offset(left, y - layout.size.height / 2f))
    }
}

/** 包未提供图形时的中性占位：只有一个虚线框和类型名，不模拟任何专业符号。 */
fun DrawScope.drawGraphicPlaceholder(
    bounds: Rect,
    label: String,
    cs: MochiColorScheme,
    textMeasurer: TextMeasurer,
    fault: Boolean = false,
) {
    val color = if (fault) cs.error else cs.outline
    drawRoundRect(
        color = color.copy(alpha = 0.35f),
        topLeft = bounds.topLeft,
        size = bounds.size,
        cornerRadius = CornerRadius(min(bounds.width, bounds.height) * 0.08f),
        style = Stroke(max(1f, bounds.height * 0.025f)),
    )
    val layout = textMeasurer.measure(
        label,
        TextStyle(color = if (fault) cs.error else cs.onSurfaceVariant, fontSize = 10.sp),
    )
    drawText(
        layout,
        topLeft = Offset(bounds.center.x - layout.size.width / 2f, bounds.center.y - layout.size.height / 2f),
    )
}
