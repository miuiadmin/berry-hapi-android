# Berry Design — Berry-HAPI 视觉与交互设计语言规范

代码真相源：`android/app/src/main/kotlin/app/hapi/companion/ui/theme/BerrySurfaceSpec.kt`（别名 `BerryDesign`）

## 1. 圆角体系
| 层级 | 圆角 | 适用组件 |
|---|---|---|
| 居中弹窗 / 抽屉边缘 | `28.dp` (`DialogCorner`) | `HapiAlertDialog`、`HapiChoiceDialog`、`SessionConfigSheet`、`ThreadSidePanel` |
| 浮层菜单 / 分组卡片 | `24.dp` (`CardCorner`) | `HapiMenuSurface`、`HapiDateRangePicker`、`ComposerStatusBar` 浮层、`AgentQuotaPopover`、`ScheduleTimePicker`、`SettingsCard`、关于页卡片、账本分组卡片 |
| 轻量悬浮条 / 提示卡 | `20.dp` (`FloatingCorner`) | `HapiToastCard`、`FueCalloutCard`、`SuggestionPopup`、`AsyncQuestionsPanel` |
| 交互行 / 按钮 / 输入框 / 报错块 | `14.dp` (`ControlCorner`) | `HapiButton`、`SettingsFilledButton`、`SettingsSmallButton`、`HapiTextField`、`HapiDialogError`、菜单行、选项行 |
| 图标柔和底托 | `10.dp` (`IconChipCorner`, `32.dp` 见方) | `HapiActionMenuItem`、`HapiMenuItem`、`AttachmentPickerSheet` |
| 悬浮返回键 / 头像 / 提醒圆点 | `CircleShape` | 悬浮 `<` 返回键（`44.dp`）、居中大头像（`76.dp`）、`BerryCountBadge` 提醒角标（单位数严格 `20×20.dp` 正圆） |

## 2. 色彩、模糊与层次
- **分组画布底色**：亮色 `#F6F7F8`（柔灰衬托纯白分组卡片），暗色 `tokens.bg`。
- **卡片/浮层底色**：统一使用 `tokens.dialogBg`。
- **微弱轮廓与内缩分割线**：`0.5.dp` `whisperRim`（亮色 `Black 5%` / 暗色 `White 10%`）与 `0.5.dp` `insetDivider`。
- **图标柔和底托**：必须调用 `BerryDesign.iconChipFill(tokens, destructive)`（严禁对 `tokens.subtleBg` 覆写 `.copy(alpha = ...)`）。
- **弹窗背景模糊（全屏通透无分层）**：
  - 居中模态弹窗一律清除 `FLAG_DIM_BEHIND`（`dimAmount = 0f`），在 API 31+ 开启 `FLAG_BLUR_BEHIND`（`18.dp`）以柔和分离复杂底层内容；
  - 弹窗窗口强制 `decorFitsSystemWindows = false`、`statusBarColor/navigationBarColor = TRANSPARENT` 且 `isNavigationBarContrastEnforced = false`，彻底消除系统导航栏上方的水平模糊分层断层。
- **提醒角标（`BerryCountBadge`）**：
  - 单位数 `1..9` 严格使用 `20.dp × 20.dp` 正圆 `CircleShape`，两位数及以上使用 `20.dp` 高度 `CircleShape` 胶囊；
  - 采用现代柔和珊瑚红（亮 `#FF3B30` / 暗 `#FF453A`）配 `includeFontPadding = false` 垂直绝对居中数字，淘汰 `18×16.dp` 压扁椭圆红块。

## 3. 动效规范
- **顶部悬浮提示 (`HapiToastHost`)**：自顶部弹簧下滑入场、消失时平滑上滑收回。
- **锚点菜单 (`HapiMenuPopup`) / 居中弹窗 (`HapiAlertDialog`)**：顺锚点方向 iOS 弹簧滑入 + 轻微缩放 + 渐显。
- **消息发送气泡飞出（Telegram / WhatsApp 风格）**：新发出的用户消息气泡自底栏发送框右下角弹簧飞入聊天流（`translationY: +48dp -> 0`、`translationX: +12dp -> 0`、`scale: 0.84 -> 1`、`TransformOrigin(1f, 1f)`），同一 `localId` 仅播放一次（服务端回显无缝衔接不重播，历史消息不播放），配合发送键轻微弹性回弹。
- **减弱动效尊重**：系统开启 `reducedMotion` 时所有动效自动退化为即时静态显示。

## 4. 页面范式（设置 / 关于 / 机器人账本）
- 统一采用 **柔灰画布 + 顶部悬浮圆形 `<` 返回键 + 居中/清晰 Hero 卡片 + 24dp 纯白分组大圆角卡片**。
- 账本页面配备 Berry Design 胶囊分段标签栏（`segmentedTrack` + 纯白浮起激活标签）替代生硬底线 Tab。
