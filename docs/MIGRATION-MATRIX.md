# iOS build 6 → Android 迁移复盘

本表来自参考包 README、Shared/Models.swift、StudyDomain.swift、Attachment.swift、Core/Store、Features、Services、Widgets 与 ShareExtension。状态“已实现”仅指源码有业务实现，不代表 APK 已编译或真机通过；“部分”说明缺口，不可将本候选版视为完整功能等价发行。

| 功能/原 iOS 实现 | Android 源码与入口 | 状态/待验证 |
|---|---|---|
| 今天：进行中、下一项、今日安排 | MainActivity 今天 / Domain occurrences | 已实现；午夜和跨时区设备验证 |
| 今天：今日、逾期未完成、无日期任务 | todayTask / 今天任务 | 领域测试通过 |
| 冷启动页面与自定义 3 中间 Tab | 设置 → 外观与导航 | 已实现；真机旋转/恢复待验 |
| 三种底栏显示模式 | COUI NavigationBar；13 的普通填色栏 | 已实现，Android 13 图标+字在窄屏回退为文字 |
| 多学期、选中学期、学期编辑 | 课程 → 学期；Semesters | 已实现；日历/提醒联动待验 |
| 1–24 节次、时间验证、停课日期 | 学期编辑 / validate | 领域测试通过 |
| 课次规则：周几、节次、周次、师生/地点/备注 | 课程编辑 | 已实现；周次支持逗号/区间 |
| 学期课次主档、成绩、关联课程与考试任务笔记 | 课程工作空间 | 已实现；同名冲突人工处理不足 |
| 单周/双周、节假日停课、跨时区 | Domain.week / occurrences | 领域测试通过 |
| 调课、取消、额外加课、extraOnly | 调课加课管理 | 领域测试通过 |
| 5/7 天周表、本周/上一周/下一周、冲突提示 | WeekTable | 部分；缺完整跨节合并布局、当前时间红线、专属课次详情 |
| 课表自定义密度字号、颜色、背景、显示星期 | 原项目 timetable 数据保留；课程颜色可改 | 部分；主题设置尚未逐项迁移 |
| JSON 文件、文本、围栏、5 MB、重复身份匹配 | ImportSchedule / SAF | 领域测试通过；替换按规则匹配，调课/加课 ID 重建 |
| 课表 JSON、CSV、ICS、PNG | 课程导出 | 源码已实现；PNG 只显示冲突首条与计数 |
| 本地日程独立于系统权限、全天/时间/备注 | 日程与编辑 | 已实现；全天按开始结束显示，未优化跨日网格 |
| 系统日历读取和写入 | CalendarContract 读取、ACTION_INSERT 用户确认 | 部分；没有批量幂等双向同步，iOS Calendar 不能直接调用 |
| 日程月视图、周视图、日视图 | 日期选择与当天列表 | 部分；完整月网格和周日历仍待补齐 |
| 任务清单 CRUD、删除任务迁移未分类 | 任务 → 清单 | 领域测试通过 |
| 任务筛选与默认筛选、优先级、状态 | 任务与设置 | 已实现 |
| 任务标题、详情、截止、计划时长 | EditPage | 已实现 |
| 子任务、重复、重复实例只生成一次 | Domain.completeTask | 领域测试通过；子任务用列表输入编辑 |
| 任务与课程/笔记/考试/项目关联 | 编辑选择器 | 已实现 |
| 多提醒默认空、通知权限 | 输入提醒时间 / AlarmManager | 已实现；OEM 后台实际到达待验 |
| 任务附件和网页 | SAF / 外部查看器 | 已实现；文件导出与批量部分成功 UX 未完全等价 |
| Apple 提醒事项导出更新 | 本地任务提醒及系统日历入口 | Android 无通用等价提醒事项写入 API，不支持苹果服务 |
| 考试 CRUD、成绩、地点、关联课程 | 考试 → 编辑 | 已实现 |
| 专注/课间/自习/考试模式，自定义时长 | 专注 | 已实现 |
| 停止/完成结算、历史和累计时长 | finishTimer / focusRecords | 领域测试通过；通知到期后进入应用结算 |
| 多级笔记文件夹、收藏、置顶、废纸篓 | 笔记与文件夹 | 已实现；循环验证测试通过 |
| 搜索标题正文/标签、笔记筛选 | 笔记 | 已实现；当前使用内存列表筛选，未实现数据库分页/全文索引 |
| Markdown 编辑、预览、正文撤销重做 | EditPage / Markdown | 部分；简单行级预览、格式插入、撤销重做；不含完整 Markdown 渲染 |
| 笔记大纲、查找替换、UUID 链接 | Note 编辑工具 | 部分；大纲展示和替换，未完成点击标题跳转及内部链接导航 |
| 历史版本与附件恢复 | 编辑历史条目 | 已实现历史快照与恢复；历史比较、自动草稿、增量保存待补 |
| OCR 图片识别 | ML Kit Chinese | 源码已实现；模型/实际识别待验 |
| PDF 阅读/高亮 | FileProvider + 系统 PDF 查看器及笔记导出 | 部分；不含应用内 PDF 高亮 |
| 手写与触控笔 | 手写画板 PNG | 部分；无压力感知、多画笔、原 PencilKit 矢量迁移 |
| 前台录音 | MediaRecorder | 源码已实现；媒体权限/厂商待验 |
| 代码高亮和网页收藏 | Markdown 正文、任务链接 | 部分；代码块基础文本，无完整语法高亮 |
| 统一附件选择、图片/视频/普通文件、单件 100 MB | SAF OpenMultipleDocuments / Files | 已实现；外部查看器依设备是否安装 |
| 外置附件与历史引用 | Files + SQLite | 已实现；未引用文件暂不清理 |
| 备份 JSON，合并/覆盖 | Android ZIP、iOS portable JSON 单向导入 | 部分；iOS 目录式 manifest 及反向 iOS 备份未支持 |
| 选择文件夹并持久授权、写权限测试 | SAF DocumentFile | 已实现；云盘提供者实际授权待验 |
| 生物识别/设备密码/应用独立密码 | BiometricPrompt / FLAG_SECURE | 部分；独立应用密码未实现 |
| 私密小组件、系统搜索及时注销 | Widget 隐私、无系统索引 | 部分；Android AppSearch/全局搜索尚未实现 |
| Spotlight 深链接 / Siri/App Intents | Launcher shortcuts / 入口路由 | 部分；没有 Siri、语音快捷指令的直接迁移 |
| 控制中心、新建笔记、专注、今日课表 | Quick Settings tile + 动态快捷入口 | 部分；本版只有一个专注 Tile，快捷入口三项 |
| 分享扩展多文件或 URL | ACTION_SEND / SEND_MULTIPLE / FileProvider | 已实现；确认后导入笔记 |
| 下一节课、今日安排、计时、StandBy | 今日桌面小组件/计时通知 | 部分；单组件显示今天下一项或计时，非 iOS 的独立多组件/StandBy |
| ActivityKit / Live Activities | 倒计时 ongoing 通知 | Android 等价路径，通知可被系统或用户关闭 |
| Android 13+、刘海、分屏、折叠、深浅、字号 | Compose/COUI、安全 insets、横向周表 | 部分；品牌/折叠大屏/低内存性能未真机测 |
| R8 Full release、签名和 GitHub Actions | app/build.gradle.kts、workflows | 配置已写；完整编译尚未成功，发行阻塞 |

## 后续优先级

1. 完成 Actions 真实编译、修复构建级问题，确保 Debug 在 API 33 启动，检查优化后的 Release。
2. 真机验证权限、附件、导入覆盖、录音 OCR、备份、闹钟和小组件，包括 ColorOS/OriginOS/HyperOS/One UI/HarmonyOS 的 Android 兼容版本（不包含不运行 Android APK 的纯 HarmonyOS）。
3. 实现未迁移的细项：完整月/周日历视图、课程卡跨节布局与主题细项、Markdown/PDF 编辑能力、笔记草稿、索引分页、更多组件和系统集成。
4. 在逐功能清单全部验收之前，不声明 iOS 功能 100% 对齐，不上传正式 Release 标签。
