package com.nailong.android

import android.Manifest
import android.app.*
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.*
import android.content.pm.PackageManager
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.provider.CalendarContract
import android.widget.RemoteViews
import java.time.*
import java.time.format.DateTimeFormatter
import java.util.concurrent.Executors

object CalendarSync {
    private const val ACCOUNT = "nailong-local"
    private const val CAL_NAME = "nailong-courses"
    private const val MARK = "[nailong-managed:"
    fun permitted(context: Context) =
        context.checkSelfPermission(Manifest.permission.READ_CALENDAR) == PackageManager.PERMISSION_GRANTED &&
        context.checkSelfPermission(Manifest.permission.WRITE_CALENDAR) == PackageManager.PERMISSION_GRANTED

    private fun calendar(context: Context, create: Boolean): Long? {
        val resolver = context.contentResolver
        val result = resolver.query(CalendarContract.Calendars.CONTENT_URI, arrayOf("_id"),
            "account_name=? AND account_type=? AND name=?",
            arrayOf(ACCOUNT, CalendarContract.ACCOUNT_TYPE_LOCAL, CAL_NAME), null)
            ?: error("无法读取系统日历")
        result.use { if (it.moveToFirst()) return it.getLong(0) }
        if (!create) return null
        val uri = CalendarContract.Calendars.CONTENT_URI.buildUpon()
            .appendQueryParameter(CalendarContract.CALLER_IS_SYNCADAPTER,"true")
            .appendQueryParameter(CalendarContract.Calendars.ACCOUNT_NAME,ACCOUNT)
            .appendQueryParameter(CalendarContract.Calendars.ACCOUNT_TYPE,CalendarContract.ACCOUNT_TYPE_LOCAL).build()
        val values = ContentValues().apply {
            put(CalendarContract.Calendars.ACCOUNT_NAME,ACCOUNT)
            put(CalendarContract.Calendars.ACCOUNT_TYPE,CalendarContract.ACCOUNT_TYPE_LOCAL)
            put(CalendarContract.Calendars.NAME,CAL_NAME)
            put(CalendarContract.Calendars.CALENDAR_DISPLAY_NAME,"nailong 课程")
            put(CalendarContract.Calendars.CALENDAR_COLOR,Color.rgb(22,119,255))
            put(CalendarContract.Calendars.CALENDAR_ACCESS_LEVEL,CalendarContract.Calendars.CAL_ACCESS_OWNER)
            put(CalendarContract.Calendars.OWNER_ACCOUNT,ACCOUNT)
            put(CalendarContract.Calendars.VISIBLE,1)
            put(CalendarContract.Calendars.SYNC_EVENTS,1)
            put(CalendarContract.Calendars.CALENDAR_TIME_ZONE,ZoneId.systemDefault().id)
        }
        return context.contentResolver.insert(uri,values)?.let(ContentUris::parseId)
            ?: error("此设备不允许创建本地日历")
    }

    // One-way, idempotent reconciliation. Never touch events without our marker in our own calendar.
    @Synchronized fun reconcile(context: Context, data: Data, clear: Boolean = false): Int {
        check(permitted(context)) { "请先授权日历读写权限" }
        val calendarId = calendar(context,!clear) ?: return 0
        val resolver = context.contentResolver
        val zone = data.term?.zone ?: ZoneId.systemDefault()
        val desired = if (clear) emptyList() else Schedule.all(data)
        val existing = mutableMapOf<String,Long>()
        val duplicate = mutableListOf<Long>()
        val cursor = resolver.query(CalendarContract.Events.CONTENT_URI,
            arrayOf("_id", CalendarContract.Events.DESCRIPTION),
            "${CalendarContract.Events.CALENDAR_ID}=? AND ${CalendarContract.Events.DELETED}=0",
            arrayOf(calendarId.toString()),null) ?: error("无法读取日历事件")
        cursor.use {
            while (it.moveToNext()) {
                val desc = it.getString(1) ?: continue
                if (!desc.startsWith(MARK) || ']' !in desc) continue
                val key = desc.substringAfter(MARK).substringBefore(']')
                val id = it.getLong(0)
                if (existing.putIfAbsent(key,id) != null) duplicate.add(id)
            }
        }
        val ops = ArrayList<ContentProviderOperation>()
        fun flush() { if (ops.isNotEmpty()) { resolver.applyBatch(CalendarContract.AUTHORITY,ops); ops.clear() } }
        for (o in desired) {
            val values = ContentValues().apply {
                put(CalendarContract.Events.CALENDAR_ID,calendarId)
                put(CalendarContract.Events.TITLE,o.course.title)
                put(CalendarContract.Events.EVENT_LOCATION,o.course.location)
                put(CalendarContract.Events.DESCRIPTION,"$MARK${o.key}]\n教师：${o.course.teacher}")
                put(CalendarContract.Events.DTSTART,o.begins(zone).toEpochMilli())
                put(CalendarContract.Events.DTEND,o.finishes(zone).toEpochMilli())
                put(CalendarContract.Events.EVENT_TIMEZONE,zone.id)
                put(CalendarContract.Events.ALL_DAY,0)
            }
            val old = existing.remove(o.key)
            ops.add(if (old == null) ContentProviderOperation.newInsert(CalendarContract.Events.CONTENT_URI).withValues(values).build()
                else ContentProviderOperation.newUpdate(ContentUris.withAppendedId(CalendarContract.Events.CONTENT_URI,old)).withValues(values).build())
            if (ops.size >= 80) flush()
        }
        flush()
        for (id in existing.values + duplicate) {
            ops.add(ContentProviderOperation.newDelete(ContentUris.withAppendedId(CalendarContract.Events.CONTENT_URI,id)).build())
            if (ops.size >= 80) flush()
        }
        flush()
        return desired.size
    }
}

object ReminderEngine {
    const val ACTION_REFRESH = "com.nailong.android.REFRESH"
    const val ACTION_STOP = "com.nailong.android.STOP_TRACKING"
    private const val CHANNEL = "class-reminders"
    private const val LIVE = "class-live"
    private const val ALERT_ID = 11
    private const val LIVE_ID = 12
    fun allowed(context: Context): Boolean =
        context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED &&
            context.getSystemService(NotificationManager::class.java)?.areNotificationsEnabled() == true
    private fun activity(context: Context) = PendingIntent.getActivity(context,10,
        Intent(context,MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    fun alarm(context: Context): PendingIntent = PendingIntent.getBroadcast(context,20,
        Intent(context,RefreshReceiver::class.java).setAction(ACTION_REFRESH),PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    private fun stop(context: Context) = PendingIntent.getBroadcast(context,21,
        Intent(context,RefreshReceiver::class.java).setAction(ACTION_STOP),PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    private fun channels(nm: NotificationManager) {
        nm.createNotificationChannel(NotificationChannel(CHANNEL,"上课提醒",NotificationManager.IMPORTANCE_DEFAULT))
        nm.createNotificationChannel(NotificationChannel(LIVE,"正在上课",NotificationManager.IMPORTANCE_DEFAULT).apply {
            setSound(null,null)
        })
    }
    @Synchronized fun refresh(context: Context, data: Data) {
        val store = DataStore(context)
        val now = ZonedDateTime.now()
        val nm = requireNotNull(context.getSystemService(NotificationManager::class.java))
        val am = requireNotNull(context.getSystemService(AlarmManager::class.java))
        val permission = allowed(context)
        channels(nm)
        val current = Schedule.current(data,now)
        val next = Schedule.next(data,now)
        val tracking = current?.takeIf { it.key == store.tracking && store.reminders && permission }
        if (tracking == null) { nm.cancel(LIVE_ID); if (store.tracking != null) store.tracking = null }
        else {
            val remaining = (tracking.finishes(now.zone).toEpochMilli() - System.currentTimeMillis()).coerceAtLeast(1L)
            val builder = Notification.Builder(context,LIVE)
                .setSmallIcon(R.drawable.ic_notification).setContentTitle(tracking.course.title)
                .setContentText("正在上课 · ${tracking.course.location.ifBlank { "未设置地点" }} · ${tracking.end} 下课")
                .setContentIntent(activity(context)).setOngoing(true).setOnlyAlertOnce(true)
                .setWhen(tracking.finishes(now.zone).toEpochMilli()).setShowWhen(true).setUsesChronometer(true)
                .setChronometerCountDown(true).setTimeoutAfter(remaining)
                .setVisibility(Notification.VISIBILITY_PRIVATE)
                .addAction(Notification.Action.Builder(null,"停止跟踪",stop(context)).build())
            if (Build.VERSION.SDK_INT >= 36) {
                builder.addExtras(Bundle().apply { putBoolean(Notification.EXTRA_REQUEST_PROMOTED_ONGOING,true) })
            }
            try { nm.notify(LIVE_ID,builder.build()) } catch (_: SecurityException) { store.tracking = null }
        }
        if (store.reminders && permission) {
            // If delivered late, never notify for a class already finished; at most one alert per occurrence.
            val imminent = current ?: next?.takeIf { Duration.between(now.toInstant(),it.begins(now.zone)).seconds <= 600 }
            if (imminent == null) nm.cancel(ALERT_ID)
            if (imminent != null && store.reminderSent != imminent.key) {
                val millis = (imminent.finishes(now.zone).toEpochMilli() - System.currentTimeMillis()).coerceAtLeast(1L)
                val builder = Notification.Builder(context,CHANNEL).setSmallIcon(R.drawable.ic_notification)
                    .setContentTitle(if (imminent == current) "正在上课 · ${imminent.course.title}" else "即将上课 · ${imminent.course.title}")
                    .setContentText("${imminent.time}  ${imminent.course.location}")
                    .setContentIntent(activity(context)).setAutoCancel(true).setTimeoutAfter(millis)
                    .setVisibility(Notification.VISIBILITY_PRIVATE)
                try { nm.notify(ALERT_ID,builder.build()); store.reminderSent = imminent.key } catch (_: SecurityException) { }
            }
        } else nm.cancel(ALERT_ID)
        CourseWidget.updateAll(context,data,now)
        am.cancel(alarm(context))
        val hasWidgets = AppWidgetManager.getInstance(context).getAppWidgetIds(ComponentName(context,CourseWidget::class.java)).isNotEmpty()
        if (store.reminders || hasWidgets) {
            val whenMs = Schedule.nextBoundary(data,now,store.reminders).toEpochMilli()
            try {
                if (am.canScheduleExactAlarms() && store.reminders) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,whenMs,alarm(context))
                else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,whenMs,alarm(context))
            } catch (_: SecurityException) { am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,whenMs,alarm(context)) }
        }
    }
}
class RefreshReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val pending = goAsync()
        executor.execute {
            try {
                val store = DataStore(context)
                if (intent.action == ReminderEngine.ACTION_STOP) store.tracking = null
                ReminderEngine.refresh(context,store.load())
                if (intent.action == Intent.ACTION_TIMEZONE_CHANGED && store.sync && CalendarSync.permitted(context))
                    CalendarSync.reconcile(context,store.load())
            } catch (e: Exception) { android.util.Log.e("nailong","刷新失败",e) }
            finally { pending.finish() }
        }
    }
    companion object { private val executor = Executors.newSingleThreadExecutor() }
}
class CourseWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        val pending = goAsync()
        Thread {
            try { ReminderEngine.refresh(context,DataStore(context).load()) }
            catch (e: Exception) { android.util.Log.e("nailong","小组件刷新失败",e) }
            finally { pending.finish() }
        }.start()
    }
    companion object {
        fun updateAll(context: Context, data: Data, now: ZonedDateTime = ZonedDateTime.now()) {
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(ComponentName(context,CourseWidget::class.java))
            if (ids.isEmpty()) return
            val schoolNow = now.withZoneSameInstant(data.term?.schoolZone?.let(ZoneId::of) ?: now.zone)
            val today = Schedule.on(data,schoolNow.toLocalDate())
            val current = Schedule.current(data,now)
            val upcoming = today.firstOrNull { it.begins(now.zone) > now.toInstant() }
            val shown = current ?: upcoming
            val views = RemoteViews(context.packageName,R.layout.course_widget)
            views.setTextViewText(R.id.widget_date,schoolNow.format(DateTimeFormatter.ofPattern("M月d日")) + " · 今日 ${today.size} 节课")
            views.setTextViewText(R.id.widget_title,shown?.course?.title ?: if (today.isEmpty()) "今天没有课程" else "今日课程已结束")
            views.setTextViewText(R.id.widget_details,shown?.let { (if (current != null) "正在上课" else "下一节") + " · ${it.time}\n${it.course.location}" } ?: "点击打开 nailong")
            views.setOnClickPendingIntent(R.id.widget_root,PendingIntent.getActivity(context,30,Intent(context,MainActivity::class.java),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE))
            manager.updateAppWidget(ids,views)
        }
    }
}
