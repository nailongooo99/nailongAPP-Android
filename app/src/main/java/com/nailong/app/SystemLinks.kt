package com.nailong.app

import android.Manifest
import android.app.*
import android.appwidget.*
import android.content.*
import android.content.pm.PackageManager
import android.net.Uri
import android.os.*
import android.provider.CalendarContract
import android.service.quicksettings.TileService
import android.view.View
import android.widget.RemoteViews
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.nailong.app.domain.*
import kotlinx.coroutines.*
import java.time.*

object SystemLinks {
    fun channels(c:Context){
        val nm=c.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel("reminders","课程与任务提醒",NotificationManager.IMPORTANCE_DEFAULT))
        nm.createNotificationChannel(NotificationChannel("focus","学习计时",NotificationManager.IMPORTANCE_LOW))
    }
    fun route(c:Context,route:String)=Intent(c,MainActivity::class.java).setAction(Intent.ACTION_VIEW).putExtra("route",route).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
    fun open(c:Context,destination:String)=PendingIntent.getActivity(c,destination.hashCode(),route(c,destination),PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    fun canNotify(c:Context)=ContextCompat.checkSelfPermission(c,Manifest.permission.POST_NOTIFICATIONS)==PackageManager.PERMISSION_GRANTED
    private fun alarm(c:Context,key:String,create:Boolean):PendingIntent?{
        val intent=Intent(c,AlarmReceiver::class.java).setData(Uri.parse("nailong://alarm/"+Uri.encode(key))).putExtra("key",key)
        return PendingIntent.getBroadcast(c,0,intent,PendingIntent.FLAG_IMMUTABLE or (if(create)PendingIntent.FLAG_UPDATE_CURRENT else PendingIntent.FLAG_NO_CREATE))
    }
    @Synchronized
    @android.annotation.SuppressLint("MissingPermission") // guarded by canNotify and canScheduleExactAlarms
    fun refresh(c:Context,d:Data){
        val am=c.getSystemService(AlarmManager::class.java);val nm=c.getSystemService(NotificationManager::class.java)
        val prefs=c.getSharedPreferences("alarms",0)
        prefs.getStringSet("keys",emptySet()).orEmpty().forEach{alarm(c,it,false)?.let{p->am.cancel(p);p.cancel()}}
        val keys=mutableSetOf<String>();val now=Instant.now()
        fun set(key:String,whenAt:Instant){
            if(whenAt<=now)return
            val p=alarm(c,key,true)?:return
            try{
                if(am.canScheduleExactAlarms())am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,whenAt.toEpochMilli(),p)
                else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,whenAt.toEpochMilli(),p)
            }catch(_:SecurityException){am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,whenAt.toEpochMilli(),p)}
            keys+=key
        }
        if(d.settings.reminders && canNotify(c)){
            Domain.occurrences(d,now,now.plusSeconds(30L*86400),false).take(60).forEach{set("course:"+it.id,it.start.minusSeconds(d.settings.reminderMinutes*60L))}
        }
        if(canNotify(c))d.tasks.filterNot{SchoolRules.closed(it.status)}.flatMap{t->t.reminders.map{t.id to Instant.parse(it)}}.filter{it.second>now}.sortedBy{it.second}.take(100).forEach{set("task:"+it.first+":"+it.second,it.second)}
        val timer=d.timerSession
        if(timer!=null && Instant.parse(timer.end)>now){
            set("timer:"+timer.id,Instant.parse(timer.end))
            if(canNotify(c)){
                val title=if(d.settings.appLock || d.settings.widgetPrivate)"学习计时" else timer.title
                val n=NotificationCompat.Builder(c,"focus").setSmallIcon(R.drawable.ic_focus).setContentTitle(title).setContentText("计时进行中").setWhen(Instant.parse(timer.end).toEpochMilli()).setUsesChronometer(true).setChronometerCountDown(true).setOngoing(true).setVisibility(NotificationCompat.VISIBILITY_PRIVATE).setContentIntent(open(c,"focus")).build()
                nm.notify(100,n)
            }
        }else nm.cancel(100)
        prefs.edit().putStringSet("keys",keys).apply()
        val mgr=AppWidgetManager.getInstance(c);PlanWidget.render(c,mgr,mgr.getAppWidgetIds(ComponentName(c,PlanWidget::class.java)),d)
    }
    @android.annotation.SuppressLint("MissingPermission") // guarded by canNotify
    fun notify(c:Context,key:String){
        if(!canNotify(c))return
        val timer=key.startsWith("timer:")
        val title=if(timer)"学习计时已结束" else if(key.startsWith("task:"))"任务提醒" else "课程即将开始"
        c.getSystemService(NotificationManager::class.java).notify(key.hashCode(),NotificationCompat.Builder(c,"reminders").setSmallIcon(R.drawable.ic_focus).setContentTitle(title).setContentText("打开 nailong 查看详情").setContentIntent(open(c,if(timer)"focus" else if(key.startsWith("task:"))"tasks" else "courses")).setAutoCancel(true).setVisibility(NotificationCompat.VISIBILITY_PRIVATE).build())
    }
    fun insertCalendar(c:Context,o:Occurrence){
        val intent=Intent(Intent.ACTION_INSERT,CalendarContract.Events.CONTENT_URI).putExtra(CalendarContract.Events.TITLE,o.title).putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME,o.start.toEpochMilli()).putExtra(CalendarContract.EXTRA_EVENT_END_TIME,o.end.toEpochMilli()).putExtra(CalendarContract.EXTRA_EVENT_ALL_DAY,o.allDay).putExtra(CalendarContract.Events.EVENT_LOCATION,o.location).putExtra(CalendarContract.Events.DESCRIPTION,o.notes)
        c.startActivity(intent)
    }
    data class CalendarItem(val id:Long,val title:String,val start:Instant,val end:Instant,val calendar:String)
    fun calendars(c:Context,from:Instant,to:Instant):List<CalendarItem>{
        require(ContextCompat.checkSelfPermission(c,Manifest.permission.READ_CALENDAR)==PackageManager.PERMISSION_GRANTED){"日历权限未授权"}
        val builder=CalendarContract.Instances.CONTENT_URI.buildUpon()
        ContentUris.appendId(builder,from.toEpochMilli());ContentUris.appendId(builder,to.toEpochMilli())
        val columns=arrayOf(CalendarContract.Instances.EVENT_ID,CalendarContract.Instances.TITLE,CalendarContract.Instances.BEGIN,CalendarContract.Instances.END,CalendarContract.Instances.CALENDAR_DISPLAY_NAME)
        return buildList{
            c.contentResolver.query(builder.build(),columns,null,null,CalendarContract.Instances.BEGIN+" ASC")?.use{cur->while(cur.moveToNext() && size<1000)add(CalendarItem(cur.getLong(0),cur.getString(1)?:"无标题",Instant.ofEpochMilli(cur.getLong(2)),Instant.ofEpochMilli(cur.getLong(3)),cur.getString(4)?:"日历"))}
        }
    }
}
class AlarmReceiver:BroadcastReceiver(){
    override fun onReceive(c:Context,intent:Intent){
        val key=intent.getStringExtra("key")?:return;val pending=goAsync()
        CoroutineScope(Dispatchers.IO).launch{
            try{
                val repo=(c.applicationContext as NailongApp).repo
                val d=repo.load()
                val valid=when{
                    key.startsWith("timer:")->d.timerSession?.let{key=="timer:"+it.id && Instant.parse(it.end)<=Instant.now()}==true
                    key.startsWith("task:")->d.tasks.any{t->!SchoolRules.closed(t.status) && t.reminders.any{key=="task:"+t.id+":"+Instant.parse(it)}}
                    else->d.settings.reminders && Domain.occurrences(d,Instant.now().minusSeconds(7200),Instant.now().plusSeconds(86400),false).any{key=="course:"+it.id}
                }
                if(valid){
                    if(key.startsWith("timer:"))SystemLinks.refresh(c,repo.change{Domain.stop(it)})
                    SystemLinks.notify(c,key)
                }
            }catch(e:Exception){android.util.Log.e("nailong","Alarm handling failed",e)}finally{pending.finish()}
        }
    }
}
class RefreshReceiver:BroadcastReceiver(){
    override fun onReceive(c:Context,intent:Intent){
        val p=goAsync();CoroutineScope(Dispatchers.IO).launch{
            try{val repo=(c.applicationContext as NailongApp).repo;var d=repo.load();if(d.timerSession?.end?.let{Instant.parse(it)<=Instant.now()}==true)d=repo.change{Domain.stop(it)};SystemLinks.refresh(c,d)}catch(e:Exception){android.util.Log.e("nailong","Refresh failed",e)}finally{p.finish()}
        }
    }
}
class PlanWidget:AppWidgetProvider(){
    override fun onUpdate(c:Context,m:AppWidgetManager,ids:IntArray){
        val p=goAsync();CoroutineScope(Dispatchers.IO).launch{try{render(c,m,ids,(c.applicationContext as NailongApp).repo.load())}catch(e:Exception){android.util.Log.e("nailong","Refresh failed",e)}finally{p.finish()}}
    }
    companion object{
        fun render(c:Context,m:AppWidgetManager,ids:IntArray,d:Data){
            val hidden=d.settings.appLock || d.settings.widgetPrivate
            val day=LocalDate.now(d.zone)
            val text=if(hidden)"内容已隐藏 · 点击打开" else buildString{
                Domain.next(d)?.let{append("下一节 ${it.title}\n${it.start.atZone(d.zone).toLocalTime()} ${it.location}\n")}
                val items=Domain.day(d,day)
                append("今日 ${items.size} 项安排")
                d.active?.let{append(" · 第 ${SchoolRules.week(day,Domain.date(it.startDate)).coerceAtLeast(1)} 周")}
            }
            ids.forEach{id->
                val v=RemoteViews(c.packageName,R.layout.plan_widget)
                v.setTextViewText(R.id.widget_text,text)
                v.setOnClickPendingIntent(R.id.widget_root,SystemLinks.open(c,"home"))
                val remaining=d.timerSession?.end?.let{Instant.parse(it).toEpochMilli()-System.currentTimeMillis()}?:0
                v.setViewVisibility(R.id.widget_timer,if(remaining>0 && !hidden)View.VISIBLE else View.GONE)
                if(remaining>0 && !hidden){v.setChronometer(R.id.widget_timer,SystemClock.elapsedRealtime()+remaining,null,true);v.setChronometerCountDown(R.id.widget_timer,true)}
                m.updateAppWidget(id,v)
            }
        }
    }
}
class FocusTile:TileService(){
    override fun onClick(){
        super.onClick()
        val intent=SystemLinks.route(this,"focus")
        if(Build.VERSION.SDK_INT>=34)startActivityAndCollapse(PendingIntent.getActivity(this,41,intent,PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
        else { @Suppress("DEPRECATION") startActivityAndCollapse(intent) }
    }
}
