# 构建与测试记录

交付：Android 1.0.0 Build 1 源码候选版。

## 本环境实际执行

- 读取原始 iOS ZIP（83 个文件），对照原 README、领域模型、导出/备份服务、系统入口与设备验收清单。
- `bash Scripts/test-domain.sh`：使用 JDK `javac` 编译实际被 Android Kotlin 调用的 `SchoolRules.java`，**91 项断言通过**。覆盖周次、星期、学期边界、日期时间、任务今天筛选、重复日期、DST、重叠区间、计时结束边界。
- 三个原始课表模板通过原始 JSON Schema（Draft 2020-12）校验。
- 11 个 XML 文件可解析；2 个 GitHub Actions YAML 文件可解析；JSON 文件可解析；Shell 脚本 `bash -n` 通过。
- 源码人工复核：事务更新、路径限制、提醒取消、重复任务、防循环文件夹、签名密钥处理、应用锁小组件隐私。

## 未执行 / 阻塞

当前环境没有 Android SDK、Gradle、Kotlin 编译器、ADB、Android 模拟器或实体设备；网络依赖下载不可用。未执行 Kotlin/Compose 类型检查、Room KSP、Android Lint、APK/AAB 构建、R8、签名、安装或 UI 测试。Kotlin 测试及 Room 仪器测试已经编写，但结果为**未运行**，不计入 91 项。

Gradle Wrapper JAR 未生成；CI 使用固定 Gradle 9.1.0 安装方式。真实签名密钥由用户提供。依赖版本根据官方 Compose/AGP 文档选择，未实际解析验证。初次 Actions 可能出现需要修复的编译、依赖或 Lint 错误。

## 已知实现风险

- 功能对照表中标注的部分/待开发项目尚未达到 iOS 等价；不能将源码候选版直接发行。
- Room 为记录级 JSON，尚无 SQL 分页/FTS；笔记草稿不是正式后台增量保存。
- 系统分享未确认时不保证进程终止后保留；应用锁重新组合可能影响外部选择器返回，需要真机复核。
- SAF 云盘写入/持久权限、Android ZIP 与真实 iOS FolderManifest 兼容尚未实测。
- 恢复失败后可能遗留未引用附件；保留旧附件以避免破坏历史。备份明文，不是独立加密存储。
- 通知和小组件受系统调度、OEM、权限及强制停止限制；当前提醒只预排有限窗口，长时间不打开应用可能漏掉后续提醒。
- API 36 目标系统行为及更高版本的运行兼容性与全部品牌兼容性尚未验证。

## CI Fix 2：构建环境修正

- 第 1 次 Actions 失败：`setup-android@v3` 默认尝试安装废弃 `tools` 包；CI Fix 1 显式设置 `packages: 'platform-tools'`。
- 第 2 次 Actions 失败：SDK 初始化已通过，但安装 `platforms;android-37` 失败，尚未进入 Gradle 构建。
- 本次统一 `compileSdk = 36`、`targetSdk = 36`、`buildToolsVersion = "36.0.0"`，保留 `minSdk = 33`。
- 根据官方发行文档选用 AGP 9.0.1 / Gradle 9.1.0 / JDK 17 / 内置 Kotlin 2.2.10 / KSP 2.3.4；Compose BOM 2025.12.00、Activity Compose 1.12.2、Lifecycle 2.10.0，降低依赖要求高于 API 36 的风险。其他依赖、签名、R8、业务源码与 UI 源码保持不变。
- 两个工作流统一 SDK 稳定通道及 Gradle 版本；Gradle 命令增加 `--stacktrace` 便于后续定位。
- 版本依据为官方文档，不等同于实际 Maven 解析或 SDK 安装成功。当前环境仍无完整 Android 工具链；Actions 构建、Lint、R8、签名、设备测试继续待验证。

## CI Fix 3：Kotlin 编译错误

第三次 Actions 已成功完成 SDK 安装、Gradle 启动、资源处理及 KSP 任务，失败发生于 `compileDebugKotlin` / `compileReleaseKotlin`。

日志根因：
1. `Models.kt` 声明 `List<ExtraLesson>`，但 Android 领域模型实际定义 `Extra`。后续 `Domain.kt`、`Repository.kt` 和 `Courses.kt` 报出的多个类型推断错误均为该未解析类型的级联错误。
2. `Courses.kt` 同时导入 `java.time.*`，无限定名 `Period(...)` 可能解析到 `java.time.Period`，而其构造方式与项目课程节次模型不匹配。

本次修复：
- `Data.extraLessons` 使用 `List<Extra>?`。
- Room 对 Extra 记录使用显式 `Extra` 类型编码/解码。
- 课程编辑器显式构造 `com.nailong.app.domain.Period`。
- 添加 Extra 的 Room 持久化集成回归断言。

本环境没有 Kotlin 编译器或 Android SDK，尚不能声称 Kotlin 编译通过；需要新的 Actions 验证后续编译器诊断。Java 91 项领域测试不受影响。

## CI Fix 4：Room Schema / KSP

第四次 Actions 日志的可见堆栈落在 Room `DatabaseBundle.deserialize` → `SchemaBundle.deserialize` → `Database.exportSchema`，说明故障点已经从应用 Kotlin 类型解析转移到 Room schema export。当前用户粘贴的摘录未包含堆栈顶部异常消息，不能确定具体 JSON 字段或文件是否损坏。

本次采用官方 Room Gradle Plugin 2.8.4：
- 根工程声明插件，app 模块应用插件。
- `room { schemaDirectory("$projectDir/schemas") }` 取代手工 KSP `room.schemaLocation` 参数。
- 继续 `exportSchema=true`，不通过关闭 Schema 导出来绕过错误。
- Room Gradle Plugin 将 Schema 中间输出与版本控制目录分离，并在编译后汇总，避免手工参数将同一目录直接作为 processor 输入/输出。

本次静态验证只能确认插件版本、插件应用和 DSL 配置一致；当前执行环境无 Android SDK、Gradle、Kotlin 编译器，因此未运行 KSP 或 Kotlin 编译。需新一轮 Actions 验证。若仍失败，必须获取 `DatabaseBundle.deserialize` 之前的第一条异常消息，以及 `app/schemas` 文件清单。
