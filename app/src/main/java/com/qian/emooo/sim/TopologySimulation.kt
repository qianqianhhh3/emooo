package com.qian.emooo.sim

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.qian.emooo.data.array
import com.qian.emooo.data.boolOr
import com.qian.emooo.data.obj
import com.qian.emooo.data.objects
import com.qian.emooo.data.stringOr
import com.qian.emooo.data.stringOrNull
import com.qian.emooo.data.AppStore
import com.qian.emooo.model.Simulation
import com.qian.emooo.ui.PrimaryButton
import ui.feice.mochi.basic.MochiButton
import ui.feice.mochi.basic.MochiButtonStyle
import ui.feice.mochi.basic.MochiChip
import ui.feice.mochi.basic.Text
import ui.feice.mochi.theme.MochiTheme
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

private data class TopoNode(
    val id: String,
    val label: String,
    val type: String,
    val x: Float,
    val y: Float,
    val graphic: PackageGraphic?,
)

private data class TopoPaletteItem(val type: String, val label: String, val graphic: PackageGraphic?)

private data class TopoEdge(val from: String, val to: String)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TopologySimulation(sim: Simulation, store: AppStore, onResult: (Double, String) -> Unit) {
    val cfg = sim.config
    val cs = MochiTheme.colorScheme
    val density = LocalDensity.current
    val kind = cfg.stringOr("kind", "topology")
    val directed = cfg.boolOr("directed", kind == "flowchart")
    val gfxPalette = remember(cs) { graphicPalette(cs) }
    val symbols = remember(sim.id, gfxPalette) { loadSymbolMap(store, cfg.obj("symbols"), gfxPalette) }
    var nodes by remember(sim.id) {
        mutableStateOf((cfg.array("nodes") ?: org.json.JSONArray()).objects().mapIndexed { i, n ->
            val type = n.stringOr("type", "")
            TopoNode(
                id = n.stringOr("id", "n$i"), label = n.stringOr("label", "节点"),
                type = type,
                x = n.numberOrSafe("x", 0.5).toFloat().coerceIn(0.12f, 0.88f),
                y = n.numberOrSafe("y", 0.5).toFloat().coerceIn(0.08f, 0.92f),
                graphic = loadGraphic(store, n.opt("graphic"), gfxPalette) ?: symbols[type],
            )
        })
    }
    var edges by remember(sim.id) {
        mutableStateOf((cfg.array("edges") ?: org.json.JSONArray()).objects().map {
            TopoEdge(it.stringOr("from"), it.stringOr("to"))
        })
    }
    val palette = remember(sim.id, symbols) {
        (cfg.array("palette") ?: org.json.JSONArray()).objects().map {
            val type = it.stringOr("type", "node")
            TopoPaletteItem(type, it.stringOr("label", "节点"), loadGraphic(store, it.opt("graphic"), gfxPalette) ?: symbols[type])
        }
    }
    val diagnosis = cfg.obj("diagnosis")
    val diagnosisAnswer = diagnosis?.stringOrNull("answerComponentId") ?: diagnosis?.stringOrNull("answerNodeId")
    val diagnosisPrompt = diagnosis?.stringOr("prompt", "请点选故障节点") ?: "请点选故障节点"
    var selectedId by remember { mutableStateOf<String?>(null) }
    var diagnosisPick by remember { mutableStateOf<String?>(null) }
    var mode by remember { mutableStateOf("move") }
    var feedback by remember { mutableStateOf<String?>(null) }
    var addCounter by remember { mutableStateOf(1) }
    val latestNodes = rememberUpdatedState(nodes)
    val latestEdges = rememberUpdatedState(edges)
    val latestMode = rememberUpdatedState(mode)
    val latestDiagnosis = rememberUpdatedState(diagnosisAnswer != null)
    val nodeW = with(density) { 116.dp.toPx() }
    val nodeH = with(density) { 54.dp.toPx() }
    val textMeasurer = rememberTextMeasurer()

    fun hit(pos: Offset, w: Float, h: Float): TopoNode? = latestNodes.value.filter { n ->
        abs(pos.x - n.x * w) <= nodeW / 2 && abs(pos.y - n.y * h) <= nodeH / 2
    }.minByOrNull { n -> hypot((pos.x - n.x * w).toDouble(), (pos.y - n.y * h).toDouble()) }

    fun addNode(item: TopoPaletteItem) {
        var id: String
        do { id = "n_${addCounter++}" } while (latestNodes.value.any { it.id == id })
        val n = TopoNode(id, item.label, item.type, 0.5f + ((addCounter % 3) - 1) * 0.14f, 0.5f + ((addCounter % 2) * 0.12f), item.graphic)
        nodes = latestNodes.value + n
        selectedId = id
    }

    Column(Modifier.fillMaxWidth()) {
        if (sim.description.isNotBlank()) {
            Text(sim.description, style = MochiTheme.textStyles.footnote, color = cs.onSurfaceVariant, modifier = Modifier.padding(vertical = 4.dp))
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(if (kind == "flowchart") "流程图仿真" else "拓扑仿真", style = MochiTheme.textStyles.labelLarge, color = cs.onSurfaceVariant)
            Spacer(Modifier.width(8.dp))
            MochiChip("移动", selected = mode == "move", onClick = { mode = "move" })
            Spacer(Modifier.width(6.dp))
            MochiChip("连线", selected = mode == "connect", onClick = { mode = "connect" })
            Spacer(Modifier.weight(1f))
            if (selectedId != null && mode == "move") {
                MochiButton(onClick = {
                    val id = selectedId
                    nodes = nodes.filter { it.id != id }
                    edges = edges.filter { it.from != id && it.to != id }
                    selectedId = null
                }, style = MochiButtonStyle.Text, minHeight = 36.dp) { Text("删除") }
            }
        }
        if (diagnosisAnswer != null) {
            Column(Modifier.fillMaxWidth().padding(top = 4.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("故障点选：", style = MochiTheme.textStyles.labelLarge, color = cs.error)
                    Text(diagnosisPrompt, style = MochiTheme.textStyles.bodyMedium)
                }
                if (diagnosisPick != null) {
                    Text(
                        "已选 ${nodes.firstOrNull { it.id == diagnosisPick }?.label ?: diagnosisPick}",
                        style = MochiTheme.textStyles.footnote, color = cs.primary,
                        modifier = Modifier.padding(top = 2.dp),
                    )
                }
            }
        }
        if (palette.isNotEmpty()) {
            FlowRow(
                Modifier.fillMaxWidth().padding(vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                for (item in palette) {
                    MochiChip("＋ ${item.label}", selected = false, onClick = { addNode(item) })
                }
            }
        }
        Box(Modifier.fillMaxWidth().height(330.dp).simCanvasBackground(cs)) {
            Canvas(
                Modifier.fillMaxWidth().height(330.dp)
                    .pointerInput(Unit) {
                        detectTapGestures { pos ->
                            val n = hit(pos, size.width.toFloat(), size.height.toFloat())
                            if (n != null) {
                                selectedId = n.id
                                if (latestDiagnosis.value) diagnosisPick = n.id
                            } else selectedId = null
                        }
                    }
                    .pointerInput(Unit) {
                        var dragLocal: String? = null
                        var connectLocal: String? = null
                        var lastPos = Offset.Zero
                        detectDragGestures(
                            onDragStart = { start ->
                                val n = hit(start, size.width.toFloat(), size.height.toFloat())
                                if (n != null) {
                                    selectedId = n.id
                                    dragLocal = n.id
                                    if (latestMode.value == "connect") connectLocal = n.id
                                }
                            },
                            onDrag = { change, drag ->
                                if (latestMode.value == "move" && connectLocal == null) {
                                    val id = dragLocal
                                    if (id != null) {
                                        val w = max(size.width.toFloat(), 1f); val h = max(size.height.toFloat(), 1f)
                                        val halfW = nodeW / (2 * w); val halfH = nodeH / (2 * h)
                                        nodes = latestNodes.value.map { n ->
                                            if (n.id == id) n.copy(
                                                x = (n.x + drag.x / w).coerceIn(halfW + 0.01f, 1f - halfW - 0.01f),
                                                y = (n.y + drag.y / h).coerceIn(halfH + 0.01f, 1f - halfH - 0.01f),
                                            ) else n
                                        }
                                    }
                                }
                                lastPos = change.position
                                change.consume()
                            },
                            onDragEnd = {
                                val from = connectLocal
                                if (from != null) {
                                    val to = hit(lastPos, size.width.toFloat(), size.height.toFloat())
                                    if (to != null && to.id != from) {
                                        val e = TopoEdge(from, to.id)
                                        val exists = latestEdges.value.any {
                                            if (directed) it.from == e.from && it.to == e.to
                                            else (it.from == e.from && it.to == e.to) || (it.from == e.to && it.to == e.from)
                                        }
                                        if (!exists) edges = latestEdges.value + e
                                    }
                                }
                                dragLocal = null; connectLocal = null
                            },
                            onDragCancel = { dragLocal = null; connectLocal = null },
                        )
                    },
            ) {
                val w = size.width; val h = size.height
                drawSimCanvasGrid(cs, 24.dp.toPx())
                // 边
                for (e in edges) {
                    val a = nodes.firstOrNull { it.id == e.from } ?: continue
                    val b = nodes.firstOrNull { it.id == e.to } ?: continue
                    var p1 = Offset(a.x * w, a.y * h); var p2 = Offset(b.x * w, b.y * h)
                    val dx = p2.x - p1.x; val dy = p2.y - p1.y
                    val len = max(hypot(dx, dy), 1f)
                    val ux = dx / len; val uy = dy / len
                    // 裁剪到节点矩形外缘：按射线与矩形的交点取最近距离，竖线/斜线也能正确贴边
                    fun edgeTrim(halfW: Float, halfH: Float): Float = min(
                        halfW / max(abs(ux), 1e-4f),
                        halfH / max(abs(uy), 1e-4f),
                    )
                    p1 = Offset(p1.x + ux * edgeTrim(nodeW / 2, nodeH / 2), p1.y + uy * edgeTrim(nodeW / 2, nodeH / 2))
                    p2 = Offset(p2.x - ux * edgeTrim(nodeW / 2, nodeH / 2), p2.y - uy * edgeTrim(nodeW / 2, nodeH / 2))
                    drawSimWire(p1, p2, cs.onSurfaceVariant, 2.8.dp.toPx(), cs.surfaceContainerLowest)
                    if (directed) {
                        val angle = atan2(uy, ux)
                        val arrowLen = 10.dp.toPx(); val spread = 0.42f
                        val a1 = Offset(p2.x - arrowLen * cos(angle - spread), p2.y - arrowLen * sin(angle - spread))
                        val a2 = Offset(p2.x - arrowLen * cos(angle + spread), p2.y - arrowLen * sin(angle + spread))
                        val path = Path().apply {
                            moveTo(p2.x, p2.y); lineTo(a1.x, a1.y); lineTo(a2.x, a2.y); close()
                        }
                        drawPath(path, cs.surfaceContainerLow, style = Stroke(4.dp.toPx()))
                        drawPath(path, cs.onSurfaceVariant)
                    }
                }
                for (n in nodes) {
                    drawTopologyNode(
                        n = n, kind = kind, cx = n.x * w, cy = n.y * h,
                        nodeW = nodeW, nodeH = nodeH, cs = cs, textMeasurer = textMeasurer,
                        selected = n.id == selectedId,
                        fault = diagnosisAnswer != null && n.id == diagnosisPick,
                    )
                }
            }
        }
        FlowRow(
            Modifier.fillMaxWidth().padding(top = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            MochiChip("清空连线", selected = false, onClick = { edges = emptyList() })
            MochiChip("取消选择", selected = false, onClick = { selectedId = null; diagnosisPick = null })
        }
        if (sim.mode != "sandbox") {
            Spacer(Modifier.height(8.dp))
            PrimaryButton("提交本仿真评分", {
                val grade = gradeTopology(nodes, edges, cfg, directed, diagnosisAnswer, diagnosisPick)
                feedback = grade.feedback
                onResult(grade.ratio, grade.feedback)
            }, Modifier.fillMaxWidth())
            if (feedback != null) {
                Text(feedback!!, color = if (feedback!!.startsWith("全部")) cs.primary else cs.error, style = MochiTheme.textStyles.footnote, modifier = Modifier.padding(top = 8.dp))
            }
        } else {
            Text("自由练习模式：可添加节点并自行绘制连接，不计分。", style = MochiTheme.textStyles.footnote, color = cs.onSurfaceVariant, modifier = Modifier.padding(top = 8.dp))
        }
    }
}

private fun gradeTopology(
    nodes: List<TopoNode>,
    edges: List<TopoEdge>,
    cfg: org.json.JSONObject,
    directed: Boolean,
    diagnosisAnswer: String?,
    diagnosisPick: String?,
): SimGrade {
    val target = cfg.obj("target")
    val checks = ArrayList<SimCheck>()
    if (target != null) {
        val expectedEdges = parsePairs(target.array("edges")).map { (a, b) ->
            if (directed) a to b else normalizedPair(a to b)
        }.toSet()
        val actual = edges.map { if (directed) it.from to it.to else normalizedPair(it.from to it.to) }.toSet()
        val edgeCheck = target.stringOr("edgeCheck", "exact")
        if (edgeCheck != "none") {
            val passed = when (edgeCheck) {
                "subset" -> actual.containsAll(expectedEdges)
                else -> actual == expectedEdges
            }
            checks.add(SimCheck("连接关系", passed, if (passed) "" else "目标 ${expectedEdges.size} 条，当前 ${actual.size} 条"))
        }
        val nodeTypes = target.obj("nodeTypes")
        if (nodeTypes != null) {
            for (key in nodeTypes.keys()) {
                val expectedType = nodeTypes.optString(key)
                val n = nodes.firstOrNull { it.id == key }
                checks.add(SimCheck("节点 $key 类型", n?.type == expectedType, if (n == null) "缺少节点" else ""))
            }
        }
    }
    if (diagnosisAnswer != null) {
        checks.add(SimCheck("故障点选", diagnosisPick == diagnosisAnswer, if (diagnosisPick == null) "未选择" else ""))
    }
    return gradeChecks(checks)
}

private fun org.json.JSONObject.numberOrSafe(key: String, default: Double): Double =
    if (has(key) && !isNull(key)) optDouble(key, default).let { if (it.isNaN()) default else it } else default


private fun DrawScope.drawTopologyNode(
    n: TopoNode, kind: String, cx: Float, cy: Float, nodeW: Float, nodeH: Float,
    cs: ui.feice.mochi.theme.MochiColorScheme, textMeasurer: androidx.compose.ui.text.TextMeasurer,
    selected: Boolean, fault: Boolean,
) {
    val ink = if (fault) cs.error else cs.onSurface
    val accent = if (fault) cs.error else cs.primary
    val states = buildSet {
        if (selected) add("selected")
        if (fault) add("fault")
    }

    if (kind == "flowchart") {
        val w = 92.dp.toPx()
        val h = 40.dp.toPx()
        val bounds = androidx.compose.ui.geometry.Rect(cx - w / 2, cy - h / 2, cx + w / 2, cy + h / 2)
        if (n.graphic != null) {
            drawGraphic(n.graphic, bounds, cs, textMeasurer, states = states, fault = fault)
        } else {
            drawGraphicPlaceholder(bounds, n.label, cs, textMeasurer, fault = fault)
        }
        val layout = textMeasurer.measure(
            n.label, TextStyle(color = ink, fontSize = 11.sp, fontWeight = FontWeight.Medium),
            constraints = Constraints(maxWidth = (w - 10.dp.toPx()).toInt()), maxLines = 2,
        )
        drawText(layout, topLeft = Offset(cx - layout.size.width / 2f, cy - layout.size.height / 2f))
        return
    }

    // 网络设备：选中或故障时给一块浅底；图标本身由学习包提供
    if (selected || fault) {
        drawRoundRect(
            color = if (fault) cs.errorContainer else cs.primaryContainer.copy(alpha = 0.35f),
            topLeft = Offset(cx - nodeW / 2, cy - nodeH / 2),
            size = Size(nodeW, nodeH), cornerRadius = CornerRadius(14.dp.toPx()),
        )
        drawRoundRect(
            color = accent, topLeft = Offset(cx - nodeW / 2, cy - nodeH / 2),
            size = Size(nodeW, nodeH), cornerRadius = CornerRadius(14.dp.toPx()),
            style = Stroke(1.5.dp.toPx()),
        )
    }
    val iconBounds = androidx.compose.ui.geometry.Rect(
        cx - 33.dp.toPx(), cy - 30.dp.toPx(), cx + 33.dp.toPx(), cy + 8.dp.toPx(),
    )
    if (n.graphic != null) {
        drawGraphic(n.graphic, iconBounds, cs, textMeasurer, states = states, fault = fault)
    } else {
        drawGraphicPlaceholder(iconBounds, n.type.ifBlank { "?" }, cs, textMeasurer, fault = fault)
    }
    val labelLayout = textMeasurer.measure(
        n.label, TextStyle(color = ink, fontSize = 11.sp, fontWeight = FontWeight.Medium),
        constraints = Constraints(maxWidth = (nodeW - 6.dp.toPx()).toInt()), maxLines = 1,
    )
    drawText(labelLayout, topLeft = Offset(cx - labelLayout.size.width / 2f, cy + 12.dp.toPx()))
}
