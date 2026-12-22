package com.qian.emooo.sim

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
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
import com.qian.emooo.data.intOr
import com.qian.emooo.data.numberOr
import com.qian.emooo.data.obj
import com.qian.emooo.data.objects
import com.qian.emooo.data.stringOr
import com.qian.emooo.data.stringOrNull
import com.qian.emooo.model.Simulation
import com.qian.emooo.ui.PrimaryButton
import ui.feice.mochi.basic.MochiButton
import ui.feice.mochi.basic.MochiButtonStyle
import ui.feice.mochi.basic.Text
import ui.feice.mochi.theme.MochiTheme
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

private data class AsmPart(val id: String, val label: String, val type: String, val graphic: PackageGraphic?, val model: ObjModel?)
private data class AsmSlot(val id: String, val label: String, val x: Float, val y: Float)
private data class TargetPlacement(val partId: String, val slotId: String, val rotation: Int)

@Composable
fun AssemblySimulation(sim: Simulation, store: AppStore, onResult: (Double, String) -> Unit) {
    val cfg = sim.config
    val cs = MochiTheme.colorScheme
    val density = LocalDensity.current
    val gfxPalette = remember(cs) { graphicPalette(cs) }
    val symbols = remember(sim.id, gfxPalette) { loadSymbolMap(store, cfg.obj("symbols"), gfxPalette) }
    val parts = remember(sim.id, symbols) { (cfg.array("parts") ?: org.json.JSONArray()).objects().mapIndexed { i, p ->
        val type = p.stringOr("type", "box")
        val modelPath = p.stringOr("model").ifBlank {
            p.stringOr("graphic").takeIf { it.lowercase().endsWith(".obj") } ?: ""
        }
        AsmPart(
            p.stringOr("id", "p$i"), p.stringOr("label", "零件 ${i + 1}"), type,
            loadGraphic(store, p.opt("graphic"), gfxPalette) ?: symbols[type],
            loadObjModel(store, modelPath),
        )
    } }
    val slots = remember(sim.id) { (cfg.array("slots") ?: org.json.JSONArray()).objects().mapIndexed { i, s ->
        AsmSlot(
            s.stringOr("id", "s$i"), s.stringOr("label", "工位 ${i + 1}"),
            s.numberOr("x", 0.5).toFloat().coerceIn(0.15f, 0.85f),
            s.numberOr("y", 0.35).toFloat().coerceIn(0.15f, 0.62f),
        )
    } }
    val initial = (cfg.array("initial") ?: org.json.JSONArray()).objects()
    var placements by remember(sim.id) {
        mutableStateOf(initial.associate { it.stringOr("partId") to it.stringOr("slotId") }.filter { it.key.isNotBlank() && it.value.isNotBlank() })
    }
    var rotations by remember(sim.id) {
        mutableStateOf(
            (cfg.array("parts") ?: org.json.JSONArray()).objects().associate { p ->
                p.stringOr("id") to p.intOr("rotation", 0)
            } + initial.associate { it.stringOr("partId") to it.intOr("rotation", 0) }
        )
    }
    var order by remember(sim.id) { mutableStateOf(placements.keys.toList()) }
    var selectedPart by remember { mutableStateOf<String?>(null) }
    var draggingPart by remember { mutableStateOf<String?>(null) }
    var dragPos by remember { mutableStateOf<Offset?>(null) }
    var feedback by remember { mutableStateOf<String?>(null) }
    val latestPlacements = rememberUpdatedState(placements)
    val latestRotations = rememberUpdatedState(rotations)
    val latestOrder = rememberUpdatedState(order)
    val latestSelected = rememberUpdatedState(selectedPart)
    val latestParts = rememberUpdatedState(parts)
    val latestSlots = rememberUpdatedState(slots)
    val textMeasurer = rememberTextMeasurer()
    val trayCardW = with(density) { 92.dp.toPx() }
    val trayCardH = with(density) { 62.dp.toPx() }
    val trayGap = with(density) { 8.dp.toPx() }
    val trayBottom = with(density) { 10.dp.toPx() }
    val halfSlotW = with(density) { 64.dp.toPx() }
    val halfSlotH = with(density) { 34.dp.toPx() }
    val trayMarginPx = with(density) { 16.dp.toPx() }
    val boxDropOffset = with(density) { 36.dp.toPx() }
    val boxDropHalf = with(density) { 52.dp.toPx() }

    fun unplaced(): List<AsmPart> = latestParts.value.filter { it.id !in latestPlacements.value.keys }
    fun perRow(w: Float): Int = max(1, floor((w - trayMarginPx + trayGap) / (trayCardW + trayGap)).toInt())
    fun trayRect(index: Int, part: AsmPart, w: Float, h: Float): androidx.compose.ui.geometry.Rect {
        val rowCount = perRow(w)
        val row = index / rowCount
        val col = index % rowCount
        val rowWidth = min(rowCount, unplaced().size - row * rowCount) * trayCardW + (min(rowCount, unplaced().size - row * rowCount) - 1) * trayGap
        val startX = (w - rowWidth) / 2f
        val left = startX + col * (trayCardW + trayGap)
        val top = h - trayBottom - trayCardH - row * (trayCardH + trayGap)
        return androidx.compose.ui.geometry.Rect(Offset(left, top), androidx.compose.ui.geometry.Size(trayCardW, trayCardH))
    }
    fun trayHit(pos: Offset, w: Float, h: Float, list: List<AsmPart>): AsmPart? {
        for ((i, p) in list.withIndex()) {
            if (trayRect(i, p, w, h).contains(pos)) return p
        }
        return null
    }
    fun slotAt(pos: Offset, w: Float, h: Float): AsmSlot? {
        val list = latestSlots.value
        return list.maxByOrNull { s ->
            val dx = abs(pos.x - s.x * w) / halfSlotW
            val dy = abs(pos.y - s.y * h) / halfSlotH
            if (dx + dy <= 1.05f) 1f - (dx + dy) else -1f
        }?.takeIf { s ->
            val dx = abs(pos.x - s.x * w) / halfSlotW
            val dy = abs(pos.y - s.y * h) / halfSlotH
            dx + dy <= 1.05f
        }
    }
    fun partAt(pos: Offset, w: Float, h: Float): Pair<String, Boolean>? {
        val list = unplaced()
        trayHit(pos, w, h, list)?.let { return it.id to false }
        // 已放置的箱子中心比工位中心高 36dp，命中用稍大区域
        for (s in latestSlots.value) {
            if (abs(pos.x - s.x * w) <= halfSlotW * 0.85f && abs(pos.y - (s.y * h - boxDropOffset)) <= boxDropHalf) {
                val partId = latestPlacements.value.entries.firstOrNull { it.value == s.id }?.key
                if (partId != null) return partId to true
            }
        }
        return null
    }
    fun place(partId: String, slotId: String) {
        val occupied = latestPlacements.value.entries.firstOrNull { it.value == slotId && it.key != partId }
        if (occupied != null) return
        placements = latestPlacements.value + (partId to slotId)
        if (partId !in latestOrder.value) order = latestOrder.value + partId
        selectedPart = partId
    }
    fun removeSelected() {
        val id = selectedPart ?: return
        placements = placements - id
        feedback = null
    }

    Column(Modifier.fillMaxWidth()) {
        if (sim.description.isNotBlank()) Text(sim.description, style = MochiTheme.textStyles.footnote, color = cs.onSurfaceVariant, modifier = Modifier.padding(vertical = 4.dp))
        Text("等轴测装配台：把下方零件拖到工位上；点选后可旋转。", style = MochiTheme.textStyles.footnote, color = cs.onSurfaceVariant)
        Spacer(Modifier.height(6.dp))
        Box(Modifier.fillMaxWidth().height(410.dp).simCanvasBackground(cs)) {
            Canvas(
                Modifier.fillMaxWidth().height(410.dp)
                    .pointerInput(Unit) {
                        detectTapGestures { pos ->
                            val w = size.width.toFloat(); val h = size.height.toFloat()
                            val hit = partAt(pos, w, h)
                            if (hit != null) {
                                selectedPart = hit.first
                            } else {
                                val slot = slotAt(pos, w, h)
                                if (slot != null) {
                                    val occupied = latestPlacements.value.entries.firstOrNull { it.value == slot.id }
                                    if (occupied != null) selectedPart = occupied.key
                                    else {
                                        val sel = latestSelected.value
                                        if (sel != null && sel !in latestPlacements.value.keys) {
                                            place(sel, slot.id)
                                        }
                                    }
                                } else selectedPart = null
                            }
                        }
                    }
                    .pointerInput(Unit) {
                        detectDragGestures(
                            onDragStart = { start ->
                                val w = size.width.toFloat(); val h = size.height.toFloat()
                                val p = trayHit(start, w, h, unplaced())
                                if (p != null) {
                                    draggingPart = p.id
                                    selectedPart = p.id
                                    dragPos = start
                                }
                            },
                            onDrag = { change, _ ->
                                if (draggingPart != null) {
                                    dragPos = change.position
                                }
                                change.consume()
                            },
                            onDragEnd = {
                                val id = draggingPart
                                val pos = dragPos
                                if (id != null && pos != null) {
                                    val slot = slotAt(pos, size.width.toFloat(), size.height.toFloat())
                                    if (slot != null) place(id, slot.id)
                                }
                                draggingPart = null; dragPos = null
                            },
                            onDragCancel = { draggingPart = null; dragPos = null },
                        )
                    },
            ) {
                val w = size.width; val h = size.height
                // 等轴测网格底：两条斜线族，低对比度，不抢零件的视觉重心
                val gridStep = 46.dp.toPx()
                val gridColor = cs.onSurfaceVariant.copy(alpha = 0.16f)
                var gx = -h
                while (gx < w + h) {
                    drawLine(gridColor, Offset(gx, 0f), Offset(gx + h * 0.58f, h), 1f)
                    gx += gridStep
                }
                var gx2 = 0f
                while (gx2 < w + h) {
                    drawLine(gridColor, Offset(gx2, 0f), Offset(gx2 - h * 0.58f, h), 1f)
                    gx2 += gridStep
                }
                val slabDepth = 8.dp.toPx()
                // 工位：带厚度的等轴测托盘
                for (s in slots) {
                    val cx = s.x * w; val cy = s.y * h
                    drawOval(
                        color = cs.shadow.copy(alpha = 0.14f),
                        topLeft = Offset(cx - halfSlotW * 0.9f, cy + halfSlotH * 0.35f),
                        size = Size(halfSlotW * 1.8f, halfSlotH * 0.85f),
                    )
                    val leftSide = Path().apply {
                        moveTo(cx - halfSlotW, cy); lineTo(cx, cy + halfSlotH)
                        lineTo(cx, cy + halfSlotH + slabDepth); lineTo(cx - halfSlotW, cy + slabDepth); close()
                    }
                    val rightSide = Path().apply {
                        moveTo(cx + halfSlotW, cy); lineTo(cx, cy + halfSlotH)
                        lineTo(cx, cy + halfSlotH + slabDepth); lineTo(cx + halfSlotW, cy + slabDepth); close()
                    }
                    drawPath(leftSide, cs.surfaceContainerHigh)
                    drawPath(rightSide, cs.surfaceContainerHighest)
                    val top = Path().apply {
                        moveTo(cx, cy - halfSlotH); lineTo(cx + halfSlotW, cy); lineTo(cx, cy + halfSlotH); lineTo(cx - halfSlotW, cy); close()
                    }
                    drawPath(top, cs.surfaceVariant)
                    drawPath(top, cs.outlineVariant, style = Stroke(1.2.dp.toPx()))
                    val labelLayout = textMeasurer.measure(
                        s.label, TextStyle(color = cs.onSurfaceVariant, fontSize = 10.sp),
                        constraints = Constraints(maxWidth = (halfSlotW * 1.6f).toInt()), maxLines = 1,
                    )
                    drawText(labelLayout, topLeft = Offset(cx - labelLayout.size.width / 2f, cy + halfSlotH + slabDepth + 3.dp.toPx()))
                    val entry = placements.entries.firstOrNull { it.value == s.id }
                    if (entry != null) {
                        val part = parts.firstOrNull { it.id == entry.key }
                        drawOval(
                            color = cs.shadow.copy(alpha = 0.22f),
                            topLeft = Offset(cx - 40.dp.toPx(), cy - 2.dp.toPx()),
                            size = Size(80.dp.toPx(), 18.dp.toPx()),
                        )
                        drawIsoBox(cx, cy, part?.label ?: entry.key, rotations[entry.key] ?: 0, cs, textMeasurer, selectedPart == entry.key, graphic = part?.graphic, model = part?.model)
                    }
                }
                // 零件盘：小立方体预览 + 名称 + 朝向角标
                for ((i, p) in unplaced().withIndex()) {
                    val rect = trayRect(i, p, w, h)
                    if (rect.left < -1f || rect.top < -1f) continue
                    drawRoundRect(
                        color = if (selectedPart == p.id || draggingPart == p.id) cs.primaryContainer else cs.surfaceContainerHigh,
                        topLeft = rect.topLeft, size = rect.size, cornerRadius = androidx.compose.ui.geometry.CornerRadius(16.dp.toPx()),
                    )
                    drawRoundRect(
                        color = if (selectedPart == p.id) cs.primary else cs.outlineVariant,
                        topLeft = rect.topLeft, size = rect.size, cornerRadius = androidx.compose.ui.geometry.CornerRadius(16.dp.toPx()),
                        style = Stroke(if (selectedPart == p.id) 2.dp.toPx() else 1.dp.toPx()),
                    )
                    drawIsoBox(rect.center.x, rect.top + 33.dp.toPx(), "", rotations[p.id] ?: 0, cs, textMeasurer, selectedPart == p.id, scale = 0.40f, graphic = p.graphic, model = p.model)
                    val l = textMeasurer.measure(
                        p.label, TextStyle(color = cs.onSurface, fontSize = 10.sp, fontWeight = FontWeight.Medium),
                        constraints = Constraints(maxWidth = (rect.width - 8.dp.toPx()).toInt()), maxLines = 1,
                    )
                    drawText(l, topLeft = Offset(rect.center.x - l.size.width / 2f, rect.bottom - 15.dp.toPx()))
                    drawText(
                        textMeasurer.measure("R${rotations[p.id] ?: 0}", TextStyle(color = cs.onSurfaceVariant, fontSize = 8.sp)),
                        topLeft = Offset(rect.right - 28.dp.toPx(), rect.top + 3.dp.toPx()),
                    )
                }
                // 拖拽幽灵：显示零件剪影和插入位置
                val drag = draggingPart
                val pos = dragPos
                if (drag != null && pos != null) {
                    val part = parts.firstOrNull { it.id == drag }
                    drawRoundRect(
                        color = cs.primary.copy(alpha = 0.18f), topLeft = Offset(pos.x - trayCardW / 2, pos.y - trayCardH / 2),
                        size = Size(trayCardW, trayCardH), cornerRadius = androidx.compose.ui.geometry.CornerRadius(16.dp.toPx()),
                    )
                    drawIsoBox(pos.x, pos.y + 8.dp.toPx(), part?.label ?: drag, rotations[drag] ?: 0, cs, textMeasurer, true, scale = 0.72f, graphic = part?.graphic, model = part?.model)
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            MochiButton(onClick = {
                val id = selectedPart
                if (id != null) rotations = latestRotations.value + (id to ((latestRotations.value[id] ?: 0) + 90) % 360)
            }, style = MochiButtonStyle.Tonal, minHeight = 40.dp) { Text("旋转 90°") }
            MochiButton(onClick = { removeSelected() }, style = MochiButtonStyle.Text, minHeight = 40.dp, enabled = selectedPart != null) { Text("放回零件盘") }
        }
        Row(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.End) {
            Text("已装配 ${placements.size}/${parts.size}", style = MochiTheme.textStyles.footnote, color = cs.onSurfaceVariant)
        }
        if (sim.mode != "sandbox") {
            Spacer(Modifier.height(8.dp))
            PrimaryButton("提交本仿真评分", {
                val grade = gradeAssembly(parts, slots, placements, rotations, order, cfg)
                feedback = grade.feedback
                onResult(grade.ratio, grade.feedback)
            }, Modifier.fillMaxWidth())
            if (feedback != null) {
                Text(feedback!!, color = if (feedback!!.startsWith("全部")) cs.primary else cs.error, style = MochiTheme.textStyles.footnote, modifier = Modifier.padding(top = 8.dp))
            }
        } else {
            Text("自由练习模式：零件与工位由包定义，可自行拖拽、旋转，不计分。", style = MochiTheme.textStyles.footnote, color = cs.onSurfaceVariant, modifier = Modifier.padding(top = 8.dp))
        }
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawIsoBox(
    cx: Float, cy: Float, label: String, rotation: Int, cs: ui.feice.mochi.theme.MochiColorScheme,
    textMeasurer: androidx.compose.ui.text.TextMeasurer, selected: Boolean, scale: Float = 1f,
    graphic: PackageGraphic? = null, model: ObjModel? = null,
) {
    val hw = 48.dp.toPx() * scale
    val hh = 26.dp.toPx() * scale
    val bh = 40.dp.toPx() * scale
    if (model != null) {
        // 零件是真正的 OBJ 网格：应用做等轴测投影、遮挡排序和按 90° 旋转
        val bounds = androidx.compose.ui.geometry.Rect(
            cx - hw, cy - bh / 2f - hh, cx + hw, cy - bh / 2f + hh,
        )
        drawObjModel(model, bounds, cs, rotation, selected)
        if (label.isNotBlank()) {
            val layout = textMeasurer.measure(
                label, TextStyle(color = cs.onSurface, fontSize = 10.sp, fontWeight = FontWeight.Medium),
                constraints = Constraints(maxWidth = (hw * 1.5f).toInt()), maxLines = 1,
            )
            drawText(layout, topLeft = Offset(cx - layout.size.width / 2f, cy - bh / 2f - hh - layout.size.height - 2.dp.toPx()))
        }
        return
    }
    if (graphic != null) {
        // 零件外观由学习包提供；应用只负责旋转与缩放绘制
        val bounds = androidx.compose.ui.geometry.Rect(
            cx - hw, cy - bh / 2f - hh, cx + hw, cy - bh / 2f + hh,
        )
        rotate(rotation.toFloat(), pivot = bounds.center) {
            drawGraphic(
                graphic, bounds, cs, textMeasurer,
                states = if (selected) setOf("selected") else emptySet(),
            )
        }
        if (selected) {
            drawRoundRect(
                cs.primary, bounds.topLeft, bounds.size,
                androidx.compose.ui.geometry.CornerRadius(10.dp.toPx()), style = Stroke(2.dp.toPx()),
            )
        }
        if (label.isNotBlank()) {
            val layout = textMeasurer.measure(
                label, TextStyle(color = cs.onSurface, fontSize = 10.sp, fontWeight = FontWeight.Medium),
                constraints = Constraints(maxWidth = (hw * 1.5f).toInt()), maxLines = 1,
            )
            drawText(layout, topLeft = Offset(cx - layout.size.width / 2f, cy - bh / 2f - hh - layout.size.height - 2.dp.toPx()))
        }
        return
    }
    val top = Path().apply {
        moveTo(cx, cy - hh - bh); lineTo(cx + hw, cy - bh); lineTo(cx, cy - bh + hh); lineTo(cx - hw, cy - bh); close()
    }
    val left = Path().apply {
        moveTo(cx - hw, cy - bh); lineTo(cx, cy - bh + hh); lineTo(cx, cy + hh); lineTo(cx - hw, cy); close()
    }
    val right = Path().apply {
        moveTo(cx + hw, cy - bh); lineTo(cx, cy - bh + hh); lineTo(cx, cy + hh); lineTo(cx + hw, cy); close()
    }
    drawPath(left, cs.primaryContainer)
    drawPath(right, cs.primary.copy(alpha = 0.78f))
    drawPath(top, cs.surfaceContainerHigh)
    // 结构边：外轮廓 + 顶面两条脊线，让等轴测体块在深浅色下都清晰
    val edge = cs.outline.copy(alpha = 0.65f)
    drawPath(top, if (selected) cs.primary else edge, style = Stroke(if (selected) 2.2.dp.toPx() else 1.dp.toPx()))
    drawPath(left, edge, style = Stroke(0.8.dp.toPx()))
    drawPath(right, edge, style = Stroke(0.8.dp.toPx()))
    drawLine(edge, Offset(cx - hw, cy - bh), Offset(cx, cy - bh + hh), 0.8.dp.toPx())
    drawLine(edge, Offset(cx + hw, cy - bh), Offset(cx, cy - bh + hh), 0.8.dp.toPx())
    // 朝向标记：顶面中心的一枚小箭头
    val len = 16.dp.toPx() * scale
    val ang = when (((rotation % 360) + 360) % 360 / 90) { 0 -> -45.0; 1 -> 135.0; 2 -> 45.0; else -> -135.0 }
    val rad = Math.toRadians(ang)
    val tip = Offset(cx + (kotlin.math.cos(rad) * len).toFloat(), cy - bh + (kotlin.math.sin(rad) * len * 0.55f).toFloat())
    drawLine(cs.tertiary, Offset(cx, cy - bh), tip, strokeWidth = 1.8.dp.toPx())
    drawCircle(cs.tertiary, 2.dp.toPx() * scale.coerceAtLeast(0.5f), Offset(cx, cy - bh))
    if (label.isNotBlank()) {
        val layout = textMeasurer.measure(
            label, TextStyle(color = cs.onSurface, fontSize = 10.sp, fontWeight = FontWeight.Medium),
            constraints = Constraints(maxWidth = (hw * 1.5f).toInt()), maxLines = 1,
        )
        drawText(layout, topLeft = Offset(cx - layout.size.width / 2f, cy - bh - layout.size.height / 2f - 1.dp.toPx()))
    }
}

private fun gradeAssembly(
    parts: List<AsmPart>,
    slots: List<AsmSlot>,
    placements: Map<String, String>,
    rotations: Map<String, Int>,
    order: List<String>,
    cfg: org.json.JSONObject,
): SimGrade {
    val target = cfg.obj("target") ?: return SimGrade(0.0, "该仿真没有配置评分目标", emptyList())
    val checks = ArrayList<SimCheck>()
    val expected = (target.array("placements") ?: org.json.JSONArray()).objects().map {
        TargetPlacement(it.stringOr("partId"), it.stringOr("slotId", it.stringOr("slot")), ((it.intOr("rotation", 0) % 360) + 360) % 360)
    }
    for (t in expected) {
        val actualSlot = placements[t.partId]
        val actualRot = rotations[t.partId] ?: 0
        val finalRot = ((actualRot % 360) + 360) % 360
        val partLabel = parts.firstOrNull { it.id == t.partId }?.label ?: t.partId
        checks.add(SimCheck("装配 $partLabel", actualSlot == t.slotId && finalRot == t.rotation, if (actualSlot == null) "未放置" else "槽位/朝向不符"))
    }
    if (target.boolOr("requireOrder", false)) {
        val expectedOrder = target.array("order")?.let { arr -> (0 until arr.length()).map { arr.optString(it) } } ?: emptyList()
        checks.add(SimCheck("装配顺序", order == expectedOrder, if (order == expectedOrder) "" else "当前顺序：${order.joinToString(" → ")}"))
    }
    return gradeChecks(checks)
}
