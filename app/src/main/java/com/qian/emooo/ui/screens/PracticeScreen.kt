package com.qian.emooo.ui.screens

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
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.qian.emooo.core.QuestionGrade
import com.qian.emooo.core.QuestionGrader
import com.qian.emooo.core.ScoringEngine
import com.qian.emooo.core.ScoringOptions
import com.qian.emooo.core.ScoringResult
import com.qian.emooo.core.toOutcome
import com.qian.emooo.data.AppStore
import com.qian.emooo.data.HistoryEntry
import com.qian.emooo.model.Question
import com.qian.emooo.model.TrainingPackage
import com.qian.emooo.ui.AppCard
import com.qian.emooo.ui.AppText
import com.qian.emooo.ui.PrimaryButton
import com.qian.emooo.ui.QuestionView
import com.qian.emooo.ui.SecondaryButton
import com.qian.emooo.ui.TopBar
import com.qian.emooo.ui.initialAnswer
import ui.feice.mochi.basic.Text
import ui.feice.mochi.theme.MochiTheme
import java.util.UUID

@Composable
fun PracticeScreen(
    pkg: TrainingPackage,
    store: AppStore,
    questions: List<Question>,
    title: String,
    profileId: String,
    onBack: () -> Unit,
    onFinish: (ScoringResult, String, String) -> Unit,
) {
    val profile = pkg.scoring.profile(profileId)
    if (profile == null || questions.isEmpty()) {
        Column(Modifier.fillMaxSize()) {
            TopBar("练习", onBack = onBack)
            AppText("没有可练习的题目。", modifier = Modifier.padding(16.dp), color = MochiTheme.colorScheme.error)
        }
        return
    }
    val cs = MochiTheme.colorScheme
    var index by remember { mutableStateOf(0) }
    val q = questions[index]
    var answer by remember(index, q.id) { mutableStateOf(initialAnswer(q)) }
    var checked by remember(index, q.id) { mutableStateOf(false) }
    var grade by remember(index, q.id) { mutableStateOf<QuestionGrade?>(null) }
    var outcomes by remember { mutableStateOf(emptyList<com.qian.emooo.core.ItemOutcome>()) }
    var error by remember(index, q.id) { mutableStateOf<String?>(null) }

    Column(Modifier.fillMaxSize()) {
        TopBar(title = title, subtitle = "第 ${index + 1} / ${questions.size} 题", onBack = onBack)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 24.dp)) {
            AppCard {
                Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                    AppText(
                        when (q.type) {
                            "single" -> "单选"; "multiple" -> "多选"; "boolean" -> "判断"; "fill" -> "填空"
                            "code-fill" -> "代码填空"; "numeric" -> "计算"; "short" -> "简答"; "code" -> "代码"
                            "sort" -> "排序"; "truth" -> "真值表"; "hotspot" -> "点选"; "identify" -> "识别"
                            else -> q.type
                        },
                        style = MochiTheme.textStyles.labelLarge, color = cs.primary,
                    )
                    Spacer(Modifier.padding(start = 10.dp))
                    AppText("难度 ${q.difficulty} · ${q.points.toInt()} 分", style = MochiTheme.textStyles.footnote, color = cs.onSurfaceVariant)
                    Spacer(Modifier.weight(1f))
                    AppText(com.qian.emooo.model.CategoryCatalog.name(q.category), style = MochiTheme.textStyles.footnote, color = cs.onSurfaceVariant)
                }
                Spacer(Modifier.height(10.dp))
                QuestionView(q, answer, { answer = it; error = null }, store, enabled = !checked)
            }
            if (error != null) {
                AppText(error!!, color = cs.error, style = MochiTheme.textStyles.footnote, modifier = Modifier.padding(top = 8.dp, start = 4.dp))
            }
            if (checked && grade != null) {
                Spacer(Modifier.height(12.dp))
                AppCard {
                    AppText(
                        grade!!.feedback,
                        style = MochiTheme.textStyles.titleMedium,
                        color = if (grade!!.correct) cs.primary else cs.error,
                    )
                    Spacer(Modifier.height(6.dp))
                    AppText("标准答案：${grade!!.expectedText}", style = MochiTheme.textStyles.bodySmall)
                    if (q.explanation.isNotBlank()) {
                        Spacer(Modifier.height(6.dp))
                        AppText("解析：${q.explanation}", style = MochiTheme.textStyles.bodySmall, color = cs.onSurfaceVariant)
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (!checked) {
                    PrimaryButton("确认答案", {
                        if (isBlankAnswer(q, answer)) {
                            error = "请先作答"
                        } else {
                            val g = QuestionGrader.grade(q, answer, profile)
                            grade = g
                            checked = true
                            outcomes = outcomes + q.toOutcome(g)
                        }
                    }, Modifier.fillMaxWidth())
                } else if (index < questions.lastIndex) {
                    PrimaryButton("下一题", {
                        index++
                        error = null
                    }, Modifier.fillMaxWidth())
                } else {
                    PrimaryButton("查看评分", {
                        val result = ScoringEngine.score(pkg, outcomes, ScoringOptions(profileId = profileId))
                        store.addHistory(
                            HistoryEntry(
                                UUID.randomUUID().toString(), pkg.manifest.id, pkg.manifest.name, title, "practice",
                                System.currentTimeMillis(), result.overall, result.masteryName, result.passed, result.profileName,
                            )
                        )
                        onFinish(result, title, "practice")
                    }, Modifier.fillMaxWidth())
                }
            }
        }
    }
}

private fun isBlankAnswer(q: Question, answer: Any?): Boolean = when (q.type) {
    "multiple" -> (answer as? Collection<*>)?.isEmpty() ?: true
    "boolean", "single", "identify", "hotspot" -> answer == null || answer.toString().isBlank()
    "fill", "code-fill" -> ((answer as? List<*>)?.all { it?.toString().isNullOrBlank() } ?: true)
    "truth" -> ((answer as? List<*>)?.flatMap { row -> (row as? List<*>) ?: emptyList<Any?>() }?.all { it?.toString().isNullOrBlank() } ?: true)
    "sort" -> (answer as? List<*>)?.isEmpty() ?: true
    else -> answer?.toString().isNullOrBlank() == true
}
