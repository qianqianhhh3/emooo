package com.qian.emooo.sim

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import ui.feice.mochi.shape.MochiRoundedRectangle
import ui.feice.mochi.theme.MochiColorScheme

import com.qian.emooo.data.boolOr
import com.qian.emooo.data.numberOr
import com.qian.emooo.data.obj
import com.qian.emooo.data.stringOr
import org.json.JSONArray
import org.json.JSONObject

data class SimCheck(val label: String, val passed: Boolean, val detail: String = "")

data class SimGrade(val ratio: Double, val feedback: String, val checks: List<SimCheck>)

fun gradeChecks(checks: List<SimCheck>): SimGrade {
    if (checks.isEmpty()) return SimGrade(0.0, "该仿真没有配置评分目标", emptyList())
    val passed = checks.count { it.passed }
    val ratio = passed.toDouble() / checks.size
    val failed = checks.filter { !it.passed }
    val text = if (failed.isEmpty()) "全部 ${checks.size} 项检查通过"
    else "通过 $passed/${checks.size} 项；未通过：" + failed.joinToString("、") { it.label + if (it.detail.isNotBlank()) "（${it.detail}）" else "" }
    return SimGrade(ratio, text, checks)
}

fun parsePairs(array: JSONArray?): List<Pair<String, String>> {
    if (array == null) return emptyList()
    val out = ArrayList<Pair<String, String>>()
    for (i in 0 until array.length()) {
        val item = array.opt(i)
        when (item) {
            is JSONArray -> {
                if (item.length() >= 2) out.add(item.optString(0) to item.optString(1))
            }
            is JSONObject -> {
                val a = item.stringOr("from").ifBlank { item.stringOr("a") }
                val b = item.stringOr("to").ifBlank { item.stringOr("b") }
                if (a.isNotBlank() && b.isNotBlank()) out.add(a to b)
            }
            else -> Unit
        }
    }
    return out
}

fun normalizedPair(pair: Pair<String, String>): Pair<String, String> =
    if (pair.first <= pair.second) pair else pair.second to pair.first

fun JSONObject.requireTolerance(default: Double = 1e-6): Double = numberOr("tolerance", default)


/** 画布统一底色 + 细边框，避免和页面底色糊在一起。 */
fun Modifier.simCanvasBackground(cs: MochiColorScheme, radius: Dp = 22.dp): Modifier =
    this.background(cs.surfaceContainerLowest, MochiRoundedRectangle(radius))
        .border(1.dp, cs.outlineVariant.copy(alpha = 0.75f), MochiRoundedRectangle(radius))

/** 先画网格再画导线：主格线更清楚，次格线只做参考。 */
fun DrawScope.drawSimCanvasGrid(cs: MochiColorScheme, step: Float, majorEvery: Int = 4) {
    if (step <= 0f) return
    var i = 0
    var x = step
    while (x < size.width) {
        val major = i % majorEvery == 0
        drawLine(
            cs.onSurfaceVariant.copy(alpha = if (major) 0.30f else 0.14f),
            Offset(x, 0f), Offset(x, size.height), if (major) 1.6f else 1f,
        )
        x += step; i++
    }
    i = 0
    var y = step
    while (y < size.height) {
        val major = i % majorEvery == 0
        drawLine(
            cs.onSurfaceVariant.copy(alpha = if (major) 0.30f else 0.14f),
            Offset(0f, y), Offset(size.width, y), if (major) 1.6f else 1f,
        )
        y += step; i++
    }
}

/** 导线先描一圈底色再画主体线，压在网格上或交叉时也不会糊掉。 */
fun DrawScope.drawSimWire(
    from: Offset,
    to: Offset,
    color: Color,
    width: Float,
    halo: Color,
    pathEffect: PathEffect? = null,
) {
    drawLine(halo, from, to, strokeWidth = width + 4.dp.toPx(), pathEffect = pathEffect)
    drawLine(color, from, to, strokeWidth = width, pathEffect = pathEffect)
}

/** 折线导线：拐角做小圆角，先铺底色描边再画主体，交叉和压网格都清楚。 */
fun DrawScope.drawSimPolylineWire(
    points: List<Offset>,
    color: Color,
    width: Float,
    halo: Color,
    corner: Float = 10.dp.toPx(),
    pathEffect: PathEffect? = null,
) {
    if (points.size < 2) return
    val path = Path().apply {
        moveTo(points.first().x, points.first().y)
        for (i in 1 until points.lastIndex) {
            val prev = points[i - 1]
            val cur = points[i]
            val next = points[i + 1]
            val v1 = cur - prev
            val v2 = next - cur
            val l1 = max(hypot(v1.x.toDouble(), v1.y.toDouble()).toFloat(), 0.001f)
            val l2 = max(hypot(v2.x.toDouble(), v2.y.toDouble()).toFloat(), 0.001f)
            val r = min(corner, min(l1, l2) / 2f)
            val before = Offset(cur.x - v1.x / l1 * r, cur.y - v1.y / l1 * r)
            val after = Offset(cur.x + v2.x / l2 * r, cur.y + v2.y / l2 * r)
            lineTo(before.x, before.y)
            quadraticTo(cur.x, cur.y, after.x, after.y)
        }
        lineTo(points.last().x, points.last().y)
    }
    drawPath(path, halo, style = Stroke(width + 4.dp.toPx(), pathEffect = pathEffect))
    drawPath(path, color, style = Stroke(width, pathEffect = pathEffect))
}
