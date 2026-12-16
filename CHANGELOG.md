# 1.0.0 (Android Build 1) — 原生迁移源码候选版

- 建立 Kotlin / Jetpack Compose / Material 3 / Room Android 13+ 工程。
- 迁移核心课程、日程、任务、考试、笔记、专注模型与业务入口。
- 保留原版课表 JSON 模板和 schema，增加 iOS 完整 JSON / FolderManifest 导入路径。
- 添加 Android SAF、Photo Picker、通知、闹钟、应用锁、系统分享、小组件和快捷入口。
- 添加 GitHub Actions Release 构建、R8 Full、签名校验、APK/AAB 与发布工作流。
- 91 项 Java 领域断言通过；Android 编译与真机验收未执行。
- 功能差距和限制见 `docs/FEATURE-PARITY.md`、`docs/BUILD-VALIDATION.md`。
