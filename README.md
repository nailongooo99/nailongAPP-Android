# nailong · Android 1.0.0 (Build 1)

个人课程、日程、任务、笔记与专注工作空间。Android 原生迁移候选版，基于用户提供的 `nailong-v1.0.0-build6-ios27.2-source.zip`。原 iOS 工程未修改。

> **交付状态：未经过 Android SDK/Gradle 完整编译、R8 构建或真机验收的源码候选版。**
> 本次环境已运行 91 项 Java 学校时间/任务/计时领域断言；三个原版课表模板通过原版 JSON Schema 校验；XML、YAML 与脚本静态检查通过。Kotlin/Compose、Room KSP、签名和 Android 设备行为必须在 Actions 或 Android Studio 验证。功能差距见 `docs/FEATURE-PARITY.md`，不能将本版称为 iOS 全功能等价正式版。

## 固定必看提示词

请严格按照我的要求进行生成/修复，软件的所有ui等设计风格/语言都必须以谷歌最新设计样式为准，禁止使用其他设计语言！启用经过 R8 Full 优化的 Release 发布版本！如有疑问请先提出，如无疑问，请将优化后的最终完整项目文件zip打包发我，其他地方别动，禁止修改其他任何代码！。

## 技术规格

| 项目 | 版本/方案 |
| --- | --- |
| 应用名 / 包名 | nailong / `com.nailong.app` |
| 版本 | 1.0.0，Android 独立 versionCode 1 |
| 最低系统 | Android 13 / API 33 |
| 编译 / 目标 | API 36 |
| 构建 | AGP 9.0.1、Gradle 9.1.0、JDK 17、内置 Kotlin 2.2.10、KSP 2.3.4 |
| UI | Compose BOM 2025.12.00、Material 3、动态色、浅/深色、宽屏 NavigationRail |
| 架构 | ViewModel + 单向数据流 + 领域逻辑 + Repository + Room |
| 存储 | 按业务记录保存的 Room SQLite；附件独立文件；事务校验 |
| Release | R8 Full Mode、资源压缩、APK / AAB、mapping、SHA-256 |
| 隐私 | 不申请全盘存储权限；不包含网络账号、分析 SDK、广告 SDK；OCR 为本地模型 |

版本选择（CI Fix 2）：GitHub Actions 第 2 次运行报告 `platforms;android-37` 不可用，故统一采用 API 36、AGP 9.0.1、Gradle 9.1.0、Kotlin 2.2.10、KSP 2.3.4、Compose BOM 2025.12.00（Material 3 1.4）、Activity Compose 1.12.2 与 Lifecycle 2.10.0 的稳定基线，不使用浮动版本。该组合并非所有组件的最新版本，优先保证已发布工具链的兼容性；尚未实际下载依赖或完整编译验证。Material 3 是唯一应用设计语言，未仿制 iOS。宽屏使用 NavigationRail，但未完成全部 Material 3 Expressive 组件和折叠屏铰链验收。数据库按记录保存复杂 JSON 载荷，不是完全关系化、按需加载的数据库。

## 1. 新手：通过 GitHub Actions 构建

建议使用新的 Android 仓库，或在原仓库创建 `android` 分支。不要直接删除原 iOS 文件。若使用 `android` 分支，请手动运行 Actions，或把分支名添加到工作流触发列表。

1. 解压 ZIP。将 `nailong-android-v1.0.0-build1` 目录**内部**所有文件上传到仓库根目录（包括 `.github`、`.gitignore`）。
2. 打开 GitHub 仓库的 Actions → `nailong · Android Release` → Run workflow。
3. 工作流会安装 JDK、Android SDK、Gradle，先运行 Java 领域测试、Kotlin 单元测试和 Lint，再构建 R8 Release APK/AAB。
4. 构建成功后，在该次运行底部 Artifacts 下载 `nailong-android-release`。若无签名密钥，APK 文件名含 `unsigned`，不能直接安装。
5. `validation-reports` 包含测试、Lint、Room 生成的 schema（如成功生成）。将首次生成的 `app/schemas/` 纳入 Git 管理，供以后数据库迁移使用。
6. 手动运行 `nailong · Emulator acceptance`，执行 API 33 和 API 36 的 Room 集成测试。它是独立工作流，未被自动发行门禁调用。
7. 按 `docs/DEVICE-TEST-CHECKLIST.md` 验收。首次构建如失败，保存 Actions 完整错误日志，先修复再发版。

### 1.1 创建永久签名密钥（仅首次）

在安装了 JDK 的电脑终端执行：

```bash
keytool -genkeypair -v -keystore nailong-release.jks -alias nailong -keyalg RSA -keysize 2048 -validity 10000
```

妥善保管密钥和密码，**永远不要把 JKS 或密码提交 Git**。签名密钥丢失将无法用同一包名正常覆盖安装个人发行版。建议离线备份两份。

Linux：

```bash
base64 -w 0 nailong-release.jks
```

macOS：

```bash
base64 -i nailong-release.jks | tr -d '\n'
```

Windows PowerShell：

```powershell
[Convert]::ToBase64String([IO.File]::ReadAllBytes("nailong-release.jks"))
```

在 GitHub 仓库 Settings → Secrets and variables → Actions → New repository secret 添加：

| Secret | 值 |
| --- | --- |
| `NAILONG_KEYSTORE_BASE64` | JKS 文件的完整 Base64 |
| `NAILONG_STORE_PASSWORD` | 密钥库密码 |
| `NAILONG_KEY_ALIAS` | nailong（或你创建的别名） |
| `NAILONG_KEY_PASSWORD` | 私钥密码 |

重新运行构建。已签名 APK 将经过 `apksigner verify`，输出 `nailong-1.0.0-build1-release.apk`。未配置密钥的普通构建仅输出无签名产物，绝不使用临时 Debug 密钥伪装成正式发行。

### 1.2 发布到 GitHub Releases

先完成构建和真机测试，再在本地执行：

```bash
git tag android-v1.0.0-build1
git push origin android-v1.0.0-build1
```

标签触发工作流，缺少签名密钥时直接失败。只有构建、测试、Lint、签名验证成功后，publish Job 才创建 Release。Release 上传 APK/AAB 与校验文件；mapping 保留在 Actions artifact 中。后续版本同时更新 `app/build.gradle.kts` 中的 versionCode/versionName、工作流产物命名和文档。每次更新 versionCode 必须递增。

## 1.4 CI Fix 4：Room Schema / KSP 导出配置

第四次 Actions 已越过 SDK 安装、Gradle 初始化和前一轮 Kotlin 类型错误，失败堆栈进入 `DatabaseBundle.deserialize`、`SchemaBundle.deserialize`、`Database.exportSchema`。用户提供的日志摘录未包含最上方异常消息，因而无法确认是否另有损坏的旧 Schema JSON；本次针对可见的 Room Schema 输入/输出配置风险作最小修复。

采用官方 Room Gradle Plugin（版本与 `room-compiler` / `room-runtime` 同为 2.8.4）：
- 根 `build.gradle.kts` 增加 `androidx.room` 插件声明。
- `app/build.gradle.kts` 应用 `androidx.room` 插件。
- 在 `android {}` 内通过 `room { schemaDirectory("$projectDir/schemas") }` 管理 Schema。
- 删除手工 `ksp { arg("room.schemaLocation", ...) }`，避免 KSP 直接把版本控制目录同时当作 processor 输入和输出。
- Room Gradle Plugin 为各编译变体设置独立的中间 Schema 输出，再汇总复制到 `app/schemas`；`exportSchema=true` 保留，未关闭迁移 Schema 导出。

该配置依据 Android 官方 Room Gradle Plugin 文档。仍需新一轮 Actions 验证 KSP 和 Room schema export；若再次失败，请提供 `DatabaseBundle.deserialize` 上方第一条 `e:` / `Caused by:` 异常消息及 schema 文件列表，以区分旧 schema 内容损坏与其他编译器错误。

本次 Git 提交描述：`fix(build): 使用 Room Gradle Plugin 管理 KSP Schema 导出`

## 1.3 CI Fix 3：Kotlin 编译错误

第三次 Actions 已通过 SDK 安装和 Gradle 启动，但 Kotlin 编译发现 `ExtraLesson` 未定义及课程 `Period` 类型名称冲突。CI Fix 3 将数据模型统一为已定义的 `Extra`，Room 对 Extra 记录显式编码/解码，并在课程编辑器中显式使用 `com.nailong.app.domain.Period`。同时添加 Extra 的 Room 持久化回归测试。该修复尚需新的 GitHub Actions 编译结果确认。

本次 Git 提交描述：`fix(build): 使用 Room Gradle Plugin 管理 KSP Schema 导出`

## 2. 本地 Android Studio

安装支持 AGP 9.0 的 Android Studio，配置 JDK 17、Android SDK API 36 与 Build Tools 36.0.0。首次同步需要网络。

本包没有未经验证的 Gradle Wrapper JAR；Actions 通过 setup-gradle 安装固定版本，电脑可安装 Gradle 9.1.0 后运行：

```bash
gradle wrapper --gradle-version 9.1.0
./gradlew :app:assembleDebug
./gradlew :app:testDebugUnitTest
```

Windows 使用 `gradlew.bat`。生成的官方 Wrapper 文件（包括 JAR）应提交 Git。可用 `bash Scripts/build-android.sh` 执行和 CI 一致的测试及 Release 构建。使用签名环境变量 `NAILONG_KEYSTORE`（JKS 路径）、`NAILONG_STORE_PASSWORD`、`NAILONG_KEY_ALIAS`、`NAILONG_KEY_PASSWORD` 生成已签名包。

## 3. Android 功能入口

- 今天：今日课程、日程、今日/逾期/无日期任务、下一节课、专注。
- 课程：学期、节次、停课日期、课程主档、课次规则、单双周、调课、额外加课、JSON 导入预览及 JSON/CSV/ICS/PNG 导出。
- 日程：本地月历、任务与考试投影、个人日程、系统日历查询和系统编辑器。
- 笔记：文件夹、搜索、标签、收藏/置顶、回收站、Markdown、草稿、历史、OCR、手写、前台录音、附件。
- 更多：任务、考试、专注、收件箱、全局搜索、设置。
- 设置：主题、导航、课表、学校时区、提醒、应用锁、备份与恢复。
- 系统：桌面小组件、长按图标快捷入口、快捷设置专注 Tile、系统分享接收。

具体实现状态与未完成项见 `docs/FEATURE-PARITY.md`。本版不是所有功能均通过实机验证的发行版。

## 4. iOS 数据迁移

先在 iOS 端导出完整 JSON 或 `.backup` 文件夹，**不要卸载原应用**。Android 的设置 → 备份与恢复 → 导入完整 JSON / 导入 iOS .backup 文件夹。默认合并，同 ID 保留本机；覆盖恢复需要确认并创建本地恢复点。课表 JSON 只含课程，使用课程页导入。

- 课表 JSON v1 保留原模板、schema、周次和调课规则。
- 完整 JSON 采用原 `BackupFile` 字段、ISO-8601 日期、Base64 附件。Android 本地附件独立保存，内联 JSON 导出附件总量限制 50 MB，导入文本限制 80 MB。
- iOS `.backup` 读取 `FolderManifest`，转换 Swift 默认 2001 年参考日期，复制 `files/` 附件。此路径尚未用真实 iOS 文件夹备份实机验证。
- Android 大型备份为 SAF 目录中的 `.backup.zip`（manifest + 独立附件），不是 iOS 原生 `.backup` 目录格式，iOS 不一定能读取。
- Android 备份不转移设备锁凭据、系统日历授权、系统提醒标识或正在运行的计时。备份是明文，应妥善保管。
- 原 Core Data SQLite 不直接跨平台读取；只通过受支持的导出格式迁移。恢复后检查数量、关联、附件和时间。

## 5. 不同设备

使用 Android 标准 API，不要求 GMS 账号或厂商私有权限。小米/Redmi、OPPO/一加/realme、vivo/iQOO、荣耀、华为兼容 Android APK 的系统、三星、Pixel 等仍需真机验证。HarmonyOS NEXT 等不运行 Android APK 的系统不在兼容范围。通知、精确闹钟、后台限制、系统日历、文件提供者、指纹/人脸、桌面组件支持情况以设备实际能力为准。拒绝权限时保留本地功能，不保证每个厂商的后台提醒准时。

## 6. 目录

- `app/src/main/java/com/nailong/app/domain`：领域模型、课表规则、校验、合并。
- `data`：Room、附件、导出、iOS 文件夹备份读取。
- `ui`：Compose 页面与 Material 3 组件。
- `SystemLinks.kt`：通知、闹钟、小组件、系统日历、快捷设置。
- `app/src/test` / `app/src/androidTest`：待 CI 执行的 Kotlin 与 Android 测试。
- `Tests` / `Scripts`：已执行的 Java 领域测试、构建脚本。
- `.github/workflows`：构建、签名、发布、模拟器测试。
- `docs`：功能对照、测试报告、验收清单、原版课表格式。

官方参考：
- https://developer.android.com/about/versions/16/setup-sdk
- https://developer.android.com/blog/posts/whats-new-in-the-jetpack-compose-december-release
- https://developer.android.com/build/migrate-to-ksp
- https://developer.android.com/develop/ui/compose/setup-compose-dependencies-and-compiler
- https://developer.android.com/build/releases/agp-9-0-0-release-notes
- https://developer.android.com/build/migrate-to-built-in-kotlin
- https://developer.android.com/develop/ui/compose/designsystems/material3
- https://developer.android.com/topic/performance/app-optimization/enable-app-optimization

Git 提交描述：`fix(ci): 统一 Android API 36 稳定构建工具链并保留 R8 Full 优化`
