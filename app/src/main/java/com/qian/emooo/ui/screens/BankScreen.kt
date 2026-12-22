package com.qian.emooo.ui.screens

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.qian.emooo.model.CategoryCatalog
import com.qian.emooo.model.Question
import com.qian.emooo.model.Simulation
import com.qian.emooo.model.TrainingPackage
import com.qian.emooo.ui.AppText
import com.qian.emooo.ui.EmptyState
import com.qian.emooo.ui.PrimaryButton
import ui.feice.mochi.basic.MochiChip
import ui.feice.mochi.basic.MochiTextField
import ui.feice.mochi.list.MochiListRow
import ui.feice.mochi.list.MochiListSection
import ui.feice.mochi.list.mochiListSection
import ui.feice.mochi.list.rows
import ui.feice.mochi.navigation.MochiLazyLargeTitleScaffold
import ui.feice.mochi.theme.MochiTheme
import kotlin.math.min

@Composable
fun BankScreen(
    pkg: TrainingPackage?,
    onImport: () -> Unit,
    onStartPractice: (List<Question>, String) -> Unit,
    onOpenSim: (String) -> Unit,
) {
    if (pkg == null) {
        MochiLazyLargeTitleScaffold(title = "题库与仿真") {
            item { EmptyState("library", "还没有学习包", "导入学习包后，题库和仿真会出现在这里。", "导入学习包", onImport) }
        }
        return
    }
    val cs = MochiTheme.colorScheme
    var mode by remember { mutableStateOf("questions") }
    var category by remember { mutableStateOf<String?>(null) }
    var query by remember { mutableStateOf("") }
    val categories = (pkg.questions.map { it.category } + pkg.simulations.map { it.category }).filter { it.isNotBlank() }.distinct().sorted()
    MochiLazyLargeTitleScaffold(
        title = "题库与仿真",
        subtitle = "${pkg.questions.size} 道题 · ${pkg.simulations.size} 个仿真",
        searchBar = {
            MochiTextField(
                value = query,
                onValueChange = { query = it },
                modifier = Modifier.fillMaxWidth(),
                placeholder = if (mode == "questions") "搜索题干、知识点或标签" else "搜索仿真标题、说明或引擎",
                clearButton = true,
            )
        },
    ) {
        item {
            Row(Modifier.padding(vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MochiChip("题目 ${pkg.questions.size}", selected = mode == "questions", onClick = { mode = "questions"; category = null })
                MochiChip("仿真 ${pkg.simulations.size}", selected = mode == "sims", onClick = { mode = "sims"; category = null })
            }
        }
        item {
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                MochiChip("全部", selected = category == null, onClick = { category = null })
                for (c in categories) MochiChip(CategoryCatalog.name(c), selected = category == c, onClick = { category = c })
            }
        }
        if (mode == "questions") {
            val pool = pkg.questions.filter { q ->
                (category == null || q.category == category) &&
                    (query.isBlank() || q.stem.contains(query, true) || q.topic.contains(query, true) || q.tags.any { it.contains(query, true) })
            }
            item {
                Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    AppText("匹配 ${pool.size} 题", style = MochiTheme.textStyles.footnote, color = cs.onSurfaceVariant, modifier = Modifier.weight(1f))
                    PrimaryButton(
                        "随机练习 ${min(pool.size, 10)} 题",
                        onClick = { if (pool.isNotEmpty()) onStartPractice(pool.shuffled().take(10), "随机练习") },
                        enabled = pool.isNotEmpty(),
                    )
                }
            }
            if (pool.isEmpty()) {
                item { EmptyState("library", "没有匹配的题目", "换个分类或关键词试试。") }
            } else {
                mochiListSection(key = "questions") {
                    rows(pool, key = { it.id }) { q ->
                        MochiListRow(
                            title = q.topic.ifBlank { typeLabel(q.type) },
                            subtitle = CategoryCatalog.name(q.category) + " · " + q.stem.replace("\n", " "),
                            value = q.points.let { if (it == it.toInt().toDouble()) "${it.toInt()} 分" else "%.1f 分".format(it) },
                            chevron = true,
                            onClick = { onStartPractice(listOf(q), "单题练习") },
                        )
                    }
                }
            }
        } else {
            val pool = pkg.simulations.filter { s ->
                (category == null || s.category == category) &&
                    (query.isBlank() || s.title.contains(query, true) || s.description.contains(query, true) || engineLabel(s.engine).contains(query, true))
            }
            item {
                AppText(
                    "匹配 ${pool.size} 个仿真",
                    modifier = Modifier.padding(vertical = 8.dp),
                    style = MochiTheme.textStyles.footnote, color = cs.onSurfaceVariant,
                )
            }
            if (pool.isEmpty()) {
                item { EmptyState("flask", "没有匹配的仿真", "换个分类或关键词试试。") }
            } else {
                mochiListSection(key = "simulations") {
                    rows(pool, key = { it.id }) { sim ->
                        MochiListRow(
                            title = sim.title,
                            subtitle = engineLabel(sim.engine) + (if (sim.description.isNotBlank()) " · " + sim.description else ""),
                            value = if (sim.mode == "sandbox") "自由练习" else sim.points.let { if (it == it.toInt().toDouble()) "${it.toInt()} 分" else "%.1f 分".format(it) },
                            chevron = true,
                            onClick = { onOpenSim(sim.id) },
                        )
                    }
                }
            }
        }
    }
}

private fun typeLabel(type: String): String = when (type) {
    "single" -> "单选"; "multiple" -> "多选"; "boolean" -> "判断"; "fill" -> "填空"
    "code-fill" -> "代码填空"; "numeric" -> "计算"; "short" -> "简答"; "code" -> "代码"
    "sort" -> "排序"; "truth" -> "真值表"; "hotspot" -> "点选"; "identify" -> "识别"
    else -> type
}

fun engineLabel(engine: String): String = when (engine) {
    "circuit" -> "电路仿真"
    "python" -> "Python 编程"
    "topology" -> "拓扑/流程仿真"
    "assembly3d" -> "3D 装配仿真"
    "form" -> "表单流程仿真"
    "lab" -> "虚拟实验"
    else -> engine
}
