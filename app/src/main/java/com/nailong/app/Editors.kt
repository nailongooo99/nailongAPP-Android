package com.nailong.app

import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.text.style.TextAlign
import com.itos.coui.button.Button
import com.itos.coui.button.CouiButtonStyle
import com.itos.coui.dialog.CouiDialogAction
import com.itos.coui.dialog.Dialog
import com.itos.coui.layout.Group
import com.itos.coui.layout.Item
import com.itos.coui.layout.Divider
import com.itos.coui.text.Text
import com.itos.coui.text.CouiTextKind
import com.itos.coui.textfield.TextField
import com.itos.coui.theme.CouiTheme
import org.json.JSONObject
import org.json.JSONArray
import java.time.*
import java.time.format.DateTimeFormatter

@Composable internal fun Label(text:String,kind:CouiTextKind=CouiTextKind.ItemTitle,modifier:Modifier=Modifier) = Text(modifier=modifier,text=text,kind=kind,textAlign=TextAlign.Start)
@Composable internal fun Action(text:String,modifier:Modifier=Modifier,primary:Boolean=false,enabled:Boolean=true,click:()->Unit) {
    Button(modifier=modifier,onClick=click,enabled=enabled,style=if(primary)CouiButtonStyle.Primary else CouiButtonStyle.Secondary){Text(text=text,kind=CouiTextKind.Button,color=if(primary)CouiTheme.colorScheme.onAccent else CouiTheme.colorScheme.onSurface)}
}
@Composable internal fun Line(title:String,summary:String="",click:(()->Unit)?=null,trailing:@Composable ()->Unit={}) {
    Item(onClick=click,title={Label(title)},summary=if(summary.isBlank())null else {{Label(summary,CouiTextKind.ItemSummary)}},trailing=trailing)
}
@Composable internal fun Field(title:String,value:String,onValue:(String)->Unit,multi:Boolean=false) {
    Column(Modifier.fillMaxWidth().padding(horizontal=20.dp,vertical=5.dp)){Label(title,CouiTextKind.GroupTitle);TextField(modifier=Modifier.fillMaxWidth(),value=value,onValueChange=onValue,placeholder=title,minLines=if(multi)3 else 1,maxLines=if(multi)12 else 1)}
}
@Composable internal fun Choice(title:String,value:String,choices:List<Pair<String,String>>,update:(String)->Unit) {
    var open by remember{mutableStateOf(false)}
    Line(title,choices.firstOrNull{it.first==value}?.second?:value,click={open=true})
    if(open)Dialog(onDismissRequest={open=false},title=title,confirmAction=CouiDialogAction("关闭",{open=false})){
        choices.forEach{(k,v)->Line((if(k==value)"✓  " else "")+v,click={update(k);open=false})}
    }
}
internal data class Editor(val table:String,val row:JSONObject)
internal data class Spec(val key:String,val title:String,val type:String="text",val choices:List<String> = emptyList())
internal fun spec(k:String,t:String,type:String="text",vararg c:String)=Spec(k,t,type,c.toList())
internal val names=mapOf("semesters" to "学期","courses" to "课次规则","courseSubjects" to "课程主档","changes" to "调课或停课","extraLessons" to "额外加课","events" to "日程","notes" to "笔记","folders" to "文件夹","studyTasks" to "任务","taskListRecords" to "任务清单","examRecords" to "考试","focusRecords" to "专注记录")
internal fun fields(table:String):List<Spec> = when(table){
    "semesters"->listOf(spec("name","学期名称"),spec("startDate","开始日期 YYYY-MM-DD"),spec("endDate","结束日期 YYYY-MM-DD"),spec("holidays","停课日期（逗号分隔）","list"),spec("periods","节次（每行 08:00-08:45）","periods"))
    "courses"->listOf(spec("name","课程名称"),spec("teacher","教师"),spec("location","教室"),spec("weekday","星期（1–7）","int"),spec("startPeriod","开始节次","int"),spec("endPeriod","结束节次","int"),spec("weeks","周次（逗号或区间）","weeks"),spec("extraOnly","仅额外加课","bool"),spec("subjectID","课程主档","ref:courseSubjects"),spec("color","课程颜色 #RRGGBB"),spec("notes","备注","multi"))
    "courseSubjects"->listOf(spec("name","课程名称"),spec("teacher","教师"),spec("grade","成绩"),spec("color","颜色 #RRGGBB"),spec("notes","课程备注","multi"))
    "changes"->listOf(spec("courseID","课程规则","ref:courses"),spec("originalDate","原课次日期 YYYY-MM-DD"),spec("cancelled","停课","bool"),spec("newDate","调整日期 YYYY-MM-DD"),spec("startPeriod","开始节次","int"),spec("endPeriod","结束节次","int"),spec("location","教室"))
    "extraLessons"->listOf(spec("courseID","课程规则","ref:courses"),spec("date","加课日期 YYYY-MM-DD"),spec("startPeriod","开始节次","int"),spec("endPeriod","结束节次","int"),spec("location","教室"))
    "events","examRecords"->listOf(spec("title","标题"),spec("start","开始日期时间","date"),spec("end","结束日期时间","date"),spec("allDay","全天","bool"),spec("location","地点"),spec("notes","备注","multi"))+if(table=="examRecords")listOf(spec("subjectID","课程","ref:courseSubjects"),spec("completed","考试已结束","bool"),spec("grade","成绩"))else listOf(spec("kind","类型","choice","个人日程","活动","约会"),spec("done","完成","bool"))
    "studyTasks"->listOf(spec("title","任务标题"),spec("details","详情","multi"),spec("listID","清单","ref:taskListRecords"),spec("due","截止日期时间（可空）","date"),spec("plannedStart","计划日期时间（可空）","date"),spec("plannedMinutes","计划分钟","int"),spec("priority","优先级","choice","无","低","中","高"),spec("status","状态","choice","待处理","进行中","已完成","已取消"),spec("repetition","重复","choice","不重复","每天","每周","每月"),spec("subtasks","子任务（每行一项；✓ 表示完成）","subtasks"),spec("reminders","提醒（每行 YYYY-MM-DD HH:mm）","dates"),spec("subjectID","课程","ref:courseSubjects"),spec("noteID","笔记","ref:notes"),spec("examID","考试","ref:examRecords"),spec("project","项目"),spec("links","网页链接（每行一条）","lines"))
    "notes"->listOf(spec("title","标题"),spec("body","Markdown 正文","multi"),spec("folderID","文件夹","ref:folders"),spec("subjectID","课程","ref:courseSubjects"),spec("tags","标签（逗号分隔）","list"),spec("pinned","置顶","bool"),spec("favorite","收藏","bool"))
    "folders"->listOf(spec("name","文件夹名称"),spec("parentID","父文件夹","ref:folders"))
    else->listOf(spec("name","名称"))
}
internal fun displayDate(i:Instant?,z:ZoneId)=i?.atZone(z)?.format(DateTimeFormatter.ofPattern("uuuu-MM-dd HH:mm"))?:""
internal fun parseDate(s:String,z:ZoneId)=if(s.isBlank())null else runCatching{Instant.parse(s)}.getOrElse{LocalDateTime.parse(s.replace(' ','T')).atZone(z).toInstant()}
internal fun fieldValue(r:JSONObject,f:Spec,z:ZoneId):String=when(f.type){
    "date"->displayDate(r.instant(f.key),z)
    "dates"->r.strs(f.key).joinToString("\n"){displayDate(Instant.parse(it),z)}
    "list","weeks"->r.optJSONArray(f.key)?.let{a->(0 until a.length()).joinToString(","){a.get(it).toString()}}?:""
    "lines"->r.strs(f.key).joinToString("\n")
    "periods"->r.arr(f.key).joinToString("\n"){it.str("start")+"-"+it.str("end")}
    "subtasks"->r.arr(f.key).joinToString("\n"){(if(it.optBoolean("done"))"✓ " else "")+it.named()}
    "bool"->r.optBoolean(f.key).toString()
    else->r.str(f.key)
}
internal fun newRow(table:String,d:JSONObject):JSONObject {
    val now=Instant.now();val day=now.atZone(d.zone()).toLocalDate(); val t=d.activeTerm()
    return json("id" to uid()).apply{
        when(table){
            "semesters"->{put("name","新学期");put("startDate",day.toString());put("endDate",day.plusDays(139).toString());setRows("periods",listOf("08:00-08:45","08:55-09:40","10:00-10:45","10:55-11:40","14:00-14:45","14:55-15:40","16:00-16:45","16:55-17:40","19:00-19:45","19:55-20:40").mapIndexed{i,s->json("number" to i+1,"start" to s.substringBefore('-'),"end" to s.substringAfter('-'))})}
            "courses","courseSubjects"->{require(t!=null){"请先创建学期"};put("semesterID",t.id());put("color","#6F83BC");if(table=="courses"){put("weekday",1);put("startPeriod",1);put("endPeriod",minOf(2,t.arr("periods").size));put("weeks",JSONArray(listOf(1)))}}
            "changes","extraLessons"->{val c=d.arr("courses").firstOrNull{it.str("semesterID")==t?.id()}?:error("请先添加课程");put("courseID",c.id());put("startPeriod",c.getInt("startPeriod"));put("endPeriod",c.getInt("endPeriod"));put("location",c.str("location"));put(if(table=="changes")"originalDate" else "date", t!!.str("startDate"));put("newDate",t.str("startDate"))}
            "events","examRecords"->{put("start",now.toString());put("end",now.plusSeconds(3600).toString());put("kind","个人日程");put("color","#348F80")}
            "studyTasks"->{put("plannedMinutes",30);put("priority","无");put("status","待处理");put("repetition","不重复");put("modified",now.toString())}
            "notes"->{put("created",now.toString());put("modified",now.toString());put("attachments",JSONArray());put("body","")}
        }
    }
}
@Composable internal fun EditPage(editor:Editor,d:JSONObject,save:(JSONObject)->Unit,delete:()->Unit,attach:()->Unit,extras:@Composable (JSONObject)->Unit,close:()->Unit) {
    val old=editor.row;val table=editor.table;val specs=fields(table); val values=remember(old.id()){mutableStateMapOf<String,String>().apply{specs.forEach{put(it.key,fieldValue(old,it,d.zone()))}}}
    var error by remember{mutableStateOf("")};var confirm by remember{mutableStateOf(false)}
    var preview by remember{mutableStateOf(false)};var find by remember{mutableStateOf("")};var replacement by remember{mutableStateOf("")};var restoredRevision by remember{mutableStateOf<JSONObject?>(null)};val undo=remember{mutableStateListOf<String>()};val redo=remember{mutableStateListOf<String>()}
    val exists=d.arr(table).any{it.id()==old.id()}
    LaunchedEffect(old.str("modified")){if(table=="notes"&&restoredRevision==null){specs.forEach{if(it.key=="body")values[it.key]=fieldValue(old,it,d.zone())}}}
    fun set(k:String,v:String){if(k=="body"){undo.add(values[k]?:"");if(undo.size>100)undo.removeAt(0);redo.clear()};values[k]=v}
    fun result():JSONObject {
        val out=old.copyJson()
        for(f in specs){
            val v=values[f.key]?:""
            when(f.type){
                "date"->out.put(f.key,parseDate(v,d.zone())?.toString()?:JSONObject.NULL)
                "dates"->out.put(f.key,JSONArray(v.lines().filter{it.isNotBlank()}.map{parseDate(it.trim(),d.zone())!!.toString()}))
                "list"->out.put(f.key,JSONArray(v.split(',', '，').map{it.trim()}.filter{it.isNotEmpty()}.distinct()))
                "lines"->out.put(f.key,JSONArray(v.lines().map{it.trim()}.filter{it.isNotEmpty()}))
                "weeks"->out.put(f.key,JSONArray(v.split(',', '，').filter{it.isNotBlank()}.flatMap{part->val a=part.trim().split('-');if(a.size==1)listOf(a[0].toInt())else{require(a.size==2);val s=a[0].toInt();val e=a[1].toInt();require(s in 1..54 && e in s..54);(s..e).toList()}}.distinct().sorted()))
                "int"->out.put(f.key,v.toInt())
                "bool"->out.put(f.key,v=="true")
                "periods"->out.setRows(f.key,v.lines().filter{it.isNotBlank()}.mapIndexed{i,s->val p=s.trim().split('-');require(p.size==2){"每行使用 HH:mm-HH:mm"};json("number" to i+1,"start" to p[0],"end" to p[1])})
                "subtasks"->out.setRows(f.key,v.lines().filter{it.isNotBlank()}.map{line->val title=line.removePrefix("✓ ").trim();json("id" to (old.arr(f.key).firstOrNull{it.named()==title}?.id()?:uid()),"title" to title,"done" to line.startsWith("✓ "))}.distinctBy{it.id()})
                else->if(f.type.startsWith("ref:") && v.isBlank())out.remove(f.key) else out.put(f.key,v)
            }
        }
        if(table=="notes"||table=="studyTasks")out.put("modified",Instant.now().toString())
        restoredRevision?.optJSONArray("attachments")?.let{out.put("attachments",it)}
        if(table=="notes"&&exists&&listOf("title","body","tags","attachments").any{out.opt(it).toString()!=old.opt(it).toString()})out.setRows("revisions",(old.arr("revisions")+json("id" to uid(),"date" to Instant.now().toString(),"title" to old.str("title"),"body" to old.str("body"),"tags" to (old.optJSONArray("tags")?:JSONArray()),"attachments" to (old.optJSONArray("attachments")?:JSONArray()))).takeLast(50))
        return out
    }
    Group(title=if(exists)"编辑${names[table]}" else "新建${names[table]}"){
        for(f in specs){
            val v=values[f.key]?:""
            when{
                f.type=="bool"->Choice(f.title,v,listOf("true" to "开启","false" to "关闭")){set(f.key,it)}
                f.type=="choice"->Choice(f.title,v,f.choices.map{it to it}){set(f.key,it)}
                f.type.startsWith("ref:")->Choice(f.title,v,listOf("" to "未关联")+d.arr(f.type.removePrefix("ref:")).filter{it.id()!=old.id()&&it.str("deleted").isBlank()}.map{it.id() to it.named()}){set(f.key,it)}
                else->Field(f.title,v,{set(f.key,it)},f.type in listOf("multi","periods","subtasks","dates","lines"))
            }
        }
        if(table=="notes"){
            Row(Modifier.fillMaxWidth().padding(12.dp),horizontalArrangement=Arrangement.spacedBy(6.dp)){Action("撤销",Modifier.weight(1f),enabled=undo.isNotEmpty()){redo.add(values["body"]?:"");values["body"]=undo.removeAt(undo.lastIndex)};Action("重做",Modifier.weight(1f),enabled=redo.isNotEmpty()){undo.add(values["body"]?:"");values["body"]=redo.removeAt(redo.lastIndex)};Action("预览",Modifier.weight(1f)){preview=!preview}}
            if(preview) Markdown(values["body"]?:"")
            Row(Modifier.fillMaxWidth().padding(12.dp),horizontalArrangement=Arrangement.spacedBy(6.dp)){
                Action("标题",Modifier.weight(1f)){set("body",(values["body"]?:"")+"\n## 标题\n")}
                Action("清单",Modifier.weight(1f)){set("body",(values["body"]?:"")+"\n- [ ] 待办\n")}
                Action("代码",Modifier.weight(1f)){set("body",(values["body"]?:"")+"\n"+"```"+"\n代码\n"+"```"+"\n")}
            }
            Field("查找",find,{find=it});Field("替换为",replacement,{replacement=it})
            Action("全部替换",Modifier.padding(horizontal=12.dp),enabled=find.isNotEmpty()){set("body",(values["body"]?:"").replace(find,replacement))}
            Choice("链接其他笔记","",listOf("" to "选择笔记")+d.arr("notes").filter{it.id()!=old.id()&&it.str("deleted").isBlank()}.map{it.id() to it.named()}){id->if(id.isNotEmpty()){val n=d.arr("notes").first{it.id()==id};set("body",(values["body"]?:"")+"\n["+n.named()+"](nailong-note://"+id+")")}}
            val headings=(values["body"]?:"").lines().filter{it.startsWith("#")};if(headings.isNotEmpty())Line("正文大纲",headings.joinToString("\n"))

            if(exists)old.arr("revisions").reversed().forEach{r->Line("历史 "+displayDate(r.instant("date"),d.zone()),r.str("title"),click={set("title",r.str("title"));set("body",r.str("body"));set("tags",r.strs("tags").joinToString(","));restoredRevision=r})}
        }
        if(table in listOf("notes","studyTasks")&&exists&&specs.all{values[it.key]==fieldValue(old,it,d.zone())}){Line("添加附件","图片、视频、PDF、普通文件",click=attach);extras(old)}
        if(error.isNotBlank())Line("请检查",error)
        Row(Modifier.fillMaxWidth().padding(12.dp),horizontalArrangement=Arrangement.spacedBy(8.dp)){
            Action("取消",Modifier.weight(1f),click=close)
            Action("保存",Modifier.weight(1f),primary=true){try{val r=result();val trial=d.copyJson();trial.upsert(table,r);if(table=="semesters")trial.put("activeSemesterID",r.id());normalizeSubjects(trial);validate(trial);save(r)}catch(e:Exception){error=e.message?:"输入无效"}}
        }
        if(exists)Line(if(table=="notes")"移至废纸篓 / 永久删除" else "删除${names[table]}",click={confirm=true})
    }
    if(confirm)Dialog(title="确认删除？",message="此操作会更新相关联记录，请先备份重要数据。",onDismissRequest={confirm=false},dismissAction=CouiDialogAction("取消",{confirm=false}),confirmAction=CouiDialogAction("删除",{confirm=false;delete()}))
}
@Composable internal fun Markdown(body:String){
    Column(Modifier.padding(16.dp),verticalArrangement=Arrangement.spacedBy(6.dp)){
        body.lines().forEach{line->val heading=line.startsWith("#");Label(line.replace(Regex("^#{1,6} +"),"").replace("**","").replace(Regex("^[-*] "),"• "),if(heading)CouiTextKind.TopBar else CouiTextKind.ItemTitle)}
    }
}
