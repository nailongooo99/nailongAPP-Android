package com.nailong.app.domain

import java.time.*
import java.text.Normalizer
import java.util.Locale
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString

object Domain {
    fun key(s:String)=Normalizer.normalize(s.trim(),Normalizer.Form.NFC).lowercase(Locale.ROOT)
    fun date(s:String)=SchoolRules.date(s)
    fun courseColor(name:String,palette:List<String>):String { var hash=14695981039346656037uL; key(name).toByteArray(Charsets.UTF_8).forEach{hash=(hash xor (it.toInt() and 255).toULong())*1099511628211uL};return palette[(hash%palette.size.toULong()).toInt()] }
    fun weeks(s:Semester)=SchoolRules.week(date(s.endDate),date(s.startDate))
    // 仅对没有有效主档的旧课次自动归组，保留显式关联。
    fun normalize(d:Data):Data {
        var masters=d.subjects
        val courses=d.courses.map { c ->
            if(masters.any{it.id==c.subjectID && it.semesterID==c.semesterID}) c else {
                val match=masters.filter{it.semesterID==c.semesterID && key(it.name)==key(c.name)}.singleOrNull()
                val m=match ?: Subject(semesterID=c.semesterID,name=c.name,teacher=c.teacher,notes=c.notes,color=c.color).also{masters=masters+it}
                c.copy(subjectID=m.id)
            }
        }
        return d.copy(courses=courses,courseSubjects=masters,notes=d.notes.map{n->courses.find{it.id==n.courseID}?.subjectID?.let{n.copy(subjectID=it)}?:n})
    }
    private fun unique(ids:List<String>,label:String) { require(ids.size==ids.toSet().size && ids.none{it.isBlank()}){"$label ID 重复或为空"} }
    private fun color(c:String)=c.matches(Regex("#[0-9a-fA-F]{6}"))
    private fun period(a:Int,b:Int,s:Semester){require(a in 1..s.periods.size && b in a..s.periods.size){"节次越界"}}
    private fun validAttachments(a:List<Attachment>){
        unique(a.map{it.id},"附件")
        a.forEach{require(it.name.isNotBlank() && it.byteCount in 0..100_000_000 && (it.key==null || it.key.matches(Regex("[0-9A-Fa-f-]{36}")))){"附件无效"}}
    }
    // 每次事务提交和导入前统一验证；异常不得覆盖现有数据库。
    fun validate(d:Data):Data {
        unique(d.semesters.map{it.id},"学期");unique(d.courses.map{it.id},"课程")
        unique(d.subjects.map{it.id},"课程主档");unique(d.changes.map{it.id},"调课")
        unique(d.extras.map{it.id},"加课");unique(d.notes.map{it.id},"笔记")
        unique(d.folders.map{it.id},"文件夹");unique(d.lists.map{it.id},"清单")
        unique(d.tasks.map{it.id}+d.events.map{it.id}+d.exams.map{it.id},"学习事项")
        unique(d.focus.map{it.id},"专注记录")
        require(d.activeSemesterID==null || d.active!=null){"当前学期不存在"}
        d.semesters.forEach{s->
            val a=date(s.startDate);val b=date(s.endDate)
            require(s.name.isNotBlank() && a<=b && weeks(s) in 1..54 && s.periods.size in 1..24){"学期名称、日期或节次无效"}
            var last=LocalTime.MIN
            s.periods.forEachIndexed{i,p->val start=SchoolRules.time(p.start);val end=SchoolRules.time(p.end);require(p.number==i+1 && start>=last && end>start){"节次不连续或时间重叠"};last=end}
            require(s.holidays.distinct().size==s.holidays.size && s.holidays.all{SchoolRules.inside(date(it),a,b)}){"停课日期无效"}
        }
        d.subjects.forEach{m->require(m.name.isNotBlank() && color(m.color) && d.semesters.any{it.id==m.semesterID}){"课程主档无效"}}
        d.courses.forEach{c->
            val s=d.semesters.firstOrNull{it.id==c.semesterID}?:error("课程学期不存在")
            require(c.name.isNotBlank() && c.weekday in 1..7 && color(c.color)){"课程名称、星期或颜色无效"}
            period(c.startPeriod,c.endPeriod,s)
            require(if(c.extraOnly==true)c.weeks.isEmpty() else c.weeks.isNotEmpty() && c.weeks.distinct().size==c.weeks.size && c.weeks.all{it in 1..weeks(s)}){"课程周次无效"}
            require(c.subjectID==null || d.subjects.any{it.id==c.subjectID && it.semesterID==s.id}){"课程主档不存在"}
        }
        unique(d.changes.map{it.courseID+"@"+it.originalDate},"调课日期")
        d.changes.forEach{x->
            val c=d.courses.firstOrNull{it.id==x.courseID}?:error("调课课程不存在")
            val s=d.semesters.first{it.id==c.semesterID}
            require(SchoolRules.matches(date(x.originalDate),date(s.startDate),date(s.endDate),c.weekday,c.weeks,c.extraOnly==true)){"调课原日期不匹配"}
            if(!x.cancelled){require(SchoolRules.inside(date(x.newDate),date(s.startDate),date(s.endDate))){"调课目标越界"};period(x.startPeriod,x.endPeriod,s)}
        }
        d.extras.forEach{x->val c=d.courses.firstOrNull{it.id==x.courseID}?:error("加课课程不存在");val s=d.semesters.first{it.id==c.semesterID};require(SchoolRules.inside(date(x.date),date(s.startDate),date(s.endDate))){"加课日期越界"};period(x.startPeriod,x.endPeriod,s)}
        d.folders.forEach{f->require(f.name.isNotBlank());val seen=mutableSetOf(f.id);var p=f.parentID;while(p!=null){val parent=p;require(seen.add(parent)){"文件夹循环"};p=(d.folders.find{it.id==parent}?:error("父文件夹不存在")).parentID}}
        d.notes.forEach{n->
            require(n.folderID==null || d.folders.any{it.id==n.folderID});require(n.courseID==null || d.courses.any{it.id==n.courseID})
            require(n.subjectID==null || d.subjects.any{it.id==n.subjectID})
            Instant.parse(n.created);Instant.parse(n.modified);n.deleted.instant()
            validAttachments(n.attachments);val rev=n.revisions.orEmpty();require(rev.size<=30);unique(rev.map{it.id},"版本");rev.forEach{Instant.parse(it.date);validAttachments(it.attachments.orEmpty())}
        }
        d.lists.forEach{require(it.name.isNotBlank())}
        d.tasks.forEach{t->
            require(t.title.isNotBlank() && t.plannedMinutes in 1..1440 && t.status in listOf("待处理","进行中","已完成","已取消") && t.priority in listOf("无","低","中","高") && t.repetition in listOf("不重复","每天","每周","每月")){"任务字段无效"}
            require(t.listID==null || d.lists.any{it.id==t.listID});require(t.subjectID==null || d.subjects.any{it.id==t.subjectID})
            require(t.noteID==null || d.notes.any{it.id==t.noteID});require(t.examID==null || d.exams.any{it.id==t.examID})
            require(t.reminders.size<=16 && t.reminders.distinct().size==t.reminders.size);t.reminders.forEach{Instant.parse(it)}
            t.due.instant();t.plannedStart.instant();Instant.parse(t.modified);unique(t.subtasks.map{it.id},"子任务");validAttachments(t.attachments)
        }
        d.events.forEach{require(it.title.isNotBlank() && Instant.parse(it.start)<Instant.parse(it.end) && color(it.color));require(it.courseID==null || d.courses.any{c->c.id==it.courseID})}
        d.exams.forEach{require(it.title.isNotBlank() && Instant.parse(it.start)<Instant.parse(it.end));require(it.subjectID==null || d.subjects.any{m->m.id==it.subjectID})}
        d.timerSession?.let{require(it.title.isNotBlank() && Duration.between(Instant.parse(it.start),Instant.parse(it.end)).seconds in 1..28800)}
        d.focus.forEach{require(Instant.parse(it.start)<=Instant.parse(it.end) && Instant.parse(it.end)<=Instant.parse(it.plannedEnd))}
        require(d.theme.days in listOf("auto","five","seven") && d.theme.density in listOf("auto","compact","comfortable") && d.theme.fontSize in 8.0..18.0 && d.theme.palette.size in 1..12 && d.theme.palette.all{color(it)} && d.theme.card in listOf("soft","outline","solid")) {"课表主题无效"}
        d.zone;require(d.settings.reminderMinutes in 0..120 && d.settings.appearance in listOf("system","light","dark") && color(d.settings.accent))
        return d
    }
    // 学校墙钟时间与设备显示时区分离；普通课次、调课和独立加课分别计算。
    fun occurrences(d:Data,from:Instant,to:Instant,personal:Boolean=true,termID:String?=d.activeSemesterID):List<Occurrence>{
        if(from>=to)return emptyList()
        val out=mutableListOf<Occurrence>();val z=d.zone
        d.semesters.find{it.id==termID}?.let{s->
            val a=date(s.startDate);val b=date(s.endDate)
            d.courses.filter{it.semesterID==s.id}.forEach{c->
                val changes=d.changes.filter{it.courseID==c.id}
                fun add(day:LocalDate,p:Int,q:Int,room:String,id:String,original:String?,extra:String?,kind:String){
                    val start=day.atTime(SchoolRules.time(s.periods[p-1].start)).atZone(z).toInstant()
                    val end=day.atTime(SchoolRules.time(s.periods[q-1].end)).atZone(z).toInstant()
                    if(start<end && SchoolRules.overlaps(start,end,from,to))out+=Occurrence(id,c.name,start,end,room,c.teacher,c.notes,c.color,c.id,original,extra,kind,p,q)
                }
                var day=maxOf(a,from.atZone(z).toLocalDate())
                val stop=minOf(b,to.atZone(z).toLocalDate())
                while(day<=stop){
                    val k=day.toString()
                    if(SchoolRules.matches(day,a,b,c.weekday,c.weeks,c.extraOnly==true) && k !in s.holidays && changes.none{it.originalDate==k})add(day,c.startPeriod,c.endPeriod,c.location,c.id+"-"+k,k,null,"课程")
                    day=day.plusDays(1)
                }
                changes.filterNot{it.cancelled}.forEach{add(date(it.newDate),it.startPeriod,it.endPeriod,it.location,c.id+"-"+it.originalDate,it.originalDate,null,"调课")}
                d.extras.filter{it.courseID==c.id}.forEach{add(date(it.date),it.startPeriod,it.endPeriod,it.location,"extra-"+it.id,null,it.id,"额外加课")}
            }
        }
        if(personal){
            d.events.forEach{out+=Occurrence(it.id,it.title,Instant.parse(it.start),Instant.parse(it.end),it.location,notes=it.notes,color=it.color,kind=it.kind,allDay=it.allDay)}
            d.exams.forEach{out+=Occurrence(it.id,it.title,Instant.parse(it.start),Instant.parse(it.end),it.location,notes=it.notes,kind="考试",allDay=it.allDay==true)}
            d.tasks.filter{it.status!="已取消"}.forEach{t->t.plannedStart.instant()?.let{out+=Occurrence(t.id,t.title,it,it.plusSeconds(t.plannedMinutes*60L),notes=t.details,kind="任务")}}
        }
        return out.filter{SchoolRules.overlaps(it.start,it.end,from,to)}.map{if(it.courseID!=null && d.theme.automaticColors && d.theme.palette.isNotEmpty())it.copy(color=courseColor(it.title,d.theme.palette))else it}.sortedWith(compareBy({it.start},{it.id}))
    }
    fun day(d:Data,date:LocalDate)=occurrences(d,date.atStartOfDay(d.zone).toInstant(),date.plusDays(1).atStartOfDay(d.zone).toInstant())
    fun termItems(d:Data,s:Semester)=occurrences(d,date(s.startDate).atStartOfDay(d.zone).toInstant(),date(s.endDate).plusDays(1).atStartOfDay(d.zone).toInstant(),false,s.id)
    fun next(d:Data,now:Instant=Instant.now())=d.active?.let{occurrences(d,now,date(it.endDate).plusDays(1).atStartOfDay(d.zone).toInstant(),false).firstOrNull{it.start>=now}}
    fun today(t:Task,d:Data,now:Instant=Instant.now())=SchoolRules.today(now,d.zone,t.due.instant(),t.plannedStart.instant(),t.status)
    // spawnedNextID 防止完成、撤销、再次完成时重复生成下一项。
    fun complete(d:Data,id:String):Data {
        val t=d.tasks.first{it.id==id};val done=t.status!="已完成"
        var updated=t.copy(status=if(done)"已完成" else "待处理",modified=nowIso())
        var list=d.tasks
        val anchor=(t.due?:t.plannedStart).instant()
        val next=SchoolRules.next(anchor,d.zone,t.repetition)
        if(done && t.spawnedNextID==null && anchor!=null && next!=null){
            val n=t.copy(id=uid(),status="待处理",modified=nowIso(),due=SchoolRules.next(t.due.instant(),d.zone,t.repetition)?.let(::iso),plannedStart=SchoolRules.next(t.plannedStart.instant(),d.zone,t.repetition)?.let(::iso),reminders=t.reminders.map{iso(Instant.parse(it).plus(Duration.between(anchor,next)))},subtasks=t.subtasks.map{Subtask(title=it.title)},spawnedNextID=null,reminderIdentifier=null)
            updated=updated.copy(spawnedNextID=n.id);list=list+n
        }
        return d.copy(studyTasks=list.upsert(updated){it.id})
    }
    fun stop(d:Data,now:Instant=Instant.now()):Data {
        val t=d.timerSession?:return d
        val f=Focus(t.id,t.mode,t.title,t.start,iso(SchoolRules.stopped(Instant.parse(t.start),Instant.parse(t.end),now)),t.end,t.subjectID)
        return d.copy(timerSession=null,focusRecords=d.focus.upsert(f){it.id})
    }
    fun parseSchedule(raw:String):Data{
        require(raw.toByteArray().size<=5_000_000){"课表超过 5 MB"}
        var text=raw.trim().trim('\uFEFF').trim()
        if(text.startsWith("```")){val lines=text.lines();require(lines.size>=3 && lines.first().trim().lowercase() in listOf("```","```json") && lines.last().trim()=="```"){"代码围栏无效"};text=lines.drop(1).dropLast(1).joinToString("\n")}
        val f=codec.decodeFromString<ScheduleFile>(text)
        require(f.schemaVersion==1 && f.courses.size<=1000 && f.changes.orEmpty().size<=2000 && f.extraLessons.orEmpty().size<=2000){"课表版本或记录数量无效"}
        unique(f.courses.map{it.id},"JSON 课程")
        val s=Semester(name=f.semester.name,startDate=f.semester.startDate,endDate=f.semester.endDate,periods=f.periods,holidays=f.semester.holidays.orEmpty())
        val map=f.courses.associate{it.id to Course(semesterID=s.id,name=it.name,teacher=it.teacher.orEmpty(),location=it.location.orEmpty(),weekday=it.weekday,startPeriod=it.startPeriod,endPeriod=it.endPeriod,weeks=it.weeks,color=it.color?:"#6F83BC",notes=it.notes.orEmpty(),extraOnly=it.extraOnly)}
        val changes=f.changes.orEmpty().map{x->val c=map[x.courseId]?:error("调课引用未知课程");Change(courseID=c.id,originalDate=x.originalDate,cancelled=x.cancelled,newDate=x.newDate?:x.originalDate,startPeriod=x.startPeriod?:c.startPeriod,endPeriod=x.endPeriod?:c.endPeriod,location=x.location?:c.location)}
        val extras=f.extraLessons.orEmpty().map{x->val c=map[x.courseId]?:error("加课引用未知课程");Extra(courseID=c.id,date=x.date,startPeriod=x.startPeriod,endPeriod=x.endPeriod,location=x.location?:c.location)}
        return validate(normalize(Data(semesters=listOf(s),activeSemesterID=s.id,courses=map.values.toList(),changes=changes,extraLessons=extras)))
    }
    // 同名学期必须确认替换；仅匹配唯一课次时复用原 ID。
    fun importSchedule(old:Data,incoming:Data,replace:Boolean):Data{
        val s=incoming.active?:error("缺少学期")
        val same=old.semesters.find{it.name==s.name && it.startDate==s.startDate}
        if(same==null)return validate(normalize(old.copy(semesters=old.semesters+s,activeSemesterID=s.id,courses=old.courses+incoming.courses.map{it.copy(subjectID=null)},changes=old.changes+incoming.changes,extraLessons=old.extras+incoming.extras)))
        require(replace){"同名同开始日期学期已存在，请确认替换"}
        val prior=old.courses.filter{it.semesterID==same.id};val oldIDs=prior.map{it.id}.toSet();val used=mutableSetOf<String>();val mapping=mutableMapOf<String,String>()
        val rules=incoming.courses.map{c->
            val named=prior.filter{it.id !in used && key(it.name)==key(c.name)}
            val exact=named.filter{it.weekday==c.weekday && it.startPeriod==c.startPeriod && it.endPeriod==c.endPeriod && (it.extraOnly==true)==(c.extraOnly==true)}
            val match=exact.singleOrNull()?:if(exact.isEmpty())named.singleOrNull() else null
            val r=c.copy(id=match?.id?:uid(),semesterID=same.id,subjectID=match?.subjectID)
            match?.let{used+=it.id};mapping[c.id]=r.id;r
        }
        return validate(normalize(old.copy(semesters=old.semesters.upsert(s.copy(id=same.id)){it.id},activeSemesterID=same.id,courses=old.courses.filterNot{it.id in oldIDs}+rules,changes=old.changes.filterNot{it.courseID in oldIDs}+incoming.changes.map{it.copy(courseID=mapping.getValue(it.courseID))},extraLessons=old.extras.filterNot{it.courseID in oldIDs}+incoming.extras.map{it.copy(courseID=mapping.getValue(it.courseID))},notes=old.notes.map{if(it.courseID in oldIDs && it.courseID !in used)it.copy(courseID=null) else it},events=old.events.map{if(it.courseID in oldIDs && it.courseID !in used)it.copy(courseID=null) else it})))
    }
    fun schedule(d:Data,s:Semester):String{
        val c=d.courses.filter{it.semesterID==s.id};val ids=c.map{it.id}.toSet()
        return codec.encodeToString(ScheduleFile(1,TermFile(s.name,s.startDate,s.endDate,s.holidays),s.periods,c.map{CourseFile(it.id,it.name,it.weekday,it.startPeriod,it.endPeriod,it.weeks,it.teacher,it.location,it.color,it.notes,it.extraOnly)},d.changes.filter{it.courseID in ids}.map{ChangeFile(it.courseID,it.originalDate,it.cancelled,it.newDate,it.startPeriod,it.endPeriod,it.location)},d.extras.filter{it.courseID in ids}.map{ExtraFile(it.courseID,it.date,it.startPeriod,it.endPeriod,it.location)}))
    }
    fun merge(a:Data,b:Data):Data{
        fun <T> combine(x:List<T>,y:List<T>,id:(T)->String)= (x+y).distinctBy(id)
        return validate(normalize(a.copy(semesters=combine(a.semesters,b.semesters){it.id},activeSemesterID=a.activeSemesterID?:b.activeSemesterID,courses=combine(a.courses,b.courses){it.id},changes=combine(a.changes,b.changes){it.id},extraLessons=combine(a.extras,b.extras){it.id},events=combine(a.events,b.events){it.id},folders=combine(a.folders,b.folders){it.id},notes=combine(a.notes,b.notes){it.id},courseSubjects=combine(a.subjects,b.subjects){it.id},studyTasks=combine(a.tasks,b.tasks){it.id},taskListRecords=combine(a.lists,b.lists){it.id},examRecords=combine(a.exams,b.exams){it.id},focusRecords=combine(a.focus,b.focus){it.id})))
    }
}
