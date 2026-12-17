package com.nailong.app

import org.json.JSONArray
import org.json.JSONObject
import java.time.*
import java.time.temporal.ChronoUnit
import java.util.UUID
import java.text.Normalizer

internal fun uid() = UUID.randomUUID().toString()
internal fun json(vararg pairs: Pair<String, Any?>) = JSONObject().apply { pairs.forEach { (k,v) -> put(k,v ?: JSONObject.NULL) } }
internal fun JSONObject.str(k:String, default:String="") = optString(k,default).let { if(it=="null") default else it }
internal fun JSONObject.arr(k:String):List<JSONObject> = optJSONArray(k)?.let { a -> (0 until a.length()).map { a.getJSONObject(it) } } ?: emptyList()
internal fun JSONObject.strs(k:String):List<String> = optJSONArray(k)?.let { a -> (0 until a.length()).map { a.getString(it) } } ?: emptyList()
internal fun JSONObject.ints(k:String):List<Int> = optJSONArray(k)?.let { a -> (0 until a.length()).map { a.getInt(it) } } ?: emptyList()
internal fun JSONObject.copyJson() = JSONObject(toString())
internal fun JSONObject.setRows(k:String,v:List<JSONObject>) { put(k,JSONArray(v)) }
internal fun JSONObject.id() = str("id")
internal fun JSONObject.named() = str("title",str("name","无标题"))
internal fun JSONObject.instant(k:String):Instant? = str(k).takeIf(String::isNotBlank)?.let(Instant::parse)
internal fun JSONObject.closed() = str("status") in listOf("已完成","已取消")
internal fun key(s:String) = Normalizer.normalize(s.trim(),Normalizer.Form.NFC).lowercase(java.util.Locale.ROOT)
internal val tables = listOf("semesters","courseSubjects","courses","changes","extraLessons","events","folders","notes","studyTasks","taskListRecords","examRecords","focusRecords")
internal fun emptyData() = json("settings" to json("appearance" to "system","schoolTimeZone" to ZoneId.systemDefault().id,"defaultTaskFilter" to "全部","tabDisplayMode" to "图标+文字","startupTab" to "今天")).apply { tables.forEach { put(it,JSONArray()) } }
internal fun JSONObject.settings() = optJSONObject("settings") ?: json().also { put("settings",it) }
internal fun JSONObject.zone():ZoneId = ZoneId.of(settings().str("schoolTimeZone",ZoneId.systemDefault().id))
internal fun JSONObject.activeTerm() = arr("semesters").firstOrNull { it.id()==str("activeSemesterID") }
internal fun JSONObject.upsert(table:String, row:JSONObject) = setRows(table,arr(table).filterNot { it.id()==row.id() }+row)
internal fun JSONObject.removeRow(table:String,id:String) {
    setRows(table,arr(table).filterNot { it.id()==id })
    when(table) {
        "taskListRecords" -> arr("studyTasks").filter{it.str("listID")==id}.forEach{it.remove("listID")}
        "folders" -> { arr("folders").filter{it.str("parentID")==id}.forEach{it.remove("parentID")}; arr("notes").filter{it.str("folderID")==id}.forEach{it.remove("folderID")} }
        "courses" -> { setRows("changes",arr("changes").filterNot{it.str("courseID")==id}); setRows("extraLessons",arr("extraLessons").filterNot{it.str("courseID")==id}); arr("notes").filter{it.str("courseID")==id}.forEach{it.remove("courseID")} }
        "courseSubjects" -> { arr("courses").filter{it.str("subjectID")==id}.forEach{it.remove("subjectID")}; listOf("notes","studyTasks","examRecords","focusRecords").forEach{t->arr(t).filter{it.str("subjectID")==id}.forEach{it.remove("subjectID")}} }
        "notes" -> arr("studyTasks").filter{it.str("noteID")==id}.forEach{it.remove("noteID")}
        "examRecords" -> arr("studyTasks").filter{it.str("examID")==id}.forEach{it.remove("examID")}
        "semesters" -> { arr("courses").filter{it.str("semesterID")==id}.forEach{removeRow("courses",it.id())}; arr("courseSubjects").filter{it.str("semesterID")==id}.forEach{removeRow("courseSubjects",it.id())}; if(str("activeSemesterID")==id) put("activeSemesterID", arr("semesters").firstOrNull()?.id() ?: JSONObject.NULL) }
    }
}
internal fun week(day:LocalDate,start:LocalDate) = ChronoUnit.WEEKS.between(start.minusDays((start.dayOfWeek.value-1).toLong()),day.minusDays((day.dayOfWeek.value-1).toLong())).toInt()+1
internal fun localInstant(day:LocalDate,time:String,zone:ZoneId)=day.atTime(LocalTime.parse(time)).atZone(zone).toInstant()
internal fun date(s:String):LocalDate = LocalDate.parse(s).also { require(it.year in 1900..2200 && it.toString()==s) {"日期须为 YYYY-MM-DD"} }
internal fun time(s:String):LocalTime = LocalTime.parse(s).also { require(Regex("[0-9]{2}:[0-9]{2}").matches(s)) {"节次时间须为 HH:mm"} }
internal fun checkPeriods(term:JSONObject, start:Int,end:Int) { require(start in 1..term.arr("periods").size && end in start..term.arr("periods").size) {"节次范围无效"} }
internal fun colorOk(s:String)=Regex("#[0-9a-fA-F]{6}").matches(s)
internal fun normalizeSubjects(d:JSONObject) {
    for(c in d.arr("courses")) {
        val existing=d.arr("courseSubjects").firstOrNull { it.id()==c.str("subjectID") && it.str("semesterID")==c.str("semesterID") }
        if(existing!=null) continue
        val matches=d.arr("courseSubjects").filter { it.str("semesterID")==c.str("semesterID") && key(it.str("name"))==key(c.str("name")) }
        val subject=matches.singleOrNull() ?: json("id" to uid(),"semesterID" to c.str("semesterID"),"name" to c.str("name"),"teacher" to c.str("teacher"),"notes" to c.str("notes"),"color" to c.str("color","#6F83BC")).also { d.upsert("courseSubjects",it) }
        c.put("subjectID",subject.id())
    }
}
internal fun validate(d:JSONObject) {
    d.zone()
    tables.forEach { t -> val rows=d.arr(t); require(rows.size<=50000 && rows.all{it.id().isNotBlank()} && rows.map{it.id()}.distinct().size==rows.size) {"$t 记录 ID 无效或重复"} }
    val terms=d.arr("semesters").associateBy{it.id()}
    require(d.str("activeSemesterID").isBlank() || d.str("activeSemesterID") in terms) {"当前学期不存在"}
    for(t in terms.values) {
        val start=date(t.str("startDate")); val end=date(t.str("endDate")); require(t.str("name").isNotBlank() && end>=start && week(end,start)<=54) {"学期名称或范围无效"}
        val ps=t.arr("periods"); require(ps.size in 1..24) {"每日 1–24 节"}
        var last=LocalTime.MIN
        ps.forEachIndexed{i,p-> val a=time(p.str("start")); val b=time(p.str("end")); require(p.getInt("number")==i+1 && a>=last && b>a){"节次不连续或时间重叠"}; last=b }
        val holidays=t.strs("holidays"); require(holidays.distinct().size==holidays.size && holidays.all{ date(it) in start..end }){"停课日期无效"}
    }
    val subjects=d.arr("courseSubjects").associateBy{it.id()}
    subjects.values.forEach{require(it.str("name").isNotBlank() && it.str("semesterID") in terms && colorOk(it.str("color","#6F83BC"))){"课程主档无效"}}
    val courses=d.arr("courses").associateBy{it.id()}
    courses.values.forEach { c->
        val t=terms[c.str("semesterID")] ?: error("课程学期不存在")
        require(c.str("name").isNotBlank() && c.optInt("weekday") in 1..7 && colorOk(c.str("color","#6F83BC"))){"课程名称、星期或颜色无效"}
        checkPeriods(t,c.getInt("startPeriod"),c.getInt("endPeriod"))
        val weeks=c.ints("weeks"); require(weeks.distinct().size==weeks.size && weeks.all{it in 1..week(date(t.str("endDate")),date(t.str("startDate")))} && (if(c.optBoolean("extraOnly")) weeks.isEmpty() else weeks.isNotEmpty())){"课程周次无效"}
        require(c.str("subjectID").isBlank() || subjects[c.str("subjectID")]?.str("semesterID")==t.id()){"课程主档关联无效"}
    }
    val seenChanges=mutableSetOf<Pair<String,String>>()
    for(type in listOf("changes","extraLessons")) for(x in d.arr(type)) {
        val c=courses[x.str("courseID")] ?: error("未知课程引用"); val t=terms.getValue(c.str("semesterID")); val a=date(t.str("startDate")); val b=date(t.str("endDate"))
        if(type=="changes") {
            val original=date(x.str("originalDate")); require(seenChanges.add(c.id() to original.toString()) && original in a..b && original.dayOfWeek.value==c.getInt("weekday") && week(original,a) in c.ints("weeks") && !c.optBoolean("extraOnly")){"调课原日期不匹配或重复"}
            if(x.optBoolean("cancelled")) continue
        }
        require(date(x.str(if(type=="changes") "newDate" else "date")) in a..b){"调整日期不在学期内"}
        checkPeriods(t,x.getInt("startPeriod"),x.getInt("endPeriod"))
    }
    val folders=d.arr("folders").associateBy{it.id()}
    for(f in folders.values) {
        require(f.str("name").isNotBlank()){"文件夹名称不能为空"}; var parent=f.str("parentID"); val visited=mutableSetOf(f.id())
        while(parent.isNotBlank()) { require(visited.add(parent) && parent in folders){"文件夹循环或父级不存在"}; parent=folders.getValue(parent).str("parentID") }
    }
    val lists=d.arr("taskListRecords").associateBy{it.id()}; lists.values.forEach{require(it.str("name").isNotBlank()){"清单名不能为空"}}
    val ids=mutableSetOf<String>()
    listOf("events","examRecords","studyTasks").forEach{t->d.arr(t).forEach{x->require(ids.add(x.id()) && x.str("title").isNotBlank()){"事项 ID 重复或标题为空"}; if(t!="studyTasks")require(x.instant("start")!!<x.instant("end")!!){"结束必须晚于开始"}}}
    for(t in d.arr("studyTasks")) {
        require(t.optInt("plannedMinutes",30) in 1..1440 && (t.str("listID").isBlank() || t.str("listID") in lists)){"任务计划或清单无效"}
        require(t.str("status","待处理") in listOf("待处理","进行中","已完成","已取消") && t.str("repetition","不重复") in listOf("不重复","每天","每周","每月")){"任务状态或重复规则无效"}
        t.instant("due");t.instant("plannedStart"); val r=t.strs("reminders"); require(r.size<=16 && r.distinct().size==r.size){"提醒最多 16 个且不可重复"};r.forEach(Instant::parse)
    }
    for(n in d.arr("notes")) require(n.str("folderID").isBlank() || n.str("folderID") in folders){"笔记文件夹不存在"}
}
internal data class Occurrence(val id:String,val title:String,val start:Instant,val end:Instant,val location:String="",val teacher:String="",val kind:String="课程",val courseId:String="",val original:String="",val color:String="#6F83BC",val source:String="")
internal fun occurrences(d:JSONObject,from:Instant,to:Instant,personal:Boolean=true,term:JSONObject?=d.activeTerm()):List<Occurrence> {
    if(from>=to)return emptyList()
    val zone=d.zone(); val results=mutableListOf<Occurrence>()
    if(term!=null) {
        val a=date(term.str("startDate")); val b=date(term.str("endDate")); val ps=term.arr("periods")
        for(c in d.arr("courses").filter{it.str("semesterID")==term.id()}) {
            fun emit(day:LocalDate,original:String,p:Int,q:Int,place:String,kind:String,id:String) {
                val start=localInstant(day,ps[p-1].str("start"),zone); val end=localInstant(day,ps[q-1].str("end"),zone)
                if(start<to && end>from)results+=Occurrence(id,c.str("name"),start,end,place,c.str("teacher"),kind,c.id(),original,c.str("color","#6F83BC"),"courses")
            }
            val changes=d.arr("changes").filter{it.str("courseID")==c.id()}
            var day=maxOf(a,from.atZone(zone).toLocalDate()); val last=minOf(b,to.atZone(zone).toLocalDate())
            while(day<=last) {
                val k=day.toString()
                if(!c.optBoolean("extraOnly") && day.dayOfWeek.value==c.optInt("weekday") && week(day,a) in c.ints("weeks") && k !in term.strs("holidays") && changes.none{it.str("originalDate")==k}) emit(day,k,c.getInt("startPeriod"),c.getInt("endPeriod"),c.str("location"),"课程",c.id()+"-"+k)
                day=day.plusDays(1)
            }
            changes.filterNot{it.optBoolean("cancelled")}.forEach{x->emit(date(x.str("newDate")),x.str("originalDate"),x.getInt("startPeriod"),x.getInt("endPeriod"),x.str("location"),"调课",c.id()+"-"+x.str("originalDate"))}
            d.arr("extraLessons").filter{it.str("courseID")==c.id()}.forEach{x->emit(date(x.str("date")),"",x.getInt("startPeriod"),x.getInt("endPeriod"),x.str("location"),"额外加课",x.id())}
        }
    }
    if(personal) for(table in listOf("events","examRecords","studyTasks")) for(x in d.arr(table)){
        if(table=="studyTasks" && x.str("status")=="已取消")continue
        val s=x.instant(if(table=="studyTasks") "plannedStart" else "start") ?: continue
        val e=if(table=="studyTasks") s.plusSeconds(x.optInt("plannedMinutes",30)*60L) else x.instant("end") ?: continue
        if(s<to && e>from) results+=Occurrence(x.id(),x.named(),s,e,x.str("location"),kind=when(table){"examRecords"->"考试";"studyTasks"->"任务";else->x.str("kind","个人日程")},source=table)
    }
    return results.sortedWith(compareBy<Occurrence>{it.start}.thenBy{it.id})
}
internal fun dayItems(d:JSONObject,day:LocalDate)=occurrences(d,day.atStartOfDay(d.zone()).toInstant(),day.plusDays(1).atStartOfDay(d.zone()).toInstant())
internal fun todayTask(t:JSONObject,now:Instant,zone:ZoneId):Boolean {
    val day=now.atZone(zone).toLocalDate(); val dates=listOfNotNull(t.instant("due"),t.instant("plannedStart")).map{it.atZone(zone).toLocalDate()}
    return day in dates || (!t.closed() && (dates.isEmpty() || dates.any{it<day}))
}
internal fun completeTask(d:JSONObject,id:String,now:Instant=Instant.now()) {
    val t=d.arr("studyTasks").first{it.id()==id}; val was=t.str("status")=="已完成"
    t.put("status",if(was)"待处理" else "已完成");t.put("modified",now.toString())
    val anchor=t.instant("due") ?: t.instant("plannedStart")
    if(was || t.str("spawnedNextID").isNotBlank() || anchor==null || t.str("repetition","不重复")=="不重复")return
    fun next(i:Instant):Instant { val z=i.atZone(d.zone());return when(t.str("repetition")){"每天"->z.plusDays(1);"每周"->z.plusWeeks(1);"每月"->z.plusMonths(1);else->z}.toInstant() }
    val n=t.copyJson().apply { put("id",uid()); put("status","待处理");remove("spawnedNextID"); remove("reminderIdentifier"); listOf("due","plannedStart").forEach{k->instant(k)?.let{put(k,next(it).toString())}};put("reminders",JSONArray(t.strs("reminders").map{Instant.parse(it).plusMillis(Duration.between(anchor,next(anchor)).toMillis()).toString()}));setRows("subtasks",arr("subtasks").map{json("id" to uid(),"title" to it.named(),"done" to false)}) }
    t.put("spawnedNextID",n.id());d.upsert("studyTasks",n)
}
internal fun finishTimer(d:JSONObject,now:Instant=Instant.now()) {
    val t=d.optJSONObject("timerSession")?:return
    val start=t.instant("start")?:return;val end=t.instant("end")?:return
    d.upsert("focusRecords",t.copyJson().apply{put("plannedEnd",end.toString());put("end",maxOf(start,minOf(now,end)).toString())});d.remove("timerSession")
}
internal fun parseJson(input:String):JSONObject {
    var s=input.trim().trim('\uFEFF').trim()
    if(s.startsWith("```")) { val lines=s.lines();require(lines.size>=3 && lines.first().trim().lowercase() in listOf("```json","```") && lines.last().trim()=="```"){"JSON 围栏不完整"};s=lines.drop(1).dropLast(1).joinToString("\n") }
    require(s.startsWith("{") && s.endsWith("}")){"需要完整 JSON 对象"}
    return JSONObject(s)
}
internal fun importSchedule(input:String,base:JSONObject,replace:Boolean):JSONObject {
    require(input.toByteArray().size<=5_000_000){"课表文件超过 5 MB"}
    val f=parseJson(input);require(f.getInt("schemaVersion")==1){"课表版本不支持"}
    val d=base.copyJson();val src=f.getJSONObject("semester");val previous=d.arr("semesters").firstOrNull{key(it.str("name"))==key(src.str("name")) && it.str("startDate")==src.str("startDate") && it.str("endDate")==src.str("endDate")}
    require(previous==null || replace){"同一学期已存在；请启用替换"}
    val term=src.copyJson().apply{put("id",previous?.id()?:uid());put("periods",f.getJSONArray("periods"));if(!has("holidays"))put("holidays",JSONArray())}
    val old=d.arr("courses").filter{it.str("semesterID")==term.id()};val mapped=mutableMapOf<String,JSONObject>(); val used=mutableSetOf<String>()
    val rules=f.arr("courses");require(rules.size<=1000 && f.arr("changes").size<=2000 && f.arr("extraLessons").size<=2000){"课表记录过多"}
    if(previous!=null){d.setRows("courses",d.arr("courses").filterNot{it.str("semesterID")==term.id()});listOf("changes","extraLessons").forEach{t->d.setRows(t,d.arr(t).filterNot{x->old.any{it.id()==x.str("courseID")}})}}
    d.upsert("semesters",term);d.put("activeSemesterID",term.id())
    for(e in rules){
        require(e.id().isNotBlank() && e.id() !in mapped){"课程 ID 重复或为空"}
        val match=old.firstOrNull{it.id()==e.id() && it.id() !in used} ?: old.singleOrNull{it.id() !in used && key(it.str("name"))==key(e.str("name")) && it.optInt("weekday")==e.optInt("weekday") && it.optInt("startPeriod")==e.optInt("startPeriod") && it.optInt("endPeriod")==e.optInt("endPeriod")}
        val c=e.copyJson().apply{put("id",match?.id()?:uid());put("semesterID",term.id());put("color",str("color","#6F83BC"));match?.str("subjectID")?.takeIf{it.isNotBlank()}?.let{put("subjectID",it)}}
        match?.let{used+=it.id()};mapped[e.id()]=c;d.upsert("courses",c)
    }
    for(type in listOf("changes","extraLessons")) for(e in f.arr(type)){
        val c=mapped[e.str("courseId")]?:error("未知课程引用")
        d.upsert(type,e.copyJson().apply{put("id",uid());put("courseID",c.id());remove("courseId");if(type=="changes")put("newDate",str("newDate",str("originalDate")));put("startPeriod",optInt("startPeriod",c.getInt("startPeriod")));put("endPeriod",optInt("endPeriod",c.getInt("endPeriod")));put("location",str("location",c.str("location")))})
    }
    d.arr("notes").filter{n->old.any{it.id()==n.str("courseID")} && n.str("courseID") !in used}.forEach{it.remove("courseID")}
    normalizeSubjects(d);validate(d);return d
}
internal fun exportSchedule(d:JSONObject):JSONObject {
    val term=d.activeTerm()?:error("请先选择学期");val c=d.arr("courses").filter{it.str("semesterID")==term.id()}
    val t=term.copyJson().apply{remove("id");remove("periods")}
    fun adjustments(k:String)=JSONArray(d.arr(k).filter{x->c.any{it.id()==x.str("courseID")}}.map{it.copyJson().apply{put("courseId",str("courseID"));remove("courseID");remove("id")}})
    return json("schemaVersion" to 1,"semester" to t,"periods" to term.getJSONArray("periods"),"courses" to JSONArray(c.map{it.copyJson().apply{remove("semesterID");remove("subjectID")}}),"changes" to adjustments("changes"),"extraLessons" to adjustments("extraLessons"))
}
