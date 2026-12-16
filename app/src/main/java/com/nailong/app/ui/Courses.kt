@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class,androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
package com.nailong.app.ui

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.nailong.app.MainViewModel
import com.nailong.app.domain.*
import com.nailong.app.data.Exports
import java.time.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable fun Courses(d:Data,vm:MainViewModel){
    val c=LocalContext.current
    var termEdit by remember{mutableStateOf<Semester?>(null)}
    var courseEdit by remember{mutableStateOf<Course?>(null)}
    var subjectEdit by remember{mutableStateOf<Subject?>(null)}
    var occurrence by remember{mutableStateOf<Occurrence?>(null)}
    var extra by remember{mutableStateOf<Course?>(null)}
    var importOpen by remember{mutableStateOf(false)}
    var raw by remember{mutableStateOf("")}
    var preview by remember{mutableStateOf<Data?>(null)}
    var exportKind by remember{mutableStateOf("json")}
    var exportDay by remember{mutableStateOf(LocalDate.now(d.zone))}
    val save=rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")){uri->
        if(uri!=null)vm.run{val current=vm.services.repo.load();val term=current.active?:error("无学期");val kind=exportKind;withContext(Dispatchers.IO){val bytes=when(kind){"csv"->Exports.csv(current,term);"ics"->Exports.ics(current,term);"png"->Exports.weekImage(current,exportDay);else->Domain.schedule(current,term).toByteArray()};vm.services.files.write(uri,bytes)}}
    }
    val pick=rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()){uri->if(uri!=null)vm.run{raw=withContext(Dispatchers.IO){vm.services.files.text(uri)};preview=null}}
    val s=d.active
    var day by remember(s?.id){mutableStateOf(s?.let{val now=LocalDate.now(d.zone);if(SchoolRules.inside(now,Domain.date(it.startDate),Domain.date(it.endDate)))now else Domain.date(it.startDate)}?:LocalDate.now(d.zone))}
    FlowRow(horizontalArrangement=Arrangement.spacedBy(8.dp)){
        Button(onClick={val start=SchoolRules.monday(LocalDate.now(d.zone));termEdit=Semester(name="新学期",startDate=start.toString(),endDate=start.plusDays(139).toString())}){Text("新建学期")}
        OutlinedButton(onClick={importOpen=true;preview=null}){Text("导入 JSON")}
        if(s!=null)OutlinedButton(onClick={termEdit=s}){Text("编辑学期")}
    }
    if(d.semesters.isNotEmpty())Relation("当前学期",d.activeSemesterID,d.semesters.map{it.id to "${it.name} · ${it.startDate}"}){id->vm.change{it.copy(activeSemesterID=id)}}
    if(s!=null){
        Panel{
            Text(s.name,style=MaterialTheme.typography.headlineSmall)
            Text("${s.startDate} — ${s.endDate} · ${Domain.weeks(s)} 周")
            val all=remember(d,s){Domain.termItems(d,s)}
            val conflict=remember(all){all.indices.any{i->i+1<all.size && all[i+1].start<all[i].end}}
            if(conflict)Text("存在重叠课程，请核对",color=MaterialTheme.colorScheme.error)
            FlowRow(horizontalArrangement=Arrangement.spacedBy(6.dp)){listOf("json","csv","ics","png").forEach{k->TextButton(onClick={exportKind=k;exportDay=day;save.launch("nailong-course.$k")}){Text(k.uppercase())}}}
        }
        val monday=SchoolRules.monday(day)
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween){TextButton(onClick={day=day.minusWeeks(1)}){Text("上一周")};Text("第 ${SchoolRules.week(day,Domain.date(s.startDate))} 周");TextButton(onClick={day=day.plusWeeks(1)}){Text("下一周")}}
        TextButton(onClick={day=LocalDate.now(d.zone)}){Text("返回今天")}
        val weekItems=(0..6).map{monday.plusDays(it.toLong())}.associateWith{Domain.day(d,it).filter{o->o.courseID!=null}}
        val count=if(d.theme.days=="seven" || weekItems.entries.any{it.key.dayOfWeek.value>=6 && it.value.isNotEmpty()})7 else 5
        TimetableGrid(d,s,monday,count,weekItems){occurrence=it}
        Section("课程主档","＋ 课次"){courseEdit=Course(semesterID=s.id,weeks=(1..Domain.weeks(s)).toList())}
        d.subjects.filter{it.semesterID==s.id}.forEach{m->
            Panel{Row(Modifier.fillMaxWidth()){Column(Modifier.weight(1f)){Text(m.name,style=MaterialTheme.typography.titleMedium);Text(listOf(m.teacher,m.grade.orEmpty()).filter{it.isNotBlank()}.joinToString(" · "))};TextButton(onClick={subjectEdit=m}){Text("主档")}}
                d.courses.filter{it.subjectID==m.id}.forEach{rule->ListItem(headlineContent={Text("周${rule.weekday} · ${rule.startPeriod}–${rule.endPeriod} 节")},supportingContent={Text(rule.location+" · "+if(rule.extraOnly==true)"仅加课" else rule.weeks.joinToString(","))},modifier=Modifier.clickable{courseEdit=rule});TextButton(onClick={extra=rule}){Text("额外加课")}}
                Text("关联：${d.notes.count{it.subjectID==m.id && it.deleted==null}} 笔记 · ${d.tasks.count{it.subjectID==m.id}} 任务 · ${d.exams.count{it.subjectID==m.id}} 考试")
                d.notes.filter{it.subjectID==m.id && it.deleted==null}.forEach{Text("笔记 · "+it.title)}
                d.tasks.filter{it.subjectID==m.id}.forEach{Text("任务 · "+it.title)}
                d.exams.filter{it.subjectID==m.id}.forEach{Text("考试 · "+it.title)}
            }
        }
    }
    termEdit?.let{SemesterEditor(it,vm,{termEdit=null})}
    courseEdit?.let{CourseEditor(it,d,vm,{courseEdit=null})}
    subjectEdit?.let{m->
        var name by remember(m.id){mutableStateOf(m.name)};var teacher by remember(m.id){mutableStateOf(m.teacher)};var notes by remember(m.id){mutableStateOf(m.notes)};var grade by remember(m.id){mutableStateOf(m.grade.orEmpty())}
        Editor("课程主档",{subjectEdit=null},{vm.change({x->x.copy(courseSubjects=x.subjects.upsert(m.copy(name=name,teacher=teacher,notes=notes,grade=grade)){it.id},courses=x.courses.map{if(it.subjectID==m.id)it.copy(name=name,teacher=teacher)else it})},{subjectEdit=null})}){Field("课程名称",name,{name=it});Field("教师",teacher,{teacher=it});Field("成绩",grade,{grade=it});Field("备注",notes,{notes=it},true)}
    }
    occurrence?.let{o->OccurrenceEditor(o,d,vm){occurrence=null}}
    extra?.let{r->ExtraEditor(r,d,vm){extra=null}}
    if(importOpen)Editor("导入课表 JSON",{importOpen=false},{
        val p=preview
        if(p==null)guard(vm){preview=Domain.parseSchedule(raw)}
        else vm.change({Domain.importSchedule(it,p,true)},{importOpen=false;raw="";preview=null})
    }){
        OutlinedButton(onClick={pick.launch(arrayOf("application/json","text/*","application/octet-stream"))}){Text("选择 JSON 文件")}
        FlowRow{listOf("course-template.json","course-template-with-extras.json","course-template-empty.json").forEachIndexed{i,n->TextButton(onClick={raw=c.assets.open(n).bufferedReader().use{it.readText()};preview=null}){Text("模板 ${i+1}")}}}
        Field("粘贴 JSON",raw,{raw=it;preview=null},true)
        preview?.let{p->Text("预览：${p.active?.name} · ${p.courses.size} 条课次 · ${p.changes.size} 调整 · ${p.extras.size} 加课");Text(if(d.semesters.any{it.name==p.active?.name && it.startDate==p.active?.startDate})"再次点击保存即确认替换同名学期；保留匹配 ID。" else "再次点击保存确认导入。")}
        if(preview==null)Text("先点击保存进行校验和预览，不会立即写入。")
    }
}
@Composable fun SemesterEditor(s:Semester,vm:MainViewModel,close:()->Unit){
    var name by remember{mutableStateOf(s.name)};var start by remember{mutableStateOf(s.startDate)};var end by remember{mutableStateOf(s.endDate)}
    var periods by remember{mutableStateOf(s.periods.joinToString("\n"){it.start+"-"+it.end})};var holidays by remember{mutableStateOf(s.holidays.joinToString("\n"))}
    var remove by remember{mutableStateOf(false)}
    Editor("学期",close,{guard(vm){val p=periods.lines().filter{it.isNotBlank()}.mapIndexed{i,v->val a=v.trim().split("-");require(a.size==2);com.nailong.app.domain.Period(i+1,a[0],a[1])};val term=s.copy(name=name,startDate=start,endDate=end,periods=p,holidays=holidays.lines().map{it.trim()}.filter{it.isNotBlank()});vm.change({it.copy(semesters=it.semesters.upsert(term){x->x.id},activeSemesterID=term.id)},close)}}){
        Field("学期名称",name,{name=it});Field("开始日期 YYYY-MM-DD",start,{start=it});Field("结束日期",end,{end=it});Field("节次（每行 HH:mm-HH:mm）",periods,{periods=it},true);Field("停课日期（每行一个）",holidays,{holidays=it},true)
        if(vm.data.value?.semesters?.any{it.id==s.id}==true)TextButton(onClick={remove=true}){Text("删除学期")}
    }
    if(remove)Confirm("删除学期","删除课次和调整，保留笔记、任务、考试并解除关联。",{remove=false}){
        vm.change({d->val ids=d.courses.filter{it.semesterID==s.id}.map{it.id}.toSet();val masters=d.subjects.filter{it.semesterID==s.id}.map{it.id}.toSet();d.copy(semesters=d.semesters.filterNot{it.id==s.id},activeSemesterID=if(d.activeSemesterID==s.id)d.semesters.firstOrNull{it.id!=s.id}?.id else d.activeSemesterID,courses=d.courses.filterNot{it.id in ids},courseSubjects=d.subjects.filterNot{it.id in masters},changes=d.changes.filterNot{it.courseID in ids},extraLessons=d.extras.filterNot{it.courseID in ids},notes=d.notes.map{it.copy(courseID=it.courseID?.takeUnless{v->v in ids},subjectID=it.subjectID?.takeUnless{v->v in masters})},events=d.events.map{it.copy(courseID=it.courseID?.takeUnless{v->v in ids})},studyTasks=d.tasks.map{it.copy(subjectID=it.subjectID?.takeUnless{v->v in masters})},examRecords=d.exams.map{it.copy(subjectID=it.subjectID?.takeUnless{v->v in masters})})},close)
    }
}
@Composable fun CourseEditor(c:Course,d:Data,vm:MainViewModel,close:()->Unit){
    var x by remember{mutableStateOf(c)};var weekday by remember{mutableStateOf(c.weekday.toString())};var first by remember{mutableStateOf(c.startPeriod.toString())};var last by remember{mutableStateOf(c.endPeriod.toString())};var weeks by remember{mutableStateOf(c.weeks.joinToString(","))};var remove by remember{mutableStateOf(false)}
    Editor("课次规则",close,{guard(vm){val value=x.copy(weekday=weekday.toInt(),startPeriod=first.toInt(),endPeriod=last.toInt(),weeks=if(x.extraOnly==true)emptyList()else weeks.split(",","，"," ").filter{it.isNotBlank()}.map{it.toInt()});vm.change({it.copy(courses=it.courses.upsert(value){v->v.id})},close)}}){
        Field("课程名称",x.name,{x=x.copy(name=it)});Field("教师",x.teacher,{x=x.copy(teacher=it)});Field("地点",x.location,{x=x.copy(location=it)})
        Relation("主档（无则自动归组）",x.subjectID,d.subjects.filter{it.semesterID==c.semesterID}.map{it.id to it.name}){x=x.copy(subjectID=it)}
        Choice("星期",weekday,(1..7).map{it.toString()}){weekday=it};Field("开始节次",first,{first=it});Field("结束节次",last,{last=it})
        Toggle("仅额外加课",x.extraOnly==true){x=x.copy(extraOnly=it)}
        if(x.extraOnly!=true){Field("周次（逗号分隔）",weeks,{weeks=it});FlowRow{listOf("全部","单周","双周").forEach{label->TextButton(onClick={val n=Domain.weeks(d.semesters.first{it.id==c.semesterID});weeks=(1..n).filter{label=="全部" || (it%2==1)==(label=="单周")}.joinToString(",")}){Text(label)}}}}
        Field("颜色 #RRGGBB",x.color,{x=x.copy(color=it)});Field("备注",x.notes,{x=x.copy(notes=it)},true)
        if(d.courses.any{it.id==c.id})TextButton(onClick={remove=true}){Text("删除课次")}
    }
    if(remove)Confirm("删除课次","同时删除关联调课和加课；笔记保留。",{remove=false}){vm.change({v->v.copy(courses=v.courses.filterNot{it.id==c.id},changes=v.changes.filterNot{it.courseID==c.id},extraLessons=v.extras.filterNot{it.courseID==c.id},notes=v.notes.map{if(it.courseID==c.id)it.copy(courseID=null)else it},events=v.events.map{if(it.courseID==c.id)it.copy(courseID=null)else it})},close)}
}
@Composable fun OccurrenceEditor(o:Occurrence,d:Data,vm:MainViewModel,close:()->Unit){
    val c=LocalContext.current
    val rule=d.courses.find{it.id==o.courseID}?:return
    var day by remember{mutableStateOf(o.start.atZone(d.zone).toLocalDate().toString())};var first by remember{mutableStateOf(o.first.toString())};var last by remember{mutableStateOf(o.last.toString())};var room by remember{mutableStateOf(o.location)};var cancelled by remember{mutableStateOf(false)}
    Editor(o.title,close,{guard(vm){val p=first.toInt();val q=last.toInt();vm.change({v->
        if(o.extraID!=null)v.copy(extraLessons=v.extras.map{if(it.id==o.extraID)it.copy(date=day,startPeriod=p,endPeriod=q,location=room)else it})
        else {val original=o.originalDate?:error("无原课次");val old=v.changes.find{it.courseID==rule.id && it.originalDate==original};val change=Change(id=old?.id?:uid(),courseID=rule.id,originalDate=original,cancelled=cancelled,newDate=day,startPeriod=p,endPeriod=q,location=room);v.copy(changes=v.changes.upsert(change){it.id})}
    },close)}}){
        Field("日期",day,{day=it});Field("开始节次",first,{first=it});Field("结束节次",last,{last=it});Field("地点",room,{room=it})
        if(o.extraID==null)Toggle("停课",cancelled){cancelled=it}
        TextButton(onClick={guard(vm){com.nailong.app.SystemLinks.insertCalendar(c,o)}}){Text("添加到系统日历")}
        TextButton(onClick={vm.change({v->if(o.extraID!=null)v.copy(extraLessons=v.extras.filterNot{it.id==o.extraID})else v.copy(changes=v.changes.filterNot{it.courseID==rule.id && it.originalDate==o.originalDate})},close)}){Text(if(o.extraID!=null)"删除加课" else "撤销调课")}
    }
}
@Composable fun ExtraEditor(rule:Course,d:Data,vm:MainViewModel,close:()->Unit){
    var day by remember{mutableStateOf(LocalDate.now(d.zone).toString())};var first by remember{mutableStateOf(rule.startPeriod.toString())};var last by remember{mutableStateOf(rule.endPeriod.toString())};var room by remember{mutableStateOf(rule.location)}
    Editor("独立加课",close,{guard(vm){val x=Extra(courseID=rule.id,date=day,startPeriod=first.toInt(),endPeriod=last.toInt(),location=room);vm.change({it.copy(extraLessons=it.extras+x)},close)}}){Field("日期",day,{day=it});Field("开始节次",first,{first=it});Field("结束节次",last,{last=it});Field("地点",room,{room=it})}
}
