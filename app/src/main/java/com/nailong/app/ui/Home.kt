package com.nailong.app.ui
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.nailong.app.MainViewModel
import com.nailong.app.domain.*
import java.time.*
import kotlinx.coroutines.delay

@Composable fun Home(d:Data,vm:MainViewModel,go:(String)->Unit){
    var now by remember{mutableStateOf(Instant.now())}
    LaunchedEffect(Unit){while(true){now=Instant.now();delay(1000)}}
    val day=now.atZone(d.zone).toLocalDate()
    Text(day.toString(),style=MaterialTheme.typography.headlineMedium)
    Panel{
        Text(d.active?.name?:"还没有学期",style=MaterialTheme.typography.titleMedium)
        val next=Domain.next(d,now)
        Text(next?.let{"下一节 · ${it.title}"}?:"没有即将开始的课程",style=MaterialTheme.typography.headlineSmall)
        next?.let{Text("${it.start.atZone(d.zone).toLocalDate()} ${fmt(it,d.zone)} · ${it.location}")}
        Button(onClick={go("courses")}){Text("查看课表")}
    }
    Section("今日安排","日程"){go("calendar")}
    val items=Domain.day(d,day)
    if(items.isEmpty())Text("今天暂无安排")else items.forEach{OccRow(it,d){go(if(it.courseID!=null)"courses" else "calendar")}}
    var newTask by remember{mutableStateOf<Task?>(null)}
    Section("今日任务","＋ 新建"){newTask=Task()}
    d.tasks.filter{Domain.today(it,d,now)}.forEach{t->Row(Modifier.fillMaxWidth()){Checkbox(t.status=="已完成",{vm.change{Domain.complete(it,t.id)}});Column(Modifier.weight(1f)){Text(t.title);Text(t.status,style=MaterialTheme.typography.bodySmall)};TextButton(onClick={go("tasks")}){Text("详情")}}}
    TextButton(onClick={go("tasks")}){Text("查看全部任务")}
    newTask?.let{TaskEditor(d,vm,it,{newTask=null})}
    Panel{Text("专注计时",style=MaterialTheme.typography.titleMedium);TimerText(d,vm);Button(onClick={go("focus")}){Text("打开专注")}}
}
@Composable fun TimerText(d:Data,vm:MainViewModel){
    val timer=d.timerSession
    if(timer==null){Text("未开始");return}
    var seconds by remember(timer.id){mutableLongStateOf(0)}
    LaunchedEffect(timer.id){while(true){seconds=Duration.between(Instant.now(),Instant.parse(timer.end)).seconds.coerceAtLeast(0);if(seconds==0L && Instant.now()>=Instant.parse(timer.end)){vm.stop();break};delay(250)}}
    Text("%02d:%02d:%02d".format(seconds/3600,seconds/60%60,seconds%60),style=MaterialTheme.typography.displaySmall)
    Text(timer.title);OutlinedButton(onClick=vm::stop){Text("结束计时")}
}
@Composable fun FocusPage(d:Data,vm:MainViewModel){
    var mode by remember{mutableStateOf("专注")};var minutes by remember{mutableStateOf("25")};var subject by remember{mutableStateOf<String?>(null)}
    Panel{TimerText(d,vm);Choice("计时模式",mode,listOf("课间","专注","考试","自习")){mode=it;minutes=mapOf("课间" to "10","专注" to "25","考试" to "90","自习" to "45").getValue(it)};Field("分钟（1–480）",minutes,{minutes=it});Relation("关联课程",subject,d.subjects.map{it.id to it.name}){subject=it}
        Button(onClick={guard(vm){vm.start(mode,minutes.toInt(),subject)}}){Text(if(d.timerSession==null)"开始" else "结束当前并开始新计时")}}
    Section("专注历史")
    Text("累计 ${d.focus.sumOf{Duration.between(Instant.parse(it.start),Instant.parse(it.end)).seconds}/60} 分钟")
    d.focus.sortedByDescending{it.start}.forEach{Panel{Text(it.title);Text("${local(it.start,d.zone)} · ${Duration.between(Instant.parse(it.start),Instant.parse(it.end)).seconds/60} 分钟")}}
}
