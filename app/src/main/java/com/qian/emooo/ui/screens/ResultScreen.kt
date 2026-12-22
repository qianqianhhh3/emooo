package com.qian.emooo.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.qian.emooo.core.ScoringResult
import com.qian.emooo.ui.AppCard
import com.qian.emooo.ui.AppText
import com.qian.emooo.ui.PrimaryButton
import com.qian.emooo.ui.ProgressLine
import com.qian.emooo.ui.SectionLabel
import com.qian.emooo.ui.TopBar
import ui.feice.mochi.basic.MochiProgressRing
import ui.feice.mochi.list.MochiListRow
import ui.feice.mochi.list.MochiListSection
import ui.feice.mochi.basic.Text
import ui.feice.mochi.shape.MochiRoundedRectangle
import ui.feice.mochi.theme.MochiTheme

@Composable
fun ResultScreen(
    result: ScoringResult,
    title: String,
    kind: String,
    packName: String,
    onBack: () -> Unit,
) {
    val cs = MochiTheme.colorScheme
    val kindLabel = when (kind) {
        "exam" -> "模拟考试"
        "simulation" -> "仿真练习"
        else -> "练习"
    }
    Column(Modifier.fillMaxSize()) {
        TopBar(title = "评分结果", subtitle = "$packName · $kindLabel", onBack = onBack)
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            AppCard(Modifier.padding(top = 4.dp)) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                    MochiProgressRing(
                        progress = (result.overall / 100f).toFloat(),
                        size = 132.dp,
                        strokeWidth = 11.dp,
                        color = if (result.passed) cs.primary else cs.error,
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("%.0f".format(result.overall), style = MochiTheme.textStyles.headlineLarge, color = cs.onSurface)
                            Text("百分制", style = MochiTheme.textStyles.footnote, color = cs.onSurfaceVariant)
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    AppText(result.masteryName, style = MochiTheme.textStyles.titleLarge)
                    Spacer(Modifier.height(4.dp))
                    AppText(
                        if (result.passed) "已达到合格线 ${result.passScore.toInt()}" else "合格线 ${result.passScore.toInt()}，继续加油",
                        style = MochiTheme.textStyles.footnote,
                        color = if (result.passed) cs.primary else cs.error,
                    )
                    Spacer(Modifier.height(4.dp))
                    AppText("原始得分 ${"%.1f".format(result.earned)} / ${"%.1f".format(result.possible)}", style = MochiTheme.textStyles.footnote, color = cs.onSurfaceVariant)
                    AppText("评分方案：${result.profileName}", style = MochiTheme.textStyles.footnote, color = cs.onSurfaceVariant)
                }
            }
            SectionLabel("能力维度", Modifier.fillMaxWidth().padding(top = 6.dp))
            AppCard {
                val dims = result.dimensions.filter { it.ratio != null }
                if (dims.isEmpty()) {
                    AppText("本次没有可统计的维度数据。", style = MochiTheme.textStyles.footnote, color = cs.onSurfaceVariant)
                }
                for (d in dims) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        AppText(d.name, modifier = Modifier.weight(1f), style = MochiTheme.textStyles.labelLarge)
                        AppText("${((d.ratio ?: 0.0) * 100).toInt()}% · 权重 ${"%.0f".format(d.weight)}", style = MochiTheme.textStyles.footnote, color = cs.onSurfaceVariant)
                    }
                    Spacer(Modifier.height(5.dp))
                    ProgressLine((d.ratio ?: 0.0).toFloat())
                    Spacer(Modifier.height(12.dp))
                }
            }
            if (result.recommendations.isNotEmpty()) {
                SectionLabel("评分建议", Modifier.fillMaxWidth().padding(top = 6.dp))
                for (r in result.recommendations) {
                    AppCard(Modifier.padding(bottom = 10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                Modifier.background(
                                    if (r.severity == "error" || r.severity == "danger" || r.severity == "warn") cs.errorContainer else cs.primaryContainer,
                                    MochiRoundedRectangle(10.dp),
                                ).padding(horizontal = 8.dp, vertical = 4.dp),
                            ) {
                                AppText(
                                    if (r.severity == "error" || r.severity == "danger") "重点" else if (r.severity == "warn") "注意" else "建议",
                                    style = MochiTheme.textStyles.labelSmall,
                                    color = if (r.severity == "error" || r.severity == "danger" || r.severity == "warn") cs.onErrorContainer else cs.onPrimaryContainer,
                                )
                            }
                            Spacer(Modifier.padding(start = 8.dp))
                            AppText(r.title, style = MochiTheme.textStyles.titleMedium, modifier = Modifier.weight(1f))
                        }
                        if (r.message.isNotBlank()) {
                            Spacer(Modifier.height(6.dp))
                            AppText(r.message, style = MochiTheme.textStyles.bodySmall, color = cs.onSurfaceVariant)
                        }
                        for (a in r.actions) {
                            AppText("· $a", style = MochiTheme.textStyles.bodySmall, modifier = Modifier.padding(top = 4.dp))
                        }
                    }
                }
            }
            MochiListSection(
                header = "逐项明细",
                modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
            ) {
                for ((i, o) in result.outcomes.withIndex()) {
                    val ok = o.unanswered.not() && o.earned >= o.possible - 1e-6
                    MochiListRow(
                        title = (i + 1).toString() + ". " + o.title.ifBlank { o.id },
                        subtitle = o.feedback.ifBlank { null },
                        value = "${"%.1f".format(o.earned)}/${"%.1f".format(o.possible)}",
                    )
                }
            }
            Spacer(Modifier.height(22.dp))
            PrimaryButton("返回", onBack, Modifier.fillMaxWidth())
        }
    }
}
