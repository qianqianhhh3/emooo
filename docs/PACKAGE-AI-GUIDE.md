# 易模学习包 AI 生成手册

版本：1.0（对应 `formatVersion = 1`）  
适用应用：易模（单招 / 高职专招训练与仿真 App，Android，开源 GPL-3.0-or-later）

这份手册用于让 AI 或人**稳定地生成一个可被易模导入的 ZIP 学习包**。你只需要按文件结构输出 JSON 与可选图片，打包为 ZIP 即可。

> 关键事实：应用 APK 本身**不包含任何题库、课程、建议文本或模拟题目**。所有内容、权重与建议规则都来自学习包。因此，生成包时要把内容写完整，不要假设应用里有默认题、默认课程或默认建议。

---

## 1. 一分钟了解产物

最终交付一个 `.zip` 文件，内部结构如下（可以整体放在一个顶层目录中，也可以直接放在 ZIP 根目录）：

```text
my-pack.zip
├── manifest.json          # 包身份与元数据
├── courses.json           # 训练课程
├── questions.json         # 题库
├── exams.json             # 模拟测试（组卷规则）
├── scoring.json           # 评分方案、维度权重、建议规则
├── simulations.json       # 六类仿真的参数与目标
└── media/                 # 可选：图片、图形与模型
    ├── icon.png             # 可选：manifest.icon 引用的包图标
    ├── identify.png
    ├── graphics/            # 可选：仿真 SVG
    └── models/              # 可选：装配 OBJ/MTL
```

六个 JSON 文件都必须存在；数组可以为空。图片、包图标、仿真图形与模型都不是必需项。

### 最短可解析骨架

```json
{
  "manifest": { "format": "emooo.package", "formatVersion": 1, "id": "org.example.pack", "name": "示例包", "version": "1.0.0" }
}
```

（上面只是字段提示，不是合法单文件。落地时必须拆成六个文件，后文给出每个文件的最小完整写法。）

---

## 2. 必须遵守的硬约束

1. **坐标归一化**：所有画布坐标 `x`、`y`、热区 `x/y/w/h`、端口 `x/y` 都是 `0..1` 的相对值。原点在左上角，`x` 向右、`y` 向下。
2. **ID 唯一**：
   - 课程 `id` 全局唯一；章节 `id` 在所有课程中全局唯一（建议用 `课程id_章节id`）。
   - 题目、试卷、仿真各自的 `id` 在所有条目中唯一。
   - 评分方案 `profile.id` 唯一；同一方案内维度 `id` 唯一。
   - 试卷引用的题号、仿真号必须存在。
3. **专业大类代码**：使用两位字符串，必须是下面 19 个代码之一，或自行扩展新的两位代码（解析器不阻断新代码，但 UI 会显示“未分类”）。本应用内置目录：

   | 代码 | 专业大类 | 代码 | 专业大类 |
   |---|---|---|---|
   | 41 | 农林牧渔 | 51 | 电子与信息 |
   | 42 | 资源环境与安全 | 52 | 医药卫生 |
   | 43 | 能源动力与材料 | 53 | 财经商贸 |
   | 44 | 土木建筑 | 54 | 旅游 |
   | 45 | 水利 | 55 | 文化艺术 |
   | 46 | 装备制造 | 56 | 新闻传播 |
   | 47 | 生物与化工 | 57 | 教育与体育 |
   | 48 | 轻工纺织 | 58 | 公安与司法 |
   | 49 | 食品药品与粮食 | 59 | 公共管理与服务 |
   | 50 | 交通运输 |  |  |

4. **题目类型枚举**：`single`、`multiple`、`boolean`、`fill`、`numeric`、`short`、`code`、`sort`、`identify`、`hotspot`、`truth`、`code-fill`。
5. **仿真引擎枚举**：`circuit`、`python`、`topology`、`assembly3d`、`form`、`lab`。
6. **文件大小限制**：ZIP 条目不超过 3000 个；解压后总大小不超过 64 MB；单文件不超过 16 MB。不允许绝对路径、`..` 路径、重名条目。
7. **图片**：课程与题目图片只支持 Android `BitmapFactory` 能解码的格式（PNG/JPEG/WebP）；包图标和仿真图形还支持 SVG；路径写在 `manifest.icon`、题目 `media[].src`、课程 `image` block 的 `text` 或仿真 `symbols`/`graphic` 中，相对包根目录。建议使用 `media/xxx.png` 或 `media/xxx.svg`。
8. **不要写 Markdown 作为课程正文**：课程正文是结构化 block 数组，不是一个大 Markdown 字符串。

---

## 3. `manifest.json`

| 字段 | 必填 | 说明 |
|---|---|---|
| `format` | 是 | 固定 `emooo.package` |
| `formatVersion` | 是 | 固定 `1` |
| `id` | 是 | 3–81 位，字母数字开头，可含 `. _ -` |
| `name` | 是 | 显示名称 |
| `version` | 建议 | 如 `1.0.0`；同 id 再次导入会覆盖旧包 |
| `author` | 否 | 作者/机构 |
| `description` | 否 | 包说明 |
| `license` | 否 | 内容许可，如 `CC-BY-4.0` |
| `categories` | 否 | 本包覆盖的大类代码数组 |
| `icon` | 否 | 包图标，`media/` 下的 SVG 或 PNG/JPEG/WebP 相对路径；SVG 可用主题 token（如 `var(--primary)`） |
| `createdAt` | 否 | ISO 日期字符串 |

```json
{
  "format": "emooo.package",
  "formatVersion": 1,
  "id": "org.example.electronics",
  "name": "电子技术基础训练包",
  "version": "1.0.0",
  "author": "某校电子教研组",
  "description": "面向电子与信息大类的电路、Python 与虚拟实验训练。",
  "license": "CC-BY-4.0",
  "categories": ["51", "46"],
  "icon": "media/icon.svg"
}
```

### 3.1 包图标 `icon`（可选）

`manifest.icon` 用来给学习包配一个图标。应用在**首页当前包卡片、我的页当前学习包、已安装包列表**中显示它；没有配置或读取失败时显示默认图标。这个图标只用于应用内展示，不会替换 Android 桌面启动器图标。

字段规则：

- 值必须是相对于包根目录的 `media/...` 路径；不能写绝对路径、URL 或包含 `..`。
- 支持 `.svg`、`.png`、`.jpg`、`.jpeg`、`.webp`。**推荐 SVG**：纯文本，普通大语言模型可以直接生成，也方便换色。
- 位图建议 **512×512 或 256×256、1:1 正方形**；主体放在中间 66% 的安全区内，避免放在圆角/圆形裁切时被切掉。
- SVG 建议使用正方形 `viewBox="0 0 96 96"`，只写基本图元、路径、分组、渐变；可以写主题颜色占位符（`var(--primary)`、`var(--onPrimary)` 等，完整列表见 7.0 节）。不要写 `<script>`、`<foreignObject>`、外部 URL、外链字体或外链图片。
- 应用导入时会检查：`manifest.icon` 以 `media/` 开头、文件存在、扩展名在白名单内、SVG 含 `<svg>` 且不含脚本。任何一项不通过都会导致整包导入失败。

可直接复制的最小 SVG 图标示例（`media/icon.svg`）：

```xml
<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 96 96" width="96" height="96">
  <rect x="4" y="4" width="88" height="88" rx="22" fill="var(--primary)"/>
  <path d="M26 32 H70 V64 H26 Z" fill="var(--onPrimary)"/>
  <path d="M48 32 V64" stroke="var(--primary)" stroke-width="4"/>
</svg>
```

对应的 `manifest.json`：

```json
{
  "format": "emooo.package",
  "formatVersion": 1,
  "id": "org.example.electronics",
  "name": "电子技术基础训练包",
  "version": "1.0.0",
  "icon": "media/icon.svg"
}
```

如果包提供的是位图，就写 `"icon": "media/icon.png"` 并把同名文件放进 ZIP 的 `media/` 目录；不要在 JSON 里写 base64 或外部图片地址。

学习包不能配置应用主题、底栏配色或桌面启动图标；这些由应用统一管理。`manifest` 里不需要、也不会读取 `theme`、`colors` 之类的字段。

---

## 4. `courses.json`

```json
{
  "courses": [
    {
      "id": "c1",
      "title": "欧姆定律",
      "description": "课程简介",
      "category": "51",
      "tags": ["电路"],
      "estimatedMinutes": 20,
      "lessons": [
        {
          "id": "c1_l1",
          "title": "电压、电流与电阻",
          "blocks": [
            { "type": "heading", "text": "三个基本量" },
            { "type": "paragraph", "text": "段落正文。" },
            { "type": "list", "items": ["要点一", "要点二"] },
            { "type": "code", "language": "python", "text": "print(1)" },
            { "type": "tip", "text": "操作提示。" },
            { "type": "image", "text": "media/ohms-law.png" }
          ]
        }
      ]
    }
  ]
}
```

Block 类型：

- `heading`：小节标题，用 `text`
- `paragraph`：正文段落，用 `text`
- `list`：无序列表，用 `items`
- `code`：代码块，用 `text`，`language` 仅作展示标注
- `tip`：提示卡片，用 `text`
- `image`：图片，`text` 是图片相对路径

### 4.1 课程例题（`examples`）

每节课可以带一组例题，用于“例题精讲”卡片。例题在**课程页内直接完成**：作答、判分、解析与标准答案都留在当前章节，不跳转到题库。

```json
{
  "id": "l1", "title": "电压、电流与电阻",
  "blocks": [ ... ],
  "examples": [
    {
      "id": "ex_1", "title": "例题 1：欧姆定律",
      "stem": "一个 6 Ω 的电阻两端加 12 V 电压，求电流。",
      "steps": ["写出 I = U / R", "代入 U=12、R=6", "I = 2 A"],
      "answer": "2 A",
      "questionId": "q_single_ohm"
    }
  ]
}
```

- `examples` 可选；每个例题的 `stem`、`steps`、`answer` 是核心字段，`title` 与 `id` 建议填写。
- `questionId` 可选，必须指向本包 `questions.json` 中存在的题目。填写后课程页会内嵌这道题的作答控件，提交后按评分方案判分并显示题目解析、标准答案以及例题的步骤与答案；不填写时只展示分步讲解。
- 例题解析要分步、可核对，不要只给答案；建议把公式、代入、单位与结论分开写。
- 章节完成仍由学习者手动标记；例题用于先学后练，不强制阻塞完成按钮。

---

## 5. `questions.json`

### 5.1 通用字段

| 字段 | 说明 |
|---|---|
| `id` | 题目唯一 ID |
| `type` | 题型枚举 |
| `category` | 大类代码 |
| `topic` | 知识点/主题，用于搜索与筛选 |
| `difficulty` | 1–5 |
| `points` | 原始分值，>0，≤1000 |
| `stem` | 题干，可包含换行 |
| `explanation` | 解析，答后展示 |
| `tags` | 字符串数组 |
| `dimensions` | 可选。该题在各能力维度上的分摊权重，如 `{"knowledge":0.7,"operation":0.3}`；不写则按 `scoring.json` 的匹配规则归属 |
| `media` | 可选图片数组 `[{"type":"image","src":"media/a.png","alt":"说明"}]` |
| `options` | 选择题/识别题选项 `[{"id":"a","text":"..."}]` |
| `answer` | 标准答案，格式随题型变化（见下表） |
| `accept` | 填空题/简答题额外接受的答案字符串；也支持在单个答案中用 `|` 分隔多个可接受写法 |
| `acceptRegex` | 正则数组；非空时优先使用，整串匹配（`Regex.matches`），默认忽略大小写，`caseSensitive=true` 时区分 |
| `caseSensitive` | 默认 `false` |
| `tolerance` | 数值题容差，绝对误差；缺省 `0` |
| `sortItems` | 排序题的初始展示项 `[{"id":"s1","text":"..."}]` |
| `regions` | 热区题区域 `[{"id":"r1","label":"A","x":0.05,"y":0.1,"w":0.2,"h":0.3}]` |
| `truthColumns` | 真值表列标题数组 |
| `rows` | 真值表行 `[{"label":"A=0, B=0","cells":[""]}]` |
| `template` | 代码填空的模板源码，可包含 `______` 标记 |
| `shuffleOptions` | 是否打乱选项（展示提示字段，当前解析保留） |

### 5.2 答案格式与判分

| type | UI 交互 | `answer` 格式 | 判分 |
|---|---|---|---|
| `single` | 单选 | 选中项 `id` 字符串 | 完全相等 |
| `multiple` | 多选 | 正确项 `id` 字符串数组 | 全对得 1；部分正确且无错选时得 `正确选中数/正确总数 × partialCredit.multiple`，每错选一个再减 `penaltyPerWrong`；下限 0 |
| `boolean` | 判断 | `true` / `false` | 完全相等 |
| `fill` | 一个或多个填空 | 单个字符串，或字符串数组（多个空） | 每空独立匹配；支持 `|` 和 `accept`；全部匹配取平均 |
| `numeric` | 数值输入 | 数字 | 绝对误差 ≤ `tolerance`（缺省 `1e-9`） |
| `short` | 短文本 | 字符串 | 优先 `acceptRegex`；否则忽略大小写/多余空白后与 `answer`、`accept`、`|` 分支比较 |
| `code` | 代码文本框 | 字符串 | 同 `short`；文本域用等宽字体展示 |
| `code-fill` | 代码填空 | 字符串数组（逐空） | 同 `fill`；`template` 在题面以代码块显示 |
| `sort` | 上移/下移排序 | 正确顺序的 `id` 数组 | 全对得 1；否则按相同位置比例 × `partialCredit.sort`（未配置则为 0） |
| `truth` | 真值表逐格输入 | 二维字符串数组，行×列 | 所有格子逐格比对，按正确格子比例给分 |
| `hotspot` | 图片热区点选 | 热区 `id` | 完全相等；题面需要提供图片 |
| `identify` | 图片/符号识别选择题 | 选项 `id` | 完全相等，等价于带图的单选 |

### 5.3 示例

**单选（看代码答输出）**

```json
{
  "id": "q_py_out", "type": "single", "category": "51", "topic": "Python 循环",
  "difficulty": 2, "points": 3,
  "stem": "下面代码输出？\n\ns = 0\nfor i in range(1, 4):\n    s += i\nprint(s)",
  "options": [
    { "id": "a", "text": "3" }, { "id": "b", "text": "6" },
    { "id": "c", "text": "10" }, { "id": "d", "text": "24" }
  ],
  "answer": "b",
  "explanation": "累加 1+2+3=6。"
}
```

**多选**

```json
{
  "id": "q_multi", "type": "multiple", "category": "51", "stem": "正确的有？",
  "options": [{ "id": "a", "text": "A" }, { "id": "b", "text": "B" }, { "id": "c", "text": "C" }],
  "answer": ["a", "c"], "points": 4
}
```

**填空（多空 + 备选写法）**

```json
{
  "id": "q_fill", "type": "fill", "category": "51", "stem": "U = ____ × R，I 表示 ____。",
  "answer": ["I", "电流"], "accept": ["I=Ampere"], "points": 3
}
```

**数值**

```json
{ "id": "q_num", "type": "numeric", "category": "51", "stem": "2Ω 与 4Ω 串联，总电阻？", "answer": 6, "tolerance": 0.01, "points": 3 }
```

**排序**

```json
{
  "id": "q_sort", "type": "sort", "category": "51", "stem": "按正确顺序排列：",
  "sortItems": [
    { "id": "s1", "text": "闭合开关" },
    { "id": "s2", "text": "连接导线" },
    { "id": "s3", "text": "检查电路" }
  ],
  "answer": ["s2", "s3", "s1"], "points": 4
}
```

**真值表**

```json
{
  "id": "q_truth", "type": "truth", "category": "51", "stem": "完成 XOR 真值表：",
  "truthColumns": ["输出 Y"],
  "rows": [
    { "label": "A=0, B=0", "cells": [""] },
    { "label": "A=0, B=1", "cells": [""] },
    { "label": "A=1, B=0", "cells": [""] },
    { "label": "A=1, B=1", "cells": [""] }
  ],
  "answer": [["0"], ["1"], ["1"], ["0"]], "points": 4
}
```

**热区点选**

```json
{
  "id": "q_hot", "type": "hotspot", "category": "51", "stem": "点选电源符号。",
  "media": [{ "type": "image", "src": "media/symbols.png", "alt": "元件符号" }],
  "regions": [
    { "id": "a", "label": "A", "x": 0.05, "y": 0.2, "w": 0.25, "h": 0.6 },
    { "id": "b", "label": "B", "x": 0.37, "y": 0.2, "w": 0.25, "h": 0.6 }
  ],
  "answer": "b", "points": 2
}
```

**图片识别**

```json
{
  "id": "q_id", "type": "identify", "category": "51", "stem": "图中符号是？",
  "media": [{ "type": "image", "src": "media/symbols.png", "alt": "" }],
  "options": [{ "id": "a", "text": "电阻" }, { "id": "b", "text": "电源" }],
  "answer": "b", "points": 2
}
```

---

## 6. `scoring.json` 与评分算法

### 6.1 结构

```json
{
  "defaultProfile": "default",
  "profiles": [
    {
      "id": "default",
      "name": "默认评分",
      "dimensions": [
        {
          "id": "knowledge", "name": "基础知识", "weight": 0.6,
          "match": { "questionTypes": ["single", "multiple", "fill"] }
        },
        {
          "id": "operation", "name": "操作能力", "weight": 0.4,
          "match": { "simEngines": ["circuit", "python", "topology", "assembly3d", "form", "lab"] }
        }
      ],
      "partialCredit": { "multiple": 0.5, "sort": 0.5 },
      "penaltyPerWrong": 0.1,
      "difficultyMultipliers": { "1": 0.9, "2": 1.0, "3": 1.1, "4": 1.2, "5": 1.3 },
      "passScore": 60,
      "mastery": [
        { "id": "excellent", "name": "优秀", "min": 85 },
        { "id": "good", "name": "良好", "min": 70 },
        { "id": "pass", "name": "合格", "min": 60 },
        { "id": "begin", "name": "待提升", "min": 0 }
      ],
      "recommendations": [
        {
          "id": "weak_operation", "severity": "warn", "title": "多做仿真",
          "message": "操作与仿真维度低于 60%。",
          "actions": ["重做电路仿真", "完成一个虚拟实验"],
          "when": { "dimension": "operation", "maxDimension": 0.6 }
        }
      ]
    }
  ]
}
```

### 6.2 算法（按顺序执行）

1. 每道题/仿真的原始满分为 `points`，得分 = `points × 判分比例`。
2. 按 `difficultyMultipliers[difficulty]`（缺省 1）对满分和得分同乘折算：
   `有效满分 = points × 难度系数`，`有效得分 = points × 判分比例 × 难度系数`。
3. 把每项有效满分/得分分摊到能力维度：
   - **优先**使用题目或仿真自己的 `dimensions`：只保留当前方案中存在的维度，权重归一化后按比例分摊（写出的有效维度会瓜分全部分数；不属于当前方案的键会被忽略）。为清晰起见，建议各 `dimensions` 的权重和写为 1。
   - 否则使用维度的 `match` 条件。`questionTypes`、`simEngines`、`categories`、`tags` 之间是“且”关系，各自内部是“或”关系。选择最具体（条件数量最多）的匹配维度；同具体度多个维度按维度 `weight` 比例分摊；若没有具体匹配，则使用没有写 `match` 条件的“通用维度”，并按权重分摊。
4. 每个维度得分率 = 该维度有效得分 / 该维度有效满分（无数据时显示为空，不参与总分）。
5. **总分（百分制）= Σ(维度得分率 × 维度权重) / Σ(有权重数据的维度权重) × 100**。
6. `passed = 总分 >= (exam.passScore ?? profile.passScore)`。
7. `mastery`：按 `min` 从高到低取第一个 `总分 >= min` 的等级；都不满足时取最低等级。
8. `recommendations`：所有 `when` 条件都满足的规则全部保留（最多展示 6 条）。条件在**当前方案**下判断：

   | `when` 字段 | 含义 |
   |---|---|
   | `always` | 布尔。`true` 表示恒真（可单独使用作为兜底建议）；`false` 直接不匹配 |
   | `minOverall` / `maxOverall` | 总分区间（百分制，含端点） |
   | `dimension` | 下面两个分数阈值的维度 id；该维度没有数据时不匹配 |
   | `minDimension` / `maxDimension` | 该维度得分率区间（0..1，含端点） |
   | `passed` | 与当前合格判定一致时才匹配（使用试卷覆盖的 passScore） |

   `when` 为空对象 `{}` 的规则不会匹配。`severity` 建议使用 `info`、`warn`、`error`、`danger`。

> 建议文本与规则由包提供；应用只负责按上述算法求值、排序与展示。不要期待应用内置“多刷题”之类的默认建议。

---

## 7. `simulations.json` 总则

每个仿真对象：

| 字段 | 说明 |
|---|---|
| `id` / `title` / `description` | 唯一 ID、标题、说明 |
| `engine` | 六种引擎之一 |
| `category` | 大类代码 |
| `difficulty` | 1–5 |
| `points` | 该仿真满分；自由练习可写 0 |
| `dimensions` | 可选，覆盖维度分摊；不写则按 `scoring.json` 匹配 |
| `mode` | `task`（可评分）或 `sandbox`（自由操作，不评分）；缺省 `task` |
| `timeLimitSeconds` | 可选元数据。当前版本整卷倒计时由 `exam.durationMinutes` 控制；单独仿真页不额外强制倒计时 |
| `config` | 引擎专属配置 |

所有仿真都会在提交时生成检查项，按“通过项数 / 总检查项数”得到该仿真的判分比例；最终再按 `points` 换成分数。**如果没有可检查目标，判分比例为 0**。因此 `task` 必须配置至少一个目标；`sandbox` 不需要目标，也不会出现在自动抽题组卷中。

---

### 7.0 仿真图形与模型（由学习包提供）

应用不内置任何按类型写死的仿真符号、器材图标或零件模型。外观全部来自学习包，应用只提供通用绘制与解析能力。格式选择的第一原则是**普通大语言模型能直接生成**：二维用 SVG 文本，三维用 OBJ/MTL 文本，不依赖 Blender、专用生成器或二进制编码工具。

#### 二维图形：SVG

在仿真 `config` 中用 `symbols` 按类型映射 SVG，条目可写包内相对路径或内联状态映射：

```json
"symbols": {
  "resistor": "media/graphics/circuit-resistor.svg",
  "switch": {
    "open": "media/graphics/circuit-switch-open.svg",
    "closed": "media/graphics/circuit-switch-closed.svg"
  }
}
```

- `config.symbols[type]`：按元件/节点/器材 `type` 取图形。
- 单个对象上的 `graphic`（`components[]`、`palette[]`、`nodes[]`、`items[]`）：覆盖该对象的图形，优先于 `symbols`。
- SVG 图形文件必须位于包内（推荐 `media/graphics/`），是标准 SVG 1.1 文本：基本图元、`path`（含圆弧 `A`）、`g`、`transform`、渐变、`clipPath`、基础文本。脚本、`foreignObject` 和外部引用不进入包格式。
- 颜色使用主题 token 占位符，应用解析前替换成当前主题色：`var(--ink)`、`var(--muted)`、`var(--primary)`、`var(--secondary)`、`var(--tertiary)`、`var(--error)`、`var(--surface)`、`var(--container)`、`var(--containerHigh)`、`var(--outline)`、`var(--outlineVariant)`。也可以直接写标准颜色值。
- 需要按状态换图时，`graphic` / `symbols[type]` 写成映射对象：`base`、`default`、`open`、`closed`、`selected`、`fault`。应用按当前状态取对应图形，未命中时退回 `base` / `default`。
- 旧的矢量 JSON（`viewBox` + `shapes`）继续兼容，适合极简符号；新包优先用 SVG。JSON Schema 见 `docs/schema/graphics.schema.json`。

SVG 示例（`media/graphics/circuit-resistor.svg`）：

```xml
<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 100 40" width="100" height="40">
  <line x1="0" y1="20" x2="22" y2="20" stroke="var(--ink)" stroke-width="2.5"/>
  <rect x="22" y="13" width="56" height="14" fill="var(--surface)" stroke="var(--ink)" stroke-width="2.5"/>
  <line x1="78" y1="20" x2="100" y2="20" stroke="var(--ink)" stroke-width="2.5"/>
</svg>
```

#### 三维零件：OBJ + MTL

装配仿真的零件用 `parts[].model` 指向包内 OBJ 文本：

```json
"parts": [
  { "id": "base", "label": "底座", "model": "media/models/base.obj" },
  { "id": "cover", "label": "盖板", "model": "media/models/cover.obj" }
]
```

- OBJ 使用文本子集：`v`、`vn`、`f`（三角面/多边形面）、`usemtl`、`mtllib`；MTL 使用 `newmtl`、`Kd`、`d`。不支持的自由曲面、动画字段会被忽略。
- 应用把 OBJ 解析成网格，做等轴测投影、按面深度排序、平面着色，并按 `rotation` 绕 Y 轴旋转 90°；`rotation` 仍取 `0/180/270/90`。
- 零件外观不再用二维图片旋转替代。未提供 `model` 时，可退回二维 `graphic` 或中性等轴测占位块。
- 导入时校验模型文件存在、包含顶点与面、`mtllib` 指向的 `.mtl` 也在包内，并且不接受的二进制模型会被拒绝。

各引擎的取图键：

| 引擎 | 二维取图 | 三维模型 |
|---|---|---|
| `circuit` | `symbols[元件类型]`、`components[].graphic` | — |
| `topology` | `symbols[节点类型]`、`nodes[].graphic`（网络设备与流程图共用） | — |
| `lab` | `symbols[器材类型]`、`items[].graphic` | — |
| `assembly3d` | `parts[].graphic`（可选退回） | `parts[].model` |

示例包的完整图形源文件见 `examples/full-course-pack/media/graphics/` 与 `examples/full-course-pack/media/models/`，可直接复制到新包中修改。图形 JSON Schema 见 `docs/schema/graphics.schema.json`。

### 7.1 `circuit` 电路仿真

#### 组件字段

```json
{ "id": "r1", "type": "resistor", "label": "R1", "x": 0.5, "y": 0.3,
  "value": 100, "closed": false, "adjustable": false, "min": 0, "max": 0, "fault": null }
```

- `type`：`battery`/`source`（电压源）、`resistor`、`lamp`、`motor`、`fuse`、`switch`、`voltmeter`、`ammeter`。
- 所有元件有 `a`、`b` 两个端点；电源 `a` 是正极，`b` 是负极。
- `value`：电压源电压（V）；电阻/灯泡/电机/保险丝的电阻（Ω）；对电压表/电流表/开关无效。
- `closed`：开关初始是否闭合。
- `adjustable` + `min`/`max`：显示滑杆供调节；未写 `max` 时 UI 会以当前值估算，建议一定写完整范围。
- `fault`：`open`（开路）或 `short`（短路）；用于构造故障场景。故障也可通过 `diagnosis.inject` 注入。
- `palette`：可添加元件列表，`type` 与上面一致，带 `value`、`closed`、`adjustable`、`min`、`max`。

#### 接线与求解

- 初始导线 `wires`：`[["bat.a","sw.a"], ...]`，每一项是两个端口引用 `元件id.a` 或 `元件id.b`。
- 求解器是直流改进节点法：导线并点、闭合开关并点、短路元件并点；电阻/灯泡/电机/保险丝为电导；电压表理想开路；电流表 0.0001 Ω 内阻；电池为理想电压源。孤立节点用极小漏电导固定参考电位。
- `voltmeter` 读数 = 两端电压差；`ammeter` 读数 = 流过电流；电阻/灯泡/电机可读 `voltage`、`current`、`resistance`；电池可读 `voltage`、`current`（正值为对外输出方向）。
- 电压表与电荷表必须并联/串联到正确位置才能得到预期读数；纯导线短路电压源会导致矩阵奇异并提示“电路无解”。

#### 目标与诊断

```json
"target": {
  "wireCheck": "exact",
  "wires": [["bat.a","sw.a"], ["sw.b","r1.a"], ["r1.b","bat.b"], ["r1.a","vm.a"], ["r1.b","vm.b"]],
  "switches": [{ "componentId": "sw", "closed": true }],
  "measurements": [
    { "componentId": "vm", "property": "voltage", "value": 6, "tolerance": 0.05 },
    { "componentId": "r1", "property": "current", "value": 1, "tolerance": 0.02 }
  ]
},
"diagnosis": {
  "prompt": "点选故障元件",
  "answerComponentId": "r2",
  "inject": { "componentId": "r2", "type": "open" }
}
```

- `wireCheck`：`exact`（导线集合完全一致）、`subset`（至少包含目标线）、`none`（不检查）。比较时忽略两个端点的顺序。
- `switches`：检查开关最终闭合状态。
- `measurements`：`property` 支持 `voltage`、`current`、`resistance`；`tolerance` 是绝对容差。
- `diagnosis`：存在时 UI 进入“故障诊断”模式，点击元件即为作答；`answerComponentId` 必填。`inject` 可选，在载入时将指定元件设为 `open`/`short`。诊断本身是一个独立检查项。

#### 波形确认（可选）

```json
"waveform": {
  "prompt": "对照参考波形，调节参数使两条波形重合。",
  "shape": "sine",
  "amplitude": 6,
  "frequency": 20,
  "amplitudeMax": 10,
  "frequencyMax": 50,
  "amplitudeTolerance": 0.2,
  "frequencyTolerance": 1.0
}
```

- 参考波形由 `shape`（`sine`/`square`/`triangle`）、`amplitude`、`frequency` 决定；用户通过波形类型芯片、振幅滑杆、频率滑杆调整自己的波形，两条线在 Canvas 上叠加显示。
- 提交时检查形状完全一致、振幅绝对误差 ≤ `amplitudeTolerance`、频率绝对误差 ≤ `frequencyTolerance`。
- 振幅轴量程为 `0..amplitudeMax`，横向显示 `0..frequencyMax` 内的 4 个周期；量程必须覆盖目标值。

#### 交互

点调色板添加元件；拖动元件本体移动；从端口拖到另一个端口连线；点空白处的导线可删除；点击开关切换通断；选中元件后在下方调滑杆；诊断模式下点击元件即选择故障点。

---

### 7.2 `python` 编程仿真

```json
{
  "starterCode": "n = int(input())\ns = 0\nprint(s)\n",
  "tests": [
    { "name": "样例 1", "stdin": "5", "expectedOutput": "15" },
    { "name": "隐藏用例", "stdin": "100", "expectedOutput": "5050", "hidden": true }
  ],
  "hint": "使用 for 循环累加。",
  "timeoutMs": 2000
}
```

- 每个用例独立运行，`stdin` 按行喂给 `input()`；输出与期望输出按“**每行去掉行尾空白、去掉末尾空行、统一换行符**”后比较，大小写敏感。
- 全部用例通过才得满分；判分比例 = 通过用例数 / 用例数。
- `hidden=true` 的用例在界面上只显示通过情况，不显示输入和期望输出。
- `timeoutMs` 限制 100–5000；由 PocketPy 看门狗按超时中止死循环。每个测试用例使用全新的解释器状态。
- 应用内嵌 **PocketPy 2.2.1**（C11、MIT、轻量）作为 Python 3.x 执行引擎，不再使用自研子集解释器。它支持常见 Python 3 语法：变量与运算、条件/循环、函数与递归、类与单继承、`lambda`、列表/字典/集合/元组、推导式、`try/except`、`with`、f-string、`yield` 生成器函数、解包、常用内置函数与部分标准模块（如 `math`、`random`、`json`、`collections`、`functools`、`datetime`、`typing` 等，具体以 PocketPy 2.2.1 为准）。
- 它仍**不是完整 CPython**，生成学习包时请避开这些已知差异：生成器表达式 `(x for x in items)` 不支持；`try/except` 的 `else` / `finally` 不支持；继承只支持单继承；`match/case` 只做值比较，不支持类模式/捕获模式；整数为 64 位而不是任意精度；`__slots__`、`__del__`、完整描述符/元类协议不支持；没有 `sys.path` 搜索，不能加载 CPython 二进制扩展；文件/网络等 OS 模块未启用。完整差异见 [PocketPy Comparison with CPython](https://pocketpy.github.io/features/differences/)。
- 题目作者应优先使用常见 Python 3 语法，并在导入前用 PocketPy 实际跑一遍；若题目依赖 CPython 专有能力，应改用应用外评测，而不是把差异留给学生。

---

### 7.3 `topology` 拓扑 / 流程图仿真

```json
{
  "kind": "topology",
  "directed": false,
  "nodes": [
    { "id": "pc1", "label": "PC1", "type": "pc", "x": 0.2, "y": 0.3 },
    { "id": "sw1", "label": "交换机", "type": "switch", "x": 0.5, "y": 0.3 }
  ],
  "palette": [{ "type": "pc", "label": "PC" }],
  "edges": [{ "from": "pc1", "to": "sw1" }],
  "target": {
    "edgeCheck": "exact",
    "edges": [["pc1", "sw1"], ["sw1", "router"]],
    "nodeTypes": { "pc1": "pc" }
  },
  "diagnosis": {
    "prompt": "点选故障节点",
    "answerNodeId": "sw1"
  }
}
```

- `kind`：`topology`（网络拓扑）或 `flowchart`（流程图）。`directed` 缺省：流程图 `true`，拓扑 `false`；拓扑目标边按无向比较，流程图按有向比较。
- 节点位置 `x/y` 归一化。`type` 用于 `target.nodeTypes` 校验；常见：`pc`、`switch`、`router`、`server`、`start`、`process`、`decision`。
- 初始 `edges` 可以是 `{"from","to"}` 或 `["n1","n2"]`。
- `target.edgeCheck`：`exact` / `subset` / `none`。`subset` 表示目标边都要存在，额外边不罚。
- `palette`：可添加节点类型，点击后在画布中心附近新增。
- 交互：切到“连线”模式后从一个节点拖到另一个；移动模式下拖节点改位置；选中节点后点“删除节点”会同时删掉相关边；可通过顶部模式芯片切换。点击节点选故障（诊断模式）。

---

### 7.4 `assembly3d` 等轴测 3D 装配仿真

```json
{
  "parts": [
    { "id": "base", "label": "底座", "rotation": 0, "model": "media/models/base.obj" },
    { "id": "cover", "label": "盖板", "rotation": 0, "model": "media/models/cover.obj" }
  ],
  "slots": [
    { "id": "s1", "label": "底座位", "x": 0.3, "y": 0.35 },
    { "id": "s2", "label": "盖板位", "x": 0.7, "y": 0.35 }
  ],
  "initial": [{ "partId": "base", "slotId": "s1", "rotation": 0 }],
  "target": {
    "placements": [
      { "partId": "base", "slotId": "s1", "rotation": 0 },
      { "partId": "cover", "slotId": "s2", "rotation": 90 }
    ],
    "requireOrder": true,
    "order": ["base", "cover"]
  }
}
```

- 画布工作台、工位等交互骨架由应用绘制；零件外观由包内 `parts[].model` 指向的 OBJ 网格提供，应用负责解析、等轴测投影、遮挡排序与按 `rotation` 旋转 90°。未提供模型时可用二维 `graphic`，再缺则显示中性等轴测占位块。
- 未装配零件显示在底部零件盘；把零件卡片拖到工位上完成放置，或点选零件后点击空工位。一个工位只能放一个零件；拖拽到已占用工位无效。选中已放置零件后点“放回零件盘”可撤销。
- `rotation` 取 `0/90/180/270`；`initial` 可选，用于预先装配一部分。
- `target.placements` 逐零件检查槽位与朝向；`requireOrder=true` 时额外检查首次放置顺序 `target.order`。未列出的零件与工位不参与评分。
- 3D 工作台为应用通用等轴测 Canvas 实现，无需外部库；包内只需提供零件矢量图和尺寸，零件越少画布越清晰。

---

### 7.5 `form` 表单 / 业务流程仿真

```json
{
  "steps": [
    {
      "id": "s1", "title": "申请人信息", "description": "填写后进入下一步",
      "fields": [
        { "id": "name", "label": "姓名", "type": "text", "required": true },
        { "id": "kind", "label": "类型", "type": "radio", "required": true, "answer": "teacher",
          "options": [{ "value": "student", "label": "学生" }, { "value": "teacher", "label": "教师" }] },
        { "id": "show", "label": "补充", "type": "text", "showIf": { "field": "kind", "equals": "student" } }
      ],
      "branches": [{ "when": { "field": "kind", "equals": "student" }, "next": "s_student" }],
      "next": "s2"
    },
    { "id": "s2", "title": "费用", "fields": [
      { "id": "amount", "label": "金额", "type": "number", "required": true, "answer": "860", "tolerance": 0.01 }
    ], "next": null }
  ],
  "target": { "expectedPath": ["s1", "s2"] }
}
```

- 字段类型：`text`、`textarea`、`number`、`select`、`radio`、`checkbox`（单个布尔开关）、`multi`（多选，支持多选 chips）。
- `options` 可以是字符串数组，也可以是 `[{"value","label"}]`。
- `answer` 可选；存在该字段的答案检查。`accept`、`caseSensitive` 对文本字段生效；`tolerance` 对数值字段生效。
- 界面是线性流程：每步有“上一步 / 下一步（或提交表单）”；提交时走 `branches`（按顺序找到第一条 `when.field == when.equals`），否则走 `next`；`next` 为空表示结束。规则顺序优先于 `next`。
- `showIf`：字段只在同一步内条件满足时显示（`values[field] == equals`）。
- 判分：
  - 路径上每一步、每个当前可见的必填字段，检查是否填写（必填检查总是存在）。
  - 有 `answer` 的字段（步骤在路径中且可见）再单独检查答案。
  - `target.expectedPath` 非空时，额外检查实际访问步骤序列与它完全一致。
  - 通过检查数 / 总检查数 = 判分比例。
- 多选答案在 JSON 里写数组；必填写完整，否则显示“请填写”。

---

### 7.6 `lab` 虚拟实验 / 拖拽连线仿真

```json
{
  "items": [
    {
      "id": "tank", "label": "水浴锅", "x": 0.25, "y": 0.35,
      "ports": [
        { "id": "out", "label": "出水", "x": 1.0, "y": 0.35 },
        { "id": "back", "label": "回水", "x": 1.0, "y": 0.72 }
      ],
      "params": {
        "temperature": { "label": "温度", "value": 25, "adjustable": true, "min": 20, "max": 100 }
      }
    },
    {
      "id": "pump", "label": "循环泵", "x": 0.7, "y": 0.35,
      "ports": [{ "id": "in", "label": "入口", "x": 0.0, "y": 0.5 }],
      "params": { "speed": { "label": "转速", "value": 0, "adjustable": true, "min": 0, "max": 10 } }
    }
  ],
  "palette": [
    { "id": "beaker", "label": "烧杯", "type": "beaker",
      "ports": [{ "id": "p", "label": "口", "x": 0.5, "y": 0.0 }],
      "params": {} }
  ],
  "wires": [],
  "target": {
    "nets": [["tank.out", "pump.in"], ["pump.out", "tank.back"]],
    "parameters": [
      { "itemId": "tank", "key": "temperature", "value": 60, "tolerance": 0.5 }
    ]
  }
}
```

- 器材通过 `ports` 定义端口，`x/y` 是相对于器材矩形的归一化偏移（`0` 左/上，`1` 右/下）；不写端口时默认左右各一个，id 为 `a`、`b`。
- `params` 是对象，键是参数名；值可以是数字，或 `{label,value,adjustable,min,max}` 对象。可调节参数会在选中器材后显示滑杆。
- `wires` 初始连线与 `target.nets` 都用端口引用 `器材id.端口id`。
- 连线：从端口拖到另一个端口；也可以先点一个端口再点另一个端口；点空白处导线可删除。拖器材本体移动位置。
- 判分：`target.nets` 中每组端口必须处于同一连通分量（按无向连通性检查）；`target.parameters` 中每个参数按绝对容差检查。每组有效 net 与每个参数各算一个检查项。
- `palette` 允许用户添加额外器材，方便做成开放实验台；初始化时自动分配新 id。

---

## 8. `exams.json`

```json
{
  "exams": [
    {
      "id": "exam1", "title": "模拟考试", "description": "...",
      "category": "51", "durationMinutes": 60, "passScore": 60,
      "scoringProfileId": "default", "shuffle": true, "seed": 12345,
      "sections": [
        {
          "id": "part1", "title": "单选题", "kind": "questions",
          "questionIds": [], "count": 10, "pointsEach": 3, "shuffle": true,
          "filters": { "categories": ["51"], "questionTypes": ["single"], "difficulties": [1, 2] }
        },
        {
          "id": "part2", "title": "仿真", "kind": "simulations",
          "simulationIds": ["sim_circuit_basic"], "count": 0
        }
      ]
    }
  ]
}
```

- `durationMinutes`：整卷倒计时，时间到自动交卷；最少 1 分钟。
- `passScore`：可选，覆盖评分方案合格线。
- `scoringProfileId`：空则使用 `defaultProfile`。
- `sections`：
  - `kind` 缺省 `questions`；另一种是 `simulations`。
  - `questionIds` / `simulationIds` 非空时，**按给定列表取题，忽略 `filters` 和 `count`**。
  - 为空时用 `filters` 过滤后取 `count` 个；若 `shuffle`（section 或 exam 的 `shuffle`）则打乱。`seed` 给定后结果可复现。
  - `pointsEach` 可选，覆盖该 section 内每道题或每个仿真的分值。
  - 同一场考试内重复 id 只取一次。
  - 自动抽取仿真时会跳过 `mode=sandbox` 的仿真；显式列出沙盒仿真会进入试卷，但它没有提交评分入口。
- 过滤器字段：`categories`、`topics`、`tags`、`difficulties`、`questionTypes`、`engines`；空数组表示不限制。
- 考试最后会把所有题目与仿真按同一评分方案计算；未提交的题目/仿真按 0 分计。
- 推荐：正式考试 `scoringProfileId` 指向专门方案，`shuffle=true`，`seed` 可省略。

---

## 9. 课程、题库、仿真如何覆盖专业大类

建议每个学习包在 `manifest.categories` 写明覆盖的大类代码，并保证每门课、每道题、每场考试、每个仿真都带合法 `category`。应用内置 41–59 全部 19 个大类目录；新代码可以写入，但 UI 会显示“未分类”，因此建议使用标准代码。

面向一个专业大类生成包时，至少提供：

- 1–3 门课程
- 10 题以上与课程对应的题库
- 1 套按 `filters` 抽题的试卷
- 对应工种的 1–2 个 `task` 仿真（可附 `sandbox` 自由练习）
- 1 个评分方案，维度覆盖“知识 + 操作”，并写出可执行的建议规则

---

## 10. 原子交互与题型/引擎对照

| 岗位场景 | 原子交互 | 本应用承载方式 |
|---|---|---|
| 电工 | 调仪器、测量、接线、排故、读数采集、开关档位、拖拽连线、元件放置、故障点选、填空 | `circuit`：滑杆、滑杆/开关、端口拖线、`diagnosis` 点选、`measurements`、`waveform` 波形确认；填空题用 `fill`/`code-fill` |
| 电子 | 元件识别、画电路、真值表、点选识别、参数录入 | `circuit` + `identify`/`hotspot` + `truth` + `numeric` |
| 编程 Python | 代码编辑、代码填空、看代码答输出 | `python` + `code-fill` + `single`（题干带代码） |
| AI / 概念与流程 | 单选、多选、判断、步骤排序、点选识别 | `single`、`multiple`、`boolean`、`sort`、`identify`、`hotspot` |
| 网络 | 设备放置、拓扑拖线、IP/VLAN 录入、命令输入、故障点选 | `topology`：palette/拖线/`nodeTypes`/`diagnosis`；IP/VLAN/命令文本用 `fill`/`short`/`code` |
| 业务流程 | 表单、分支、字段校验 | `form` |
| 3D 装配/操作 | 拖放装配、旋转、顺序 | `assembly3d` |
| 虚拟实验 | 器材摆放、端口拖线、参数调节 | `lab` |

“波形确认”由 `circuit.config.waveform` 提供；如包不需要，可以不写。

---

## 11. 包校验规则（应用导入时）

- 根目录必须有 `manifest.json`、`courses.json`、`questions.json`、`exams.json`、`scoring.json`、`simulations.json`。
- `manifest.format = "emooo.package"`，`formatVersion = 1`，`id` 符合正则。
- 题目 `type`、仿真 `engine` 必须在枚举内；仿真 `mode` 只能 `task`/`sandbox`。
- 课程、章节、题目、试卷、仿真、评分方案、维度不能被重复定义（维度的唯一性按“方案 id + 维度 id”计算）。
- 试卷引用的 `questionIds`、`simulationIds` 必须存在；`scoringProfileId` 与 `defaultProfile` 必须存在。
- 试卷必须有非空 `sections`；每个 section 至少能通过显式 id 或 filters+count 生成内容（解析器只做静态校验；抽不到题时运行时会显示空卷）。
- ZIP 内路径不能越界；文件名可放在一个顶层目录内。
- 包被导入后放在应用私有目录；再次导入同 id 会覆盖旧包；删除包会同时删除其图片。

错误会以“导入失败：……”显示。生成阶段先按第 12 节检查，能避免 90% 的导入问题。

---

## 12. 生成与打包步骤

1. 用模板生成六个 JSON 与 `media/`。
2. 检查所有数组没有多余尾逗号，所有字符串正确转义。
3. 用脚本验证 JSON 语法：

   ```bash
   python3 - <<'PY'
   import json, pathlib
   for p in pathlib.Path('.').glob('*.json'):
       json.loads(p.read_text(encoding='utf-8'))
       print('OK', p)
   PY
   ```

4. 如果有 `jsonschema` 库，可按 `docs/schema/*.schema.json` 逐文件校验（`$ref` 需把 `docs/schema` 作为相对路径根或手动合并）。
5. 打包（确保 manifest 在 ZIP 根或唯一顶层目录）：

   ```bash
   cd my-pack
   zip -r ../my-pack.zip . -x '*.DS_Store' '__MACOSX/*'
   ```

6. 在易模中导入 ZIP，检查：课程页、题库页、单题练习、随机练习、试卷、每个仿真、评分结果。
7. 如需自动冒烟测试，可运行仓库自带的示例包测试：

   ```bash
   ./gradlew :app:testDebugUnitTest
   ```

   示例包在 `examples/sample-pack/`，可直接打包导入，且覆盖所有题型和六类仿真。

---

## 13. AI 生成提示词模板

把下面这段连同本手册一起交给 AI：

```text
你要生成一个「易模」学习包 ZIP，严格遵守 docs/PACKAGE-AI-GUIDE.md 与 docs/schema/*.schema.json。

目标专业：{专业名称}，大类代码：{代码}，面向层次：{中职/高职/单招}。
训练目标：{3-5 个能力点}。
请输出：
1. manifest.json、courses.json、questions.json、exams.json、scoring.json、simulations.json；
2. 至少 {N} 道题，覆盖需求中列出的题型；每题带 category/topic/difficulty/points/explanation；
3. 至少 {M} 个任务型仿真，engine 从 circuit/python/topology/assembly3d/form/lab 中按专业选择，且 target 配置可判分；
4. 一个评分方案：维度权重之和为 1，写明 match、partialCredit、difficultyMultipliers、mastery 与至少 3 条可命中建议规则；
5. 一个试卷：包含题目 section 与仿真 section；
6. 所有 id 唯一、所有引用存在、所有坐标在 0..1；
7. 最后给出 ZIP 打包命令与导入前自检清单。

不要依赖应用内置内容；应用没有默认题库、默认课程、默认建议或默认仿真目标。
```

---

## 14. 常见坑

1. **`answer` 写错类型**：多选必须是数组；数值题必须是数字而不是数字字符串（虽然解析允许字符串，但严格写数字更安全）；真值表必须是二维数组。
2. **排序题 `sortItems` 与 `answer` 的 id 不一致**：`answer` 必须引用 `sortItems` 里的 id。
3. **填空题 JSON 数组与空数**：`fill` 的 `answer` 是数组时，UI 会按数组长度生成对应数量的输入框；模板中的空数应与之一致。
4. **电路目标使用导线 id 而不是端口引用**：导线必须写 `bat.a` 这类端口引用，不能写元件 id。
5. **电路缺少测量目标**：`target.measurements` 中 `componentId` 必须是已存在的 id；目标测量值为零时也要明确写 `0`。
6. **诊断题同时要求精确接线**：故障注入会影响求解结果；如果同时要求接线、读数与故障点选，请先把目标读数按故障后状态算好，或把 `wireCheck` 设为 `none` 专注诊断。
7. **Python 中用了不支持的语法**：如 `enumerate`、字典、`try`、`import`，应用内置解释器会报错。把代码限制在手册列出的子集内。
8. **把图片放在 ZIP 外**：图片必须进入 ZIP，相对路径要与 `media[].src` 完全一致。
9. **重复 `id`**：尤其是同一课程两个章节重名、同一类元素（题、仿真）重复。导入时会直接报错。
10. **`mode: "sandbox"` 放进自动抽题的仿真 section**：自动抽题会跳过它；如果显式列出，它在考试中不可评分。正式试卷请用 `task`。
11. **建议规则不会命中**：`when` 里的 `dimension` 必须是当前方案中的维度 id；`minDimension`/`maxDimension` 使用 0..1 的得分率，不是百分数。
12. **维度权重不归一化**：算法会用“有数据的维度权重”归一化，但维度权重写成和为 1 更容易理解与维护。

---

## 15. 示例包

仓库内提供了一份可直接导入的验证包：

- 源文件：`examples/sample-pack/`
- 打包结果：`examples/sample-pack.zip`

它包含 2 门课程、12 道题（覆盖全部题型）、9 个仿真（六类引擎 + 沙盒）、2 套试卷与 1 个评分方案。它只用于验证格式、交互和评分，不应被当作真实考试内容。

应用本身仍然**不携带**这个包；它只存在于仓库与用户导入的文件中。

---

*文档中的 UI 文案、行为与算法描述与应用源码一致；若你修改了引擎参数或评分语义，请同步更新本文件与 `docs/schema/`。*
