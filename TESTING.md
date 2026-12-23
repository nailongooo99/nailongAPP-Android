# 本次升级测试记录

## 当前交付（2026-12-23）

- 实际执行原版及修改后的 `./gradlew :app:testDebugUnitTest :app:lintRelease :app:assembleDebug :app:assembleRelease`，均在 Wrapper 下载阶段退出，退出码 1，`java.net.UnknownHostException: services.gradle.org`。
- 当前 JDK 21，缺少项目要求的 JDK 25、Android SDK 37.2、ADB、Gradle 本地缓存。
- 两个原始 iOS JSON 示例用 Python 标准库解析通过；与上传示例逐字节相同。不是 Android 导入运行测试。
- app XML 与 GitHub Actions YAML 解析通过；原有 Manifest、Gradle、CI/Release 文件逐字节保持不变；COUI 和 COUI Icons 模块与上传 Kit 逐文件相同。
- 新增 8 个 JVM JUnit 用例，原 11 个用例保留（备份版本负例调整为 schema 3），合计 19 个用例。未执行，不能写成通过。
- 尚未验证：Kotlin 编译、Compose 布局、Debug/Lint/JUnit/R8 Release、安装升级、厂商适配、日历/闹钟/小组件及真机数据迁移。不可作为正式发行验收。

详见 `UPGRADE_STATUS.md`。以下为上传项目既有测试记录，仅属于原版，不代表本次升级通过。

---

# nailong 验证记录

## 已执行

- 使用 Kotlin 2.4.20 编译纯 JVM 业务模块 Model.kt、DataCodec.kt 与 ModelTest.kt，并通过 JUnit 4.13.2 执行 11 项测试：学期首周和边界、单双周、连续节次、当前课程起止、冲突检测、缩短节数和周数时拒绝无效数据、无效引用和重复 ID、节次重叠、JSON 往返与不支持的备份版本、首周实际上课日期、切换学期隔离等。结果：11/11 通过。
- 使用 Android 37.2 SDK、Kotlin 2.4.20 和同版本 Compose 编译插件、实际 AndroidX 依赖以及 AAPT2 生成的资源类，直接编译 app、coui、coui-icons 共 167 个 Kotlin 源文件，最终退出码 0，生成 697 个 JVM class 文件。上游 Kit 存在弃用 API 等警告，未修改其源码。此项是完整源码编译检查，尚不是 Gradle APK/Dex/R8 构建。
- 使用 SDK Build-Tools 37.0.0 AAPT2 对 app、coui、coui-icons 三个模块的资源分别 compile/link，全部通过。
- 解析应用 XML、两个 GitHub Actions YAML 并对内嵌 Shell 运行 bash -n；测试版本标签脚本的正常、错误与 versionCode 边界输入，通过。
- 核验包名、最低 API、R8 开关、README 固定提示词，确认没有 Material Compose 组件导入。对 coui、coui-icons 模块与原上传文件逐文件比较，内容完全相同。

## 尚需 GitHub CI 与真机完成

通过 GitHub Actions 的 Android CI 执行：

```bash
./gradlew :app:testDebugUnitTest :app:lintRelease :app:assembleDebug :app:assembleRelease
```

当前环境最初 Gradle 下载失败，之后补齐 Gradle 9.6.0、JDK 25、Android SDK 37.2 和构建工具，但 Gradle 无法正常解析远端依赖；尝试本地转发 Maven 下载，完整 APK 构建仍未在当前交付前完成。因此不宣称完整 APK 已在本环境生成、R8 产物已验证或应用已在真机通过。发行工作流必须实际通过后再正式发布。

本项目源码之外的构建工具缓存与临时测试材料不会包含在交付 ZIP 中。

## 真机测试清单（建议依次进行）

| 测试 | 操作 | 预期 |
| --- | --- | --- |
| 首次启动 | 新安装；进入四个主页面 | 空态正常，无虚拟数据，无崩溃 |
| 学期 | 创建、编辑多个学期，切换当前学期 | 课表互相隔离 |
| 节次 | 增删或重排节次，输入错误格式或重叠时间 | 校验提示，不能保存无效课表 |
| 课程 | 新增跨节、单周/双周、修改、删除；故意添加冲突同周课程 | 日期标记与列表正确，冲突被阻止 |
| 首页 | 将课程安排在当前时间附近；等待到开始、结束 | 当前/下一节/已结束状态准确 |
| 笔记 | 新建、编辑、搜索、标记完成、删除，尝试返回未保存编辑 | 数据持久化、取消和确认正常 |
| 日历 | 允许权限后同步两次，再修改/删除课程及切换学期 | 不重复，按应用课表更新；仅处理 nailong 标识事件 |
| 日历拒权 | 拒绝授权、关闭提供程序、撤销权限 | 并不影响查看与编辑，提示失败 |
| 通知 | 拒绝权限、允许权限、开启/关闭提醒；在开课前10分钟测试 | 允许时收到提醒；拒绝时不崩溃 |
| 实时活动 | Android 16 进行中课程手动启动跟踪、锁屏、停止跟踪 | 由系统决定提升；到课程结束通知消失 |
| Android 15 | 同时测试上课提醒和手动跟踪 | 普通持续倒计时通知替代，不使用高版本私有接口 |
| 闹钟 | 精确权限允许/拒绝；省电、休眠、强制停止、重启、改时区 | 符合系统限制，重启/重新打开后调度重建 |
| 小组件 | 添加、缩放、重启、修改课程、上课及下课边界 | 显示正确，不保证系统即时刷新 |
| 备份 | 导出、删除测试数据、导入、取消和确认 | 完整恢复所有数据 |
| 损坏备份 | 导入无效 JSON、错误版本、重复 ID、冲突课程 | 拒绝恢复，原数据不变 |
| 适配 | 深色/浅色、放大字体、手势导航/三键、横屏、平板和折叠屏 | 重点确认文字、键盘和底栏没有遮挡 |
| Release | Actions 通过后在测试设备安装签名 APK，重复上述测试 | R8 后的运行行为与 Debug 一致 |
| 升级 | 安装低版本及使用相同签名的更高版本 | 正常覆盖升级且保留数据 |

设备矩阵建议：Pixel/原生 Android 15/16，OPPO/一加/realme，vivo/iQOO，小米/Redmi，荣耀，三星。如有平板或折叠设备也加入。厂商自启动、省电、桌面更新及 Live Updates 的最终策略并不能由应用强制控制。

请记录机型、系统版本、操作步骤、预期与实际结果。出现崩溃请提供去除个人信息的 Logcat 与对应 R8 mapping（不要提供密钥或密码）。
