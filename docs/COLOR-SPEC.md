# 易模配色规范（Mochi / Material 3 Tonal）

本项目的界面颜色只从 **mochi 主题语义色**中取，页面和仿真 Canvas 不再出现零散硬编码颜色。

## 1. 唯一来源

- 品牌种子色：`#2B6A5A`（青黛绿），只在 `ui/theme/EmoooTheme.kt` 的 `EmoooPalette.Seed` 中出现一次。
- 配色模式：`ColorSchemeMode.System`，跟随系统浅色 / 深色。
- 配色算法：`PaletteStyle.TonalSpot`，让 primary / secondary / tertiary 保持在同一个色相家族，避免 Expressive 带来的棕/橙跳色。
- 对比度：`contrastLevel = 0.0`。
- 所有组件通过 `MochiTheme.colorScheme` 取色，禁止在页面里写 `if (dark)` 分支或 `Color(0x...)`。

## 2. 角色映射

| 用途 | 语义色 |
|---|---|
| 页面底色 | `MochiDefaults.groupedBackground()` |
| 卡片 / 分组容器 | `MochiListCard` / `MochiListSection` 默认色（surface 容器体系） |
| 主操作按钮 | `MochiButton` Filled（primary / onPrimary） |
| 次操作按钮 | `MochiButton` Tonal / Outlined |
| 普通文字 | `onBackground` / `onSurface` |
| 次要说明文字 | `onSurfaceVariant` |
| 可点击文字 / 主链接 | `primary` |
| 选中项容器 | `primaryContainer`，前景 `onPrimaryContainer` |
| 错误、故障、危险 | `error` / `onError`；浅底用 `errorContainer` / `onErrorContainer` |
| 提示与辅助强调 | `tertiary` / `onTertiary` |
| 画布空白底 | `surfaceContainerLowest` |
| 仿真元件 / 节点卡片 | `surfaceContainerHigh`，描边 `outlineVariant`，选中描边 `primary` |
| 分隔线 / 边框 | `outlineVariant` |
| 模态遮罩 | `scrim` |

**不要让 `secondaryContainer` 承担品牌、选中态或主操作语义。** 它只作为 TonalSpot 生成的辅助容器，用在芯片默认态等组件内部；底部标签栏选中块明确改用 `primaryContainer`。

## 3. 底部标签栏

`emoeoTabBarColors()` 固定为：

- `container = surfaceContainerHigh`
- `indicator = primaryContainer`
- `selectedContent = onPrimaryContainer`
- `content = onSurfaceVariant`
- `shadow = shadow`
- 角标默认使用 `error` / `onError`

选中图标用 filled 风格，未选中用 outline 风格；不新增第二种选中强调色。

## 4. 仿真画布

- 导线 / 当前网络 / 有效连接：`primary`
- 拖拽中的临时连线：`primary.copy(alpha = 0.55f)` + 虚线
- 元件 / 节点 / 工位：`surfaceContainerHigh`；槽位底：`surfaceVariant`
- 选中描边：`primary`
- 故障、诊断选中、错误读数：`error` / `errorContainer`
- 波形参考线：`onSurfaceVariant.copy(alpha = 0.4f)`；用户可调波形：`primary`
- 3D 装配体左侧面：`primaryContainer`；右侧面：`primary`；顶面：`surfaceContainerHigh`
- 禁止在 Canvas 里写固定 RGB 或十六进制颜色；透明度变化只允许基于语义色 `copy(alpha=...)`。

## 5. 启动与系统栏

- 启动窗口 / 启动图底色：浅色 `#F6F8F7`，深色 `#0B1411`（`res/values*/colors.xml`）。
- 启动主题：浅色 `Theme.Material.Light.NoActionBar`，深色 `Theme.Material.NoActionBar`；两者都把状态栏和导航栏设为透明，具体图标明暗由 mochi 的 `systemBarAppearance` 和 edge-to-edge 处理。
- 自适应图标背景：品牌种子色 `#2B6A5A`，前景使用白色系统机器人矢量。

## 6. 自查清单

- 新增页面不出现 `Color(0x...)`、`Color.Red`、`Color.Gray` 等硬编码颜色（`Color.Transparent` 仅用于透明容器）。
- 选中态、主按钮、错误态分别只使用 primary / primaryContainer、primary、error 家族。
- 浅色与深色都通过 `MochiTheme` 自动切换，不手写两套颜色。
- 旧 `ui/theme/Color.kt`、`Theme.kt`、`Type.kt` 的紫色 Material 主题已删除。
