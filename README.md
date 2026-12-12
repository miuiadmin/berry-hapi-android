# Berry-HAPI Android

**Berry-HAPI** 是 **[Hapi](https://github.com/tiann/hapi) 的 Android 定制客户端**：协议、Hub、Runner 与 Web 保持上游能力，界面与交互按手机重新设计，不追求与 Web 1:1。

- 应用名：`Berry-HAPI`；包名：`com.berry.hapi`（与上游 `run.hapi.companion` 独立共存，使用独立签名密钥）。
- 版本号：`0.0.x-<上游发布号>`，例如 `0.0.3-v29.270-stack`。
- 更新：设置 → 关于 → **检查更新**，读取本仓库 GitHub Releases 的 latest，下载 APK、校验 SHA-256 后交给系统安装器。

## 为什么单独建仓库

`miuiadmin/hapi` 是 Hub/Runner/Web/CLI 与 Android 的 fork 单仓，用来**跟进上游并发布服务端**。Android 客户端的发布节奏、设计取舍和版本号与 Hub 无关，因此拆成这个只含 Android 的公共仓库：

- **不会影响上游 Hub/Runner 更新**。Hub/Runner 继续在 fork 的 `stack` 分支跟进 `tiann/hapi`；本仓库只发布 APK。
- 本仓库只保留 `android/`、Android 需要的 `shared/fixtures/` 与 `shared/src/sessionJobs.*`，历史也经过裁剪。
- 上游 Android 变更通过 `scripts/sync-upstream.sh` 的 `git subtree` 拉取，人工解决冲突；不是自动覆盖。

详见 [docs/UPSTREAM.md](docs/UPSTREAM.md) 与 [AGENTS.md](AGENTS.md)。

## 下载

到 [Releases](https://github.com/miuiadmin/berry-hapi-android/releases/latest) 下载 `berry-hapi-android-*.apk` 与 `checksums.sha256`，校验后安装。

首次从旧签名包切换时，若系统提示签名冲突，需要卸载旧包再安装；此后同仓库升级保持同一签名。签名密钥由发布者持有，不进入仓库。

## 构建

```bash
cd android
./gradlew :core:protocol:test :core:data:testDebugUnitTest :app:testDebugUnitTest
./gradlew :app:assembleDebug
```

发布构建需要 `HAPI_UPLOAD_KEYSTORE`、`HAPI_UPLOAD_KEYSTORE_PASSWORD`、`HAPI_UPLOAD_KEY_ALIAS`、`HAPI_UPLOAD_KEY_PASSWORD`（GitHub Actions secrets 或本机环境变量）。没有密钥时 release 产物未签名，仅供本地检查。

## 设计语言

- **客户端优先**：手机上的阅读、单手操作、滚动稳定、系统返回与无障碍优先于“和 Web 一样”。
- **主题**：跟随 Hapi token（颜色、圆角、字号比例）；Markdown 排版按 Android 阅读节奏调整。
- **动效**：展开/折叠只做布局与淡入，不重建内容；加载用与页面同构的静态骨架，不用转圈或 Web 骨架。
- **弹窗**：常规选择、排序、切换主机一律居中；底部弹窗只保留真正的移动端操作表/全屏面板。

完整规范见 [docs/DESIGN.md](docs/DESIGN.md) 与 [AGENTS.md](AGENTS.md)。

## License

Android 客户端代码来自 Hapi（MIT）；本仓库的定制部分同样以 MIT 发布。上游版权与许可见 `android/README.md` 与上游仓库。
