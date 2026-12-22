# 易模（emooo）

面向单招 / 高职专招的训练与仿真模拟 Android 应用。开源协议：**GPL-3.0-or-later**。

- 应用本体**不内置**任何题库、课程、评分建议、建议文本或模拟题目。
- 所有内容、题目、权重、建议规则与仿真参数都来自用户导入的 ZIP 学习包。
- 离线可用；导入后数据保存在应用私有目录，可切换、覆盖、删除多个学习包。
- 支持专业大类代码 41–59 全部 19 个分类。
- 学习包可通过 `manifest.icon` 定义包图标（SVG / PNG / JPEG / WebP），在首页、包管理和已安装包列表中显示；未提供时使用默认图标。

## 功能

- **训练课程**：结构化章节（标题、段落、列表、代码、提示、图片）；例题在课程页内直接作答、判分并展开解析，不跳转到题库，学习进度本地记录。
- **题库**：按分类/关键词检索，支持单题练习与按过滤条件随机抽题练习。
- **模拟测试**：按包内 `exams.json` 组卷、整卷倒计时、自动交卷，统一评分。
- **评分与建议**：评分算法完全由包内 `scoring.json` 的维度权重、难度系数、部分得分、合格线与规则条件驱动；输出百分制总分、能力维度、掌握等级与建议。
- **六类仿真**（全部由包内 `simulations.json` 配置）：
  1. 电路仿真（直流 MNA 求解、元件拖放、端口拖线、开关/滑杆、测量读数、故障点选、波形确认）
  2. Python 编程仿真（代码编辑、样例/隐藏用例、内嵌 PocketPy 2.2.1 引擎）
  3. 拓扑 / 流程图仿真（节点放置、拖动、拖拽连线、方向边、故障点选）
  4. 等轴测 3D 装配仿真（零件拖放、工位、旋转、顺序）
  5. 表单 / 业务流程仿真（字段校验、条件显示、分支路径、答案检查）
  6. 虚拟实验 / 拖拽连线仿真（器材摆放、多端口连线、参数滑杆、连通性检查）
- 每个仿真都支持 `mode: "task"` 评分模式与 `mode: "sandbox"` 自由练习模式；`palette` 可让用户自行添加元件/节点/器材并绘制。
- 仿真符号、节点图标、器材外观由学习包的 `media/graphics/*.svg` 提供，装配零件由 `media/models/*.obj` + `.mtl` 提供；应用内置通用 SVG / OBJ 解析与绘制能力，不依赖特定生成器，没有按类型写死的专业符号。

## UI

界面基于本地源码中的 **mochi-compose 0.3.0**（Jetpack Compose 组件库）与 **mochi-icons 0.3.0**；使用 G2 连续圆角、胶囊、MochiTheme、MochiButton、MochiTextField、MochiSlider、MochiSwitch、MochiProgressRing 等组件。本地源码位于：

`/home/qian/项目/project_backup/project/jianyin/jianyin/mochi-compose`

项目通过 Maven 依赖接入 `io.github.feice11:mochi-compose:0.3.0` 与 `mochi-icons:0.3.0`，Kotlin 2.3.0，Compose BOM 2026.02.01。

## 配色规范

统一使用 mochi 品牌种子色 `#2B6A5A` + `PaletteStyle.TonalSpot`，页面不硬编码颜色。详见 [docs/COLOR-SPEC.md](docs/COLOR-SPEC.md)。

## 学习包格式

规范文件在：

- [AI 生成手册](docs/PACKAGE-AI-GUIDE.md)
- [JSON Schema 目录](docs/schema/)
- [可直接导入的验证样例包源文件](examples/sample-pack/)
- [验证样例包 ZIP](examples/sample-pack.zip)
- [全功能课程包源文件](examples/full-course-pack/)（4 门课、14 题、9 个仿真、2 套试卷）
- [全功能课程包 ZIP](examples/full-course-pack.zip)（不随 APK 打包）

ZIP 结构：

```text
manifest.json        # 可含 "icon": "media/icon.png"
courses.json
questions.json
exams.json
scoring.json
simulations.json
media/            # 可选：图片、graphics/*.svg、models/*.obj + .mtl
```

导入时执行严格校验：ZIP 路径越界、重复 ID、未知题型/引擎、引用不存在的题目/仿真/评分方案都会报错。详细字段、答案格式、评分公式、六类仿真配置、原子交互映射与 AI 提示词模板见手册。

## 构建

环境：JDK 21（`gradle/gradle-daemon-jvm.properties` 已指向 21）、Android SDK（compileSdk 37）、Gradle 9.6.0（wrapper 自动下载/已缓存）。

```bash
./gradlew :app:assembleDebug
# 输出：app/build/outputs/apk/debug/app-debug.apk
./gradlew :app:testDebugUnitTest
```

当前调试包构建通过，核心单元测试覆盖直流电路求解器、样例包解析与评分算法；Python 仿真使用 NDK 编译的内嵌 PocketPy 引擎。

## 源码结构

```text
app/src/main/java/com/qian/emooo/
├── MainActivity.kt
├── model/Models.kt                 领域模型与 41–59 分类目录
├── data/
│   ├── JsonExt.kt                  JSON 解析辅助
│   ├── PackageParser.kt            ZIP/JSON 解析与静态校验
│   └── AppStore.kt                 包安装、切换、删除、进度与历史
├── core/
│   ├── QuestionGrader.kt           12 种题型判分
│   ├── ScoringEngine.kt            维度权重评分与建议规则
│   └── ExamBuilder.kt              组卷、抽题、分值覆盖
├── sim/
│   ├── PythonEngine.kt            JNI 调用内嵌 PocketPy
│   ├── CircuitSolver.kt            直流改进节点法求解
│   ├── CircuitSimulation.kt        电路交互 + 波形确认
│   ├── PythonSimulation.kt         Python 仿真
│   ├── TopologySimulation.kt       拓扑/流程图
│   ├── AssemblySimulation.kt       3D 装配
│   ├── FormSimulation.kt           表单流程
│   ├── LabSimulation.kt            虚拟实验
│   └── SimCommon.kt                仿真通用检查
└── ui/
    ├── App.kt                      底部导航与路由
    ├── Common.kt                   Mochi 基础组件封装
    ├── QuestionView.kt             通用题型作答
    ├── SimulationHost.kt           仿真分发
    └── screens/                    首页、课程、题库、模考、结果、我的
```

## 已知边界

- Python 仿真内嵌 **PocketPy 2.2.1**（轻量 C11 解释器），支持常见 Python 3 语法，但仍不是完整 CPython；生成器表达式、`try` 的 `else/finally`、CPython 扩展、文件/网络模块等有差异，详见手册 7.2 节。
- 电路求解器为直流线性网络，不含交流相量、动态元件与数字逻辑仿真；波形确认是独立的示波器匹配交互。
- “3D”装配的工作台采用应用内置等轴测 Canvas 投影，不依赖外部 3D 引擎；零件是包内 `parts[].model` 指向的 OBJ 网格，应用负责解析、遮挡排序、着色与旋转。
- `sim.timeLimitSeconds` 是元数据；官方倒计时由整卷 `durationMinutes` 强制。
- 0.3.0 版 mochi 未公开 `MochiLucideIcon` 新 API；当前使用兼容的 `MochiIonicon` 与官方图标名。

## 许可与第三方

- 本项目源代码：GPL-3.0-or-later，见 [LICENSE](LICENSE)。
- mochi-compose / mochi-icons：Apache-2.0，第三方声明见 [docs/THIRD_PARTY_NOTICES-mochi.md](docs/THIRD_PARTY_NOTICES-mochi.md)。
- PocketPy 2.2.1：MIT，第三方声明见 [docs/THIRD_PARTY_NOTICES-pocketpy.md](docs/THIRD_PARTY_NOTICES-pocketpy.md)。
- 由用户导入的学习包内容（题库、课程、建议等）的版权与许可由包作者在 `manifest.license` 中声明，不随本项目分发。
