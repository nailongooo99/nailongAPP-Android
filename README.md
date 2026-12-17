# nailong · Android 1.0.0 (build 6)

个人课程、日程、任务、笔记、考试与专注工作空间。基于用户提供的 iOS v1.0.0 build 6 业务源码迁移；全新独立 Android 工程，不修改 iOS 源码。代码由 ChatGPT 辅助生成。

> **交付状态：Android 首轮迁移源码候选版，不是已完成真机验收的发行版。** 已执行真实 Kotlin/JVM 领域测试 16 项全部通过；Android 完整编译、R8 APK、安装和全部设备实测仍需 Actions 验证。见 [BUILD-VALIDATION.md](docs/BUILD-VALIDATION.md) 与逐功能 [MIGRATION-MATRIX.md](docs/MIGRATION-MATRIX.md)。

## 固定必看提示词

请严格按照我的要求进行生成/修复，软件的所有ui等设计风格/语言都我上传的COUI-Kit-main.zip项目中的样式为准，禁止使用其他设计语言！启用经过 R8 Full 优化的 Release 发布版本！如有疑问请先提出，如无疑问，请将优化后的最终完整项目文件zip打包发我，其他地方别动，禁止修改其他任何代码！。所写代码注并且我要提交git，请给我一句话概括git提交时的描述。注意必须要满足先前所有对话的逻辑要求。自己先测试一下代码是否正确运行，有没有逻辑漏洞等问题。注意适配所有品牌不同设备系统限制等。我是一个小白，请完整、详细的帮助我完成开发！

## 技术规格

- 软件名：nailong；包名：`com.nailong.app`；最低 Android 13 / API 33。
- 与所附 COUI Kit 版本相匹配：compileSdk 37.2、targetSdk 37、AGP 9.4.1、Kotlin 2.4.20、Jetpack Compose 1.13.0、Gradle 9.6.0。CI 使用 JDK 25，字节码目标 Java 17。
- 原生 Kotlin + Compose，UI → ViewModel/StateFlow → 数据仓库 → SQLite，领域规则独立。采用单向数据流，文件 I/O 和数据库改写放在 IO dispatcher。
- 直接纳入 COUI Kit commit `11b1546642e125d866fb90c87fe263cc871d9f08` 的 `coui` 与 `coui-icons`。两模块 src 原样复制，简化其 Maven 发布脚本而不改组件源码。保留 MPL 2.0 LICENSE、NOTICE 和商标说明。没有引入 Material 3 视觉组件。Android 13 使用库原生普通填色；14+ 在底栏使用支持的实时材质。系统日历、文件选择、生物识别等系统 UI 由设备自身绘制。
- Release 使用 AGP `optimization { enable = true }`，R8 Full、资源压缩和优化默认规则；不添加全量 keep 规则。
- 数据保存在应用私有目录；系统备份关闭；附件独立存放，单件最大 100 MB。支持系统分享和 SAF，无需所有文件访问权限。

## GitHub Actions（新手一步一步）

1. 解压本文件，将 **nailong-android 目录内**全部文件上传到一个新的 Android 仓库根目录。不要覆盖已有 iOS 仓库。确认隐藏目录 `.github/workflows/`、`.gitignore` 与 Gradle Wrapper jar 均包含。
2. 在仓库 Actions 页面启用工作流；推送 main/master 或点击 **nailong · Android build → Run workflow**。
3. 工作流安装指定 SDK，执行单元测试、Lint、Debug 构建、R8 Release 构建、AAB 构建。成功后在该次运行的 Artifacts 下载 `nailong-android-运行编号`。
4. 未配置正式签名时，Debug APK 可以测试安装，Release APK/AAB 为未签名构建，不能作为正式发布包直接升级。请勿使用每次变化的临时密钥发布。
5. 配置长期固定密钥后重新构建，签名 APK 可安装；以后升级必须保持相同包名、签名密钥及递增 versionCode。
6. 手动运行 **nailong · Android 13 emulator** 做 API 33 安装启动与 SQLite/备份回环测试；通过后仍需使用真机清单进行发行验收。
7. 通过测试且配置签名后，推送 `v1.0.0-android.6` 标签；Actions 自动发布签名 APK 和 AAB 到 Releases。不要在未经验证的版本上推标签。

### 正式签名

第一次创建长期密钥：

```bash
keytool -genkeypair -v -keystore nailong-release.jks -alias nailong -keyalg RSA -keysize 2048 -validity 10000
```

在 GitHub 仓库 Settings → Secrets and variables → Actions → New repository secret 添加：
- `ANDROID_KEYSTORE_BASE64`：JKS/PKCS12 文件的单行 Base64（Linux: `base64 -w0 nailong-release.jks`；macOS: `base64 -i nailong-release.jks | tr -d '\n'`）。
- `ANDROID_KEYSTORE_PASSWORD`：密钥库密码。
- `ANDROID_KEYSTORE_ALIAS`：别名，如 nailong。
- `ANDROID_KEY_PASSWORD`：私钥密码。

**切勿**把密钥文件、密码或 Base64 上传到仓库、发送给他人。妥善离线备份密钥。

### 本地构建

使用能识别 Android SDK 37.2 与 AGP 9.4 的 Android Studio，安装对应 SDK 和 JDK 25。打开根目录，等待 Gradle 同步。

```bash
./gradlew :app:testDebugUnitTest
./gradlew :app:assembleDebug
bash scripts/build-release.sh
```

Windows 可运行 `gradlew.bat :app:assembleDebug`。输出在 `app/build/outputs/`；Release 脚本把 APK/AAB、映射表和校验和复制到 dist。签名可通过环境变量 KEYSTORE_FILE/KEYSTORE_PASSWORD/KEYSTORE_ALIAS/KEYSTORE_ALIAS_PASSWORD 注入。

## 迁移入口

- iOS **设置 → 导出完整 JSON 备份**，复制到 Android；Android 设置 → 导入备份 ZIP 或 iOS JSON → 选择合并/覆盖，先备份当前数据。Android 无法直接读取 Apple Core Data 数据库、iCloud 私有容器或 Apple Keychain。iOS 目录式 manifest 不能直接导入本候选版，请先从 iOS 导出完整 JSON。
- 原课表 JSON v1 可从文件或复制 Markdown JSON 围栏导入，支持单/双周、停课、调课、加课、extraOnly，校验后写库。重导入同学期前明确选择替换。
- Android ZIP 备份为独立 manifest + files 格式；本版不保证可被 iOS 直接识别。合并时同 ID 本机记录优先，覆盖恢复会更换全部数据。
- 应用锁用系统强生物识别或屏幕锁实现，不迁移 iOS 密码；本地文件没有额外应用级独立加密。请自行保护导出的备份。
- 课程提醒要求启用通知，精确时间需用户授权闹钟权限。无精确权限仍通过近似提醒，部分 OEM 省电策略、系统休眠、强制停止会延迟或取消提醒。应用不会要求忽略系统省电策略，不承诺所有设备完全一致。

## 工程结构

- app：Android 应用、业务页面、SQLite 仓库、系统集成、测试与原课表模板。
- coui / coui-icons：原样纳入的 COUI 库源码（构建脚本按宿主用途精简）。
- docs：功能迁移矩阵、JSON 格式、构建验证、真机测试清单。
- scripts / .github：构建、R8 Release、签名、CI 与 Android 13 模拟器测试。

## Git 提交描述

`feat(android): 基于原生 Kotlin/Compose 与 COUI Kit 迁移 nailong 学习工作空间，新增 Android 13+ 适配、数据迁移及 R8 Full CI 发布构建`
