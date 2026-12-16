@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
package com.nailong.app.ui
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.nailong.app.MainViewModel
import com.nailong.app.domain.*
import java.time.*

@Composable fun Tasks(d:Data,vm:MainViewModel){
    var filter by remember(d.settings.defaultTaskFilter){mutableStateOf(d.settings.defaultTaskFilter?:"全部")}
    var list by remember{mutableStateOf<String?>(null)};var unfiled by remember{mutableStateOf(false)}
    var query by remember{mutableStateOf("")};var edit by remember{mutableStateOf<Task?>(null)};var manage by remember{mutableStateOf(false)}
    FlowRow(horizontalArrangement=Arrangement.spacedBy(8.dp)){Button(onClick={edit=Task(listID=list)}){Text("新建任务")};OutlinedButton(onClick={manage=true}){Text("管理清单")}}
    Choice("状态",filter,listOf("全部","未完成","已关闭")){filter=it}
    Relation("清单（无 = 全部）",list,d.lists.map{it.id to it.name}){list=it;unfiled=false}
    Toggle("仅未分类",unfiled){unfiled=it;if(it)list=null}
    Field("搜索任务",query,{query=it})
    val items=d.tasks.filter{t->(list==null || t.listID==list) && (!unfiled || t.listID==null) && (filter=="全部" || (filter=="已关闭")==SchoolRules.closed(t.status)) && (t.title+" "+t.details+" "+t.project).contains(query,true)}
    if(items.isEmpty())Text("暂无任务")
    items.sortedWith(compareBy({SchoolRules.closed(it.status)},{it.due?:"9999"},{it.title})).forEach{t->Panel{Row(Modifier.fillMaxWidth()){Checkbox(t.status=="已完成",{vm.change{Domain.complete(it,t.id)}});Column(Modifier.weight(1f).clickable{edit=t}){Text(t.title,style=MaterialTheme.typography.titleMedium);Text("${t.status} · ${t.priority}优先级");t.due?.let{Text("截止 ${local(it,d.zone)}")};Text(t.subtasks.count{it.done}.toString()+"/"+t.subtasks.size+" 子任务")};TextButton(onClick={edit=t}){Text("编辑")}}}}
    edit?.let{TaskEditor(d,vm,it){edit=null}}
    if(manage)ListManager(d,vm){manage=false}
}
@Composable fun ListManager(d:Data,vm:MainViewModel,close:()->Unit){
    var selected by remember{mutableStateOf<String?>(null)};var name by remember{mutableStateOf("")};var delete by remember{mutableStateOf(false)}
    Editor("任务清单",close,{val value=TaskList(selected?:uid(),name.trim());vm.change({it.copy(taskListRecords=it.lists.upsert(value){x->x.id})},{name="";selected=null})}){
        d.lists.forEach{l->ListItem(headlineContent={Text(l.name)},supportingContent={Text("${d.tasks.count{it.listID==l.id}} 项任务")},modifier=Modifier.clickable{selected=l.id;name=l.name})}
        Field(if(selected==null)"新清单名称" else "重命名",name,{name=it})
        TextButton(onClick={selected=null;name=""}){Text("新建模式")}
        if(selected!=null)TextButton(onClick={delete=true}){Text("删除所选清单")}
    }
    if(delete)Confirm("删除清单","任务移至未分类，附件不删除。",{delete=false}){val id=selected;vm.change({v->v.copy(taskListRecords=v.lists.filterNot{it.id==id},studyTasks=v.tasks.map{if(it.listID==id)it.copy(listID=null)else it})},{delete=false;selected=null;name=""})}
}
@Composable fun TaskEditor(d:Data,vm:MainViewModel,t:Task,close:()->Unit){
    var x by remember(t.id){mutableStateOf(t)};var due by remember{mutableStateOf(local(t.due,d.zone))};var plan by remember{mutableStateOf(local(t.plannedStart,d.zone))};var duration by remember{mutableStateOf(t.plannedMinutes.toString())}
    var reminders by remember{mutableStateOf(t.reminders.joinToString("\n"){local(it,d.zone)})};var links by remember{mutableStateOf(t.links.joinToString("\n"))};var sub by remember{mutableStateOf("")};var remove by remember{mutableStateOf(false)}
    val persisted=d.tasks.find{it.id==t.id}
    Editor("任务详情",close,{guard(vm){
        val current=persisted
        val value=x.copy(due=parseLocal(due,d.zone),plannedStart=parseLocal(plan,d.zone),plannedMinutes=duration.toInt(),reminders=reminders.lines().filter{it.isNotBlank()}.map{parseLocal(it,d.zone)!!},links=links.lines().map{it.trim()}.filter{it.isNotBlank()},attachments=current?.attachments?:x.attachments,modified=nowIso())
        vm.change({v->val before=v.tasks.find{it.id==value.id};if(value.status=="已完成" && before?.status!="已完成")Domain.complete(v.copy(studyTasks=v.tasks.upsert(value.copy(status="待处理")){it.id}),value.id)else v.copy(studyTasks=v.tasks.upsert(value){it.id})},close)
    }}){
        Field("标题",x.title,{x=x.copy(title=it)});Field("详情",x.details,{x=x.copy(details=it)},true)
        Relation("清单",x.listID,d.lists.map{it.id to it.name}){x=x.copy(listID=it)}
        Choice("优先级",x.priority,listOf("无","低","中","高")){x=x.copy(priority=it)}
        Choice("状态",x.status,listOf("待处理","进行中","已完成","已取消")){x=x.copy(status=it)}
        Field("截止 YYYY-MM-DD HH:mm（可空）",due,{due=it});Field("计划开始（可空）",plan,{plan=it});Field("计划分钟",duration,{duration=it})
        Choice("重复",x.repetition,listOf("不重复","每天","每周","每月")){x=x.copy(repetition=it)}
        Field("项目",x.project,{x=x.copy(project=it)})
        Relation("课程",x.subjectID,d.subjects.map{it.id to it.name}){x=x.copy(subjectID=it)}
        Relation("笔记",x.noteID,d.notes.filter{it.deleted==null}.map{it.id to it.title}){x=x.copy(noteID=it)}
        Relation("考试",x.examID,d.exams.map{it.id to it.title}){x=x.copy(examID=it)}
        Text("提醒默认关闭；每行一个日期时间，最多 16 个。")
        Field("提醒 YYYY-MM-DD HH:mm",reminders,{reminders=it},true)
        x.subtasks.forEach{s->Row{Checkbox(s.done,{done->x=x.copy(subtasks=x.subtasks.map{if(it.id==s.id)it.copy(done=done)else it})});Text(s.title,Modifier.weight(1f));TextButton(onClick={x=x.copy(subtasks=x.subtasks.filterNot{it.id==s.id})}){Text("删除")}}}
        Field("新子任务",sub,{sub=it});TextButton(onClick={if(sub.isNotBlank()){x=x.copy(subtasks=x.subtasks+Subtask(title=sub));sub=""}}){Text("添加子任务")}
        Field("网页链接（每行一个）",links,{links=it},true)
        if(persisted!=null){Attachments(persisted.attachments,vm,taskID=t.id);TextButton(onClick={remove=true}){Text("删除任务")}}else Text("保存任务后可添加附件。")
    }
    if(remove)Confirm("删除任务","删除任务记录，历史引用的附件不会自动清理。",{remove=false}){vm.change({it.copy(studyTasks=it.tasks.filterNot{v->v.id==t.id})},close)}
}
@Composable fun Exams(d:Data,vm:MainViewModel){
    var edit by remember{mutableStateOf<Exam?>(null)}
    Button(onClick={edit=Exam()}){Text("新建考试")}
    d.exams.sortedBy{it.start}.forEach{e->Panel{Text(e.title,style=MaterialTheme.typography.titleMedium);Text("${local(e.start,d.zone)} · ${e.location}");Text(if(e.completed)"已完成 · ${e.grade}" else "待考试");TextButton(onClick={edit=e}){Text("详情")}}}
    edit?.let{ExamEditor(it,d,vm){edit=null}}
}
@Composable fun ExamEditor(e:Exam,d:Data,vm:MainViewModel,close:()->Unit){
    var x by remember{mutableStateOf(e)};var start by remember{mutableStateOf(local(e.start,d.zone))};var end by remember{mutableStateOf(local(e.end,d.zone))};var remove by remember{mutableStateOf(false)}
    Editor("考试",close,{guard(vm){val v=x.copy(start=parseLocal(start,d.zone)!!,end=parseLocal(end,d.zone)!!);vm.change({it.copy(examRecords=it.exams.upsert(v){z->z.id})},close)}}){Field("考试名称",x.title,{x=x.copy(title=it)});Field("开始 YYYY-MM-DD HH:mm",start,{start=it});Field("结束",end,{end=it});Field("地点",x.location,{x=x.copy(location=it)});Field("成绩",x.grade,{x=x.copy(grade=it)});Field("备注",x.notes,{x=x.copy(notes=it)},true);Toggle("全天",x.allDay==true){x=x.copy(allDay=it)};Toggle("已完成",x.completed){x=x.copy(completed=it)};Relation("课程",x.subjectID,d.subjects.map{it.id to it.name}){x=x.copy(subjectID=it)};if(d.exams.any{it.id==e.id})TextButton(onClick={remove=true}){Text("删除考试")}}
    if(remove)Confirm("删除考试","任务保留，考试关联解除。",{remove=false}){vm.change({it.copy(examRecords=it.exams.filterNot{v->v.id==e.id},studyTasks=it.tasks.map{t->if(t.examID==e.id)t.copy(examID=null)else t})},close)}
}
@Composable fun Attachments(items:List<Attachment>,vm:MainViewModel,noteID:String?=null,taskID:String?=null){
    val c=LocalContext.current
    val documents=rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()){uris->if(uris.isNotEmpty())vm.importAttachments(uris,noteID,taskID)}
    val media=rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(20)){uris->if(uris.isNotEmpty())vm.importAttachments(uris,noteID,taskID)}
    var menu by remember{mutableStateOf(false)}
    Box{OutlinedButton(onClick={menu=true}){Text("添加文件")};DropdownMenu(menu,{menu=false}){DropdownMenuItem(text={Text("图片与视频")},onClick={menu=false;media.launch(androidx.activity.result.PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo))});DropdownMenuItem(text={Text("文件")},onClick={menu=false;documents.launch(arrayOf("*/*"))})}}
    items.forEach{a->
        Text("${a.name} · ${a.byteCount/1024} KB")
        Row{
            TextButton(onClick={vm.run{val uri=kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO){vm.services.files.shareFile(a)};val type=android.webkit.MimeTypeMap.getSingleton().getMimeTypeFromExtension(a.name.substringAfterLast('.',"").lowercase())?:"application/octet-stream";c.startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(uri,type).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))}}){Text("预览")}
            TextButton(onClick={vm.run{val uri=kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO){vm.services.files.shareFile(a)};c.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("application/octet-stream").putExtra(Intent.EXTRA_STREAM,uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION),"导出附件"))}}){Text("导出")}
            TextButton(onClick={vm.change{d->if(noteID!=null)d.copy(notes=d.notes.map{if(it.id==noteID)it.copy(attachments=it.attachments.filterNot{v->v.id==a.id})else it})else d.copy(studyTasks=d.tasks.map{if(it.id==taskID)it.copy(attachments=it.attachments.filterNot{v->v.id==a.id})else it})}}){Text("移除")}
        }
    }
}
