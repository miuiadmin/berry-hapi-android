# AGENTS.md — Berry Hapi Android 开发守则

本文件是给所有贡献者与自动化代理的硬约束。**先读它，再改代码。**

## 1. 这是什么

Berry Hapi 是 Hapi 的 Android 定制客户端。上游提供协议、Hub、Runner 与 Web；我们只做 Android 体验，不在这里改 Hub/Runner。

- 应用名：`Berry-HAPI`；包名：`com.berry.hapi`（与上游 `run.hapi.companion` 独立共存，使用独立签名）。
- 版本：`<我们的 semver>-<上游发布号>`，当前 `0.0.3-v29.270-stack`。
- 发布：本仓库 GitHub Releases；更新检查只认本仓库 `releases/latest`。

## 2. 最高原则：客户端优先

**主体能力照搬上游，交互按 Android 重新设计。** 不要求 1:1 还原 Web。

做：
- 单手可达、48dp 点击区、系统返回/预测式返回、TalkBack、深色模式、动态字号。
- 滚动稳定：不因流式 token、展开条、骨架屏造成整页重组或跳动。
- 阅读节奏：Markdown 标题/段落/列表/引用/表格/代码块按手机屏幕调，不照搬 Web 的间距。
- 原生感：居中弹窗、胶囊按钮、原生安装器、系统分享。

不做：
- 不为了“和 Web 一样”复制桌面 hover、超宽三栏、巨大发送键、Web 骨架屏。
- 不在 UI 层重写协议；协议解析只放 `core:protocol`。
- 不引入第二套颜色/圆角常量；只用 `HapiTokens`/主题。
- 不把 Hub/Runner/Web 代码搬进本仓库。
- 不提交密钥、`local.properties`、构建产物、用户数据。

## 3. 设计语言

- **颜色**：休眠/离线会话更淡，在线运行更黑；未读响应点用主题成功绿，不用纯黑。对比度必须过 WCAG AA。
- **圆角**：卡片 16dp、代码块/图片 14dp、胶囊按钮 20dp；按压 ripple 必须被同一圆角裁剪。
- **发送**：输入区很大时，发送是停止键右侧的小胶囊，不做整高大方块；点击区仍 ≥48dp。
- **弹窗**：排序、切换主机、选择器、表单选择一律居中 `HapiChoiceDialog`/`HapiAlertDialog`。底部弹窗只用于操作表、全屏查看器、抽屉式面板，并在 PR 说明理由。
- **加载**：进入会话用与真实布局同构的静态骨架（标题/气泡/工具卡/代码块）+ 淡入；禁止旋转 loading，禁止 shimmer 脉冲。
- **展开条**：展开/折叠用 `AnimatedVisibility` 或等价布局动画，内容保持组合，不重建消息、不跳阅读位置。
- **列表**：定时任务、重复任务、未读响应、待审批必须有可见标志，不能只在 detailed 模式出现。

## 4. 性能红线

- 对话页滚动时不得每帧重组整页；流式文本只重解析尾部块。
- 任何 `staticCompositionLocalOf` 的高频值必须改成有读者表的 `compositionLocalOf`，或用稳定 key 收敛。
- 图片、代码高亮、Markdown 解析必须有缓存与上限；不得让长会话无限增长。
- 改动涉及列表/对话性能时，附测试或可复现测量（重组次数、解析次数、帧时间）。

## 5. 上游同步

- `upstream` = `https://github.com/tiann/hapi.git`，只取 `android/`。
- 用 `scripts/sync-upstream.sh`，在独立分支解决冲突，跑完整测试后再合并。
- **不要**把上游 Hub/Runner/Web 目录带进本仓库；不要自动 force-push 覆盖定制改动。
- 协议字段/接口以 Hub 契约为准；上游新增字段必须能被旧客户端忽略。

## 6. 发布

1. 全量测试：`:core:protocol:test :core:data:testDebugUnitTest :app:testDebugUnitTest`。
2. 版本名：`-PberryVersionName=0.0.1-<上游 tag>`；versionCode 用 epoch 秒，必须大于上一版。
3. Release workflow 构建签名 APK，生成 `checksums.sha256`，资产名含 versionCode。
4. 更新检查读取 latest；**只发布正式 release，不发布 draft/prerelease**，否则客户端看不到。
5. 发版说明写：上游基线、用户可见变化、已知取舍。

## 7. 提交与评审

- 一次提交一件事；说明“为什么”，不只写“改了什么”。
- 新行为必须有测试；修 bug 先写能红的用例。
- 不把格式化噪音混进功能提交。
- 改动 UI 附前后对比或 specimen；改动性能附测量。
