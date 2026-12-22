package com.qian.emooo.sim

import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.qian.emooo.data.array
import com.qian.emooo.data.boolOr
import com.qian.emooo.data.numberOr
import com.qian.emooo.data.obj
import com.qian.emooo.data.objects
import com.qian.emooo.data.stringList
import com.qian.emooo.data.stringOr
import com.qian.emooo.data.stringOrNull
import com.qian.emooo.model.Simulation
import com.qian.emooo.ui.PrimaryButton
import com.qian.emooo.ui.SecondaryButton
import ui.feice.mochi.basic.MochiChip
import ui.feice.mochi.basic.MochiSwitch
import ui.feice.mochi.basic.MochiTextField
import ui.feice.mochi.basic.Text
import ui.feice.mochi.theme.MochiTheme
import kotlin.math.abs

private data class FormField(
    val id: String,
    val label: String,
    val type: String,
    val placeholder: String,
    val help: String,
    val required: Boolean,
    val options: List<Pair<String, String>>,
    val answer: String?,
    val accept: List<String>,
    val caseSensitive: Boolean,
    val tolerance: Double,
    val showIfField: String?,
    val showIfEquals: String?,
)

private data class FormStep(
    val id: String,
    val title: String,
    val description: String,
    val fields: List<FormField>,
    val next: String?,
    val branches: List<Triple<String, String, String>>,
)

private data class BranchCondition(val field: String, val equals: String, val next: String)

@Composable
fun FormSimulation(sim: Simulation, onResult: (Double, String) -> Unit) {
    val cfg = sim.config
    val cs = MochiTheme.colorScheme
    val steps = remember(sim.id) { parseSteps(cfg) }
    val stepMap = remember(steps) { steps.associateBy { it.id } }
    var currentId by remember { mutableStateOf(steps.firstOrNull()?.id) }
    var path by remember { mutableStateOf(if (steps.isEmpty()) emptyList() else listOf(steps.first().id)) }
    var values by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    var error by remember { mutableStateOf<String?>(null) }
    var feedback by remember { mutableStateOf<String?>(null) }
    var finished by remember { mutableStateOf(false) }
    val current = currentId?.let { stepMap[it] }
    val sep = "\u001F"

    fun isVisible(f: FormField, vals: Map<String, String> = values): Boolean {
        val sf = f.showIfField ?: return true
        return vals[sf] == f.showIfEquals
    }

    fun validateStep(step: FormStep): String? {
        for (f in step.fields) {
            if (!isVisible(f)) continue
            val v = values[f.id]?.trim().orEmpty()
            if (f.required && v.isBlank()) return "请填写「${f.label}」"
        }
        return null
    }

    fun finish() {
        val grade = gradeForm(steps, stepMap, values, path, cfg)
        feedback = grade.feedback
        finished = true
        onResult(grade.ratio, grade.feedback)
    }

    fun goNext() {
        val step = current ?: return
        val err = validateStep(step)
        if (err != null) { error = err; return }
        error = null
        var next = step.next
        for ((field, expected, target) in step.branches) {
            if (values[field] == expected) { next = target; break }
        }
        if (next.isNullOrBlank() || stepMap[next] == null) {
            finish()
        } else {
            if (path.contains(next)) { error = "流程出现循环，已阻止进入 $next"; return }
            path = path + next
            currentId = next
        }
    }

    if (steps.isEmpty()) {
        Text("该表单仿真没有配置步骤。", color = cs.error)
        return
    }
    if (current == null) {
        Text("流程步骤不存在：${currentId ?: ""}", color = cs.error)
        return
    }

    Column(Modifier.fillMaxWidth()) {
        if (sim.description.isNotBlank()) Text(sim.description, style = MochiTheme.textStyles.footnote, color = cs.onSurfaceVariant, modifier = Modifier.padding(vertical = 4.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("步骤 ${path.indexOf(current.id) + 1}/${path.size}", style = MochiTheme.textStyles.labelLarge, color = cs.onSurfaceVariant)
            Spacer(Modifier.weight(1f))
            Text("已走 ${path.size} 步", style = MochiTheme.textStyles.footnote, color = cs.onSurfaceVariant)
        }
        Spacer(Modifier.height(6.dp))
        Text(current.title, style = MochiTheme.textStyles.titleMedium)
        if (current.description.isNotBlank()) Text(current.description, style = MochiTheme.textStyles.bodySmall, color = cs.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp))
        Spacer(Modifier.height(10.dp))
        for (f in current.fields) {
            if (!isVisible(f)) continue
            Spacer(Modifier.height(12.dp))
            Text(f.label + if (f.required) " *" else "", style = MochiTheme.textStyles.labelLarge)
            if (f.help.isNotBlank()) Text(f.help, style = MochiTheme.textStyles.footnote, color = cs.onSurfaceVariant)
            Spacer(Modifier.height(5.dp))
            when (f.type) {
                "textarea" -> MochiTextField(
                    value = values[f.id].orEmpty(), onValueChange = { values = values + (f.id to it) },
                    modifier = Modifier.fillMaxWidth(), placeholder = f.placeholder, singleLine = false, maxLines = 5,
                )
                "select", "radio" -> {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        for ((value, label) in f.options) {
                            MochiChip(label = label, selected = values[f.id] == value, onClick = {
                                if (f.type == "radio") {
                                    values = values + (f.id to value)
                                } else {
                                    values = if (values[f.id] == value) values - f.id else values + (f.id to value)
                                }
                            })
                        }
                    }
                }
                "multi" -> {
                    val selected = values[f.id]?.split(sep)?.filter { it.isNotBlank() }?.toSet() ?: emptySet()
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        for ((value, label) in f.options) {
                            MochiChip(label = label, selected = value in selected, showCheck = true, onClick = {
                                val nextSet = if (value in selected) selected - value else selected + value
                                values = values + (f.id to nextSet.sorted().joinToString(sep))
                            })
                        }
                    }
                }
                "checkbox" -> Row(verticalAlignment = Alignment.CenterVertically) {
                    MochiSwitch(checked = values[f.id] == "true", onCheckedChange = { values = values + (f.id to it.toString()) })
                    Spacer(Modifier.padding(start = 8.dp))
                    Text("是", style = MochiTheme.textStyles.footnote, color = cs.onSurfaceVariant)
                }
                else -> MochiTextField(
                    value = values[f.id].orEmpty(), onValueChange = { values = values + (f.id to it) },
                    modifier = Modifier.fillMaxWidth(), placeholder = f.placeholder,
                )
            }
        }
        if (error != null) {
            Text(error!!, color = cs.error, style = MochiTheme.textStyles.footnote, modifier = Modifier.padding(top = 10.dp))
        }
        Spacer(Modifier.height(14.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (path.size > 1) {
                SecondaryButton("上一步", {
                    error = null
                    val previous = path.dropLast(1)
                    path = previous
                    currentId = previous.last()
                })
            }
            PrimaryButton(if (isFinalStep(current, steps, values)) "提交表单" else "下一步", { goNext() }, Modifier.weight(1f))
        }
        if (sim.mode != "sandbox") {
            Spacer(Modifier.height(8.dp))
            Text("评分会在走完流程并提交后生成。", style = MochiTheme.textStyles.footnote, color = cs.onSurfaceVariant)
        }
        if (feedback != null) {
            Text(feedback!!, color = if (feedback!!.startsWith("全部")) cs.primary else cs.error, style = MochiTheme.textStyles.footnote, modifier = Modifier.padding(top = 8.dp))
        }
    }
}

private fun isFinalStep(step: FormStep, steps: List<FormStep>, values: Map<String, String>): Boolean {
    var next = step.next
    for ((field, expected, target) in step.branches) if (values[field] == expected) { next = target; break }
    return next.isNullOrBlank() || steps.none { it.id == next }
}

private fun parseSteps(cfg: org.json.JSONObject): List<FormStep> {
    return (cfg.array("steps") ?: org.json.JSONArray()).objects().mapIndexed { i, s ->
        val branches = (s.array("branches") ?: org.json.JSONArray()).objects().mapNotNull { b ->
            val w = b.obj("when") ?: return@mapNotNull null
            val field = w.stringOr("field"); val equals = w.stringOr("equals"); val next = b.stringOr("next")
            if (field.isBlank() || next.isBlank()) null else Triple(field, equals, next)
        }
        FormStep(
            id = s.stringOr("id", "step$i"),
            title = s.stringOr("title", "步骤 ${i + 1}"),
            description = s.stringOr("description", ""),
            fields = (s.array("fields") ?: org.json.JSONArray()).objects().mapIndexed { j, f ->
                val showIf = f.obj("showIf")
                val answerRaw = if (f.has("answer") && !f.isNull("answer")) f.opt("answer") else null
                val answer = when (answerRaw) {
                    null -> null
                    is org.json.JSONArray -> (0 until answerRaw.length()).map { answerRaw.optString(it) }.sorted().joinToString("\u001F")
                    is Boolean -> answerRaw.toString()
                    else -> answerRaw.toString()
                }
                FormField(
                    id = f.stringOr("id", "field$j"), label = f.stringOr("label", "字段"),
                    type = f.stringOr("type", "text"), placeholder = f.stringOr("placeholder", ""),
                    help = f.stringOr("help", ""), required = f.boolOr("required", false),
                    options = (f.array("options") ?: org.json.JSONArray()).let { arr ->
                        (0 until arr.length()).mapNotNull { k ->
                            when (val o = arr.opt(k)) {
                                is org.json.JSONObject -> o.stringOr("value") to o.stringOr("label", o.stringOr("value"))
                                is String -> o to o
                                else -> null
                            }
                        }
                    },
                    answer = answer, accept = f.stringList("accept"),
                    caseSensitive = f.boolOr("caseSensitive", false),
                    tolerance = f.numberOr("tolerance", 0.0),
                    showIfField = showIf?.stringOrNull("field"), showIfEquals = showIf?.stringOrNull("equals"),
                )
            },
            next = s.stringOrNull("next"),
            branches = branches,
        )
    }
}

private fun gradeForm(
    steps: List<FormStep>,
    stepMap: Map<String, FormStep>,
    values: Map<String, String>,
    path: List<String>,
    cfg: org.json.JSONObject,
): SimGrade {
    val checks = ArrayList<SimCheck>()
    val sep = "\u001F"
    for (stepId in path) {
        val step = stepMap[stepId] ?: continue
        for (f in step.fields) {
            val sf = f.showIfField
            if (sf != null && values[sf] != f.showIfEquals) continue
            val raw = values[f.id].orEmpty()
            if (f.required) checks.add(SimCheck("必填「${f.label}」", raw.isNotBlank()))
            val expected = f.answer ?: continue
            val ok: Boolean = when (f.type) {
                "number" -> {
                    val a = expected.toDoubleOrNull(); val b = raw.trim().toDoubleOrNull()
                    a != null && b != null && abs(a - b) <= (if (f.tolerance > 0) f.tolerance else 1e-9)
                }
                "checkbox" -> raw.trim().lowercase() == expected.trim().lowercase()
                "multi" -> raw.split(sep).filter { it.isNotBlank() }.toSet() == expected.split(sep).filter { it.isNotBlank() }.toSet()
                else -> {
                    val norm = { s: String -> if (f.caseSensitive) s.trim() else s.trim().lowercase() }
                    val candidates = (listOf(expected) + f.accept + expected.split('|')).map(norm).toSet()
                    norm(raw) in candidates
                }
            }
            checks.add(SimCheck("字段「${f.label}」", ok))
        }
    }
    val expectedPath = cfg.obj("target")?.array("expectedPath")?.let { arr -> (0 until arr.length()).map { arr.optString(it) } } ?: emptyList()
    if (expectedPath.isNotEmpty()) {
        checks.add(SimCheck("流程路径", path == expectedPath, "实际路径：" + path.joinToString(" → ")))
    }
    return gradeChecks(checks)
}
