package com.nailong.android

import android.Manifest
import android.app.AlarmManager
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.*
import com.itos.coui.theme.CouiTheme
import java.time.LocalDate
import java.time.ZonedDateTime
import java.util.concurrent.Executors

class MainActivity : ComponentActivity() {
    private lateinit var store: DataStore
    var data by mutableStateOf(Data())
        private set
    var readFailure by mutableStateOf<String?>(null)
        private set
    var message by mutableStateOf<String?>(null)
    var pendingImport by mutableStateOf<Data?>(null)
    var pendingSchedule by mutableStateOf<Data?>(null)
    var reminders by mutableStateOf(false)
        private set
    var sync by mutableStateOf(false)
        private set
    var tracking by mutableStateOf<String?>(null)
        private set
    var busy by mutableStateOf(false)
        private set
    var calendarStatus by mutableStateOf("尚未同步")
        private set
    var accessVersion by mutableIntStateOf(0)
        private set

    private var enableSyncAfterPermission = false
    private val calendarPermission = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        if (CalendarSync.permitted(this)) {
            if (enableSyncAfterPermission) { store.sync = true; sync = true }
            enableSyncAfterPermission = false
            syncNow()
        }
        else { enableSyncAfterPermission = false; message = "日历授权未完成。请在系统设置中开启读写日历权限。" }
    }
    private val notifyPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) {
        if (it) changeReminders(true) else message = "通知权限未开启。你仍可在应用内和小组件查看课程。"
    }
    private val exportLauncher = registerForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null && readFailure == null) {
            val snapshot = data
            perform("备份已保存") {
                contentResolver.openOutputStream(uri,"wt")?.use { it.write(DataCodec.encode(snapshot).toByteArray(Charsets.UTF_8)) }
                    ?: error("无法打开目标文件")
            }
        }
    }
    private val importLauncher = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null && !busy) {
            busy = true
            io.execute {
                val result = runCatching {
                    contentResolver.openInputStream(uri)?.let(DataCodec::read) ?: error("无法读取文件")
                }
                runOnUiThread {
                    busy = false
                    result.onSuccess { pendingImport = it }.onFailure { message = "备份读取失败：${it.message ?: "文件无效"}" }
                }
            }
        }
    }
    private val scheduleOpen = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null && !busy) {
            busy = true
            io.execute {
                val result = runCatching { contentResolver.openInputStream(uri)?.let(ScheduleFile::read) ?: error("无法读取课表") }
                runOnUiThread {
                    busy = false
                    result.onSuccess { pendingSchedule = it }.onFailure { message = "课表导入失败：${it.message}" }
                }
            }
        }
    }
    private val scheduleSave = registerForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null && !busy) {
            val snapshot = data
            perform("课表已导出") {
                val text = ScheduleFile.encode(snapshot)
                contentResolver.openOutputStream(uri,"wt")?.use { it.write(text.toByteArray(Charsets.UTF_8)) } ?: error("无法打开目标文件")
            }
        }
    }
    fun importSchedule() { if (!busy && readFailure == null) scheduleOpen.launch(arrayOf("application/json","text/plain","application/octet-stream")) }
    fun exportSchedule() { if (!busy && readFailure == null && data.term != null) scheduleSave.launch("nailong-schedule.json") }
    fun parseSchedule(text: String) {
        if (busy || readFailure != null) return
        busy = true
        io.execute {
            val result = runCatching { ScheduleFile.decode(text) }
            runOnUiThread {
                busy = false
                result.onSuccess { pendingSchedule = it }.onFailure { message = "课表导入失败：${it.message}" }
            }
        }
    }
    fun confirmSchedule() {
        val incoming = pendingSchedule ?: return
        runCatching { ScheduleFile.add(data,incoming) }.onSuccess {
            if (commit(it, confirmedConflicts = true)) { pendingSchedule = null; message = "课表已作为新学期导入" }
        }.onFailure { message = it.message ?: "导入失败" }
    }
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        store = DataStore(this)
        runCatching { store.load() }.onSuccess { data = it }.onFailure { readFailure = it.message ?: "数据无法读取" }
        reminders = store.reminders
        sync = store.sync
        tracking = store.tracking
        enableEdgeToEdge()
        setContent { CouiTheme { NailongApp(this) } }
    }
    override fun onResume() {
        super.onResume()
        accessVersion++
        if (::store.isInitialized && readFailure == null) refresh()
    }
    // Data writes are atomic. No new UI state is published until persistence succeeds.
    fun commit(newData: Data, restoring: Boolean = false, confirmedConflicts: Boolean = false): Boolean {
        if (readFailure != null && !restoring) { message = "原数据读取失败，请先导入有效备份"; return false }
        return try {
            val shouldSync = sync && (newData.terms != data.terms || newData.courses != data.courses || newData.activeTerm != data.activeTerm ||
                newData.changes != data.changes || newData.extras != data.extras || restoring)
            if (!confirmedConflicts && !restoring && (newData.terms != data.terms || newData.courses != data.courses ||
                newData.changes != data.changes || newData.extras != data.extras)) {
                newData.copy(allowConflicts = true).validated()
                val previous = data.terms.flatMap { Schedule.conflicts(data,it) }.map { (a,b) -> conflictIdentity(a,b) }.toSet()
                val added = newData.terms.flatMap { Schedule.conflicts(newData,it) }.firstOrNull { (a,b) -> conflictIdentity(a,b) !in previous }
                require(added == null) { "新增课程冲突：${added?.first?.course?.title} 与 ${added?.second?.course?.title}，${added?.first?.date}" }
            }
            store.save(newData)
            data = newData
            readFailure = null
            if (restoring) { store.tracking = null; pendingImport = null; store.reminderSent = null }
            refresh()
            if (shouldSync) queueCalendar(newData,false,false)
            true
        } catch (e: Exception) { message = e.message ?: "保存失败"; false }
    }
    fun refresh() {
        if (readFailure != null) return
        try { ReminderEngine.refresh(this,data); tracking = store.tracking }
        catch (e: Exception) { android.util.Log.w("nailong","系统集成功能刷新失败",e) }
    }
    fun changeReminders(enabled: Boolean) {
        if (readFailure != null) return
        if (enabled && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            notifyPermission.launch(Manifest.permission.POST_NOTIFICATIONS); return
        }
        if (enabled && !ReminderEngine.allowed(this)) {
            message = "系统已关闭通知，请前往通知权限设置。"; return
        }
        store.reminders = enabled; reminders = enabled
        if (!enabled) store.tracking = null
        refresh()
    }
    fun toggleTracking(o: Occurrence) {
        if (!reminders || !ReminderEngine.allowed(this)) { message = "请先在设置中开启并授权课程提醒"; return }
        if (Schedule.current(data,ZonedDateTime.now())?.key != o.key) { message = "此课程当前未在进行"; return }
        store.tracking = if (store.tracking == o.key) null else o.key
        refresh()
    }
    fun setCalendarSync(enabled: Boolean) {
        if (!enabled) { store.sync = false; sync = false; calendarStatus = "自动同步已关闭"; return }
        if (!CalendarSync.permitted(this)) {
            enableSyncAfterPermission = true
            calendarPermission.launch(arrayOf(Manifest.permission.READ_CALENDAR,Manifest.permission.WRITE_CALENDAR))
        } else { store.sync = true; sync = true; syncNow() }
    }
    fun syncNow() {
        if (readFailure != null) return
        if (!CalendarSync.permitted(this)) {
            enableSyncAfterPermission = false
            calendarPermission.launch(arrayOf(Manifest.permission.READ_CALENDAR,Manifest.permission.WRITE_CALENDAR)); return
        }
        queueCalendar(data,false,true)
    }
    fun clearCalendar() {
        if (!CalendarSync.permitted(this)) { message = "清除前需授权日历读写权限"; return }
        store.sync = false; sync = false
        queueCalendar(data,true,true)
    }
    private var calendarJob = 0
    private fun queueCalendar(snapshot: Data, clear: Boolean, announce: Boolean) {
        val job = ++calendarJob
        calendarStatus = "同步处理中…"
        io.execute {
            val result = runCatching { CalendarSync.reconcile(applicationContext,snapshot,clear) }
            runOnUiThread {
                if (job == calendarJob) {
                    calendarStatus = result.fold({ if (clear) "已清除 nailong 课程事件" else "已同步 $it 个课程事件" },
                        { "同步失败：${it.message ?: "系统日历不可用"}" })
                    if (announce || result.isFailure) message = calendarStatus
                }
            }
        }
    }
    private fun perform(success: String, action: () -> Unit) {
        if (busy) return
        busy = true
        io.execute {
            val result = runCatching(action)
            runOnUiThread { busy = false; message = result.fold({ success },{ "操作失败：${it.message ?: "未知错误"}" }) }
        }
    }
    fun exportBackup() { if (!busy && readFailure == null) exportLauncher.launch("nailong-${LocalDate.now()}.json") }
    fun importBackup() { if (!busy) importLauncher.launch(arrayOf("application/json","text/plain","application/octet-stream")) }
    fun exactAllowed(): Boolean {
        // Read the version so recomposition occurs after returning from Settings.
        @Suppress("UNUSED_VARIABLE") val version = accessVersion
        return getSystemService(AlarmManager::class.java)?.canScheduleExactAlarms() == true
    }
    fun openExactSettings() = openSystem(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,Uri.parse("package:$packageName")))
    fun openNotificationSettings() = openSystem(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE,packageName))
    private fun openSystem(intent: Intent) {
        try { startActivity(intent) } catch (_: Exception) { message = "此设备未提供此系统设置入口，请手动打开系统设置。" }
    }
    fun pinWidget() {
        val manager = AppWidgetManager.getInstance(this)
        if (!manager.isRequestPinAppWidgetSupported) {
            message = "请长按桌面空白处，在小组件列表中添加 nailong 今日课程。"; return
        }
        try {
            if (!manager.requestPinAppWidget(ComponentName(this,CourseWidget::class.java),null,null))
                message = "桌面不支持直接添加，请手动添加。"
        } catch (_: Exception) { message = "请在桌面小组件列表中手动添加。" }
    }
    companion object { private val io = Executors.newSingleThreadExecutor() }
}
