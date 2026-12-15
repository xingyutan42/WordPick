# WordPick — 长期记忆（MEMORY）

建立日期：2026-12-15

## 长期架构与关键决策
- 工程基于 `Wizard679/word-flash` 的 Kotlin + Jetpack Compose + SQLite 单模块 `:app`，保留源码包目录 `com/cishua/app` 但 package 标识统一为 `com.wordpick.app`。
- 只保留四选一（英选汉）学习阶段与四 Tab 信息架构；移除 `Speaker`/TTS、音标/例句展示、认词卡与拼写阶段。
- 词库唯一来源为 ECDICT（MIT License）：CET-4 标签并集生成 5,351 词；CET-6 仅取 `cet6` 标签并剔除 CET-4 重合，得到 1,755 词；`word_index.json` 作为导入时离线反查字典。
- 答题状态机：`streak` 连对达到设置阈值（默认 2）掌握；错误清零并标 `wrongBook`，由 ViewModel 插入当前队列后第 K 题；间隔曲线 1h→6h→1d→3d→7d→15d→30d；错题重刷移出阈值仅在错题复习会话内生效。
- 云端构建使用 `gradle/actions/setup-gradle@v4` 指定 Gradle 8.9，不依赖仓库内 Gradle Wrapper；AGP 8.7.0、Kotlin 1.9.24、Compose BOM 2024.06.00、compileSdk 35、buildTools 35.0.0。
- Release 签名通过 CI 每次运行生成的临时 keystore 提供，口令只放在 CI 命令/环境变量中，不入库。
