package com.qian.emooo.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.qian.emooo.core.ExamBuilder
import com.qian.emooo.core.QuestionGrader
import com.qian.emooo.core.ScoringEngine
import com.qian.emooo.core.ScoringOptions
import com.qian.emooo.core.ScoringResult
import com.qian.emooo.core.toOutcome
import com.qian.emooo.data.AppStore
import com.qian.emooo.data.HistoryEntry
import com.qian.emooo.model.CategoryCatalog
import com.qian.emooo.model.TrainingPackage
import com.qian.emooo.ui.AppCard
import com.qian.emooo.ui.AppText
import com.qian.emooo.ui.OutlinedButton
import com.qian.emooo.ui.PrimaryButton
import com.qian.emooo.ui.QuestionView
import com.qian.emooo.ui.SecondaryButton
import com.qian.emooo.ui.SimulationHost
import com.qian.emooo.ui.TopBar
import com.qian.emooo.ui.initialAnswer
import kotlinx.collections.immutable.persistentListOf
import kotlinx.coroutines.delay
import ui.feice.mochi.basic.MochiButton
import ui.feice.mochi.basic.MochiDialog
import ui.feice.mochi.basic.MochiDialogAction
import ui.feice.mochi.basic.MochiDialogActionRole
import ui.feice.mochi.basic.MochiButtonStyle
import ui.feice.mochi.basic.Text
import ui.feice.mochi.theme.MochiTheme
import java.util.UUID

@Composable
fun ExamRunnerScreen(
    pkg: TrainingPackage,
    store: AppStore,
    examId: String,
    onBack: () -> Unit,
    onFinish: (ScoringResult, String, String) -> Unit,
) {
    val exam = pkg.exam(examId)
    if (exam == null) {
        Column(Modifier.fillMaxSize()) { TopBar("模拟考试", onBack = onBack); AppText("未找到试卷 $examId", modifier = Modifier.padding(16.dp), color = MochiTheme.colorScheme.error) }
        return
    }
    val built = remember(examId) { ExamBuilder.build(pkg, exam) }
    val profileId = built.scoringProfileId.ifBlank { null } ?: pkg.scoring.defaultProfile
    val cs = MochiTheme.colorScheme
    val total = built.questions.size + built.simulations.size
    var current by remember { mutableStateOf(0) }
    var answers by remember { mutableStateOf<Map<String, Any?>>(emptyMap()) }
    var simResults by remember { mutableStateOf<Map<String, Pair<Double, String>>>(emptyMap()) }
    var remaining by remember { mutableIntStateOf(exam.durationMinutes * 60) }
    var confirmSubmit by remember { mutableStateOf(false) }
    var submitted by remember { mutableStateOf(false) }

    fun finishNow() {
        if (submitted) return
        submitted = true
        val profile = pkg.scoring.profile(profileId) ?: return
        val qOutcomes = built.questions.map { item ->
            val q = item.question
            val g = QuestionGrader.grade(q, answers[q.id] ?: initialAnswer(q), profile)
            q.toOutcome(g).copy(id = q.id, possible = item.points, earned = item.points * g.ratio)
        }
        val sOutcomes = built.simulations.map { sim ->
            val r = simResults[sim.id]
            if (r == null) sim.toOutcome(0.0, "未提交", true).copy(possible = sim.points, earned = 0.0)
            else sim.toOutcome(r.first, r.second).copy(possible = sim.points, earned = sim.points * r.first.coerceIn(0.0, 1.0))
        }
        val result = ScoringEngine.score(
            pkg, qOutcomes + sOutcomes,
            ScoringOptions(profileId = profileId, passScoreOverride = exam.passScore),
        )
        store.addHistory(
            HistoryEntry(
                UUID.randomUUID().toString(), pkg.manifest.id, pkg.manifest.name, exam.title, "exam",
                System.currentTimeMillis(), result.overall, result.masteryName, result.passed, result.profileName,
            )
        )
        onFinish(result, exam.title, "exam")
    }

    LaunchedEffect(Unit) {
        while (!submitted && remaining > 0) {
            delay(1000)
            if (!submitted) remaining -= 1
        }
        if (!submitted && remaining <= 0) {
            finishNow()
        }
    }

    if (total == 0) {
        Column(Modifier.fillMaxSize()) {
            TopBar(exam.title, onBack = onBack)
            AppText("这套试卷没有可作答的题目或仿真，请检查包里的 exam 配置。", modifier = Modifier.padding(16.dp), color = cs.error)
        }
        return
    }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            TopBar(title = exam.title, subtitle = "$profileId · 剩余 ${formatTime(remaining)}", onBack = onBack)
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                AppText("第 ${current + 1} / $total 项", style = MochiTheme.textStyles.labelLarge, color = cs.onSurfaceVariant)
                Spacer(Modifier.weight(1f))
                MochiButton(onClick = { confirmSubmit = true }, style = MochiButtonStyle.Text, minHeight = 38.dp) { Text("交卷") }
            }
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 24.dp)) {
                if (current < built.questions.size) {
                    val item = built.questions[current]
                    val q = item.question
                    AppCard {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            AppText("${item.points.let { if (it == it.toInt().toDouble()) it.toInt().toString() else "%.1f".format(it) }} 分", style = MochiTheme.textStyles.labelLarge, color = cs.primary)
                            Spacer(Modifier.padding(start = 10.dp))
                            AppText(CategoryCatalog.name(q.category), style = MochiTheme.textStyles.footnote, color = cs.onSurfaceVariant)
                            Spacer(Modifier.weight(1f))
                            AppText("难度 ${q.difficulty}", style = MochiTheme.textStyles.footnote, color = cs.onSurfaceVariant)
                        }
                        Spacer(Modifier.height(8.dp))
                        QuestionView(
                            q = q,
                            answer = answers[q.id] ?: initialAnswer(q),
                            onAnswer = { answers = answers + (q.id to it) },
                            store = store,
                        )
                    }
                } else {
                    val sim = built.simulations[current - built.questions.size]
                    AppCard {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            AppText(engineLabel(sim.engine), style = MochiTheme.textStyles.labelLarge, color = cs.primary)
                            Spacer(Modifier.padding(start = 10.dp))
                            AppText("${sim.points.let { if (it == it.toInt().toDouble()) it.toInt().toString() else "%.1f".format(it) }} 分", style = MochiTheme.textStyles.footnote, color = cs.onSurfaceVariant)
                            Spacer(Modifier.weight(1f))
                            if (simResults.containsKey(sim.id)) AppText("已提交", style = MochiTheme.textStyles.footnote, color = cs.primary)
                            else AppText("未提交", style = MochiTheme.textStyles.footnote, color = cs.error)
                        }
                        Spacer(Modifier.height(4.dp))
                        AppText(sim.title, style = MochiTheme.textStyles.titleMedium)
                        Spacer(Modifier.height(8.dp))
                        SimulationHost(sim, store, onResult = { ratio, feedback ->
                            simResults = simResults + (sim.id to (ratio to feedback))
                        })
                    }
                }
            }
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedButton("上一项", { if (current > 0) current-- }, Modifier.weight(1f), enabled = current > 0)
                OutlinedButton("下一项", { if (current < total - 1) current++ }, Modifier.weight(1f), enabled = current < total - 1)
                if (current == total - 1) {
                    PrimaryButton("交卷", { confirmSubmit = true }, Modifier.weight(1f))
                }
            }
        }
        MochiDialog(
            visible = confirmSubmit,
            onDismissRequest = { confirmSubmit = false },
            title = "确认交卷？",
            message = "还有 ${built.questions.count { answers[it.question.id] == null }} 道题、${built.simulations.count { !simResults.containsKey(it.id) }} 个仿真未提交，未提交项按 0 分计。",
            actions = persistentListOf(
                MochiDialogAction("继续作答", role = MochiDialogActionRole.Cancel, onClick = { confirmSubmit = false }),
                MochiDialogAction("确认交卷", role = MochiDialogActionRole.Primary, onClick = {
                    confirmSubmit = false
                    finishNow()
                }),
            ),
        )
    }
}

private fun formatTime(seconds: Int): String {
    val s = seconds.coerceAtLeast(0)
    return "%02d:%02d".format(s / 60, s % 60)
}

