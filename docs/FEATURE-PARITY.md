# iOS build 6 → Android build 1 功能逐项复盘

依据上传包 README、CHANGELOG、Shared/Models.swift、Shared/StudyDomain.swift、ScheduleMerge.swift、Attachment.swift、App/Core/EntityPersistence.swift、App/Services/ExportService.swift、FolderBackupService.swift、Shortcuts.swift 及 DEVICE-TEST-CHECKLIST。状态说明：

- **源码实现**：已编写 Android 业务和入口，尚未 Android SDK 编译/真机验证。
- **部分**：仅实现部分行为或采用不同平台的降级方案，不能算完全等价。
- **待开发**：尚无对应实现；不得将预留模型字段当成功能。
- 所有行都需要实际 Android 验收。原 iOS build 6 本身也是未完成 Apple SDK 验收的候选版。

| iOS 功能 | Android 对应 | 状态 / 复盘 |
|---|---|---|
| 学期新建、修改、删除、切换 | SemesterEditor / Room | 源码实现；删除保留个人记录并解除关联 |
| 节次 1–24、时间有序 | Domain.validate | 源码实现 |
| 学校时区 | java.time.ZoneId | 源码实现；跨 DST 真机待测 |
| 课程主档与课次 | Subject / Course | 源码实现 |
| 周一至周日、单/双/自定义周 | CourseEditor | 源码实现 |
| 停课日期 | Semester.holidays | 源码实现 |
| 调课、撤销调课、停课 | Change / OccurrenceEditor | 部分：已取消课次不在周表中，缺独立调整列表恢复入口 |
| 额外加课、仅加课 | Extra / ExtraEditor | 源码实现 |
| 课程冲突 | 周表并排、冲突提示 | 部分：无完整逐项冲突报告 |
| 周课表、当前线、5/7 天 | TimetableGrid | 源码实现 |
| 周表横屏、密度、字体、卡片 | 宽屏 rail、主题选项 | 部分：无完整折叠屏/铰链适配；rounded、背景/自定义调色板未完整实现 |
| 周表滑动换周 | 上/下周按钮 | 部分：无专用手势换周 |
| 课程工作空间 | 主档成绩、关联计数及记录标题 | 部分：缺完整课程工作空间跳转和独立统计 |
| JSON 文件、粘贴、围栏、模板 | SAF / Domain.parseSchedule | 源码实现 |
| 导入校验、预览、替换确认 | 两步导入、事务 | 源码实现 |
| 重导入保留身份 | Domain.importSchedule | 源码实现；唯一匹配才复用 |
| JSON/CSV/ICS 导出 | Domain.schedule / Exports | 源码实现 |
| 周课表图片导出 | PNG | 部分：简化图，最多每列 12 条，不完全等同屏幕周表 |
| 今天：今日课程、下一节、日程 | Home | 源码实现 |
| 今天：今日/逾期/无日期任务 | SchoolRules.today | 源码实现；Java 断言已通过 |
| 今天：新建任务 | TaskEditor | 源码实现 |
| 本地月历与跨日事件 | CalendarPage / Occurrence | 源码实现 |
| 个人日程 CRUD、全天、完成 | EventEditor | 源码实现 |
| 系统日历授权、查询 | CalendarContract.Instances | 源码实现；仅读查询 |
| 系统日历新建/编辑 | ACTION_INSERT / ACTION_VIEW | 部分：交给设备日历应用，依赖提供者 |
| 系统日历重复事件、仅此/以后 | 系统日历编辑器 | 部分：本地日程无重复规则，系统行为由提供者决定 |
| 日历多选筛选、持久化 | 单选筛选 | 部分：多选和重启持久化待开发 |
| 课程自动同步到专用日历、幂等删除 | ICS 导出、单条添加 | 待开发：未实现自动批量同步，不删除用户日历事件 |
| 任务独立清单、重命名、删除迁移 | ListManager | 源码实现 |
| 默认全部、未完成、已关闭 | Tasks / Prefs | 源码实现 |
| 标题、详情、截止、计划、优先级、状态 | TaskEditor | 源码实现 |
| 子任务、重复、课程/笔记/考试/项目 | TaskEditor / Domain.complete | 源码实现 |
| 多提醒、默认关闭 | Task.reminders / AlarmManager | 源码实现；未来提醒数量受调度上限和 OEM 限制 |
| 任务附件、网页 | SAF / links | 部分：网页保存，未提供完整链接预览/收藏器 |
| Apple Reminders 手动导出更新 | 无统一 Android 提醒事项 provider | 待开发：可设计 ICS/第三方导出，不伪装双向同步 |
| 考试独立记录、时间、成绩、课程 | ExamEditor | 源码实现 |
| 四类计时、替换、停止、完成历史 | FocusPage / Timer / Focus | 源码实现 |
| 后台、锁屏、重启计时 | 绝对结束时间、AlarmManager、通知 | 部分：非精确闹钟/强停/厂商限制可延迟；重启后刷新待实测 |
| ActivityKit 灵动岛/实时活动 | Android 倒计时通知 | 部分：未实现 Android 16+ Live Updates 与课程活动预约 |
| 多级笔记文件夹 | FolderManager | 源码实现；循环校验 |
| 标签、置顶、收藏、回收站 | Notes | 源码实现 |
| 笔记正文、Markdown、清单 | NoteEditor / CommonMark | 部分：基础渲染；完整表格、公式、语法高亮、富文本链接点击待开发 |
| 自动保存、草稿恢复 | 正文/标题草稿 + 手动提交 | 部分：不是 iOS 的后台增量正式保存，元数据草稿覆盖不完整 |
| 数据库分页与条件查询 | 内存筛选、40 条分批显示 | 部分：Room 查询仍全量，未实现 SQL 分页/FTS |
| 大纲、标题跳转 | 正文选区 | 部分：未保证滚动定位 |
| 查找替换、正文撤销重做 | NoteEditor | 源码实现；IME/Emoji 边界待测 |
| 笔记链接、反向链接 | UUID 链接、反向链接标题 | 部分：缺点击跳转到精确笔记 |
| 历史版本、草稿比较、附件恢复 | 30 个版本、并列文本、恢复 | 部分：无高级 diff，附件历史保存粒度待加强 |
| OCR | ML Kit 中文/拉丁文字模型 | 源码实现；实际识别和无 GMS 设备待测 |
| PDF 阅读、文字高亮 | 外部 PDF 预览 | 部分：未实现内置 PDF 阅读器及文字高亮 |
| 手写 PencilKit | Compose Canvas 导出 PNG | 部分：基础笔画，缺可编辑笔画、橡皮、压感与笔记内重开编辑 |
| 前台录音 | MediaRecorder + M4A 附件 | 源码实现；锁屏/中断/极短录音待测 |
| 网页收藏 | 文字/链接、任务 links | 部分：缺独立网页收藏与链接预览 |
| 笔记 TXT/MD/PDF | Exports | 源码实现；PDF 是基础纯文本分页 |
| 统一图片/视频/文件选择 | Photo Picker / SAF | 源码实现；多选、100 MB 单件 |
| 附件预览、导出 | FileProvider / 系统分享 | 源码实现；依赖可用外部预览器 |
| 附件错误与部分成功 | MainViewModel.importAttachments | 源码实现；未引用文件可能增长 |
| 独立实体/记录存储 | Room Record | 部分：每记录 JSON，版本/附件仍嵌套，非完全关系化 |
| Core Data 旧库迁移 | 完整 JSON/iOS FolderManifest | 部分：不直接读 Apple SQLite |
| 完整 JSON 合并/覆盖 | Files / Domain.merge | 源码实现；真实跨平台备份未测 |
| iCloud 文件夹备份 | SAF 持久 URI、Android ZIP | 部分：无 iCloud 原生账号、非 iOS 同格式写入 |
| iOS 文件夹备份读取 | IosFolder | 源码实现；Swift 参考日期转换，待真实文件验证 |
| 覆盖前恢复点 | 本地 recovery JSON + 恢复入口 | 源码实现；引用附件不自动清理 |
| 原生 Tab、三个可配置入口 | NavigationBar / NavigationRail | 源码实现 |
| 冷启动默认页、底栏三模式 | Prefs / NailongRoot | 源码实现 |
| 浅/深色、动态主题 | Material 3 / Material You | 源码实现；未完成所有 Expressive 组件 |
| Face ID/Touch ID/独立密码 | BiometricPrompt、系统凭据、PBKDF2 密码 | 部分：独立密码配置依赖系统认证；锁定时系统文件选择结果可能需要重试 |
| Spotlight 搜索与附件索引 | 应用内全局搜索 | 部分：不暴露系统索引；结果定位到模块，非精确记录 |
| Siri/App Intents 查询与写入 | Launcher shortcuts / 页面入口 | 部分：无通用语音助手写入与参数化自动化接口 |
| 操作按钮、控制中心 | Quick Settings Tile | 部分：仅专注入口，设备硬件映射由厂商提供 |
| 小组件下一节、今日、计时、学期进度 | AppWidget / Chronometer | 部分：一个综合小组件，缺多尺寸专用、交互按钮和 StandBy 等价 |
| 分享扩展、多文件/URL、暂存 | ACTION_SEND / SEND_MULTIPLE 收件箱 | 部分：用户确认后复制，进程终止前未确认的收件箱不保证保留 |
| 系统版本兼容 | minSdk 33 / API 34 Tile 分支 | 源码实现；API 33–37 设备验收待执行 |
| Full/Lite 签名 | Android 单一应用、R8 Release | 平台差异：无需 iOS 扩展 profile；保留永久 Android 签名密钥 |

## 优先补齐顺序

1. 首次 Gradle 编译、Lint、R8、签名与 API 33/37 真机。
2. 数据安全：真实 iOS 备份、附件/历史、进程死亡、锁定和恢复点。
3. 日历幂等同步、课程调整管理、通知调度续期、OEM 适配。
4. 内置 PDF 高亮、可编辑手写、完整 Markdown、正式自动保存、Room SQL 分页。
5. 系统级搜索/深链、快捷自动化、Live Updates、多尺寸小组件、折叠屏。
