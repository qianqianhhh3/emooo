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
import androidx.compose.foundation.layout.size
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
import androidx.compose.ui.graphics.PathEffect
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
import com.qian.emooo.data.jsonValue
import com.qian.emooo.data.numberOr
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
import ui.feice.mochi.basic.MochiSlider
import ui.feice.mochi.basic.MochiSwitch
import ui.feice.mochi.basic.Text
import ui.feice.mochi.theme.MochiTheme
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.sin
import kotlin.math.PI

private data class CircuitNodeUi(
    val id: String,
    val type: String,
    val label: String,
    val x: Float,
    val y: Float,
    val value: Double,
    val closed: Boolean,
    val fault: String?,
    val adjustable: Boolean,
    val minValue: Double,
    val maxValue: Double,
    val graphic: PackageGraphic?,
)

private data class PaletteItem(
    val type: String,
    val label: String,
    val value: Double,
    val closed: Boolean,
    val adjustable: Boolean,
    val minValue: Double,
    val maxValue: Double,
    val graphic: PackageGraphic?,
)

private data class ExpectedMeasurement(val componentId: String, val property: String, val value: Double, val tolerance: Double)

private fun typeLabel(type: String): String = when (type) {
    "battery", "source" -> "电源"
    "resistor" -> "电阻"
    "lamp" -> "灯泡"
    "motor" -> "电机"
    "switch" -> "开关"
    "voltmeter" -> "电压表"
    "ammeter" -> "电流表"
    "fuse" -> "保险丝"
    else -> type
}

private fun valueText(n: CircuitNodeUi, reading: CircuitPortReading?): String = when (n.type) {
    "battery", "source" -> "${trim(n.value)} V"
    "resistor" -> "${trim(n.value)} Ω"
    "lamp", "motor" -> "${trim(n.value)} Ω"
    "switch" -> if (n.closed) "闭合" else "断开"
    "voltmeter" -> reading?.display ?: "—"
    "ammeter" -> reading?.display ?: "—"
    "fuse" -> if (n.value > 0) "正常" else "熔断"
    else -> reading?.display ?: ""
}

private fun trim(v: Double): String = if (v == v.toLong().toDouble()) v.toLong().toString() else "%.2f".format(v)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CircuitSimulation(sim: Simulation, store: AppStore, onResult: (Double, String) -> Unit) {
    val cfg = sim.config
    val cs = MochiTheme.colorScheme
    val density = LocalDensity.current
    val palette = remember(cs) { graphicPalette(cs) }
    val symbols = remember(sim.id, palette) { loadSymbolMap(store, cfg.obj("symbols"), palette) }
    val initialNodes = remember(sim.id, symbols) {
        parseCircuitNodes(cfg, store, symbols, palette)
    }
    val paletteItems = remember(sim.id, symbols) { parsePalette(cfg, store, symbols, palette) }
    var nodes by remember(sim.id) { mutableStateOf(initialNodes) }
    var wires by remember(sim.id) { mutableStateOf(parsePairs(cfg.array("wires"))) }
    var selectedId by remember { mutableStateOf<String?>(null) }
    var diagnosisPick by remember { mutableStateOf<String?>(null) }
    var submittedFeedback by remember { mutableStateOf<String?>(null) }
    var addCounter by remember { mutableStateOf(1) }
    val diagnosis = cfg.obj("diagnosis")
    val diagnosisAnswer = diagnosis?.stringOrOrNull("answerComponentId")
    val diagnosisPrompt = diagnosis?.stringOr("prompt", "请点选故障元件") ?: "请点选故障元件"
    val diagnosisMode = diagnosisAnswer != null
    val target = cfg.obj("target")
    val targetWires = remember(sim.id) { parsePairs(target?.array("wires")) }
    val wireCheck = target?.stringOr("wireCheck", if (targetWires.isNotEmpty()) "exact" else "none") ?: "none"
    val measurements = remember(sim.id) { parseMeasurements(target) }
    val switchChecks = remember(sim.id) { parseSwitchChecks(target) }
    val solution = remember(nodes, wires) { CircuitSolver.solve(nodes.map { it.toElement() }, wires) }
    val waveform = cfg.obj("waveform")
    val waveTargetShape = waveform?.stringOr("shape", "sine") ?: "sine"
    val waveTargetAmp = waveform?.numberOr("amplitude", 5.0) ?: 5.0
    val waveTargetFreq = waveform?.numberOr("frequency", 20.0) ?: 20.0
    val waveAmpMax = (waveform?.numberOr("amplitudeMax", 10.0) ?: 10.0).coerceAtLeast(waveTargetAmp)
    val waveFreqMax = (waveform?.numberOr("frequencyMax", 50.0) ?: 50.0).coerceAtLeast(waveTargetFreq)
    val waveAmpTol = waveform?.numberOr("amplitudeTolerance", 0.2) ?: 0.2
    val waveFreqTol = waveform?.numberOr("frequencyTolerance", 1.0) ?: 1.0
    var waveShape by remember(sim.id) { mutableStateOf("sine") }
    var waveAmp by remember(sim.id) { mutableStateOf(waveAmpMax / 2.0) }
    var waveFreq by remember(sim.id) { mutableStateOf(waveFreqMax / 4.0) }
    val wavePrompt = waveform?.stringOr("prompt", "调节参数，使你的波形与参考波形重合") ?: "调节参数，使你的波形与参考波形重合"

    val nodeWidthDp = 116.dp
    val nodeHeightDp = 68.dp
    val portHitPx = with(density) { 26.dp.toPx() }
    val nodeW = with(density) { nodeWidthDp.toPx() }
    val nodeH = with(density) { nodeHeightDp.toPx() }
    val wireHitPx = with(density) { 16.dp.toPx() }
    val wireStubPx = with(density) { 16.dp.toPx() }
    val textMeasurer = rememberTextMeasurer()

    val latestNodes = rememberUpdatedState(nodes)
    val latestWires = rememberUpdatedState(wires)
    val latestDiagnosisMode = rememberUpdatedState(diagnosisMode)
    var draftStart by remember { mutableStateOf<String?>(null) }
    var draftEnd by remember { mutableStateOf<Offset?>(null) }

    fun updateNode(id: String, transform: (CircuitNodeUi) -> CircuitNodeUi) {
        nodes = nodes.map { if (it.id == id) transform(it) else it }
    }

    fun portOf(n: CircuitNodeUi, terminal: String, w: Float, h: Float): Offset {
        val cx = n.x * w; val cy = n.y * h
        return if (terminal == "a") Offset(cx - nodeW / 2, cy) else Offset(cx + nodeW / 2, cy)
    }

    fun hitNode(pos: Offset, w: Float, h: Float, list: List<CircuitNodeUi> = latestNodes.value): CircuitNodeUi? =
        list.filter { n ->
            abs(pos.x - n.x * w) <= nodeW / 2 && abs(pos.y - n.y * h) <= nodeH / 2
        }.minByOrNull { n -> hypot((pos.x - n.x * w).toDouble(), (pos.y - n.y * h).toDouble()) }

    fun hitPort(pos: Offset, w: Float, h: Float, list: List<CircuitNodeUi> = latestNodes.value): String? {
        var best: String? = null
        var bestDist = portHitPx
        for (n in list) {
            for (t in listOf("a", "b")) {
                val p = portOf(n, t, w, h)
                val d = hypot((pos.x - p.x).toDouble(), (pos.y - p.y).toDouble()).toFloat()
                if (d < bestDist) { bestDist = d; best = "${n.id}.$t" }
            }
        }
        return best
    }

    fun portByRef(ref: String, w: Float, h: Float, list: List<CircuitNodeUi>): Offset? {
        val id = ref.substringBeforeLast('.', "")
        val t = ref.substringAfterLast('.', "")
        val n = list.firstOrNull { it.id == id } ?: return null
        return if (t == "a" || t == "b") portOf(n, t, w, h) else null
    }

    fun wireRoute(refA: String, refB: String, w: Float, h: Float, list: List<CircuitNodeUi>): List<Offset>? {
        val a = portByRef(refA, w, h, list) ?: return null
        val b = portByRef(refB, w, h, list) ?: return null
        if (abs(a.y - b.y) < 0.5f) return listOf(a, b)
        val sideA = if (refA.substringAfterLast('.') == "a") -1f else 1f
        val sideB = if (refB.substringAfterLast('.') == "a") -1f else 1f
        val sa = Offset(a.x + sideA * wireStubPx, a.y)
        val sb = Offset(b.x + sideB * wireStubPx, b.y)
        val midY = (a.y + b.y) / 2f
        return listOf(a, sa, Offset(sa.x, midY), Offset(sb.x, midY), sb, b)
    }

    fun nearestWire(pos: Offset, w: Float, h: Float, list: List<CircuitNodeUi>, ws: List<Pair<String, String>>): Int {
        var best = -1; var bestDist = wireHitPx
        for ((idx, wire) in ws.withIndex()) {
            val route = wireRoute(wire.first, wire.second, w, h, list) ?: continue
            var d = Float.MAX_VALUE
            for (i in 0 until route.lastIndex) d = minOf(d, distancePointSegment(pos, route[i], route[i + 1]))
            if (d < bestDist) { bestDist = d; best = idx }
        }
        return best
    }

    fun addPalette(item: PaletteItem) {
        var id: String
        do { id = "${item.type.take(2)}_${addCounter++}" } while (nodes.any { it.id == id })
        val offset = (nodes.size % 3 - 1) * 0.16f
        val n = CircuitNodeUi(
            id = id, type = item.type, label = item.label, x = (0.5f + offset).coerceIn(0.18f, 0.82f), y = 0.5f,
            value = item.value, closed = item.closed, fault = null, adjustable = item.adjustable,
            minValue = item.minValue, maxValue = item.maxValue, graphic = item.graphic,
        )
        nodes = nodes + n
        selectedId = id
    }

    Column(Modifier.fillMaxWidth()) {
        val desc = sim.description
        if (desc.isNotBlank()) {
            Text(desc, color = cs.onSurfaceVariant, style = MochiTheme.textStyles.footnote, modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp))
        }
        if (diagnosisMode) {
            Column(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("故障诊断：", style = MochiTheme.textStyles.labelLarge, color = cs.error)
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
        if (paletteItems.isNotEmpty()) {
            FlowRow(
                Modifier.fillMaxWidth().padding(vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                for (p in paletteItems) {
                    MochiChip(label = "＋ ${p.label}", selected = false, onClick = { addPalette(p) })
                }
            }
        }
        Box(
            Modifier.fillMaxWidth().height(330.dp).simCanvasBackground(cs),
        ) {
            Canvas(
                modifier = Modifier.fillMaxWidth().height(330.dp)
                    .pointerInput(Unit) {
                        detectTapGestures { pos ->
                            val n = hitNode(pos, size.width.toFloat(), size.height.toFloat())
                            if (n != null) {
                                selectedId = n.id
                                if (latestDiagnosisMode.value) {
                                    diagnosisPick = n.id
                                } else if (n.type == "switch") {
                                    updateNode(n.id) { it.copy(closed = !it.closed) }
                                }
                            } else {
                                val idx = nearestWire(pos, size.width.toFloat(), size.height.toFloat(), latestNodes.value, latestWires.value)
                                if (idx >= 0) {
                                    wires = latestWires.value.filterIndexed { i, _ -> i != idx }
                                    draftStart = null; draftEnd = null
                                } else {
                                    selectedId = null
                                }
                            }
                        }
                    }
                    .pointerInput(Unit) {
                        detectDragGestures(
                            onDragStart = { start ->
                                val w = size.width.toFloat(); val h = size.height.toFloat()
                                val port = hitPort(start, w, h)
                                if (port != null) {
                                    draftStart = port
                                    draftEnd = start
                                    selectedId = port.substringBeforeLast('.')
                                } else {
                                    val n = hitNode(start, w, h)
                                    if (n != null) {
                                        selectedId = n.id
                                        draftStart = null; draftEnd = null
                                    }
                                }
                            },
                            onDrag = { change, drag ->
                                val w = size.width.toFloat(); val h = size.height.toFloat()
                                val from = draftStart
                                if (from != null) {
                                    draftEnd = change.position
                                } else {
                                    val id = selectedId
                                    if (id != null) {
                                        val halfW = nodeW / (2 * max(w, 1f)); val halfH = nodeH / (2 * max(h, 1f))
                                        updateNode(id) { n ->
                                            n.copy(
                                                x = (n.x + drag.x / max(w, 1f)).coerceIn(halfW + 0.005f, 1f - halfW - 0.005f),
                                                y = (n.y + drag.y / max(h, 1f)).coerceIn(halfH + 0.01f, 1f - halfH - 0.01f),
                                            )
                                        }
                                    }
                                }
                                change.consume()
                            },
                            onDragEnd = {
                                val w = size.width.toFloat(); val h = size.height.toFloat()
                                val from = draftStart
                                if (from != null) {
                                    val end = draftEnd
                                    val targetPort = if (end != null) hitPort(end, w, h) else null
                                    if (targetPort != null && targetPort != from) {
                                        val pair = if (from <= targetPort) from to targetPort else targetPort to from
                                        if (pair !in latestWires.value) wires = latestWires.value + pair
                                    }
                                }
                                draftStart = null; draftEnd = null
                            },
                            onDragCancel = { draftStart = null; draftEnd = null },
                        )
                    },
            ) {
                val w = size.width; val h = size.height
                // 网格在最底层，导线压在上面并带底色描边
                drawSimCanvasGrid(cs, 24.dp.toPx())
                for (wire in wires) {
                    val route = wireRoute(wire.first, wire.second, w, h, nodes) ?: continue
                    drawSimPolylineWire(
                        points = route,
                        color = if (solution.error == null) cs.onSurfaceVariant else cs.error,
                        width = 3.2.dp.toPx(), halo = cs.surfaceContainerLowest,
                        corner = 10.dp.toPx(),
                    )
                }
                if (draftStart != null && draftEnd != null) {
                    val a = portByRef(draftStart!!, w, h, nodes)
                    if (a != null) {
                        drawSimWire(
                            from = a, to = draftEnd!!,
                            color = cs.primary.copy(alpha = 0.75f),
                            width = 2.5.dp.toPx(), halo = cs.surfaceContainerLowest,
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 10f)),
                        )
                    }
                }
                for (n in nodes) {
                    val cx = n.x * w; val cy = n.y * h
                    drawSchematicNode(
                        n = n, cx = cx, cy = cy, nodeW = nodeW, nodeH = nodeH,
                        cs = cs, textMeasurer = textMeasurer,
                        selected = n.id == selectedId,
                        fault = diagnosisMode && n.id == diagnosisPick,
                        reading = solution.readings[n.id],
                    )
                    // 端点
                    for (t in listOf("a", "b")) {
                        val p = portOf(n, t, w, h)
                        val active = draftStart == "${n.id}.$t"
                        drawCircle(if (active) cs.tertiary else cs.primary, radius = 4.dp.toPx(), center = p)
                        drawCircle(cs.surface, radius = 1.8.dp.toPx(), center = p)
                    }
                }
            }
        }
        if (solution.error != null) {
            Text("⚠ ${solution.error}", color = cs.error, style = MochiTheme.textStyles.footnote, modifier = Modifier.padding(top = 6.dp))
        } else {
            Text(
                "拖动元件调整位置，拖拽端点连线，点击导线可删除。",
                color = cs.onSurfaceVariant, style = MochiTheme.textStyles.footnote, modifier = Modifier.padding(top = 6.dp),
            )
        }
        FlowRow(
            Modifier.fillMaxWidth().padding(top = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            MochiChip("撤回导线", selected = false, onClick = { if (wires.isNotEmpty()) wires = wires.dropLast(1) })
            MochiChip("清空导线", selected = false, onClick = { wires = emptyList() })
            MochiChip("取消选择", selected = false, onClick = { selectedId = null; diagnosisPick = null })
        }

        val selected = nodes.firstOrNull { it.id == selectedId }
        if (selected != null) {
            Spacer(Modifier.height(4.dp))
            Column(
                Modifier.fillMaxWidth().background(cs.surfaceContainerLow, ui.feice.mochi.shape.MochiRoundedRectangle(18.dp)).padding(12.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("${selected.label.ifBlank { typeLabel(selected.type) }}", style = MochiTheme.textStyles.titleMedium)
                    Spacer(Modifier.width(8.dp))
                    Text(typeLabel(selected.type), color = cs.onSurfaceVariant, style = MochiTheme.textStyles.footnote)
                    Spacer(Modifier.weight(1f))
                    if (selected.type == "switch") {
                        Text(if (selected.closed) "闭合" else "断开", style = MochiTheme.textStyles.footnote)
                        Spacer(Modifier.width(8.dp))
                        MochiSwitch(checked = selected.closed, onCheckedChange = { checked ->
                            updateNode(selected.id) { it.copy(closed = checked) }
                        })
                    }
                }
                if (selected.adjustable) {
                    val lo = selected.minValue.toFloat().let { if (it == 0f && selected.maxValue == 0.0) 0f else it }
                    val hi = selected.maxValue.toFloat().let { if (it == 0f) max(selected.value.toFloat() * 2f, 1f) else it }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        MochiSlider(
                            value = selected.value.toFloat().coerceIn(lo, hi),
                            onValueChange = { v -> updateNode(selected.id) { it.copy(value = v.toDouble()) } },
                            valueRange = lo..hi,
                            modifier = Modifier.weight(1f),
                        )
                        Spacer(Modifier.width(10.dp))
                        Text("${trim(selected.value)}${if (selected.type == "battery" || selected.type == "source") " V" else " Ω"}", style = MochiTheme.textStyles.labelLarge)
                    }
                }
                val reading = solution.readings[selected.id]
                if (reading != null) {
                    Text(reading.display, color = cs.onSurfaceVariant, style = MochiTheme.textStyles.footnote, modifier = Modifier.padding(top = 4.dp))
                }
            }
        }

        if (waveform != null) {
            Spacer(Modifier.height(10.dp))
            Text("波形确认", style = MochiTheme.textStyles.titleMedium)
            Text(wavePrompt, style = MochiTheme.textStyles.footnote, color = cs.onSurfaceVariant, modifier = Modifier.padding(bottom = 6.dp))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(Modifier.size(12.dp).background(cs.onSurfaceVariant.copy(alpha = 0.35f), ui.feice.mochi.shape.MochiCapsule))
                Text("参考", style = MochiTheme.textStyles.footnote, color = cs.onSurfaceVariant)
                Spacer(Modifier.width(8.dp))
                Box(Modifier.size(12.dp).background(cs.primary, ui.feice.mochi.shape.MochiCapsule))
                Text("你的设置", style = MochiTheme.textStyles.footnote, color = cs.onSurfaceVariant)
            }
            Canvas(
                Modifier.fillMaxWidth().height(150.dp).padding(top = 4.dp).simCanvasBackground(cs, 16.dp),
            ) {
                val w = size.width; val h = size.height
                val pad = 12.dp.toPx()
                // 网格
                for (i in 0..4) {
                    val x = pad + (w - pad * 2) * i / 4f
                    val y = pad + (h - pad * 2) * i / 4f
                    drawLine(cs.outlineVariant.copy(alpha = 0.35f), Offset(x, pad), Offset(x, h - pad), 1.dp.toPx())
                    drawLine(cs.outlineVariant.copy(alpha = 0.35f), Offset(pad, y), Offset(w - pad, y), 1.dp.toPx())
                }
                fun drawTrace(shape: String, amp: Double, freq: Double, color: Color, width: Float) {
                    val path = Path()
                    val steps = 240
                    val midY = h / 2f
                    val ampPx = (h / 2f - pad) * (amp / waveAmpMax).toFloat()
                    val cycles = (freq / waveFreqMax) * 4.0
                    for (i in 0..steps) {
                        val t = i.toFloat() / steps
                        val phase = (t * cycles * 2 * PI).toFloat()
                        val v = when (shape) {
                            "square" -> if (sin(phase) >= 0) 1f else -1f
                            "triangle" -> (2.0 / PI * kotlin.math.asin(sin(phase).toDouble())).toFloat()
                            else -> sin(phase)
                        }
                        val x = pad + (w - pad * 2) * t
                        val y = midY - v * ampPx
                        if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                    }
                    drawPath(path, color, style = Stroke(width))
                }
                drawTrace(waveTargetShape, waveTargetAmp, waveTargetFreq, cs.onSurfaceVariant.copy(alpha = 0.4f), 2.dp.toPx())
                drawTrace(waveShape, waveAmp, waveFreq, cs.primary, 3.dp.toPx())
            }
            FlowRow(
                Modifier.padding(top = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                for ((shape, label) in listOf("sine" to "正弦", "square" to "方波", "triangle" to "三角")) {
                    ui.feice.mochi.basic.MochiChip(label = label, selected = waveShape == shape, onClick = { waveShape = shape })
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("振幅", style = MochiTheme.textStyles.labelLarge, modifier = Modifier.width(40.dp))
                MochiSlider(
                    value = waveAmp.toFloat().coerceIn(0f, waveAmpMax.toFloat()),
                    onValueChange = { waveAmp = it.toDouble() },
                    valueRange = 0f..waveAmpMax.toFloat(), modifier = Modifier.weight(1f),
                )
                Text("%.1f".format(waveAmp), style = MochiTheme.textStyles.footnote, modifier = Modifier.width(44.dp))
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("频率", style = MochiTheme.textStyles.labelLarge, modifier = Modifier.width(40.dp))
                MochiSlider(
                    value = waveFreq.toFloat().coerceIn(0f, waveFreqMax.toFloat()),
                    onValueChange = { waveFreq = it.toDouble() },
                    valueRange = 0f..waveFreqMax.toFloat(), modifier = Modifier.weight(1f),
                )
                Text("%.1f".format(waveFreq), style = MochiTheme.textStyles.footnote, modifier = Modifier.width(44.dp))
            }
        }

        if (sim.mode != "sandbox") {
            Spacer(Modifier.height(10.dp))
            PrimaryButton(
                text = if (submittedFeedback == null) "提交本仿真评分" else "重新提交",
                onClick = {
                    val grade = gradeCircuit(
                        nodes, wires, solution, targetWires, wireCheck, measurements, switchChecks,
                        diagnosisAnswer, diagnosisPick, diagnosisMode,
                        if (waveform != null) WaveAnswer(waveShape, waveAmp, waveFreq, waveTargetShape, waveTargetAmp, waveTargetFreq, waveAmpTol, waveFreqTol) else null,
                    )
                    submittedFeedback = grade.feedback
                    onResult(grade.ratio, grade.feedback)
                },
                modifier = Modifier.fillMaxWidth(),
            )
            if (submittedFeedback != null) {
                Text(
                    submittedFeedback!!,
                    modifier = Modifier.padding(top = 8.dp, start = 4.dp, end = 4.dp),
                    style = MochiTheme.textStyles.footnote,
                    color = if (submittedFeedback!!.startsWith("全部")) cs.primary else cs.error,
                )
            }
        } else {
            Text("自由练习模式：可任意添加元件、连线和调节参数，不计分。", color = cs.onSurfaceVariant, style = MochiTheme.textStyles.footnote, modifier = Modifier.padding(top = 8.dp))
        }
    }
}

private fun CircuitNodeUi.toElement() = CircuitElement(
    id = id, type = type, label = label, value = value, closed = closed, fault = fault,
    adjustable = adjustable, minValue = minValue, maxValue = maxValue,
)

private fun parseCircuitNodes(cfg: org.json.JSONObject, store: AppStore, symbols: Map<String, PackageGraphic>, palette: Map<String, String>): List<CircuitNodeUi> {
    val inject = cfg.obj("diagnosis")?.obj("inject")
    val injectId = inject?.stringOr("componentId")
    val injectType = inject?.stringOr("type") ?: ""
    return (cfg.array("components") ?: org.json.JSONArray()).objects().mapIndexed { idx, o ->
        val id = o.stringOr("id").ifBlank { "c$idx" }
        val type = o.stringOr("type", "resistor")
        CircuitNodeUi(
            id = id, type = type, label = o.stringOr("label", ""),
            x = o.numberOr("x", 0.5).toFloat().coerceIn(0.16f, 0.84f),
            y = o.numberOr("y", 0.5).toFloat().coerceIn(0.10f, 0.90f),
            value = o.numberOr("value", 0.0),
            closed = o.boolOr("closed", false),
            fault = if (injectId == id && injectType.isNotBlank()) injectType else o.stringOrOrNull("fault"),
            adjustable = o.boolOr("adjustable", false),
            minValue = o.numberOr("min", 0.0),
            maxValue = o.numberOr("max", 0.0),
            graphic = loadGraphic(store, o.opt("graphic"), palette) ?: symbols[type],
        )
    }
}

private fun parsePalette(cfg: org.json.JSONObject, store: AppStore, symbols: Map<String, PackageGraphic>, palette: Map<String, String>): List<PaletteItem> =
    (cfg.array("palette") ?: org.json.JSONArray()).objects().map {
        val type = it.stringOr("type", "resistor")
        PaletteItem(
            type = type, label = it.stringOr("label", "元件"),
            value = it.numberOr("value", 0.0), closed = it.boolOr("closed", false),
            adjustable = it.boolOr("adjustable", false),
            minValue = it.numberOr("min", 0.0), maxValue = it.numberOr("max", 0.0),
            graphic = loadGraphic(store, it.opt("graphic"), palette) ?: symbols[type],
        )
    }

private fun parseMeasurements(target: org.json.JSONObject?): List<ExpectedMeasurement> =
    (target?.array("measurements") ?: org.json.JSONArray()).objects().map {
        ExpectedMeasurement(
            it.stringOr("componentId"), it.stringOr("property", "voltage"),
            it.numberOr("value", 0.0), it.numberOr("tolerance", 1e-6),
        )
    }

private fun parseSwitchChecks(target: org.json.JSONObject?): List<Pair<String, Boolean>> =
    (target?.array("switches") ?: org.json.JSONArray()).objects().map {
        it.stringOr("componentId") to it.boolOr("closed", true)
    }

private fun gradeCircuit(
    nodes: List<CircuitNodeUi>,
    wires: List<Pair<String, String>>,
    solution: CircuitSolution,
    targetWires: List<Pair<String, String>>,
    wireCheck: String,
    measurements: List<ExpectedMeasurement>,
    switchChecks: List<Pair<String, Boolean>>,
    diagnosisAnswer: String?,
    diagnosisPick: String?,
    diagnosisMode: Boolean,
    waveAnswer: WaveAnswer?,
): SimGrade {
    val checks = ArrayList<SimCheck>()
    if (wireCheck != "none") {
        val actual = wires.map { normalizedPair(it) }.toSet()
        val expected = targetWires.map { normalizedPair(it) }.toSet()
        val passed = when (wireCheck) {
            "subset" -> actual.containsAll(expected)
            else -> actual == expected
        }
        checks.add(SimCheck("接线", passed, if (passed) "" else "需要 ${expected.size} 根导线，实际 ${actual.size} 根"))
    }
    for (m in measurements) {
        val r = solution.readings[m.componentId]
        val actual = when (m.property) {
            "voltage" -> r?.voltage
            "current" -> r?.current
            "resistance" -> r?.resistance
            else -> null
        }
        val passed = actual != null && !actual.isNaN() && abs(actual - m.value) <= m.tolerance + 1e-9
        checks.add(SimCheck("${m.componentId} ${m.property}", passed, if (passed) "" else "目标 ${trim(m.value)}，当前 ${actual?.let { trim(it) } ?: "—"}"))
    }
    for ((id, closed) in switchChecks) {
        val n = nodes.firstOrNull { it.id == id }
        checks.add(SimCheck("开关 $id", n?.closed == closed))
    }
    if (diagnosisMode) {
        checks.add(SimCheck("故障点选", diagnosisPick != null && diagnosisPick == diagnosisAnswer, if (diagnosisPick == null) "未选择" else ""))
    }
    if (waveAnswer != null) {
        checks.add(SimCheck("波形形状", waveAnswer.userShape == waveAnswer.targetShape))
        checks.add(SimCheck("波形振幅", abs(waveAnswer.userAmp - waveAnswer.targetAmp) <= waveAnswer.ampTolerance + 1e-9))
        checks.add(SimCheck("波形频率", abs(waveAnswer.userFreq - waveAnswer.targetFreq) <= waveAnswer.freqTolerance + 1e-9))
    }
    return gradeChecks(checks)
}

private fun distancePointSegment(p: Offset, a: Offset, b: Offset): Float {
    val dx = b.x - a.x; val dy = b.y - a.y
    val len2 = dx * dx + dy * dy
    if (len2 == 0f) return hypot((p.x - a.x).toDouble(), (p.y - a.y).toDouble()).toFloat()
    val t = (((p.x - a.x) * dx + (p.y - a.y) * dy) / len2).coerceIn(0f, 1f)
    val proj = Offset(a.x + t * dx, a.y + t * dy)
    return hypot((p.x - proj.x).toDouble(), (p.y - proj.y).toDouble()).toFloat()
}

private fun org.json.JSONObject.stringOrOrNull(key: String): String? = stringOrNull(key)


private data class WaveAnswer(
    val userShape: String, val userAmp: Double, val userFreq: Double,
    val targetShape: String, val targetAmp: Double, val targetFreq: Double,
    val ampTolerance: Double, val freqTolerance: Double,
)


/** 符号由学习包提供；这里只负责等比缩放绘制，缺图形时画中性占位框。 */
private fun DrawScope.drawSchematicNode(
    n: CircuitNodeUi, cx: Float, cy: Float, nodeW: Float, nodeH: Float,
    cs: ui.feice.mochi.theme.MochiColorScheme, textMeasurer: androidx.compose.ui.text.TextMeasurer,
    selected: Boolean, fault: Boolean, reading: CircuitPortReading?,
) {
    val left = cx - nodeW / 2; val top = cy - nodeH / 2
    val ink = if (fault) cs.error else cs.onSurface
    val secondary = if (fault) cs.error else cs.onSurfaceVariant
    if (selected || fault) {
        drawRoundRect(
            color = if (fault) cs.errorContainer else cs.primaryContainer.copy(alpha = 0.5f),
            topLeft = Offset(left + 2.dp.toPx(), top + 2.dp.toPx()),
            size = Size(nodeW - 4.dp.toPx(), nodeH - 4.dp.toPx()),
            cornerRadius = CornerRadius(12.dp.toPx()),
        )
        drawRoundRect(
            color = if (fault) cs.error else cs.primary,
            topLeft = Offset(left + 2.dp.toPx(), top + 2.dp.toPx()),
            size = Size(nodeW - 4.dp.toPx(), nodeH - 4.dp.toPx()),
            cornerRadius = CornerRadius(12.dp.toPx()),
            style = Stroke(1.5.dp.toPx()),
        )
    }

    // 位号（上）与数值/读数（下）
    val refLayout = textMeasurer.measure(
        n.label.ifBlank { typeLabel(n.type) },
        TextStyle(color = secondary, fontSize = 10.sp, fontWeight = FontWeight.Medium),
        constraints = Constraints(maxWidth = (nodeW - 12.dp.toPx()).toInt()), maxLines = 1,
    )
    drawText(refLayout, topLeft = Offset(cx - refLayout.size.width / 2f, top + 3.dp.toPx()))
    val valueLayout = textMeasurer.measure(
        valueText(n, reading),
        TextStyle(color = secondary, fontSize = 11.sp),
        constraints = Constraints(maxWidth = (nodeW - 10.dp.toPx()).toInt()), maxLines = 1,
    )
    drawText(valueLayout, topLeft = Offset(cx - valueLayout.size.width / 2f, top + nodeH - 14.dp.toPx()))

    val symbolBounds = androidx.compose.ui.geometry.Rect(
        left = left + 4.dp.toPx(), top = top + 16.dp.toPx(),
        right = left + nodeW - 4.dp.toPx(), bottom = top + nodeH - 16.dp.toPx(),
    )
    val states = buildSet {
        if (fault) add("fault")
        if (selected) add("selected")
        if (n.type == "switch") add(if (n.closed) "closed" else "open")
    }
    val graphic = n.graphic
    if (graphic != null) {
        drawGraphic(graphic, symbolBounds, cs, textMeasurer, states = states, fault = fault)
    } else {
        drawGraphicPlaceholder(symbolBounds, typeLabel(n.type), cs, textMeasurer, fault = fault)
    }
    // 两端引线（从端口到符号）
    val stroke = 2.dp.toPx()
    drawLine(secondary, Offset(left, cy), Offset(left + 6.dp.toPx(), cy), stroke)
    drawLine(secondary, Offset(left + nodeW - 6.dp.toPx(), cy), Offset(left + nodeW, cy), stroke)
}
