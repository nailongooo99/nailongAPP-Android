package com.nailong.app

import android.Manifest
import android.app.*
import android.appwidget.*
import android.content.*
import android.content.pm.PackageManager
import android.content.pm.ShortcutInfo
import android.content.pm.ShortcutManager
import android.graphics.drawable.Icon
import android.net.Uri
import android.os.Build
import android.provider.CalendarContract
import android.service.quicksettings.TileService
import android.widget.RemoteViews
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import org.json.JSONObject
import java.time.*
import java.time.format.DateTimeFormatter

internal object SystemBridge {
    private const val CHANNEL="nailong_reminders"
    private const val TIMER="nailong_timer"
    private fun alarms(c:Context)=c.getSystemService(AlarmManager::class.java)
    private fun manager(c:Context)=c.getSystemService(NotificationManager::class.java)
    private fun pending(c:Context,id:String,title:String="",body:String="",at:Long=0):PendingIntent =
        PendingIntent.getBroadcast(c,0,Intent(c,AlarmReceiver::class.java).apply{data=Uri.parse("nailong://alarm/"+Uri.encode(id));putExtra("id",id);putExtra("title",title);putExtra("body",body);putExtra("at",at)},PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    fun open(c:Context,route:String)=Intent(c,MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP).putExtra("route",route)
    private fun openPending(c:Context,route:String)=PendingIntent.getActivity(c,route.hashCode(),open(c,route),PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    fun allowed(c:Context)=ContextCompat.checkSelfPermission(c,Manifest.permission.POST_NOTIFICATIONS)==PackageManager.PERMISSION_GRANTED
    private fun channels(c:Context) {
        manager(c).createNotificationChannel(NotificationChannel(CHANNEL,"课程与任务提醒",NotificationManager.IMPORTANCE_HIGH))
        manager(c).createNotificationChannel(NotificationChannel(TIMER,"学习计时",NotificationManager.IMPORTANCE_LOW))
    }
    private fun schedule(c:Context,id:String,title:String,body:String,at:Instant){
        val pi=pending(c,id,title,body,at.toEpochMilli());val am=alarms(c)
        if(am.canScheduleExactAlarms())try{am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,at.toEpochMilli(),pi);return}catch(_:SecurityException){}
        am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,at.toEpochMilli(),pi)
    }
    @Synchronized fun refresh(c:Context,d:JSONObject) {
        channels(c)
        val prefs=c.getSharedPreferences("alarms",Context.MODE_PRIVATE)
        prefs.getStringSet("ids",emptySet())!!.forEach{alarms(c).cancel(pending(c,it))}
        val now=Instant.now();val ids=mutableSetOf<String>();val s=d.settings();val hidden=s.optBoolean("widgetPrivate")||s.optBoolean("appLock")
        fun plan(id:String,title:String,body:String,at:Instant){if(at>now && ids.add(id))schedule(c,id,if(hidden)"nailong 提醒" else title,if(hidden)"打开应用查看" else body,at)}
        if(s.optBoolean("reminders")){
            val until=now.plus(Duration.ofDays(14));occurrences(d,now,until,false).take(200).forEach{o->plan("course-"+o.id,o.title,o.location,o.start.minusSeconds(s.optInt("reminderMinutes",10)*60L))}
        }
        for(t in d.arr("studyTasks").filterNot{it.closed()}) t.strs("reminders").forEachIndexed{i,a->plan("task-"+t.id()+"-"+i,t.named(),"任务提醒",Instant.parse(a))}
        val timer=d.optJSONObject("timerSession")
        if(timer!=null && timer.instant("end")!!>now){
            plan("timer-"+timer.id(),"学习计时结束",timer.named(),timer.instant("end")!!)
            if(allowed(c)){
                val n=NotificationCompat.Builder(c,TIMER).setSmallIcon(android.R.drawable.ic_lock_idle_alarm).setContentTitle(if(hidden)"nailong 计时" else timer.named()).setContentText("学习计时进行中").setWhen(timer.instant("end")!!.toEpochMilli()).setUsesChronometer(true).setChronometerCountDown(true).setOngoing(true).setContentIntent(openPending(c,"专注")).setVisibility(NotificationCompat.VISIBILITY_PRIVATE).build()
                manager(c).notify(17,n)
            }
        }else manager(c).cancel(17)
        prefs.edit().putStringSet("ids",ids).apply()
        TodayWidget.updateAll(c,d)
        runCatching{val sm=c.getSystemService(ShortcutManager::class.java);sm.dynamicShortcuts=listOf("新建笔记","专注","今天").map{route->ShortcutInfo.Builder(c,route).setShortLabel(route).setIcon(Icon.createWithResource(c,R.mipmap.ic_launcher)).setIntent(open(c,route).setAction(Intent.ACTION_VIEW)).build()}}
    }
    fun deliver(c:Context,intent:Intent){
        val id=intent.getStringExtra("id")?:return
        val d=Records(c).use{it.load()}
        if(id.startsWith("timer-")){
            val t=d.optJSONObject("timerSession")?:return
            if(id!="timer-"+t.id() || t.instant("end")!!>Instant.now())return
            manager(c).cancel(17)
        }
        if(id.startsWith("task-") && d.arr("studyTasks").none{!it.closed() && id.startsWith("task-"+it.id()+"-") && it.strs("reminders").any{a->Instant.parse(a).toEpochMilli()==intent.getLongExtra("at",0)}})return
        if(!allowed(c))return
        channels(c)
        val n=NotificationCompat.Builder(c,CHANNEL).setSmallIcon(android.R.drawable.ic_lock_idle_alarm).setContentTitle(intent.getStringExtra("title")?:"nailong").setContentText(intent.getStringExtra("body")).setAutoCancel(true).setVisibility(NotificationCompat.VISIBILITY_PRIVATE).setContentIntent(openPending(c,if(id.startsWith("timer"))"专注" else "今天")).build()
        manager(c).notify(id,id.hashCode(),n)
        TodayWidget.updateAll(c,d)
    }
}
class AlarmReceiver:BroadcastReceiver(){override fun onReceive(c:Context,i:Intent){val p=goAsync();Thread{try{SystemBridge.deliver(c,i)}catch(_:Exception){}finally{p.finish()}}.start()}}
class RefreshReceiver:BroadcastReceiver(){override fun onReceive(c:Context,i:Intent){if(i.action !in listOf(Intent.ACTION_BOOT_COMPLETED,Intent.ACTION_TIME_CHANGED,Intent.ACTION_TIMEZONE_CHANGED,AlarmManager.ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED))return;val p=goAsync();Thread{try{Records(c).use{db->val d=db.load();SystemBridge.refresh(c,d)}}catch(_:Exception){}finally{p.finish()}}.start()}}
class TodayWidget:AppWidgetProvider(){
    override fun onUpdate(c:Context,m:AppWidgetManager,ids:IntArray){runCatching{Records(c).use{updateAll(c,it.load())}}}
    companion object {internal fun updateAll(c:Context,d:JSONObject){
        val manager=AppWidgetManager.getInstance(c);val ids=manager.getAppWidgetIds(ComponentName(c,TodayWidget::class.java));if(ids.isEmpty())return
        val now=Instant.now();val zone=d.zone();val day=now.atZone(zone).toLocalDate();val next=dayItems(d,day).firstOrNull{it.end>now}
        val hidden=d.settings().optBoolean("widgetPrivate")||d.settings().optBoolean("appLock")
        val t=d.optJSONObject("timerSession")
        val text=if(hidden)"内容已隐藏，点击打开" else if(t!=null && t.instant("end")!!>now)"计时至 "+t.instant("end")!!.atZone(zone).toLocalTime().format(DateTimeFormatter.ofPattern("HH:mm")) else next?.let{it.start.atZone(zone).toLocalTime().format(DateTimeFormatter.ofPattern("HH:mm"))+"  "+it.title+"\n"+it.location} ?: "今天暂无后续安排"
        ids.forEach{id->manager.updateAppWidget(id,RemoteViews(c.packageName,R.layout.widget).apply{setTextViewText(R.id.widget_title,if(hidden)"nailong" else "今日安排");setTextViewText(R.id.widget_text,text);setOnClickPendingIntent(R.id.widget_root,PendingIntent.getActivity(c,0,SystemBridge.open(c,"今天"),PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE))})}
    }}
}
class QuickTile : TileService() {
    override fun onClick() {
        super.onClick()
        val intent = SystemBridge.open(this, "专注")
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startActivityAndCollapse(
                PendingIntent.getActivity(
                    this, 0, intent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
            )
        } else {
            startActivityOnAndroid13(intent)
        }
    }

    // PendingIntent overload requires API 34; this fallback is only called on API 33.
    @android.annotation.SuppressLint("StartActivityAndCollapseDeprecated")
    @Suppress("DEPRECATION")
    private fun startActivityOnAndroid13(intent: Intent) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startActivityAndCollapse(intent)
        }
    }
}
internal data class DeviceEvent(val title:String,val start:Instant,val end:Instant,val location:String)
internal fun deviceEvents(c:Context,day:LocalDate,zone:ZoneId):List<DeviceEvent> {
    val from=day.atStartOfDay(zone).toInstant().toEpochMilli();val to=day.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
    val uri=CalendarContract.Instances.CONTENT_URI.buildUpon().apply{ContentUris.appendId(this,from);ContentUris.appendId(this,to)}.build()
    return c.contentResolver.query(uri,arrayOf(CalendarContract.Instances.TITLE,CalendarContract.Instances.BEGIN,CalendarContract.Instances.END,CalendarContract.Instances.EVENT_LOCATION),null,null,CalendarContract.Instances.BEGIN+" ASC")?.use{q->buildList{while(q.moveToNext())add(DeviceEvent(q.getString(0)?:"无标题",Instant.ofEpochMilli(q.getLong(1)),Instant.ofEpochMilli(q.getLong(2)),q.getString(3)?:""))}}?:emptyList()
}
internal fun insertCalendar(c:Context,title:String,start:Instant,end:Instant,location:String="",notes:String="") {
    val i=Intent(Intent.ACTION_INSERT,CalendarContract.Events.CONTENT_URI).putExtra(CalendarContract.Events.TITLE,title).putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME,start.toEpochMilli()).putExtra(CalendarContract.EXTRA_EVENT_END_TIME,end.toEpochMilli()).putExtra(CalendarContract.Events.EVENT_LOCATION,location).putExtra(CalendarContract.Events.DESCRIPTION,notes)
    c.startActivity(i)
}
