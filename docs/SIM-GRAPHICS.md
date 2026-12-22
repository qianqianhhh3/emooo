# 仿真图形与课程例题设计说明

本文件说明易模如何把仿真外观和“例题精讲”落实为**包提供内容、应用提供能力**。参考资料列在末尾。

## 1. 原则

- 应用不内置任何专业符号：不按 `resistor`、`router`、`beaker` 之类的 `type` 写死图形。
- 学习包提供配套的二维 SVG（`media/graphics/*.svg`）与三维 OBJ/MTL（`media/models/*.obj`），并在仿真配置里用 `symbols` / `graphic` / `model` 关联。
- 应用内置通用解析与绘制能力：SVG 交给 AndroidSVG，OBJ 交给内置网格解析与等轴测投影渲染器；应用不依赖任何特定生成工具。
- 包没提供图形时，画布只画中性占位框；不会退回内置专业符号。
- 仿真引擎仍负责连线、拖拽、求解、受力和判分；图形只描述外观，不参与评分。

图形格式详见 `docs/PACKAGE-AI-GUIDE.md` 的“仿真图形（由学习包提供）”与 `docs/schema/graphics.schema.json`。

## 2. 二维图形：SVG

包内 `media/graphics/*.svg` 是标准 SVG 文本，普通大语言模型可直接生成。

- 支持基本图元、`path`（含 `A` 圆弧）、`g`、`transform`、渐变、`clipPath`、基础文本。
- 颜色写主题 token 占位符（`var(--ink)`、`var(--primary)` 等），应用在解析 SVG 前替换成当前主题色。
- 状态用映射对象选图：`{"open": "...svg", "closed": "...svg", "base": "...svg"}`；未命中时退回 `base` / `default`。
- 应用侧解析与绘制在 `VectorGraphic.kt`：SVG 交给 AndroidSVG 渲染；旧的 JSON 矢量格式仍保留兼容。

## 3. 三维零件：OBJ + MTL

装配仿真的零件外观由 `parts[].model` 指向的 OBJ 文本网格提供。

- OBJ 子集：`v`、`vn`、`f`、`usemtl`、`mtllib`；MTL 用 `newmtl`、`Kd`、`d`。
- 应用把 OBJ 解析成网格后做正交等轴测投影：按面深度排序、平面着色，并绕 Y 轴按 90° 旋转。
- 工作台、工位、拖拽与装配顺序判分仍由应用交互引擎负责。
- 没有 OBJ 时可退回二维 `graphic`；再缺则画中性等轴测占位块。

示例包的 `examples/full-course-pack/media/graphics/`（SVG）和 `media/models/`（OBJ/MTL）可直接复制修改。

## 4. 课程例题

每节课可以带 `examples` 数组。例题在**课程页内**完成：

- 例题卡片展示题干；有 `questionId` 时内嵌对应题目的作答控件。
- 学习者在卡片内提交，应用用包内评分方案现场判分，显示反馈、标准答案、题目解析，以及例题的编号步骤与答案。
- “重做这道例题”清空本题作答，不离开课程。
- 没有 `questionId` 的例题只展示分步讲解与答案。
- 例题由包作者提供；应用不内置任何例题、题库或图形。
- 章节完成状态仍由开关独立记录；例题不阻塞章节完成。

## 5. 参考来源

- [JLCPCB: Circuit Symbols Chart — Meanings, IEC vs ANSI](https://jlcpcb.com/blog/circuit-symbols-electrical-electronic-diagrams)
- [Grafické značky podle IEC 60617DB (PDF)](https://www.agentura-cas.cz/wp-content/uploads/Graficke-znacky-na-schematech.pdf)
- [Whimsical: Network diagram guide](https://x.whimsical.com/learn/guides/network-diagram)
- [SOLIDWORKS Exploded View](https://solidsworks.com/solidworks-exploded-view/)
- [Circuitikz manual](https://ctan.ceremade.dauphine.fr/graphics/pgf/contrib/circuitikz/doc/circuitikzmanual.tex)
