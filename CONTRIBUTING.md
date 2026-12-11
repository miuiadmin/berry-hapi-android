# Contributing

1. 读 [AGENTS.md](AGENTS.md) 与 [docs/DESIGN.md](docs/DESIGN.md)。
2. 从 `main` 开分支；一次提交一件事。
3. 改动行为先写测试；UI 改动附 specimen 或截图。
4. 跑 `cd android && ./gradlew :core:protocol:test :core:data:testDebugUnitTest :app:testDebugUnitTest`。
5. 不提交 `local.properties`、keystore、构建产物。
6. 上游同步用 `scripts/sync-upstream.sh`，冲突按 `docs/UPSTREAM.md` 处理。
