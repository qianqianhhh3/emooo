package com.qian.emooo.sim

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.qian.emooo.data.array
import com.qian.emooo.data.boolOr
import com.qian.emooo.data.obj
import com.qian.emooo.data.objects
import com.qian.emooo.data.stringOr
import com.qian.emooo.model.Simulation
import com.qian.emooo.ui.PrimaryButton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import ui.feice.mochi.basic.MochiButton
import ui.feice.mochi.basic.MochiButtonStyle
import ui.feice.mochi.basic.MochiTextField
import ui.feice.mochi.basic.Text
import ui.feice.mochi.shape.MochiRoundedRectangle
import ui.feice.mochi.theme.MochiTheme

private data class PyTest(val name: String, val stdin: String, val expectedOutput: String, val hidden: Boolean)

@Composable
fun PythonSimulation(sim: Simulation, onResult: (Double, String) -> Unit) {
    val cfg = sim.config
    val cs = MochiTheme.colorScheme
    val tests = remember(sim.id) {
        (cfg.array("tests") ?: org.json.JSONArray()).objects().mapIndexed { i, t ->
            PyTest(
                name = t.stringOr("name", "用例 ${i + 1}"),
                stdin = t.stringOr("stdin", ""),
                expectedOutput = t.stringOr("expectedOutput", ""),
                hidden = t.boolOr("hidden", false),
            )
        }
    }
    val starter = remember(sim.id) { cfg.stringOr("starterCode", "") }
    var code by remember(sim.id) { mutableStateOf(starter) }
    var stdin by remember(sim.id) { mutableStateOf(tests.firstOrNull { !it.hidden }?.stdin ?: tests.firstOrNull()?.stdin ?: "") }
    var output by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var running by remember { mutableStateOf(false) }
    var feedback by remember { mutableStateOf<String?>(null) }
    var testResults by remember { mutableStateOf<List<Boolean>?>(null) }
    val scope = rememberCoroutineScope()
    val hint = cfg.stringOr("hint", "")
    val timeout = cfg.intOrSafe("timeoutMs", 2000).toLong().coerceIn(100, 5000)

    fun runOnce() {
        if (running) return
        running = true
        scope.launch {
            val result = withContext(Dispatchers.Default) { PythonEngine.run(code, stdin, timeout.toInt()) }
            output = result.output
            error = result.error
            running = false
        }
    }

    fun submitAll() {
        if (running) return
        if (tests.isEmpty()) {
            feedback = "该题目没有配置测试用例"
            onResult(0.0, feedback!!)
            return
        }
        running = true
        scope.launch {
            val results = withContext(Dispatchers.Default) {
                tests.map { t ->
                    val r = PythonEngine.run(code, t.stdin, timeout.toInt())
                    r.error == null && PythonEngine.outputMatches(t.expectedOutput, r.output)
                }
            }
            testResults = results
            val passed = results.count { it }
            val ratio = passed.toDouble() / tests.size
            val failed = results.mapIndexedNotNull { i, ok -> if (!ok) tests[i].name else null }
            feedback = if (failed.isEmpty()) "全部 ${tests.size} 个测试通过" else "通过 $passed/${tests.size}；未通过：${failed.joinToString("、")}"
            running = false
            onResult(ratio, feedback!!)
        }
    }

    Column(Modifier.fillMaxWidth()) {
        if (sim.description.isNotBlank()) {
            Text(sim.description, style = MochiTheme.textStyles.footnote, color = cs.onSurfaceVariant, modifier = Modifier.padding(vertical = 4.dp))
        }
        if (hint.isNotBlank()) {
            Text("提示：$hint", style = MochiTheme.textStyles.footnote, color = cs.tertiary, modifier = Modifier.padding(vertical = 4.dp))
        }
        Spacer(Modifier.height(6.dp))
        MochiTextField(
            value = code,
            onValueChange = { code = it },
            modifier = Modifier.fillMaxWidth().heightIn(min = 210.dp),
            placeholder = "在这里编写 Python 代码",
            singleLine = false,
            maxLines = 24,
            textStyle = MochiTheme.textStyles.bodyMedium.copy(fontFamily = FontFamily.Monospace, fontSize = 13.sp),
            clearButton = false,
        )
        Spacer(Modifier.height(8.dp))
        MochiTextField(
            value = stdin,
            onValueChange = { stdin = it },
            modifier = Modifier.fillMaxWidth(),
            placeholder = "程序的标准输入（每行一项）",
            singleLine = false,
            maxLines = 4,
            textStyle = MochiTheme.textStyles.bodyMedium.copy(fontFamily = FontFamily.Monospace, fontSize = 13.sp),
        )
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            MochiButton(onClick = { runOnce() }, enabled = !running, style = MochiButtonStyle.Tonal, minHeight = 44.dp) {
                Text(if (running) "运行中…" else "运行代码")
            }
            MochiButton(onClick = { code = starter; output = ""; error = null; feedback = null; testResults = null }, style = MochiButtonStyle.Text, minHeight = 44.dp) {
                Text("还原初始代码")
            }
            Spacer(Modifier.weight(1f))
            Text("${code.lines().size} 行", style = MochiTheme.textStyles.footnote, color = cs.onSurfaceVariant)
        }
        Spacer(Modifier.height(8.dp))
        Column(
            Modifier.fillMaxWidth().background(cs.surfaceContainerLowest, MochiRoundedRectangle(18.dp)).padding(12.dp),
        ) {
            Text("控制台", style = MochiTheme.textStyles.labelLarge, color = cs.onSurfaceVariant)
            Spacer(Modifier.height(4.dp))
            val shown = when {
                error != null -> error!!
                output.isBlank() -> "（还没有输出）"
                else -> output.trimEnd('\n')
            }
            Text(
                shown,
                style = MochiTheme.textStyles.bodySmall.copy(fontFamily = FontFamily.Monospace, fontSize = 13.sp),
                color = if (error != null) cs.error else cs.onSurface,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        if (tests.isNotEmpty()) {
            Spacer(Modifier.height(10.dp))
            Text("测试用例", style = MochiTheme.textStyles.labelLarge, color = cs.onSurfaceVariant)
            Row(Modifier.horizontalScroll(rememberScrollState()).padding(vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                tests.forEachIndexed { i, t ->
                    val ok = testResults?.getOrNull(i)
                    val badge = when (ok) { true -> "✓"; false -> "✗"; null -> "·" }
                    Column(
                        Modifier.background(cs.surfaceContainerLow, MochiRoundedRectangle(14.dp)).padding(10.dp),
                    ) {
                        Text("$badge ${t.name}", style = MochiTheme.textStyles.labelMedium, color = when (ok) { true -> cs.primary; false -> cs.error; null -> cs.onSurfaceVariant })
                        if (!t.hidden) {
                            if (t.stdin.isNotBlank()) Text("输入：${t.stdin.replace("\n", "⏎")}", style = MochiTheme.textStyles.footnote, color = cs.onSurfaceVariant)
                            Text("期望输出：${t.expectedOutput.replace("\n", "⏎")}", style = MochiTheme.textStyles.footnote, color = cs.onSurfaceVariant)
                        } else {
                            Text("隐藏用例，提交后显示通过情况", style = MochiTheme.textStyles.footnote, color = cs.onSurfaceVariant)
                        }
                    }
                }
            }
        }
        if (sim.mode != "sandbox") {
            Spacer(Modifier.height(10.dp))
            PrimaryButton("提交全部测试并评分", { submitAll() }, Modifier.fillMaxWidth(), enabled = !running)
            if (feedback != null) {
                Text(feedback!!, color = if (feedback!!.startsWith("全部")) cs.primary else cs.error, style = MochiTheme.textStyles.footnote, modifier = Modifier.padding(top = 8.dp))
            }
        } else {
            Text("自由练习模式：可反复运行代码，不计分。", style = MochiTheme.textStyles.footnote, color = cs.onSurfaceVariant, modifier = Modifier.padding(top = 8.dp))
        }
    }
}

private fun org.json.JSONObject.intOrSafe(key: String, default: Int): Int = if (has(key) && !isNull(key)) optInt(key, default) else default
