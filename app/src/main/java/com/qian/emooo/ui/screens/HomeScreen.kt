package com.qian.emooo.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.qian.emooo.data.AppStore
import com.qian.emooo.model.CategoryCatalog
import com.qian.emooo.model.TrainingPackage
import com.qian.emooo.ui.AppCard
import com.qian.emooo.ui.AppText
import com.qian.emooo.ui.EmptyState
import com.qian.emooo.ui.OutlinedButton
import com.qian.emooo.ui.PrimaryButton
import com.qian.emooo.ui.SecondaryButton
import ui.feice.mochi.icons.MochiIonicon
import ui.feice.mochi.list.MochiListRow
import ui.feice.mochi.list.MochiListSection
import ui.feice.mochi.navigation.MochiLazyLargeTitleScaffold
import ui.feice.mochi.shape.MochiRoundedRectangle
import ui.feice.mochi.theme.MochiTheme
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun HomeScreen(
    pkg: TrainingPackage?,
    store: AppStore,
    onImport: () -> Unit,
    onOpenCourse: (String) -> Unit,
    onStartPractice: () -> Unit,
    onGoExams: () -> Unit,
) {
    val cs = MochiTheme.colorScheme
    if (pkg == null) {
        MochiLazyLargeTitleScaffold(title = "首页", subtitle = "单招 / 高职专招训练与仿真") {
            item {
                Column(Modifier.fillMaxWidth()) {
                    EmptyState(
                        icon = "cube",
                        title = "还没有学习包",
                        message = "应用本身不内置题库、课程、评分建议或仿真题目。导入一个符合规范的 ZIP 学习包后即可开始。",
                        action = "导入学习包",
                        onAction = onImport,
                    )
                }
            }
        }
        return
    }
    val codes = (pkg.manifest.categories.ifEmpty { pkg.categoryCodes.toList() }).sorted()
    val totalLessons = pkg.courses.sumOf { it.lessons.size }
    val completed = pkg.courses.sumOf { c -> c.lessons.count { l -> "${c.id}::${l.id}" in store.completedLessons } }
    val continueCourse = pkg.courses.firstOrNull { c -> c.lessons.any { l -> "${c.id}::${l.id}" !in store.completedLessons } } ?: pkg.courses.firstOrNull()

    MochiLazyLargeTitleScaffold(title = "首页", subtitle = "来自学习包「${pkg.manifest.name}」") {
        item {
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                AppCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        com.qian.emooo.ui.PackageIcon(
                            store = store,
                            packId = pkg.manifest.id,
                            iconPath = pkg.manifest.icon,
                            iconSize = 46.dp,
                        )
                        Spacer(Modifier.padding(start = 12.dp))
                        Column(Modifier.weight(1f)) {
                            AppText(pkg.manifest.name, style = MochiTheme.textStyles.titleLarge, maxLines = 2)
                            AppText("v${pkg.manifest.version} · ${pkg.manifest.author.ifBlank { "未署名作者" }}", style = MochiTheme.textStyles.footnote, color = cs.onSurfaceVariant)
                        }
                    }
                    if (pkg.manifest.description.isNotBlank()) {
                        Spacer(Modifier.height(10.dp))
                        AppText(pkg.manifest.description, style = MochiTheme.textStyles.bodySmall, color = cs.onSurfaceVariant, maxLines = 4)
                    }
                    Spacer(Modifier.height(14.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Stat("课程", pkg.courses.size.toString(), Modifier.weight(1f))
                        Stat("题目", pkg.questions.size.toString(), Modifier.weight(1f))
                        Stat("试卷", pkg.exams.size.toString(), Modifier.weight(1f))
                        Stat("仿真", pkg.simulations.size.toString(), Modifier.weight(1f))
                    }
                    Spacer(Modifier.height(10.dp))
                    AppText(
                        "已覆盖大类：" + if (codes.isEmpty()) "未标注" else codes.joinToString("、") { it + " " + CategoryCatalog.name(it) },
                        style = MochiTheme.textStyles.footnote, color = cs.onSurfaceVariant,
                    )
                }
                if (continueCourse != null) {
                    AppCard(onClick = { onOpenCourse(continueCourse.id) }) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(40.dp).clip(MochiRoundedRectangle(12.dp)).background(cs.secondaryContainer), contentAlignment = Alignment.Center) {
                                MochiIonicon("book", size = 22.dp, tint = cs.onSecondaryContainer, contentDescription = null)
                            }
                            Spacer(Modifier.padding(start = 10.dp))
                            Column(Modifier.weight(1f)) {
                                AppText("继续学习", style = MochiTheme.textStyles.labelLarge, color = cs.onSurfaceVariant)
                                AppText(continueCourse.title, style = MochiTheme.textStyles.titleMedium, maxLines = 1)
                                AppText("总进度 $completed / $totalLessons 节", style = MochiTheme.textStyles.footnote, color = cs.onSurfaceVariant)
                            }
                            MochiIonicon("chevron-forward", size = 22.dp, tint = cs.onSurfaceVariant, contentDescription = null)
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PrimaryButton("开始随机练习", onStartPractice, Modifier.weight(1f), enabled = pkg.questions.isNotEmpty())
                    SecondaryButton("模拟考试", onGoExams, Modifier.weight(1f), enabled = pkg.exams.isNotEmpty())
                }
                OutlinedButton("导入 / 更换学习包", onImport, Modifier.fillMaxWidth())
            }
        }
        item {
            MochiListSection(
                header = "最近成绩",
                modifier = Modifier.padding(top = 8.dp),
            ) {
                if (store.history.isEmpty()) {
                    MochiListRow(title = "还没有练习记录", subtitle = "完成一次练习、考试或仿真评分后会出现在这里")
                } else {
                    store.history.take(5).forEach { h ->
                        MochiListRow(
                            title = h.title,
                            subtitle = (when (h.kind) { "exam" -> "模拟考试"; "simulation" -> "仿真练习"; else -> "题目练习" }) +
                                " · " + SimpleDateFormat("MM-dd HH:mm", Locale.getDefault()).format(Date(h.timestamp)) + " · " + h.masteryName,
                            value = "%.0f 分".format(h.overall),
                        )
                    }
                }
            }
        }
        item {
            AppText(
                "应用不预置任何题库、课程、建议与模拟题目；内容与评分权重均来自用户导入包。",
                modifier = Modifier.fillMaxWidth().padding(vertical = 18.dp),
                style = MochiTheme.textStyles.footnote,
                color = cs.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
private fun Stat(label: String, value: String, modifier: Modifier = Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        AppText(value, style = MochiTheme.textStyles.titleLarge)
        AppText(label, style = MochiTheme.textStyles.footnote, color = MochiTheme.colorScheme.onSurfaceVariant)
    }
}
