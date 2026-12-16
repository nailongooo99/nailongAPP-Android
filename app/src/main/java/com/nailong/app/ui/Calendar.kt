@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
package com.nailong.app.ui
import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.CalendarContract
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.nailong.app.MainViewModel
import com.nailong.app.SystemLinks
import com.nailong.app.domain.*
import java.time.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable fun CalendarPage(d:Data,vm:MainViewModel){
    val c=LocalContext.current
    var date by remember{mutableStateOf(LocalDate.now(d.zone))}
    var edit by remember{mutableStateOf<Event?>(null)};var exam by remember{mutableStateOf<Exam?>(null)};var task by remember{mutableStateOf<Task?>(null)}
    var course by remember{mutableStateOf<Occurrence?>(null)}
    var system by remember{mutableStateOf(false)};var items by remember{mutableStateOf<List<SystemLinks.CalendarItem>>(emptyList())};var filter by remember{mutableStateOf("全部")}
    val permission=rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()){system=it;if(!it)vm.error.value="日历权限未授权，本地日程仍可用"}
    val month=YearMonth.from(date)
    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween){TextButton(onClick={date=date.minusMonths(1)}){Text("上月")};Text(month.toString(),style=MaterialTheme.typography.titleLarge);TextButton(onClick={date=date.plusMonths(1)}){Text("下月")}}
    val first=SchoolRules.monday(month.atDay(1))
    val dates=(0..41).map{first.plusDays(it.toLong())}
    val marked=remember(d,month){Domain.occurrences(d,first.atStartOfDay(d.zone).toInstant(),first.plusDays(42).atStartOfDay(d.zone).toInstant())}
    Row(Modifier.fillMaxWidth()){"一二三四五六日".forEach{Text(it.toString(),Modifier.weight(1f))}}
    dates.chunked(7).forEach{week->Row(Modifier.fillMaxWidth()){week.forEach{day->
        val start=day.atStartOfDay(d.zone).toInstant();val end=day.plusDays(1).atStartOfDay(d.zone).toInstant()
        val has=marked.any{SchoolRules.overlaps(it.start,it.end,start,end)}
        if(day==date)FilledTonalButton(onClick={date=day},modifier=Modifier.weight(1f),contentPadding=PaddingValues(0.dp)){Text(day.dayOfMonth.toString()+if(has)"·"else "")}
        else TextButton(onClick={date=day},modifier=Modifier.weight(1f),contentPadding=PaddingValues(0.dp)){Text(day.dayOfMonth.toString()+if(has)"·"else "",color=if(day.month==month.month)MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant)}
    }}}
    FlowRow(horizontalArrangement=Arrangement.spacedBy(8.dp)){
        Button(onClick={val start=date.atTime(9,0).atZone(d.zone).toInstant();edit=Event(start=iso(start),end=iso(start.plusSeconds(3600)))}){Text("新建日程")}
        OutlinedButton(onClick={date=LocalDate.now(d.zone)}){Text("今天")}
        OutlinedButton(onClick={if(ContextCompat.checkSelfPermission(c,Manifest.permission.READ_CALENDAR)==PackageManager.PERMISSION_GRANTED)system=!system else permission.launch(Manifest.permission.READ_CALENDAR)}){Text("系统日历")}
    }
    Section(date.toString())
    Domain.day(d,date).forEach{o->OccRow(o,d){when{ o.courseID!=null->course=o;o.kind=="考试"->exam=d.exams.find{it.id==o.id};o.kind=="任务"->task=d.tasks.find{it.id==o.id};else->edit=d.events.find{it.id==o.id}}}}
    LaunchedEffect(system,date){if(system)try{items=withContext(Dispatchers.IO){SystemLinks.calendars(c,date.atStartOfDay(d.zone).toInstant(),date.plusDays(1).atStartOfDay(d.zone).toInstant())}}catch(e:Exception){vm.error.value=e.message;items=emptyList()}}
    if(system){
        Section("系统日历","刷新"){vm.run{items=withContext(Dispatchers.IO){SystemLinks.calendars(c,date.atStartOfDay(d.zone).toInstant(),date.plusDays(1).atStartOfDay(d.zone).toInstant())}}}
        Choice("日历筛选",filter,listOf("全部")+items.map{it.calendar}.distinct()){filter=it}
        items.filter{filter=="全部"||it.calendar==filter}.forEach{x->ListItem(headlineContent={Text(x.title)},supportingContent={Text("${x.calendar} · ${local(iso(x.start),d.zone)}")},modifier=Modifier.clickable{guard(vm){c.startActivity(Intent(Intent.ACTION_VIEW,android.content.ContentUris.withAppendedId(CalendarContract.Events.CONTENT_URI,x.id)))}})}
    }
    edit?.let{EventEditor(it,d,vm){edit=null}};exam?.let{ExamEditor(it,d,vm){exam=null}};task?.let{TaskEditor(d,vm,it){task=null}};course?.let{OccurrenceEditor(it,d,vm){course=null}}
}
@Composable fun EventEditor(e:Event,d:Data,vm:MainViewModel,close:()->Unit){
    val c=LocalContext.current
    var x by remember{mutableStateOf(e)};var start by remember{mutableStateOf(local(e.start,d.zone))};var end by remember{mutableStateOf(local(e.end,d.zone))};var remove by remember{mutableStateOf(false)}
    fun value()=x.copy(start=parseLocal(start,d.zone)!!,end=parseLocal(end,d.zone)!!)
    Editor("个人日程",close,{guard(vm){val v=value();vm.change({it.copy(events=it.events.upsert(v){z->z.id})},close)}}){
        Field("标题",x.title,{x=x.copy(title=it)});Field("开始 YYYY-MM-DD HH:mm",start,{start=it});Field("结束",end,{end=it});Toggle("全天",x.allDay){x=x.copy(allDay=it)};Field("地点",x.location,{x=x.copy(location=it)});Field("备注",x.notes,{x=x.copy(notes=it)},true);Toggle("完成",x.done){x=x.copy(done=it)}
        TextButton(onClick={guard(vm){val v=value();SystemLinks.insertCalendar(c,Occurrence(v.id,v.title,Instant.parse(v.start),Instant.parse(v.end),v.location,notes=v.notes,allDay=v.allDay))}}){Text("添加到系统日历")}
        if(d.events.any{it.id==e.id})TextButton(onClick={remove=true}){Text("删除日程")}
    }
    if(remove)Confirm("删除日程","仅删除本地记录，不影响系统日历。",{remove=false}){vm.change({it.copy(events=it.events.filterNot{v->v.id==e.id})},close)}
}
