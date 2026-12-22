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
import com.qian.emooo.data.AppStore
import com.qian.emooo.data.array
import com.qian.emooo.data.boolOr
import com.qian.emooo.data.numberOr
import com.qian.emooo.data.obj
import com.qian.emooo.data.objects
import com.qian.emooo.data.stringOr
import com.qian.emooo.model.Simulation
import com.qian.emooo.data.intOr
import com.qian.emooo.ui.PrimaryButton
import ui.feice.mochi.basic.MochiButton
import ui.feice.mochi.basic.MochiButtonStyle
import ui.feice.mochi.basic.MochiChip
import ui.feice.mochi.basic.MochiSlider
import ui.feice.mochi.basic.Text
import ui.feice.mochi.theme.MochiTheme
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max

private data class LabPort(val id: String, val label: String, val x: Float, val y: Float)
private data class LabParam(val key: String, val label: String, val value: Double, val adjustable: Boolean, val minValue: Double, val maxValue: Double)
private data class LabItem(val id: String, val label: String, val type: String, val x: Float, val y: Float, val ports: List<LabPort>, val params: List<LabParam>, val graphic: PackageGraphic? = null)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LabSimulation(sim: Simulation, store: AppStore, onResult: (Double, String) -> Unit) {
    val cfg = sim.config
    val cs = MochiTheme.colorScheme
    val density = LocalDensity.current
    val gfxPalette = remember(cs) { graphicPalette(cs) }
    val symbols = remember(sim.id, gfxPalette) { loadSymbolMap(store, cfg.obj("symbols"), gfxPalette) }
    val initialItems = remember(sim.id, symbols) { parseItems(cfg.array("items"), store, symbols, gfxPalette) }
    var items by remember(sim.id) { mutableStateOf(initialItems) }
    val palette = remember(sim.id, symbols) { parseItems(cfg.array("palette"), store, symbols, gfxPalette) }
    var wires by remember(sim.id) { mutableStateOf(parsePairs(cfg.array("wires"))) }
    var values by remember(sim.id) {
        mutableStateOf(initialItems.flatMap { item -> item.params.map { p -> "${item.id}.${p.key}" to p.value } }.toMap())
    }
    var selectedId by remember { mutableStateOf<String?>(null) }
    var feedback by remember { mutableStateOf<String?>(null) }
    var draftStart by remember { mutableStateOf<String?>(null) }
    var draftEnd by remember { mutableStateOf<Offset?>(null) }
    var addCounter by remember { mutableStateOf(1) }
    val latestItems = rememberUpdatedState(items)
    val latestWires = rememberUpdatedState(wires)
    val latestSelected = rememberUpdatedState(selectedId)
    val textMeasurer = rememberTextMeasurer()
    val nodeW = with(density) { 124.dp.toPx() }
    val nodeH = with(density) { 82.dp.toPx() }
    val portHit = with(density) { 26.dp.toPx() }
    val wireHit = with(density) { 14.dp.toPx() }
    val portRadius = with(density) { 5.dp.toPx() }

    fun portPos(item: LabItem, port: LabPort, w: Float, h: Float): Offset =
        Offset(item.x * w + (port.x - 0.5f) * nodeW, item.y * h + (port.y - 0.5f) * nodeH)

    fun findItem(pos: Offset, w: Float, h: Float, list: List<LabItem> = latestItems.value): LabItem? =
        list.filter { abs(pos.x - it.x * w) <= nodeW / 2 && abs(pos.y - it.y * h) <= nodeH / 2 }
            .minByOrNull { it -> hypot((pos.x - it.x * w).toDouble(), (pos.y - it.y * h).toDouble()) }

    fun findPort(pos: Offset, w: Float, h: Float, list: List<LabItem> = latestItems.value): String? {
        var best: String? = null; var bestD = portHit
        for (it in list) for (p in it.ports) {
            val q = portPos(it, p, w, h)
            val d = hypot((pos.x - q.x).toDouble(), (pos.y - q.y).toDouble()).toFloat()
            if (d < bestD) { bestD = d; best = "${it.id}.${p.id}" }
        }
        return best
    }

    fun posOfRef(ref: String, w: Float, h: Float, list: List<LabItem>): Offset? {
        val itemId = ref.substringBeforeLast('.', ""); val pid = ref.substringAfterLast('.', "")
        val it = list.firstOrNull { it.id == itemId } ?: return null
        val p = it.ports.firstOrNull { it.id == pid } ?: return null
        return portPos(it, p, w, h)
    }

    fun addWire(a: String, b: String) {
        if (a == b) return
        val pair = normalizedPair(a to b)
        if (pair !in latestWires.value.map { normalizedPair(it) }) wires = latestWires.value + pair
    }

    fun addItem(item: LabItem) {
        var id: String
        do { id = "${item.type.ifBlank { "item" }}_${addCounter++}" } while (latestItems.value.any { it.id == id })
        val n = item.copy(id = id, x = 0.5f + ((addCounter % 3) - 1) * 0.14f, y = 0.5f + ((addCounter % 2) * 0.1f))
        items = latestItems.value + n
        values = values + n.params.associate { "${n.id}.${it.key}" to it.value }
        selectedId = id
    }

    fun nearestWire(pos: Offset, w: Float, h: Float, list: List<LabItem>, ws: List<Pair<String, String>>): Int {
        var best = -1; var bestD = wireHit
        for ((i, wv) in ws.withIndex()) {
            val a = posOfRef(wv.first, w, h, list) ?: continue
            val b = posOfRef(wv.second, w, h, list) ?: continue
            val d = distancePointSegment(pos, a, b)
            if (d < bestD) { bestD = d; best = i }
        }
        return best
    }

    Column(Modifier.fillMaxWidth()) {
        if (sim.description.isNotBlank()) Text(sim.description, style = MochiTheme.textStyles.footnote, color = cs.onSurfaceVariant, modifier = Modifier.padding(vertical = 4.dp))
        Text("虚拟实验台：从端口拖线；拖动器材调整位置；点空白处连线可撤回。", style = MochiTheme.textStyles.footnote, color = cs.onSurfaceVariant)
        if (palette.isNotEmpty()) {
            FlowRow(
                Modifier.fillMaxWidth().padding(vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                for (p in palette) MochiChip("＋ ${p.label}", selected = false, onClick = { addItem(p) })
            }
        }
        Box(Modifier.fillMaxWidth().height(330.dp).simCanvasBackground(cs)) {
            Canvas(
                Modifier.fillMaxWidth().height(330.dp)
                    .pointerInput(Unit) {
                        detectTapGestures { pos ->
                            val w = size.width.toFloat(); val h = size.height.toFloat()
                            val port = findPort(pos, w, h)
                            if (port != null) {
                                val pending = draftStart
                                if (pending == null) draftStart = port
                                else if (pending != port) { addWire(pending, port); draftStart = null }
                                else draftStart = null
                                return@detectTapGestures
                            }
                            val item = findItem(pos, w, h)
                            if (item != null) {
                                selectedId = item.id
                                draftStart = null
                            } else {
                                val idx = nearestWire(pos, w, h, latestItems.value, latestWires.value)
                                if (idx >= 0) wires = latestWires.value.filterIndexed { i, _ -> i != idx }
                                else selectedId = null
                            }
                        }
                    }
                    .pointerInput(Unit) {
                        detectDragGestures(
                            onDragStart = { start ->
                                val w = size.width.toFloat(); val h = size.height.toFloat()
                                val port = findPort(start, w, h)
                                if (port != null) {
                                    draftStart = port; draftEnd = start
                                    selectedId = port.substringBeforeLast('.')
                                } else {
                                    val item = findItem(start, w, h)
                                    if (item != null) { selectedId = item.id; draftStart = null; draftEnd = null }
                                }
                            },
                            onDrag = { change, drag ->
                                val w = max(size.width.toFloat(), 1f); val h = max(size.height.toFloat(), 1f)
                                if (draftStart != null) draftEnd = change.position
                                else {
                                    val id = selectedId
                                    if (id != null) {
                                        val halfW = nodeW / (2 * w); val halfH = nodeH / (2 * h)
                                        items = latestItems.value.map { it ->
                                            if (it.id == id) it.copy(
                                                x = (it.x + drag.x / w).coerceIn(halfW + 0.01f, 1f - halfW - 0.01f),
                                                y = (it.y + drag.y / h).coerceIn(halfH + 0.01f, 1f - halfH - 0.01f),
                                            ) else it
                                        }
                                    }
                                }
                                change.consume()
                            },
                            onDragEnd = {
                                val from = draftStart
                                if (from != null) {
                                    val to = draftEnd?.let { findPort(it, size.width.toFloat(), size.height.toFloat()) }
                                    if (to != null && to != from) addWire(from, to)
                                }
                                draftStart = null; draftEnd = null
                            },
                            onDragCancel = { draftStart = null; draftEnd = null },
                        )
                    },
            ) {
                val w = size.width; val h = size.height
                drawSimCanvasGrid(cs, 24.dp.toPx())
                for (wire in wires) {
                    val a = posOfRef(wire.first, w, h, items) ?: continue
                    val b = posOfRef(wire.second, w, h, items) ?: continue
                    drawSimWire(a, b, cs.primary, 3.2.dp.toPx(), cs.surfaceContainerLowest)
                }
                val from = draftStart; val end = draftEnd
                if (from != null && end != null) {
                    posOfRef(from, w, h, items)?.let { a ->
                        drawSimWire(
                            a, end, cs.primary.copy(alpha = 0.75f), 2.5.dp.toPx(), cs.surfaceContainerLowest,
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 10f)),
                        )
                    }
                }
                for (item in items) {
                    drawLabApparatus(
                        item = item, cx = item.x * w, cy = item.y * h,
                        nodeW = nodeW, nodeH = nodeH, cs = cs, textMeasurer = textMeasurer,
                        selected = item.id == selectedId, values = values,
                    )
                    for (p in item.ports) {
                        val pp = portPos(item, p, w, h)
                        val active = draftStart == "${item.id}.${p.id}"
                        drawCircle(if (active) cs.tertiary else cs.primary, portRadius, pp)
                        drawCircle(cs.surface, portRadius * 0.42f, pp)
                    }
                }
            }
        }
        FlowRow(
            Modifier.fillMaxWidth().padding(top = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            MochiChip("撤回连线", selected = false, onClick = { if (wires.isNotEmpty()) wires = wires.dropLast(1) })
            MochiChip("清空连线", selected = false, onClick = { wires = emptyList(); draftStart = null })
            MochiChip("取消选择", selected = false, onClick = { selectedId = null; draftStart = null })
        }
        val selected = items.firstOrNull { it.id == selectedId }
        if (selected != null) {
            Spacer(Modifier.height(4.dp))
            Column(Modifier.fillMaxWidth().background(cs.surfaceContainerLow, ui.feice.mochi.shape.MochiRoundedRectangle(18.dp)).padding(12.dp)) {
                Text(selected.label, style = MochiTheme.textStyles.titleMedium)
                val params = selected.params
                if (params.isEmpty()) Text("此器材没有可调参数。", style = MochiTheme.textStyles.footnote, color = cs.onSurfaceVariant)
                for (p in params) {
                    val value = values["${selected.id}.${p.key}"] ?: p.value
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(p.label, style = MochiTheme.textStyles.labelLarge, modifier = Modifier.width(66.dp))
                        if (p.adjustable) {
                            val lo = p.minValue.toFloat(); val hi = if (p.maxValue > p.minValue) p.maxValue.toFloat() else (p.value.toFloat() + 100f)
                            MochiSlider(
                                value = value.toFloat().coerceIn(lo, hi),
                                onValueChange = { values = values + ("${selected.id}.${p.key}" to it.toDouble()) },
                                valueRange = lo..hi,
                                modifier = Modifier.weight(1f),
                            )
                        } else {
                            Spacer(Modifier.weight(1f))
                        }
                        Spacer(Modifier.width(8.dp))
                        Text(trimNum(value), style = MochiTheme.textStyles.labelMedium, modifier = Modifier.width(48.dp))
                    }
                }
            }
        }
        if (sim.mode != "sandbox") {
            Spacer(Modifier.height(8.dp))
            PrimaryButton("提交本仿真评分", {
                val grade = gradeLab(items, wires, values, cfg)
                feedback = grade.feedback
                onResult(grade.ratio, grade.feedback)
            }, Modifier.fillMaxWidth())
            if (feedback != null) {
                Text(feedback!!, color = if (feedback!!.startsWith("全部")) cs.primary else cs.error, style = MochiTheme.textStyles.footnote, modifier = Modifier.padding(top = 8.dp))
            }
        } else {
            Text("自由练习模式：可自行摆放器材、拖线、调节参数，不计分。", style = MochiTheme.textStyles.footnote, color = cs.onSurfaceVariant, modifier = Modifier.padding(top = 8.dp))
        }
    }
}

private fun parseItems(array: org.json.JSONArray?, store: AppStore, symbols: Map<String, PackageGraphic>, palette: Map<String, String>): List<LabItem> {
    if (array == null) return emptyList()
    return array.objects().mapIndexed { i, o ->
        val ports = (o.array("ports")?.objects() ?: emptyList()).mapIndexed { j, p ->
            LabPort(p.stringOr("id", "p$j"), p.stringOr("label", p.stringOr("id", "p$j")), p.numberOr("x", if (j == 0) 0.0 else 1.0).toFloat(), p.numberOr("y", 0.5).toFloat())
        }.ifEmpty { listOf(LabPort("a", "a", 0f, 0.5f), LabPort("b", "b", 1f, 0.5f)) }
        val paramObj = o.obj("params") ?: org.json.JSONObject()
        val params = paramObj.keys().asSequence().map { key ->
            val v = paramObj.opt(key)
            when (v) {
                is org.json.JSONObject -> LabParam(
                    key, v.stringOr("label", key), v.numberOr("value", 0.0), v.boolOr("adjustable", false),
                    v.numberOr("min", 0.0), v.numberOr("max", 100.0),
                )
                is Number -> LabParam(key, key, v.toDouble(), false, 0.0, 100.0)
                else -> LabParam(key, key, v?.toString()?.toDoubleOrNull() ?: 0.0, false, 0.0, 100.0)
            }
        }.toList()
        val type = o.stringOr("type", "equipment")
        LabItem(
            id = o.stringOr("id", "item$i"), label = o.stringOr("label", "器材 ${i + 1}"), type = type,
            x = o.numberOr("x", 0.5).toFloat().coerceIn(0.15f, 0.85f), y = o.numberOr("y", 0.5).toFloat().coerceIn(0.12f, 0.88f),
            ports = ports, params = params,
            graphic = loadGraphic(store, o.opt("graphic"), palette) ?: symbols[type],
        )
    }
}

private fun gradeLab(
    items: List<LabItem>, wires: List<Pair<String, String>>, values: Map<String, Double>, cfg: org.json.JSONObject,
): SimGrade {
    val target = cfg.obj("target") ?: return SimGrade(0.0, "该仿真没有配置评分目标", emptyList())
    val checks = ArrayList<SimCheck>()
    val validPorts = items.flatMap { it -> it.ports.map { "${it.id}.${it.id}" } }.toSet() // 占位，下面按实际端口判断
    val portSet = items.flatMap { it -> it.ports.map { p -> "${it.id}.${p.id}" } }.toSet()
    val dsu = HashMap<String, String>()
    fun find(x: String): String {
        val p = dsu[x] ?: run { dsu[x] = x; x }
        if (p == x) return x
        val r = find(p); dsu[x] = r; return r
    }
    for ((a, b) in wires) {
        if (a !in portSet || b !in portSet) continue
        val ra = find(a); val rb = find(b); if (ra != rb) dsu[ra] = rb
    }
    val groups = ArrayList<List<String>>()
    (target.array("nets") ?: org.json.JSONArray()).let { arr ->
        for (i in 0 until arr.length()) {
            val item = arr.opt(i)
            when (item) {
                is org.json.JSONArray -> groups.add((0 until item.length()).map { item.optString(it) })
                is org.json.JSONObject -> groups.add(item.array("ports")?.let { (0 until it.length()).map { k -> it.optString(k) } } ?: emptyList())
            }
        }
    }
    for ((gi, group) in groups.withIndex()) {
        if (group.size < 2) continue
        val allConnected = group.all { find(it) == find(group.first()) }
        checks.add(SimCheck("接线组 ${gi + 1}", allConnected, if (allConnected) "" else group.joinToString("、") + " 未连通"))
    }
    val params = (target.array("parameters") ?: org.json.JSONArray()).objects()
    for (p in params) {
        val key = "${p.stringOr("itemId")}.${p.stringOr("key")}"
        val expect = p.numberOr("value", 0.0)
        val tol = p.numberOr("tolerance", 1e-6)
        val got = values[key]
        checks.add(SimCheck("参数 $key", got != null && abs(got - expect) <= tol + 1e-9, if (got == null) "未找到参数" else "当前 ${trimNum(got)}"))
    }
    return gradeChecks(checks)
}

private fun trimNum(v: Double): String = if (v == v.toLong().toDouble()) v.toLong().toString() else "%.2f".format(v)

private fun distancePointSegment(p: Offset, a: Offset, b: Offset): Float {
    val dx = b.x - a.x; val dy = b.y - a.y
    val len2 = dx * dx + dy * dy
    if (len2 == 0f) return hypot((p.x - a.x).toDouble(), (p.y - a.y).toDouble()).toFloat()
    val t = (((p.x - a.x) * dx + (p.y - a.y) * dy) / len2).coerceIn(0f, 1f)
    val proj = Offset(a.x + t * dx, a.y + t * dy)
    return hypot((p.x - proj.x).toDouble(), (p.y - proj.y).toDouble()).toFloat()
}


private fun DrawScope.drawLabApparatus(
    item: LabItem, cx: Float, cy: Float, nodeW: Float, nodeH: Float,
    cs: ui.feice.mochi.theme.MochiColorScheme, textMeasurer: androidx.compose.ui.text.TextMeasurer,
    selected: Boolean, values: Map<String, Double>,
) {
    val left = cx - nodeW / 2; val top = cy - nodeH / 2
    drawRoundRect(
        color = if (selected) cs.primaryContainer.copy(alpha = 0.35f) else cs.surfaceContainerHigh,
        topLeft = Offset(left, top), size = Size(nodeW, nodeH), cornerRadius = CornerRadius(16.dp.toPx()),
    )
    drawRoundRect(
        color = if (selected) cs.primary else cs.outlineVariant,
        topLeft = Offset(left, top), size = Size(nodeW, nodeH), cornerRadius = CornerRadius(16.dp.toPx()),
        style = Stroke(if (selected) 2.dp.toPx() else 1.dp.toPx()),
    )
    // 器材名放在左上，参数读数放在左下；中间留给包提供的器材图形
    val titleLayout = textMeasurer.measure(
        item.label, TextStyle(color = cs.onSurface, fontSize = 11.sp, fontWeight = FontWeight.Medium),
        constraints = Constraints(maxWidth = (nodeW - 12.dp.toPx()).toInt()), maxLines = 1,
    )
    drawText(titleLayout, topLeft = Offset(left + 6.dp.toPx(), top + 4.dp.toPx()))
    val firstParam = item.params.firstOrNull()
    if (firstParam != null) {
        val v = values["${item.id}.${firstParam.key}"] ?: firstParam.value
        val sub = textMeasurer.measure(
            "${firstParam.label} ${trimNum(v)}",
            TextStyle(color = cs.onSurfaceVariant, fontSize = 10.sp),
            constraints = Constraints(maxWidth = (nodeW - 12.dp.toPx()).toInt()), maxLines = 1,
        )
        drawText(sub, topLeft = Offset(left + 6.dp.toPx(), top + nodeH - 14.dp.toPx()))
    }

    val bounds = androidx.compose.ui.geometry.Rect(
        left + 8.dp.toPx(), top + 18.dp.toPx(), left + nodeW - 8.dp.toPx(), top + nodeH - 18.dp.toPx(),
    )
    val graphic = item.graphic
    if (graphic != null) {
        drawGraphic(
            graphic, bounds, cs, textMeasurer,
            states = if (selected) setOf("selected") else emptySet(),
        )
    } else {
        drawGraphicPlaceholder(bounds, item.label, cs, textMeasurer)
    }
}
