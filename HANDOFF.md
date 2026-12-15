# WordPick — 当前交接（HANDOFF）

更新时间：2026-12-15

## 当前状态
- 已以 `Wizard679/word-flash` 为基础改造为 WordPick（包名 `com.wordpick.app`，显示名 `WordPick`）。
- 词库已用 ECDICT 重建：`words_cet4.json` 5,351 词，`words_cet6.json` 1,755 词（剔除四级重合），`word_index.json` 401,543 条离线释义索引；已移除 `words_sxb.json`。
- 主流程已改为纯英选汉四选一：连续答对 2/3 次掌握、错误入错题本并按 K 题回流、错题重刷按设置移出、形近与中文歧义过滤干扰项。
- 已实现四 Tab（刷词 / 错题本 / 词库 / 统计与设置）、SAF/粘贴导入与预览、主题/字号/答题参数设置、SQLite v2 进度与自定义词书存储。
- 已新增 `.github/workflows/build-apk.yml`：JDK 17 + Gradle 8.9 + Android SDK 35 + build-tools 35.0.0，重建词库、跑校验/单测、打 Release 签名 APK 并上传 Artifact。

## 验证状态
- 本机 `python scripts/verify.py` 通过（含 `tests/test_word_assets.py` 5 项词库断言）。
- 本机无 JDK/Android SDK/Gradle，按用户要求未进行本地 Kotlin 编译、单测或 APK 构建；GitHub Actions 尚未由用户推送触发。
- Kotlin 代码做过源码级静态检查，但仍需以首次 GitHub Actions 运行结果为准。

## 下一步动作
- [ ] 用户将仓库推送到 GitHub，触发 `Build WordPick APK` 工作流并下载 `WordPick-release-apk` Artifact。
- [ ] 若云端构建暴露 Kotlin/Compose 编译错误，按 Actions 日志修复后重试。
- [ ] 按需在真机验证四选一交互、错题回流、SAF 导入和设置持久化。

## 已知阻塞/注意
- ECDICT 标签去重后 CET-6 新增词为 1,755，低于需求估算的 2,300–2,500，未用其他考试词凑数。
- CI 每次运行生成临时签名密钥，不同次构建的 APK 签名不同，不能覆盖安装升级。
- 本地 `work/` 中的上游克隆与 ECDICT 数据不提交（已加入 `.gitignore`）。
