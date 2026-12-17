# 发行前验收（未在当前环境执行）

最低 Android 13（API 33）；Android 14；当前目标 SDK 真机或模拟器。建议至少 Pixel、OPPO/OnePlus/realme ColorOS、vivo/iQOO OriginOS、Xiaomi/Redmi HyperOS、Samsung One UI，包括 6GB RAM 设备、折叠屏与平板。

- [ ] CI :app:testDebugUnitTest、lintDebug、assembleDebug、assembleRelease、bundleRelease 全部成功。
- [ ] Android 13 emulator：ActivityScenario 和 SQLite/附件/ZIP 回环测试。
- [ ] 同一签名的 Release 安装和升级；apksigner verify；验证 mapping.txt、SHA256SUMS。
- [ ] Android 13 底栏无 API 34 调用崩溃；14+ COUI 实时底栏；深色、系统字体放大、屏幕阅读器、手势/三键导航、输入法、横竖屏、不同宽高、多窗口/折叠屏。
- [ ] 空库开始，导入 3 个原 iOS 模板；非法 JSON、非法日期、重复 id、非法节次、过大/空文件、未知引用不改变原数据。
- [ ] 学期切换、周次、单双周、周末上课、调课、停课、独立加课、时区切换、冲突、所有课次导出文件可打开。
- [ ] 任务、清单、子任务、重复任务、筛选、结束状态，今天展示；多提醒新增/编辑/完成/删除后取消旧提醒。
- [ ] 本地日程在拒绝读日历权限下仍可使用；设备日历读取、系统插入确认及不支持日历的设备。
- [ ] 专注倒计时，停表、到期、重启、后台/杀进程、时区/手动改时间，历史不重复。
- [ ] 笔记多级文件夹、收藏、置顶、搜索、撤销、替换、历史和回收站；附件不会随原文件删除失效。
- [ ] 选择多张图片/视频/文件；不授予权限仍能继续用本地数据；超 100 MB、空间不足、损坏文件、文件提供者取消，附件不损坏。
- [ ] OCR 中文/英文、录音许可与停录、绘图保存；无可用外部 PDF/视频查看器时提示；导出 Markdown/PDF。
- [ ] 分享多个 URI、纯文本、取消导入，冷启动与已打开时；Android 13 Tile 不调用 API 34 重载。
- [ ] 备份到本地/云盘 SAF；取消授权、文件夹搬移、提供者拒写；UUID/Zip 路径穿越、ZIP 大小上限、缺附件、错误 schema 不覆盖原库。
- [ ] iOS 完整 JSON 样本导入、iOS UUID 引用、附件匹配；Android ZIP 恢复，以及同 ID 合并保留本机数据。
- [ ] 拒绝通知、拒绝精确闹钟权限、后台省电/Doze、重启、强制停止、系统时间调整时行为合理。允许用户管理系统权限，无强制禁用省电。
- [ ] 桌面小组件当日安排与计时、隐私模式、应用锁、快捷入口。
- [ ] Release 运行时无 R8 反射/Compose/ML Kit 错误，复测全部主流程。
