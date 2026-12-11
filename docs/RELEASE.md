# 发布流程

## 版本

- `berryVersionName=0.0.1-v29.268-stack`
- `berryVersionCode=<epoch seconds>`（必须大于上一版；Android 用它判断升级）
- 资产：`berry-hapi-android-<versionName>-<versionCode>.apk` + `checksums.sha256`

## 本地检查

```bash
cd android
./gradlew :core:protocol:test :core:data:testDebugUnitTest :app:testDebugUnitTest
./gradlew :app:assembleDebug
```

## GitHub Actions

`.github/workflows/release.yml` 手动触发，输入 tag。需要 secrets：

- `HAPI_UPLOAD_KEYSTORE`：keystore 的 base64
- `HAPI_UPLOAD_KEYSTORE_PASSWORD`
- `HAPI_UPLOAD_KEY_ALIAS`（默认 `upload`）
- `HAPI_UPLOAD_KEY_PASSWORD`

构建后校验 apksigner、生成 checksums、创建 release。**不要**发布 draft/prerelease，客户端只读 `releases/latest`。

## 首次发布

若暂时没有新仓库 secrets，可先在 `miuiadmin/hapi` 的 CI 构建同签名 APK，再把 APK 与 checksums 上传到本仓库 Release；后续把 secrets 配到本仓库即可独立发布。签名必须与旧包一致，否则只能卸载重装。
