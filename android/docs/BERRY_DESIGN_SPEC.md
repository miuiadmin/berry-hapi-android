# Berry-HAPI 视觉与交互设计规范（Qoder-iOS Surface Spec）

代码真相源：`android/app/src/main/kotlin/app/hapi/companion/ui/theme/BerrySurfaceSpec.kt`

## 1. 圆角体系
| 层级 | 圆角 | 适用组件 |
|---|---|---|
| 居中弹窗 / 抽屉边缘 | `28.dp` (`DialogCorner`) | `HapiAlertDialog`、`HapiChoiceDialog`、`SessionConfigSheet`、`ThreadSidePanel` |
| 浮层菜单 / 分组卡片 | `24.dp` (`CardCorner`) | `HapiMenuSurface`、`HapiDateRangePicker`、`ComposerStatusBar` 浮层、`AgentQuotaPopover`、`ScheduleTimePicker`、`SettingsCard` |
| 轻量悬浮条 / 提示卡 | `20.dp` (`FloatingCorner`) | `HapiToastCard`、`FueCalloutCard`、`SuggestionPopup`、`AsyncQuestionsPanel` |
| 交互行 / 按钮 / 输入框 / 报错块 | `14.dp` (`ControlCorner`) | `HapiButton`、`HapiTextField`、`HapiDialogError`、菜单行、选项行 |
| 图标柔和底托 | `10.dp` (`IconChipCorner`, `32.dp` 见方) | `HapiActionMenuItem`、`HapiMenuItem`、`AttachmentPickerSheet` |
| 悬浮返回按钮 / 头像 / 关闭键 | `CircleShape` | 设置页悬浮 `<` 按钮（`44.dp`）、居中大头像（`76.dp`）、弹窗关闭键 |

## 2. 色彩与层次（严禁黑底图标与背景模糊分层）
- **分组页面底色**：亮色 `#F6F7F8`（柔灰画布衬托纯白分组卡片），暗色沿用 `tokens.bg`。
- **卡片/浮层底色**：统一使用 `tokens.dialogBg`。
- **微弱轮廓**：`0.5.dp`，亮色 `Black 5%` / 暗色 `White 10%`（淘汰 `1.dp` 硬灰边框）。
- **行内分割线**：`0.5.dp` 内缩分割线（`insetDivider`），最后一行无分割线。
- **图标柔和底托**：必须通过 `BerrySurfaceSpec.iconChipFill(tokens, destructive)` 获取（亮色 `Black 5.5%` / 暗色 `White 9%` / 危险红 `Red500 10%~16%`），**禁止**对 `tokens.subtleBg` 调用 `.copy(alpha = 0.72f)`（亮色 `subtleBg` 基色为纯黑 `0x0A000000`，改 alpha 会变成纯黑块）。
- **弹窗窗口背景**：`WebDialogScrim()` 统一清除 `FLAG_DIM_BEHIND`（`dimAmount = 0f`）与 `FLAG_BLUR_BEHIND`（`blurBehindRadius = 0`），彻底避免下半屏背景模糊分层与黑遮罩。
- **阴影防裁切**：所有 `Popup`（外扩 `16~22.dp`）与 `Dialog`（上下外扩 `24.dp`）必须预留透明阴影缓冲区并补偿锚点坐标。

## 3. 动效规范（iOS 弹簧滑入/滑出）
- **顶部悬浮提示 (`HapiToastHost`)**：自顶部平滑弹簧下滑入场（`translationY: -72dp -> 0` + `scale: 0.94 -> 1` + `alpha: 0 -> 1`），定时/点击/上滑消失时平滑上滑收起。
- **锚点菜单 (`HapiMenuPopup`)**：顺锚点方向平移（顶部菜单 `-14dp -> 0` 下滑，底部菜单 `+14dp -> 0` 上浮）+ `scale: 0.93 -> 1` + `alpha: 0 -> 1`。
- **居中弹窗 (`HapiAlertDialog`)**：轻微上浮（`+12dp -> 0`）+ `scale: 0.94 -> 1` + `alpha: 0 -> 1`。
- **减弱动效尊重**：系统开启 `reducedMotion` 时自动退化为无动画即时显示。

## 4. 设置页排版规范
- 顶部左侧悬浮圆形返回按钮（`44.dp`，纯白 + 弥散阴影），无顶部硬分割线。
- 主设置页顶部居中 Hero 区：`76.dp` 圆形头像 + 居中加粗标题与状态/版本徽章 + 居中浅灰 Hub 地址副标题。
- 下方按功能分组呈现：分组标题（`13.sp Medium`，`tokens.hint`）置于 `24.dp` 纯白分组卡片上方；每行 `56.dp` 舒朗行高、`20.dp` 简洁单色线框图标、`16.sp Medium` 标签、右侧浅灰当前值 + 精致箭头。
