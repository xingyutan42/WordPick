# WordPick — 模块地图（MODULE-MAP）

## 目录职责
- `app/src/main/java/com/cishua/app/`：Android Kotlin 源码（package 已统一为 `com.wordpick.app`）
  - `engine/WordEngine.kt`：四选一状态机、间隔曲线、形近/歧义干扰项与推送规划
  - `data/`：词库读取、离线索引、SQLite 进度/自定义词书/错题本、导入解析
  - `vm/FeedViewModel.kt`：刷词队列、错题回流、错题本重刷、导入预览与设置状态
  - `ui/`：四 Tab Compose 界面（刷词 / 错题本 / 词库 / 统计与设置）
- `app/src/main/assets/`：`words_cet4.json`、`words_cet6.json`、`banks.json`、`word_index.json`
- `scripts/`：`verify.py`、`build_cet_vocab.py` 等工程校验与词库重建脚本
- `tests/`：Python 词库资源校验测试
- `.github/workflows/build-apk.yml`：云端单测与 Release APK 构建
- `work/`：临时克隆与原始 ECDICT 数据（不提交）
- `outputs/`：正式交付物目录
