package com.qian.emooo.ui.screens

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.key
import com.qian.emooo.core.QuestionGrade
import com.qian.emooo.core.QuestionGrader
import com.qian.emooo.data.AppStore
import com.qian.emooo.model.CategoryCatalog
import com.qian.emooo.model.Question
import com.qian.emooo.model.TrainingPackage
import com.qian.emooo.model.WorkedExample
import com.qian.emooo.ui.AppCard
import com.qian.emooo.ui.AppText
import com.qian.emooo.ui.EmptyState
import com.qian.emooo.ui.PackageImage
import com.qian.emooo.ui.Pill
import com.qian.emooo.ui.PrimaryButton
import com.qian.emooo.ui.ProgressLine
import com.qian.emooo.ui.QuestionView
import com.qian.emooo.ui.SecondaryButton
import com.qian.emooo.ui.TopBar
import com.qian.emooo.ui.initialAnswer
import ui.feice.mochi.basic.MochiSwitch
import ui.feice.mochi.list.MochiListRow
import ui.feice.mochi.list.MochiListSection
import ui.feice.mochi.navigation.MochiLazyLargeTitleScaffold
import ui.feice.mochi.theme.MochiTheme

@Composable
fun CoursesScreen(
    pkg: TrainingPackage?,
    store: AppStore,
    onImport: () -> Unit,
    onOpenCourse: (String) -> Unit,
) {
    if (pkg == null) {
        MochiLazyLargeTitleScaffold(title = "训练课程") {
            item { EmptyState("book", "还没有学习包", "导入学习包后，课程内容会出现在这里。", "导入学习包", onImport) }
        }
        return
    }
    val doneTotal = pkg.courses.sumOf { c -> c.lessons.count { "${c.id}::${it.id}" in store.completedLessons } }
    val totalLessons = pkg.courses.sumOf { it.lessons.size }
    var filter by remember { mutableStateOf<String?>(null) }
    val codes = pkg.courses.map { it.category }.filter { it.isNotBlank() }.distinct().sorted()
    MochiLazyLargeTitleScaffold(title = "训练课程", subtitle = "共 ${pkg.courses.size} 门课程 · 已完成 $doneTotal / $totalLessons 节") {
        if (pkg.courses.isEmpty()) {
            item { EmptyState("book", "学习包里没有课程", "这个包只提供了试卷或仿真，也可以在包内继续补充课程。") }
        } else {
            if (codes.isNotEmpty()) {
                item {
                    Row(
                        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Pill("全部", selected = filter == null, onClick = { filter = null })
                        for (c in codes) Pill(CategoryCatalog.name(c), selected = filter == c, onClick = { filter = c })
                    }
                }
            }
            val shown = pkg.courses.filter { filter == null || it.category == filter }
            item {
                MochiListSection(header = "课程列表", modifier = Modifier.padding(top = 4.dp)) {
                    for (c in shown) {
                        val done = c.lessons.count { "${c.id}::${it.id}" in store.completedLessons }
                        MochiListRow(
                            title = c.title,
                            subtitle = listOf(CategoryCatalog.name(c.category), c.description).filter { it.isNotBlank() }.joinToString(" · "),
                            value = "$done / ${c.lessons.size} 节",
                            chevron = true,
                            onClick = { onOpenCourse(c.id) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun CourseDetailScreen(pkg: TrainingPackage, store: AppStore, courseId: String, onBack: () -> Unit) {
    val course = pkg.course(courseId)
    if (course == null) {
        Column(Modifier.fillMaxSize()) {
            TopBar("课程", onBack = onBack)
            AppText("未找到课程 $courseId", modifier = Modifier.padding(16.dp), color = MochiTheme.colorScheme.error)
        }
        return
    }
    val cs = MochiTheme.colorScheme
    val done = course.lessons.count { "${course.id}::${it.id}" in store.completedLessons }
    var selected by remember { mutableStateOf(course.lessons.firstOrNull()?.id) }
    val lesson = course.lessons.firstOrNull { it.id == selected } ?: course.lessons.firstOrNull()
    Column(Modifier.fillMaxSize()) {
        TopBar(course.title, subtitle = "${CategoryCatalog.name(course.category)} · $done/${course.lessons.size} 节已完成", onBack = onBack)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 28.dp)) {
            if (course.description.isNotBlank()) {
                AppText(course.description, style = MochiTheme.textStyles.bodySmall, color = cs.onSurfaceVariant, modifier = Modifier.padding(bottom = 8.dp))
            }
            ProgressLine(if (course.lessons.isEmpty()) 0f else done.toFloat() / course.lessons.size)
            Spacer(Modifier.height(12.dp))
            if (lesson == null) {
                AppCard { AppText("这门课程还没有章节。", style = MochiTheme.textStyles.footnote, color = cs.onSurfaceVariant) }
            } else {
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (l in course.lessons) {
                        Pill(text = l.title, selected = l.id == lesson.id, onClick = { selected = l.id })
                    }
                }
                Spacer(Modifier.height(6.dp))
                AppText(lesson.title, style = MochiTheme.textStyles.titleLarge)
                Spacer(Modifier.height(10.dp))
                for (b in lesson.blocks) {
                    when (b.type) {
                        "heading" -> AppText(b.text, style = MochiTheme.textStyles.titleMedium, modifier = Modifier.padding(top = 8.dp, bottom = 4.dp))
                        "code" -> AppCard(Modifier.padding(vertical = 6.dp)) {
                            AppText(b.text, style = MochiTheme.textStyles.bodySmall.copy(fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace))
                        }
                        "list" -> Column(Modifier.padding(vertical = 4.dp)) {
                            for (item in b.items) AppText("· $item", style = MochiTheme.textStyles.bodyMedium, modifier = Modifier.padding(vertical = 2.dp))
                        }
                        "tip" -> AppCard(Modifier.padding(vertical = 6.dp)) {
                            AppText("提示", style = MochiTheme.textStyles.labelLarge, color = cs.tertiary)
                            AppText(b.text, style = MochiTheme.textStyles.bodySmall, color = cs.onSurfaceVariant, modifier = Modifier.padding(top = 3.dp))
                        }
                        "image" -> PackageImage(store, b.text, "", Modifier)
                        else -> AppText(b.text, style = MochiTheme.textStyles.bodyMedium, modifier = Modifier.padding(vertical = 4.dp))
                    }
                }
                if (lesson.examples.isNotEmpty()) {
                    Spacer(Modifier.height(16.dp))
                    AppText("例题精讲", style = MochiTheme.textStyles.titleLarge)
                    Spacer(Modifier.height(6.dp))
                    for (ex in lesson.examples) {
                        key(ex.id) { CourseExampleCard(pkg, store, ex) }
                    }
                }
                Spacer(Modifier.height(18.dp))
                AppCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            AppText("本章节", style = MochiTheme.textStyles.labelLarge, color = cs.onSurfaceVariant)
                            AppText("标记为已完成", style = MochiTheme.textStyles.titleMedium)
                        }
                        MochiSwitch(
                            checked = "${course.id}::${lesson.id}" in store.completedLessons,
                            onCheckedChange = { store.markLesson(course.id, lesson.id, it) },
                        )
                    }
                }
            }
        }
    }
}

/** 例题在课程页内完成：题目控件、判分、解析与答案都在当前章节，不跳转到题库。 */
@Composable
private fun CourseExampleCard(pkg: TrainingPackage, store: AppStore, ex: WorkedExample) {
    val cs = MochiTheme.colorScheme
    val linked: Question? = ex.questionId?.let { pkg.question(it) }
    val q = linked
    var answer by remember(q?.id) { mutableStateOf(q?.let { initialAnswer(it) }) }
    var checked by remember(q?.id) { mutableStateOf(false) }
    var grade by remember(q?.id) { mutableStateOf<QuestionGrade?>(null) }
    var error by remember(q?.id) { mutableStateOf<String?>(null) }
    val profile = pkg.scoring.profile(pkg.scoring.defaultProfile)

    AppCard(Modifier.padding(bottom = 9.dp)) {
        if (ex.title.isNotBlank()) {
            AppText(ex.title, style = MochiTheme.textStyles.labelLarge, color = cs.primary)
        }
        if (ex.stem.isNotBlank()) {
            Spacer(Modifier.height(4.dp))
            AppText(ex.stem, style = MochiTheme.textStyles.titleMedium)
        }
        if (q != null) {
            Spacer(Modifier.height(8.dp))
            QuestionView(
                q, answer, { if (!checked) { answer = it; error = null } }, store,
                enabled = !checked, showStem = ex.stem.isBlank(),
            )
            if (error != null) {
                AppText(error!!, color = cs.error, style = MochiTheme.textStyles.footnote, modifier = Modifier.padding(top = 6.dp))
            }
            if (checked && grade != null) {
                Spacer(Modifier.height(8.dp))
                AppText(
                    grade!!.feedback,
                    style = MochiTheme.textStyles.titleMedium,
                    color = if (grade!!.correct) cs.primary else cs.error,
                )
                AppText("标准答案：${grade!!.expectedText}", style = MochiTheme.textStyles.bodySmall, modifier = Modifier.padding(top = 4.dp))
                if (q.explanation.isNotBlank()) {
                    AppText("解析：${q.explanation}", style = MochiTheme.textStyles.bodySmall, color = cs.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp))
                }
                if (ex.steps.isNotEmpty()) {
                    Spacer(Modifier.height(8.dp))
                    AppText("解题步骤", style = MochiTheme.textStyles.labelLarge, color = cs.onSurfaceVariant)
                    for ((i, step) in ex.steps.withIndex()) {
                        AppText("${i + 1}. $step", style = MochiTheme.textStyles.bodyMedium, modifier = Modifier.padding(top = 4.dp))
                    }
                }
                if (ex.answer.isNotBlank()) {
                    AppText("例题答案：${ex.answer}", style = MochiTheme.textStyles.bodyMedium, color = cs.primary, modifier = Modifier.padding(top = 8.dp))
                }
            }
            Spacer(Modifier.height(8.dp))
            if (!checked && profile != null) {
                PrimaryButton("提交例题", {
                    if (isBlankExampleAnswer(q, answer)) {
                        error = "请先作答"
                    } else {
                        grade = QuestionGrader.grade(q, answer, profile)
                        checked = true
                    }
                }, Modifier.fillMaxWidth())
            } else if (checked) {
                SecondaryButton("重做这道例题", {
                    answer = initialAnswer(q)
                    checked = false
                    grade = null
                    error = null
                }, Modifier.fillMaxWidth())
            }
        } else {
            // 没有关联题目的纯讲解例题：直接展示分步解析
            if (ex.steps.isNotEmpty()) {
                Spacer(Modifier.height(8.dp))
                AppText("解题步骤", style = MochiTheme.textStyles.labelLarge, color = cs.onSurfaceVariant)
                for ((i, step) in ex.steps.withIndex()) {
                    AppText("${i + 1}. $step", style = MochiTheme.textStyles.bodyMedium, modifier = Modifier.padding(top = 4.dp))
                }
            }
            if (ex.answer.isNotBlank()) {
                AppText("答案：${ex.answer}", style = MochiTheme.textStyles.bodyMedium, color = cs.primary, modifier = Modifier.padding(top = 8.dp))
            }
        }
    }
}

private fun isBlankExampleAnswer(q: Question, answer: Any?): Boolean = when (q.type) {
    "multiple" -> (answer as? Collection<*>)?.isEmpty() ?: true
    "boolean", "single", "identify", "hotspot" -> answer == null || answer.toString().isBlank()
    "fill", "code-fill" -> ((answer as? List<*>)?.all { it?.toString().isNullOrBlank() } ?: true)
    "truth" -> ((answer as? List<*>)?.flatMap { row -> (row as? List<*>) ?: emptyList<Any?>() }?.all { it?.toString().isNullOrBlank() } ?: true)
    "sort" -> (answer as? List<*>)?.isEmpty() ?: true
    else -> answer?.toString().isNullOrBlank() == true
}
