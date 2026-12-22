package com.qian.emooo.ui.screens

import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.qian.emooo.core.ExamBuilder
import com.qian.emooo.model.CategoryCatalog
import com.qian.emooo.model.Exam
import com.qian.emooo.model.TrainingPackage
import com.qian.emooo.ui.EmptyState
import ui.feice.mochi.list.MochiListRow
import ui.feice.mochi.list.MochiListSection
import ui.feice.mochi.navigation.MochiLazyLargeTitleScaffold
import ui.feice.mochi.theme.MochiTheme

@Composable
fun ExamsScreen(
    pkg: TrainingPackage?,
    onImport: () -> Unit,
    onStartExam: (String) -> Unit,
) {
    if (pkg == null) {
        MochiLazyLargeTitleScaffold(title = "模拟考试") {
            item { EmptyState("clipboard", "还没有学习包", "导入学习包后，试卷会出现在这里。", "导入学习包", onImport) }
        }
        return
    }
    MochiLazyLargeTitleScaffold(title = "模拟考试", subtitle = "${pkg.exams.size} 套试卷 · 限时作答并按包内评分方案评分") {
        if (pkg.exams.isEmpty()) {
            item { EmptyState("clipboard", "学习包里没有试卷", "可以继续在学习包中添加 exams.json 配置。") }
        } else {
            item {
                MochiListSection(header = "试卷") {
                    for (exam in pkg.exams) {
                        ExamRow(pkg, exam, onClick = { onStartExam(exam.id) })
                    }
                }
            }
        }
    }
}

@Composable
private fun ExamRow(pkg: TrainingPackage, exam: Exam, onClick: () -> Unit) {
    val built = remember(exam.id) { ExamBuilder.build(pkg, exam) }
    val desc = listOf(
        CategoryCatalog.name(exam.category),
        "${exam.durationMinutes} 分钟",
        "${built.questions.size} 题 / ${built.simulations.size} 个仿真",
        "满分 ${"%.0f".format(built.totalPoints)}",
    ).joinToString(" · ")
    MochiListRow(
        title = exam.title,
        subtitle = listOf(exam.description, desc).filter { it.isNotBlank() }.joinToString("\n"),
        value = "开始",
        chevron = true,
        onClick = onClick,
        enabled = built.questions.isNotEmpty() || built.simulations.isNotEmpty(),
    )
}
