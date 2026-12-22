package com.qian.emooo.ui.screens

import androidx.compose.foundation.layout.Column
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
import com.qian.emooo.core.ScoringEngine
import com.qian.emooo.core.ScoringOptions
import com.qian.emooo.core.ScoringResult
import com.qian.emooo.core.toOutcome
import com.qian.emooo.data.AppStore
import com.qian.emooo.data.HistoryEntry
import com.qian.emooo.data.stringOr
import com.qian.emooo.model.CategoryCatalog
import com.qian.emooo.model.TrainingPackage
import com.qian.emooo.ui.AppCard
import com.qian.emooo.ui.AppText
import com.qian.emooo.ui.PrimaryButton
import com.qian.emooo.ui.SimulationHost
import com.qian.emooo.ui.TopBar
import ui.feice.mochi.theme.MochiTheme
import java.util.UUID

@Composable
fun SimulationPlayScreen(
    pkg: TrainingPackage,
    store: AppStore,
    simId: String,
    onBack: () -> Unit,
    onFinish: (ScoringResult, String, String) -> Unit,
) {
    val sim = pkg.simulation(simId)
    if (sim == null) {
        Column(Modifier.fillMaxSize()) {
            TopBar("仿真练习", onBack = onBack)
            AppText("未找到仿真 $simId", modifier = Modifier.padding(16.dp), color = MochiTheme.colorScheme.error)
        }
        return
    }
    var ratio by remember { mutableStateOf<Double?>(null) }
    var feedback by remember { mutableStateOf("") }
    val profileId = sim.config.stringOr("scoringProfileId", pkg.scoring.defaultProfile)
    val engineLabel = when (sim.engine) {
        "circuit" -> "电路仿真"
        "python" -> "Python 编程"
        "topology" -> "拓扑/流程仿真"
        "assembly3d" -> "3D 装配仿真"
        "form" -> "表单流程仿真"
        "lab" -> "虚拟实验"
        else -> sim.engine
    }
    Column(Modifier.fillMaxSize()) {
        TopBar(sim.title, subtitle = "$engineLabel · ${CategoryCatalog.name(sim.category)}", onBack = onBack)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 24.dp)) {
            AppCard {
                SimulationHost(sim, store, onResult = { r, f -> ratio = r; feedback = f })
            }
            if (sim.mode != "sandbox") {
                Spacer(Modifier.height(14.dp))
                PrimaryButton(
                    text = "生成评分结果",
                    onClick = {
                        val r = ratio ?: 0.0
                        val outcome = sim.toOutcome(r, feedback, ratio == null)
                        val result = ScoringEngine.score(
                            pkg, listOf(outcome),
                            ScoringOptions(profileId = profileId),
                        )
                        store.addHistory(
                            HistoryEntry(
                                UUID.randomUUID().toString(), pkg.manifest.id, pkg.manifest.name, sim.title, "simulation",
                                System.currentTimeMillis(), result.overall, result.masteryName, result.passed, result.profileName,
                            )
                        )
                        onFinish(result, sim.title, "simulation")
                    },
                    modifier = Modifier.fillMaxWidth(),
                    enabled = ratio != null,
                )
                if (ratio == null) {
                    AppText(
                        "请先在上方点击“提交本仿真评分”，再生成综合结果。",
                        style = MochiTheme.textStyles.footnote, color = MochiTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 8.dp, start = 4.dp),
                    )
                }
            } else {
                AppText(
                    "自由练习模式不计分；可以反复使用仿真模型。",
                    style = MochiTheme.textStyles.footnote, color = MochiTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 10.dp, start = 4.dp),
                )
            }
        }
    }
}
