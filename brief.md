# WordPick

创建日期：2026-12-15

## 定位
WordPick 是一款离线英语词汇训练 Android 应用，面向四六级与用户自定义词书，通过英选汉四选一、错题回流和间隔复习帮助记忆单词。

## 目标范围
- 核心功能：四选一刷词、独立错题本、四六级和自定义词书、离线释义反查、学习统计与显示设置。
- 验收标准：Android 单元测试通过，GitHub Actions 成功生成可安装的 Release APK Artifact；结构校验通过 `python scripts/verify.py`。

## 技术栈
- Kotlin、Jetpack Compose、SQLite、SharedPreferences
- Android SDK 35、JDK 17、Gradle 8.7

## 目录结构
- `src/` 源码
- `docs/` 方案、索引与台账
- `scripts/` 验证与辅助脚本
- `work/` 中间产物（随时可丢）
- `outputs/` 交付物（**唯一算交付**）
- `tests/` 自动化测试
- `memory/` 按日增量流水

## 不做项
- 不在目录名中混入日期、空格或版本号
- 不将临时中间文件当作最终交付物

## 待办
- [ ] 明确需求边界并开始实现
