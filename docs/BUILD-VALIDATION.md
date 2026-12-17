# 真实验证记录

## 已验证

- 解包并核对所附 iOS 与 COUI Kit 项目；`coui/src` 和 `coui-icons/src` 与原压缩包文件内容经 diff -qr 一致。
- 取得参考包指定 Gradle 9.6.0，SHA-256 与原 Wrapper 配置一致；取得 SDK Android 37.2 和 build-tools 37.0.0。
- 使用 Gradle 自带 Kotlin JVM 编译器 2.3.21、真实 org.json 20250517、JUnit 4.13.2 执行 Domain.kt 与 DomainTest.kt，输出：`OK (16 tests)`。注意这与正式 Gradle Kotlin 2.4.20 环境不同，只验证无 Android 依赖的领域层。
- 对照原 iOS 示例 JSON：空白、三条课程、额外加课四条课程，测试全部通过。
- 参考 Android 官方 R8 文档： https://developer.android.com/topic/performance/app-optimization/full-mode 及 https://developer.android.com/topic/performance/app-optimization/enable-app-optimization 。AGP 9.3+ 使用 optimization.enable；Full mode 默认开启。

- 使用 Kotlin PSI 解析 9 个应用/测试 Kotlin 文件：0 语法错误（不是类型检查）；解析 6 个应用资源 XML；bash -n 检查构建脚本通过。

## 未通过或尚未验证（发行阻塞）

- 实际尝试 `:app:compileDebugKotlin`，当前沙箱 Java/Gradle 无法通过网络代理访问 Google Maven，配置阶段无法解析 AGP 9.4.1 插件。因此没有获得完整 Kotlin/Android API 类型检查、APK/AAB、R8 执行或 UI 真机结果。
- 当前环境没有可运行的 Android 模拟器/ADB 真机；设备测试、Lint、签名和端到端功能测试需交给 GitHub Actions 与用户设备。Android 13 emulator workflow 已附。
- 当前源码存在未完整迁移的功能，见 MIGRATION-MATRIX.md。不可将 16 个领域测试等同全应用测试。
- 未访问用户 GitHub 账号、未提交 Git、未发布任何包。Actions 脚本需要推送后验证。
