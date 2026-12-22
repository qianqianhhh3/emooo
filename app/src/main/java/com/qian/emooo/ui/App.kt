package com.qian.emooo.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.qian.emooo.core.ExamBuilder
import com.qian.emooo.core.ScoringResult
import com.qian.emooo.data.AppStore
import com.qian.emooo.model.ExamFilters
import com.qian.emooo.ui.screens.BankScreen
import com.qian.emooo.ui.screens.CourseDetailScreen
import com.qian.emooo.ui.screens.CoursesScreen
import com.qian.emooo.ui.screens.ExamRunnerScreen
import com.qian.emooo.ui.screens.ExamsScreen
import com.qian.emooo.ui.screens.HomeScreen
import com.qian.emooo.ui.screens.PracticeScreen
import com.qian.emooo.ui.screens.ProfileScreen
import com.qian.emooo.ui.screens.ResultScreen
import com.qian.emooo.ui.screens.SimulationPlayScreen
import com.qian.emooo.ui.theme.emoeoTabBarColors
import kotlinx.collections.immutable.persistentListOf
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import ui.feice.mochi.basic.MochiProgressRing
import ui.feice.mochi.basic.MochiTabBarDefaults
import ui.feice.mochi.basic.MochiTabItem
import ui.feice.mochi.icons.MochiIconStyle
import ui.feice.mochi.icons.MochiIonicon
import ui.feice.mochi.navigation.MochiNavHost
import ui.feice.mochi.navigation.MochiTabScaffold
import ui.feice.mochi.navigation.rememberMochiNavigator
import ui.feice.mochi.navigation.rememberMochiTabScaffoldState
import ui.feice.mochi.theme.MochiDefaults
import ui.feice.mochi.theme.MochiTheme
import java.util.UUID

private const val RootRoute = "main"
private const val CoursePrefix = "course/"
private const val PracticePrefix = "practice/"
private const val ExamPrefix = "exam/"
private const val SimPrefix = "sim/"
private const val ResultPrefix = "result/"

private data class PracticeSpec(val ids: List<String>, val title: String, val profileId: String)
private data class ResultSpec(val result: ScoringResult, val title: String, val kind: String)

@Composable
fun App(store: AppStore) {
    val cs = MochiTheme.colorScheme
    val pkg = store.activePackage
    val scope = rememberCoroutineScope()
    val tabState = rememberMochiTabScaffoldState()
    val nav = rememberMochiNavigator(RootRoute)
    val practiceSpecs = remember { mutableStateMapOf<String, PracticeSpec>() }
    val resultSpecs = remember { mutableStateMapOf<String, ResultSpec>() }
    var importing by remember { mutableStateOf(false) }
    val tabs = remember {
        persistentListOf(
            MochiTabItem(
                label = "首页",
                selectedIcon = { tint -> MochiIonicon("home", style = MochiIconStyle.Filled, tint = tint, size = 22.dp, contentDescription = null) },
            ) { tint -> MochiIonicon("home", tint = tint, size = 22.dp, contentDescription = null) },
            MochiTabItem(
                label = "课程",
                selectedIcon = { tint -> MochiIonicon("book", style = MochiIconStyle.Filled, tint = tint, size = 22.dp, contentDescription = null) },
            ) { tint -> MochiIonicon("book", tint = tint, size = 22.dp, contentDescription = null) },
            MochiTabItem(
                label = "题库",
                selectedIcon = { tint -> MochiIonicon("library", style = MochiIconStyle.Filled, tint = tint, size = 22.dp, contentDescription = null) },
            ) { tint -> MochiIonicon("library", tint = tint, size = 22.dp, contentDescription = null) },
            MochiTabItem(
                label = "模考",
                selectedIcon = { tint -> MochiIonicon("clipboard", style = MochiIconStyle.Filled, tint = tint, size = 22.dp, contentDescription = null) },
            ) { tint -> MochiIonicon("clipboard", tint = tint, size = 22.dp, contentDescription = null) },
            MochiTabItem(
                label = "我的",
                selectedIcon = { tint -> MochiIonicon("person", style = MochiIconStyle.Filled, tint = tint, size = 22.dp, contentDescription = null) },
            ) { tint -> MochiIonicon("person", tint = tint, size = 22.dp, contentDescription = null) },
        )
    }

    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            scope.launch {
                importing = true
                store.importUri(uri)
                importing = false
            }
        }
    }
    val openImport: () -> Unit = { launcher.launch(arrayOf("*/*")) }

    LaunchedEffect(store.activeId) {
        if (nav.canPop) nav.popTo(0)
        tabState.select(0)
    }
    LaunchedEffect(store.message) {
        if (store.message != null) {
            delay(4500)
            store.clearActiveMessage()
        }
    }

    fun openPractice(ids: List<String>, title: String) {
        if (ids.isEmpty()) return
        val key = UUID.randomUUID().toString()
        practiceSpecs[key] = PracticeSpec(ids, title, pkg?.scoring?.defaultProfile ?: "")
        nav.push(PracticePrefix + key)
    }

    fun finish(result: ScoringResult, title: String, kind: String) {
        val key = UUID.randomUUID().toString()
        resultSpecs[key] = ResultSpec(result, title, kind)
        nav.pop()
        nav.push(ResultPrefix + key)
    }

    val currentRoute = nav.current
    Box(Modifier.fillMaxSize().background(MochiDefaults.groupedBackground())) {
        MochiNavHost(
            navigator = nav,
            modifier = Modifier.fillMaxSize().background(MochiDefaults.groupedBackground()),
            predictiveBack = true,
            windowGlass = false,
        ) { route ->
            when {
                route == RootRoute -> MochiTabScaffold(
                    items = tabs,
                    state = tabState,
                    modifier = Modifier.fillMaxSize(),
                    behavior = MochiTabBarDefaults.iconOnlyBehavior(selectedLabelOnly = true),
                    colors = emoeoTabBarColors(),
                ) { page ->
                    when (page) {
                        0 -> HomeScreen(
                            pkg = pkg, store = store, onImport = openImport,
                            onOpenCourse = { nav.push(CoursePrefix + it) },
                            onStartPractice = {
                                if (pkg != null) {
                                    val qs = ExamBuilder.selectQuestions(pkg, ExamFilters(), 10)
                                    openPractice(qs.map { it.id }, "随机练习")
                                }
                            },
                            onGoExams = { tabState.select(3) },
                        )
                        1 -> CoursesScreen(pkg, store, onImport = openImport, onOpenCourse = { nav.push(CoursePrefix + it) })
                        2 -> BankScreen(
                            pkg = pkg, onImport = openImport,
                            onStartPractice = { qs, title -> openPractice(qs.map { it.id }, title) },
                            onOpenSim = { nav.push(SimPrefix + it) },
                        )
                        3 -> ExamsScreen(pkg, onImport = openImport, onStartExam = { nav.push(ExamPrefix + it) })
                        else -> ProfileScreen(store, onImport = openImport)
                    }
                }
                route.startsWith(CoursePrefix) -> DetailPage {
                    if (pkg != null) {
                        CourseDetailScreen(
                            pkg, store, route.removePrefix(CoursePrefix), onBack = { nav.pop() },
                        )
                    } else MissingPage("课程已失效") { nav.pop() }
                }
                route.startsWith(PracticePrefix) -> DetailPage {
                    val spec = practiceSpecs[route.removePrefix(PracticePrefix)]
                    if (pkg != null && spec != null) {
                        val qs = spec.ids.mapNotNull { pkg.question(it) }
                        PracticeScreen(
                            pkg, store, qs, spec.title, spec.profileId.ifBlank { pkg.scoring.defaultProfile },
                            onBack = { nav.pop() },
                            onFinish = { r, t, k -> finish(r, t, k) },
                        )
                    } else MissingPage("练习会话已失效") { nav.pop() }
                }
                route.startsWith(ExamPrefix) -> DetailPage {
                    if (pkg != null) {
                        ExamRunnerScreen(
                            pkg, store, route.removePrefix(ExamPrefix),
                            onBack = { nav.pop() },
                            onFinish = { r, t, k -> finish(r, t, k) },
                        )
                    } else MissingPage("试卷已失效") { nav.pop() }
                }
                route.startsWith(SimPrefix) -> DetailPage {
                    if (pkg != null) {
                        SimulationPlayScreen(
                            pkg, store, route.removePrefix(SimPrefix),
                            onBack = { nav.pop() },
                            onFinish = { r, t, k -> finish(r, t, k) },
                        )
                    } else MissingPage("仿真已失效") { nav.pop() }
                }
                route.startsWith(ResultPrefix) -> DetailPage {
                    val spec = resultSpecs[route.removePrefix(ResultPrefix)]
                    if (spec != null) {
                        ResultScreen(
                            result = spec.result, title = spec.title, kind = spec.kind,
                            packName = pkg?.manifest?.name ?: "",
                            onBack = { nav.pop() },
                        )
                    } else MissingPage("评分结果已失效") { nav.pop() }
                }
                else -> MissingPage("页面不存在") { nav.pop() }
            }
        }

        if (importing) {
            Box(
                Modifier.fillMaxSize().background(cs.scrim.copy(alpha = 0.5f)),
                contentAlignment = Alignment.Center,
            ) {
                AppCard(Modifier.padding(32.dp)) {
                    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                        MochiProgressRing(progress = null, size = 46.dp, strokeWidth = 4.dp)
                        Spacer(Modifier.height(12.dp))
                        AppText("正在校验并导入学习包…", style = MochiTheme.textStyles.titleMedium, textAlign = TextAlign.Center)
                    }
                }
            }
        }
        val msg = store.message
        if (msg != null && !importing) {
            Box(
                Modifier.fillMaxSize().padding(horizontal = 18.dp, vertical = if (currentRoute == RootRoute) 92.dp else 20.dp),
                contentAlignment = Alignment.BottomCenter,
            ) {
                AppCard(onClick = { store.clearActiveMessage() }) {
                    AppText(msg, style = MochiTheme.textStyles.bodySmall, color = if (msg.startsWith("导入失败") || msg.startsWith("读取")) cs.error else cs.onSurface)
                }
            }
        }
    }
}

@Composable
private fun DetailPage(content: @Composable () -> Unit) {
    // 推入 / 返回转场的所有详情页都必须先铺满主题分组底色，避免页面层在转场首帧透出下层或系统窗口。
    Box(Modifier.fillMaxSize().background(MochiDefaults.groupedBackground()).navigationBarsPadding()) { content() }
}

@Composable
private fun MissingPage(message: String, onBack: () -> Unit) {
    Column(Modifier.fillMaxSize()) {
        TopBar("易模", onBack = onBack)
        Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
            AppText(message, style = MochiTheme.textStyles.titleMedium, textAlign = TextAlign.Center)
        }
    }
}
