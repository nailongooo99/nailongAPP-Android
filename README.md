# nailong

nailong 是面向 Android 15 及以上系统的个人课程日历、笔记和待办管理软件，由 ChatGPT 辅助开发。数据默认保存在本机。

## 固定必看提示词

请严格按照我的要求进行生成/修复，软件的所有ui等设计风格/语言都必须参考我给你上传的COUI-Kit-main.zip文件中的样式为准，禁止使用其他设计语言！启用经过 R8 Full 优化的 Release 发布版本！如有疑问请先提出，如无疑问，请将优化后的最终完整项目文件zip打包发我，其他地方别动，禁止修改其他任何代码！。

所写代码注并且我要提交git，请给我一句话概括git提交时的描述。注意必须要满足先前所有对话的逻辑要求。自己先测试一下代码是否正确运行，有没有逻辑漏洞等问题。注意适配所有品牌不同设备系统限制等。我是一个小白，请完整、详细的帮助我完成开发！

## 本次交付状态（阶段性源码，禁止直接发行）

本次不是七大项全部实现后的正式发布版本。当前执行环境未安装 Android SDK、ADB、Gradle，只有 JDK 21；Gradle Wrapper 在下载 Gradle 9.6.0 时因 `UnknownHostException: services.gradle.org` 失败。新增 Kotlin 代码尚未经过编译、Lint、单元测试或真机验证。请保留旧版源码及真实数据备份，先在独立 Git 分支运行 CI，绿灯后仍需真机升级与回归测试。详见 `UPGRADE_STATUS.md` 和 `TESTING.md`。

本次源码范围：课程四视图入口、周课表网格及实际冲突分栏、任意周次、学期结束日期/放假日期/学校时区、单次调课停课/补课、独立临时课、iOS Build 6 课表 JSON 文件与粘贴导入（只新增学期）、预览确认、JSON 导出及 AI 示例复制；笔记置顶、收藏、最近删除及恢复；旧 schema 1 全量备份兼容读取、新 schema 2 字段写入。现有 AtomicFile 持久化仍保留，尚未升级 SQLite/Room，未实现附件、完整 Markdown 编辑器、历史、课程主档案或替换学期等需求。COUI 模块、应用 ID、最低 SDK、签名及 R8 优化配置保持原样。

### 课表交换格式

- 课程 → 管理中心 → 导入独立课表 JSON / 导出当前学期 JSON。支持文件选择和粘贴单组 Markdown JSON 围栏。用户需在预览中确认。
- 与 iOS Build 6 的 `ScheduleFile` 使用相同的 `schemaVersion: 1`、`semester`、`periods`、`courses`、`changes`、`extraLessons` 字段。日期 `YYYY-MM-DD`，时间 `HH:mm`，周一为 1，周日为 7；`weeks` 为实际周次整数数组，`extraOnly` 为仅临时课标记。调课以 `courseId` 与 `originalDate` 定位，补课独立指定日期和节次。
- 两个原始 iOS 示例保存在 `app/src/main/assets/course-template.json` 和 `course-template-with-extras.json`。可在 AI 导入辅助中复制完整示例及提示词。Android 可选扩展 `semester.schoolTimeZone` 不属于原 iOS 交换格式，iOS 可能忽略它，时区往返不保证保留。
- 交换文件不包含笔记，不是完整备份。导入创建新学期和新内部 ID；相同名称、起止日期的学期拒绝重复导入，不支持替换合并。
- 完整备份仍通过设置导入导出；新写入 `schema: 2`，可读取旧 `schema: 1`，原课程、笔记 ID 和完成状态不主动改变。旧版应用不能保证读取新版备份。

## 软件信息

| 项目 | 配置 |
| --- | --- |
| 名称 | nailong |
| 包名 / applicationId | com.nailong.android |
| 最低系统 | Android 15 (API 35) |
| Target SDK | 36 |
| Compile SDK | 37.2（由所提供的 COUI-Kit 版本要求） |
| UI | Jetpack Compose + 本地 COUI-Kit；深浅色随系统 |
| Java | JDK 25 运行 Gradle；Java 17 字节码 |
| Gradle / AGP / Kotlin | 9.6.0 / 9.4.1 / 2.4.20，沿用 Kit 基线 |
| 初始版本 | 1.0.0 |

## 功能与使用

- **主页**：当天课表、当前课程、下一节与待办笔记数量；对正在上课的课程手动启动/结束原生倒计时跟踪。
- **课程**：新增周课表、月历、课程列表及基础管理入口，任意周次及单次调整；具体验证状态见上文。
- **笔记**：新建、编辑本地文本笔记，全文搜索、完成状态、置顶、收藏、最近删除及恢复；尚非完整 Markdown 笔记系统。
- **设置**：多学期管理、每日课表节数和时间、系统日历、提醒、小组件、导入导出、关于软件。

第一次打开为空数据，没有虚假课表。先进入设置 → 学期管理 → 新建学期 → 设为当前学期 → 课表设置，在课程页添加课程。学期第 1 周以开学日所在的周一为起点，但开学日前不排课。每学期 1–30 周，每天 1–20 节；时间为 HH:mm。课程起止为首节开始至末节结束；缩短学期周数或节数影响已有课程时拒绝保存，需先调整对应课程。

## 目录

```text
nailong/
├── app/
│   └── src/main/java/com/nailong/android/
│       ├── MainActivity.kt       # 应用状态、权限、文件操作
│       ├── Ui.kt                 # COUI 页面与表单
│       ├── Model.kt              # 课表、学期、笔记、排课计算
│       ├── DataCodec.kt          # JSON 备份和校验
│       ├── DataStore.kt          # AtomicFile 持久化
│       └── SystemIntegration.kt  # 日历、通知、闹钟、小组件
├── coui/                         # 用户上传的原 COUI-Kit 核心
├── coui-icons/                   # 用户上传的原 COUI-Kit 图标
├── gradle/                       # 版本目录和 Wrapper
├── .github/workflows/            # CI 与签名发行
├── scripts/version-from-tag.sh
├── LICENSE / NOTICE / TRADEMARKS.md
├── TESTING.md
└── README.md
```

## 本地编译

1. 安装支持 AGP 9.4 的 Android Studio，安装 JDK 25。
2. 在 SDK Manager 安装 Android SDK Platform 37.2、Build-Tools 37.0.0、Platform-Tools。
3. 解压，以包含 settings.gradle.kts 的 nailong 文件夹为项目根目录打开 Android Studio，选择 JDK 25 作为 Gradle JDK。
4. 首次 Gradle Sync 需要访问 Google Maven、Maven Central、Gradle Plugin Portal 与 Gradle 分发地址。
5. 连接 Android 15 及以上设备，允许 USB 调试，运行 app 的 Debug 构建。

Linux/macOS:

```bash
chmod +x gradlew
./gradlew :app:testDebugUnitTest :app:lintRelease :app:assembleDebug :app:assembleRelease
```

Windows PowerShell:

```powershell
.\gradlew.bat :app:testDebugUnitTest :app:lintRelease :app:assembleDebug :app:assembleRelease
```

- Debug APK：app/build/outputs/apk/debug/app-debug.apk（测试用途）。
- 未签名优化 Release：app/build/outputs/apk/release/app-release-unsigned.apk，不可直接安装。
- 配置正式签名时：app/build/outputs/apk/release/app-release.apk，可安装。
- R8 映射：app/build/outputs/mapping/release/mapping.txt，用于还原混淆后的崩溃堆栈。

Release 使用 AGP 9.4 的 optimization { enable = true }；R8 Full Mode 默认启用，未设置 android.enableR8.fullMode=false。包括代码压缩、优化、混淆和优化的资源缩减，CI 检查映射文件非空。

## GitHub Actions：新手指南

### 1. 上传

在 GitHub 创建自己的空仓库，下载并解压工程；使用 GitHub Desktop 可添加本地 nailong 文件夹作为仓库，提交全部文件（包括隐藏的 .github 目录）后发布。

或在项目根目录打开终端（把 YOUR_USER 和 YOUR_REPO 换成你的实际名称）：

```bash
git init
git add .
git commit -m "feat: 初始化 nailong COUI 课程日历与待办应用及自动化发行流程"
git branch -M main
git remote add origin https://github.com/YOUR_USER/YOUR_REPO.git
git push -u origin main
```

已有仓库请先备份原有文件，不要重复 git init/remote add 或强推。确认没有提交私钥和个人数据。

进入 GitHub 仓库 → Actions → Android CI，绿色通过后从 Artifacts 下载：
- nailong-debug-apk：解压 Artifact 后得到可安装的 Debug APK。
- nailong-release-ci：R8 优化后的未签名 Release 和 mapping。
- nailong-check-reports：测试、Lint 报告。

### 2. 创建正式签名（只做一次）

正式发行 APK 必须使用固定私钥签名。不要把密钥文件、密码、Base64 内容提交到 Git、发给别人或 AI。丢失密钥会导致无法直接覆盖升级。

在你自己的电脑终端（安装 JDK）执行：

```bash
keytool -genkeypair -v -keystore nailong-release.jks -alias nailong -keyalg RSA -keysize 3072 -validity 10000
```

按提示设置强密码，记录别名，安全离线备份密钥库和密码。JDK 默认可能为 PKCS12，密钥密码一般与密钥库密码相同。

转换为 Base64（仅在本机）：

Linux:
```bash
base64 -w0 nailong-release.jks > nailong-keystore-base64.txt
```
macOS:
```bash
base64 -i nailong-release.jks -o nailong-keystore-base64.txt
tr -d '\n' < nailong-keystore-base64.txt > nailong-keystore-one-line.txt
```
Windows PowerShell:
```powershell
[Convert]::ToBase64String([IO.File]::ReadAllBytes((Resolve-Path ".\nailong-release.jks"))) | Set-Content -NoNewline nailong-keystore-base64.txt
```

在仓库 Settings → Secrets and variables → Actions → New repository secret 创建以下四项：

| Secret | 值 |
| --- | --- |
| KEYSTORE_BASE64 | 密钥文件的 Base64 全部内容 |
| KEYSTORE_PASSWORD | 密钥库密码 |
| KEYSTORE_ALIAS | 如 nailong |
| KEYSTORE_ALIAS_PASSWORD | 密钥条目密码 |

安全删除 Base64 中间文件。不要把秘密写入 workflow 或 Issues。项目 gitignore 已排除常见密钥格式，但仍需核对提交内容。

### 3. 发布

确认 CI 通过，完成真机测试并保管好正式签名后：

```bash
git tag v1.0.0
git push origin v1.0.0
```

Signed Android Release 工作流自动运行单元测试、Lint、构建并签名优化 Release、apksigner 验签、生成 SHA256、创建 GitHub Release 并上传 APK。缺少签名或检查失败时不会发布。

以后升级用 v1.0.1、v1.1.0 等。versionCode 自动按 major × 1,000,000 + minor × 1,000 + patch 计算，必须比上一版大。普通 CI 只有只读权限，标签发行工作流拥有 Releases 写入权限。

## Android 权限与兼容性

- 日历采用 **应用 → 系统日历单向同步**，只维护当前学期事件；不反向导入系统日历。仅管理应用独立的课程日历中带标识的事件，不删除其他日历。课表改变、切换学期、恢复数据会自动同步（需开启）。厂商禁止本地日历或提供程序不支持时会显示失败，可手动重试。
- 提醒需要通知权限。可选精确闹钟权限；拒绝时使用普通闹钟，可能因省电/休眠而延误。关闭提醒会停止跟踪。强制停止、自启动受限后可能不能及时刷新，重新打开 App 恢复调度。
- Android 16+：用户主动开启正在进行课程的跟踪后请求原生 Live Updates，显示下课倒计时，有停止跟踪操作，到期自动取消。Android 15 或系统不提升时为普通持续通知。不同厂商与用户设置影响最终状态栏/锁屏展示。
- 小组件使用 Android RemoteViews，显示当天课程数量、当前/下一节，课表修改及课程边界请求刷新，系统另有约 30 分钟保底更新。桌面可能限制刷新或直接添加，不保证逐秒更新。
- 应用内页面统一使用 COUI 主题与组件；通知由 Android 自己绘制，小组件采用 Kit 色彩与卡片外观，由启动器最终渲染。没有使用其他 Compose UI 设计语言。
- 不要求联网权限、不读取其他 App 私有文件、不申请无障碍或强制后台常驻权限。使用设备本地时区，跨时区时按新本地时间安排。
- 导出为 JSON，包含全部学期、课程、笔记，未加密；单份数据上限为 16 MiB。恢复时先校验 schema、ID、引用、日期、节次和冲突，确认后整体替换；设备权限和系统日历 ID 不导入。卸载前主动导出，已同步过日历建议先手动清除。

## 许可与后续开发

COUI-Kit 来源：用户上传的 COUI-Kit-main.zip（归档标识 11b1546642e125d866fb90c87fe263cc871d9f08），上游 https://github.com/ItosEO/COUI-Kit 。本工程直接引用本地核心及图标源码，未接入 Material 3。上游 LICENSE、NOTICE、TRADEMARKS.md 以及第三方来源声明均保留；库自有源码采用 MPL-2.0，第三方原厂资源权利不因开源声明而改变。**公开 GitHub 发版前请确认第三方资源许可。** nailong 是独立应用，不代表任何厂商或上游官方。

后续改动前请阅读顶部固定提示词与 TESTING.md，只修改指定模块；保留 COUI 样式及工具链。
