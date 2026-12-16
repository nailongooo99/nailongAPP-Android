# 1.0.0 (Android Build 1) — 原生迁移源码候选版

- 建立 Kotlin / Jetpack Compose / Material 3 / Room Android 13+ 工程。
- 迁移核心课程、日程、任务、考试、笔记、专注模型与业务入口。
- 保留原版课表 JSON 模板和 schema，增加 iOS 完整 JSON / FolderManifest 导入路径。
- 添加 Android SAF、Photo Picker、通知、闹钟、应用锁、系统分享、小组件和快捷入口。
- 添加 GitHub Actions Release 构建、R8 Full、签名校验、APK/AAB 与发布工作流。
- 91 项 Java 领域断言通过；Android 编译与真机验收未执行。
- 功能差距和限制见 `docs/FEATURE-PARITY.md`、`docs/BUILD-VALIDATION.md`。

## CI Fix 3 — Kotlin 类型错误修复

- `Data.extraLessons` 改为引用项目已定义的可序列化 `Extra` 类型，消除 `ExtraLesson` 未定义造成的连锁类型推断错误。
- Room 仓库对 `Extra` 记录采用显式类型编码/解码，避免泛型推断依赖错误类型。
- 学期编辑器显式引用 `com.nailong.app.domain.Period`，消除 `java.time.Period` 与课程节次模型的名称冲突。
- 增加 Android Room 集成回归断言：保存并重新加载 Extra 记录。
- 不变更包名、应用版本、最低 SDK、UI、业务规则或 R8 Release 设置。

## CI Fix 4 — Room Schema / KSP 构建配置

- 启用官方 `androidx.room` Gradle Plugin，版本与 Room runtime/compiler 统一为 2.8.4。
- 将手工 KSP `room.schemaLocation` 参数替换为 `room { schemaDirectory(...) }`。
- 保留 `@Database(exportSchema = true)`，继续导出数据库版本 Schema。
- 由 Room Gradle Plugin 管理每个编译变体的 Schema 中间输入/输出和汇总复制。
- 未更改应用 Kotlin/Java 业务源码、UI、包名、SDK、应用版本、签名与 R8 配置。
