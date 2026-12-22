package com.qian.emooo.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.qian.emooo.data.AppStore
import com.qian.emooo.model.CategoryCatalog
import com.qian.emooo.model.Manifest
import com.qian.emooo.model.TrainingPackage
import com.qian.emooo.ui.AppCard
import com.qian.emooo.ui.AppText
import com.qian.emooo.ui.PrimaryButton
import ui.feice.mochi.basic.MochiButton
import ui.feice.mochi.basic.MochiButtonStyle
import ui.feice.mochi.basic.MochiChip
import ui.feice.mochi.basic.Text
import ui.feice.mochi.list.MochiListRow
import ui.feice.mochi.list.MochiListSection
import ui.feice.mochi.navigation.MochiLazyLargeTitleScaffold
import ui.feice.mochi.theme.MochiTheme
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private const val PROFILE_PACKS = "packs"
private const val PROFILE_HISTORY = "history"
private const val PROFILE_ABOUT = "about"

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ProfileScreen(store: AppStore, onImport: () -> Unit) {
    val cs = MochiTheme.colorScheme
    val pkg = store.activePackage
    var section by remember { mutableStateOf(PROFILE_PACKS) }
    MochiLazyLargeTitleScaffold(title = "我的", subtitle = "学习包、成绩记录与开源信息") {
        item {
            FlowRow(
                Modifier.fillMaxWidth().padding(vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                MochiChip("学习包", selected = section == PROFILE_PACKS, onClick = { section = PROFILE_PACKS })
                MochiChip("成绩", selected = section == PROFILE_HISTORY, onClick = { section = PROFILE_HISTORY })
                MochiChip("关于", selected = section == PROFILE_ABOUT, onClick = { section = PROFILE_ABOUT })
            }
        }
        when (section) {
            PROFILE_HISTORY -> {
                item {
                    HistorySummary(store.history.size, store.history.map { it.overall })
                }
                item {
                    MochiListSection(header = "最近成绩", modifier = Modifier.padding(top = 4.dp)) {
                        if (store.history.isEmpty()) {
                            MochiListRow(title = "还没有成绩记录", subtitle = "完成练习、考试或仿真评分后会出现在这里")
                        } else {
                            for (h in store.history.take(20)) {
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
            }
            PROFILE_ABOUT -> {
                item {
                    MochiListSection(header = "应用", modifier = Modifier.padding(top = 4.dp)) {
                        MochiListRow(title = "应用", value = "易模")
                        MochiListRow(title = "开源协议", value = "GPL-3.0-or-later")
                        MochiListRow(title = "专业大类覆盖", value = "41–59")
                        MochiListRow(title = "仿真引擎", value = "6 类")
                        MochiListRow(
                            title = "内容来源",
                            subtitle = "应用本体不包含任何题库、课程、评分建议、建议文本和模拟题目；这些内容全部来自用户导入的 ZIP 学习包，评分由内置算法按包内权重与规则驱动。",
                        )
                    }
                }
                item {
                    AppText(
                        "完整包规范与 AI 生成手册见项目文档 docs/PACKAGE-AI-GUIDE.md",
                        modifier = Modifier.fillMaxWidth().padding(vertical = 18.dp),
                        style = MochiTheme.textStyles.footnote,
                        color = cs.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                }
            }
            else -> {
                item {
                    CurrentPackageCard(store, pkg, onImport)
                }
                if (pkg != null) {
                    item {
                        MochiListSection(header = "包信息", modifier = Modifier.padding(top = 4.dp)) {
                            if (pkg.manifest.author.isNotBlank()) MochiListRow(title = "作者", value = pkg.manifest.author)
                            if (pkg.manifest.license.isNotBlank()) MochiListRow(title = "内容许可", value = pkg.manifest.license)
                            if (pkg.manifest.description.isNotBlank()) MochiListRow(title = "包说明", subtitle = pkg.manifest.description)
                            val codes = pkg.manifest.categories.ifEmpty { pkg.categoryCodes.toList() }.sorted()
                            MochiListRow(
                                title = "覆盖大类",
                                subtitle = if (codes.isEmpty()) "未标注" else codes.joinToString("、") { it + " " + CategoryCatalog.name(it) },
                            )
                        }
                    }
                }
                item {
                    MochiListSection(header = "已安装的包", modifier = Modifier.padding(top = 4.dp)) {
                        if (store.packages.isEmpty()) {
                            MochiListRow(title = "暂无已安装的学习包")
                        } else {
                            for (m in store.packages) {
                                PackageRow(store, m, active = m.id == store.activeId, onUse = { store.setActive(m.id) }, onDelete = { store.deletePackage(m.id) })
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CurrentPackageCard(store: AppStore, pkg: TrainingPackage?, onImport: () -> Unit) {
    val cs = MochiTheme.colorScheme
    AppCard {
        if (pkg == null) {
            AppText("当前没有启用的学习包", style = MochiTheme.textStyles.titleMedium)
            Spacer(Modifier.height(4.dp))
            AppText("导入 ZIP 学习包后，课程、题库、试卷与仿真会出现在这里。", style = MochiTheme.textStyles.bodySmall, color = cs.onSurfaceVariant)
            Spacer(Modifier.height(12.dp))
            PrimaryButton("导入学习包", onImport, Modifier.fillMaxWidth())
        } else {
            Row(verticalAlignment = Alignment.CenterVertically) {
                com.qian.emooo.ui.PackageIcon(
                    store = store,
                    packId = pkg.manifest.id,
                    iconPath = pkg.manifest.icon,
                    iconSize = 52.dp,
                )
                Spacer(Modifier.padding(start = 12.dp))
                Column(Modifier.weight(1f)) {
                    AppText("当前学习包", style = MochiTheme.textStyles.labelLarge, color = cs.onSurfaceVariant)
                    AppText(pkg.manifest.name, style = MochiTheme.textStyles.titleLarge, maxLines = 2)
                    AppText(
                        "v${pkg.manifest.version} · ${pkg.manifest.id}",
                        style = MochiTheme.textStyles.footnote, color = cs.onSurfaceVariant,
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PackageStat("课程", pkg.courses.size.toString(), Modifier.weight(1f))
                PackageStat("题目", pkg.questions.size.toString(), Modifier.weight(1f))
                PackageStat("仿真", pkg.simulations.size.toString(), Modifier.weight(1f))
                PackageStat("试卷", pkg.exams.size.toString(), Modifier.weight(1f))
            }
            Spacer(Modifier.height(12.dp))
            PrimaryButton("导入 / 更新学习包", onImport, Modifier.fillMaxWidth())
        }
    }
}

@Composable
private fun PackageStat(label: String, value: String, modifier: Modifier = Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        AppText(value, style = MochiTheme.textStyles.titleMedium)
        AppText(label, style = MochiTheme.textStyles.footnote, color = MochiTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun HistorySummary(count: Int, scores: List<Double>) {
    AppCard {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PackageStat("记录", count.toString(), Modifier.weight(1f))
            PackageStat("平均分", if (scores.isEmpty()) "—" else "%.0f".format(scores.average()), Modifier.weight(1f))
            PackageStat("最高分", if (scores.isEmpty()) "—" else "%.0f".format(scores.maxOrNull() ?: 0.0), Modifier.weight(1f))
        }
    }
}

@Composable
private fun PackageRow(store: AppStore, m: Manifest, active: Boolean, onUse: () -> Unit, onDelete: () -> Unit) {
    MochiListRow(
        title = m.name,
        subtitle = "v${m.version} · ${m.id}",
        leading = {
            com.qian.emooo.ui.PackageIcon(
                store = store, packId = m.id, iconPath = m.icon, iconSize = 38.dp,
            )
        },
        value = if (active) "当前使用" else null,
        onClick = if (active) null else onUse,
        chevron = !active,
        trailing = {
            Row(horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.CenterVertically) {
                MochiButton(onClick = onDelete, style = MochiButtonStyle.Text, minHeight = 36.dp) { Text("删除") }
            }
        },
        modifier = Modifier.padding(end = 4.dp),
    )
}
