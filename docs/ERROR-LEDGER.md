# WordPick — 报错根因台账（ERROR-LEDGER）

> 记录典型故障的「现象 → 根因 → 修复 → 预防规则」，避免同一问题重复踩坑。

| 日期 | 报错现象 | 根本原因 | 修复方案 | 预防规则 |
|---|---|---|---|---|
| 2026-12-15 | 本机 `java: command not found`，winget 安装 JDK 失败 | 环境未安装 JDK/Android SDK/Gradle，网络源不可用 | 改用 GitHub Actions 云端构建，提供 JDK 17/Gradle 8.9/Android SDK 35 | 本地不强行折腾工具链；通过 CI 验证 Kotlin/APK |
| 2026-12-15 | `curl raw.githubusercontent.com` 退出码 6 | 本机 DNS 无法解析外网原始文件域名 | clone ECDICT 仓库生成本地数据；CI 环境再联网拉取 | 数据脚本保持可重复、纯 Python 标准库 |
| 2026-12-15 | ECDICT 词库构建脚本报 CET-6 数量异常 | ECDICT 按 `cet6` 标签且排除 CET-4 后仅 1,755 词，低于需求预估范围 | 校验阈值改为基于真实来源，保留 1,755 词并记录差异 | 不伪造/借用其他考试词充数 |
| 2026-12-15 | 上游仓库无 `gradlew`/`gradle-wrapper.jar` | 仓库为控制体积裁剪了 Wrapper 与发布签名配置 | 工作流使用 `gradle/actions/setup-gradle@v4` 指定 Gradle 8.9，CI 临时生成 keystore | 云端构建不依赖本地 Wrapper 或提交签名文件 |
