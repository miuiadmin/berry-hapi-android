# 与上游的关系

## 两个仓库

| 仓库 | 作用 | 分支 |
|---|---|---|
| `miuiadmin/hapi` | Hub/Runner/Web/CLI 的 fork，跟进 `tiann/hapi` 并发布服务端 | `stack` |
| `miuiadmin/berry-hapi-android` | 只含 Android 客户端与必要夹具，发布 APK | `main` |

Android 改动**不会**影响 Hub/Runner 的上游合并；本仓库也不接收 Hub/Runner 代码。

## 同步 Android

```bash
./scripts/sync-upstream.sh
```

脚本会：fetch `upstream/main` → 用 `git subtree` 把上游 `android/` 合并到本仓库 `android/` → 提示解决冲突。建议在 `sync/upstream-YYYYMMDD` 分支操作，跑完整测试后合并。

若上游改了 `shared/fixtures/` 或 `shared/src/sessionJobs.*`，同步脚本也会更新；这些是 Android 测试的契约夹具，必须与上游一致。

## 冲突原则

1. 协议/字段：以上游为准；我们的定制只在 UI 层。
2. 设计/交互：以本仓库 `AGENTS.md` 为准；上游默认样式不自动接受。
3. 上游修 bug：优先接受；若与定制冲突，先写测试再改。
4. 不把上游 Web/Hub/Runner 文件带进来。

## 版本对应

`0.0.1-v29.270-stack` 表示：Berry 第 1 个版本，基于 fork `v29.270-stack`（上游 Hapi 对应提交）。升级上游后只改后缀，不改 Berry 主版本，除非我们做了不兼容的客户端改动。
