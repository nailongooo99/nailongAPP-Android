package com.nailong.app.domain

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.time.*
import java.time.temporal.ChronoUnit
import java.util.UUID

fun uid() = UUID.randomUUID().toString().uppercase()
fun nowIso() = Instant.now().truncatedTo(ChronoUnit.SECONDS).toString()
fun iso(i: Instant) = i.truncatedTo(ChronoUnit.SECONDS).toString()
val codec = Json { ignoreUnknownKeys = true; encodeDefaults = true; explicitNulls = false }
@Serializable data class Period(val number:Int,val start:String,val end:String)
val standardPeriods = listOf("08:00-08:45","08:55-09:40","10:00-10:45","10:55-11:40","14:00-14:45","14:55-15:40","16:00-16:45","16:55-17:40","19:00-19:45","19:55-20:40").mapIndexed { i,s -> Period(i+1,s.substringBefore("-"),s.substringAfter("-")) }
@Serializable data class Semester(val id:String=uid(),val name:String,val startDate:String,val endDate:String,val periods:List<Period> = standardPeriods,val holidays:List<String> = emptyList())
@Serializable data class Subject(val id:String=uid(),val semesterID:String,val name:String,val teacher:String="",val notes:String="",val color:String="#6F83BC",val grade:String?=null)
@Serializable data class Course(val id:String=uid(),val semesterID:String,val name:String="",val teacher:String="",val location:String="",val weekday:Int=1,val startPeriod:Int=1,val endPeriod:Int=1,val weeks:List<Int> = listOf(1),val color:String="#6F83BC",val notes:String="",val extraOnly:Boolean?=null,val subjectID:String?=null)
@Serializable data class Change(val id:String=uid(),val courseID:String,val originalDate:String,val cancelled:Boolean=false,val newDate:String,val startPeriod:Int,val endPeriod:Int,val location:String="")
@Serializable data class Extra(val id:String=uid(),val courseID:String,val date:String,val startPeriod:Int,val endPeriod:Int,val location:String="")
@Serializable data class Attachment(val id:String=uid(),val name:String,val data:String?=null,val key:String?=null,val byteCount:Long=0)
@Serializable data class Revision(val id:String=uid(),val date:String=nowIso(),val title:String,val body:String,val tags:List<String>,val attachments:List<Attachment>?=null)
@Serializable data class Folder(val id:String=uid(),val name:String,val parentID:String?=null)
@Serializable data class Note(val id:String=uid(),val title:String="",val body:String="",val folderID:String?=null,val courseID:String?=null,val subjectID:String?=null,val tags:List<String> = emptyList(),val pinned:Boolean=false,val favorite:Boolean=false,val created:String=nowIso(),val modified:String=nowIso(),val deleted:String?=null,val attachments:List<Attachment> = emptyList(),val revisions:List<Revision>?=null)
@Serializable data class Subtask(val id:String=uid(),val title:String,val done:Boolean=false)
@Serializable data class TaskList(val id:String=uid(),val name:String)
@Serializable data class Task(val id:String=uid(),val title:String="",val details:String="",val due:String?=null,val plannedStart:String?=null,val plannedMinutes:Int=30,val priority:String="无",val status:String="待处理",val subtasks:List<Subtask> = emptyList(),val repetition:String="不重复",val subjectID:String?=null,val noteID:String?=null,val examID:String?=null,val project:String="",val reminders:List<String> = emptyList(),val attachments:List<Attachment> = emptyList(),val links:List<String> = emptyList(),val modified:String=nowIso(),val reminderIdentifier:String?=null,val spawnedNextID:String?=null,val listID:String?=null)
@Serializable data class Event(val id:String=uid(),val title:String="",val start:String=nowIso(),val end:String=iso(Instant.now().plusSeconds(3600)),val allDay:Boolean=false,val location:String="",val notes:String="",val color:String="#348F80",val kind:String="个人日程",val done:Boolean=false,val courseID:String?=null)
@Serializable data class Exam(val id:String=uid(),val title:String="",val start:String=nowIso(),val end:String=iso(Instant.now().plusSeconds(3600)),val location:String="",val notes:String="",val subjectID:String?=null,val completed:Boolean=false,val grade:String="",val allDay:Boolean?=null)
@Serializable data class Timer(val id:String=uid(),val mode:String,val title:String,val start:String,val end:String,val subjectID:String?=null)
@Serializable data class Focus(val id:String,val mode:String,val title:String,val start:String,val end:String,val plannedEnd:String,val subjectID:String?=null)
@Serializable data class TimetableTheme(val days:String="auto",val density:String="auto",val font:String="system",val fontSize:Double=11.0,val background:String="system",val card:String="soft",val automaticColors:Boolean=true,val palette:List<String> = listOf("#6679B5","#318779","#A56B38","#A76085","#537FA5","#7770A9","#A56957","#60874B"),val nowLine:Boolean=true)
@Serializable data class Prefs(val reminders:Boolean=false,val reminderMinutes:Int=10,val calendarSync:Boolean=false,val liveActivities:Boolean=false,val autoLive:Boolean=false,val liveLead:Int=10,val widgetPrivate:Boolean=false,val appearance:String="system",val accent:String="#6F83BC",val appLock:Boolean=false,val timetable:TimetableTheme?=null,val lockMethods:List<String>?=null,val schoolTimeZone:String?=null,val customTabs:List<String>?=null,val spotlightEnabled:Boolean?=null,val defaultTaskFilter:String?=null,val startupTab:String?=null,val tabDisplayMode:String?=null,val dynamicColor:Boolean=true)
@Serializable data class Data(
    val semesters:List<Semester> = emptyList(),val activeSemesterID:String?=null,val courses:List<Course> = emptyList(),
    val changes:List<Change> = emptyList(),val extraLessons:List<ExtraLesson>?=null,val events:List<Event> = emptyList(),
    val timerSession:Timer?=null,val folders:List<Folder> = emptyList(),val notes:List<Note> = emptyList(),
    val settings:Prefs=Prefs(),val courseSubjects:List<Subject>?=null,val studyTasks:List<Task>?=null,
    val taskListRecords:List<TaskList>?=null,val examRecords:List<Exam>?=null,val focusRecords:List<Focus>?=null
) {
    val active get()=semesters.find{it.id==activeSemesterID}
    val extras get()=extraLessons.orEmpty()
    val subjects get()=courseSubjects.orEmpty()
    val tasks get()=studyTasks.orEmpty()
    val lists get()=taskListRecords.orEmpty()
    val exams get()=examRecords.orEmpty()
    val focus get()=focusRecords.orEmpty()
    val zone get()=settings.schoolTimeZone?.let(ZoneId::of) ?: ZoneId.systemDefault()
    val theme get()=settings.timetable ?: TimetableTheme()
}
@Serializable data class Backup(val schemaVersion:Int=1,val exportedAt:String=nowIso(),val data:Data)
@Serializable data class TermFile(val name:String,val startDate:String,val endDate:String,val holidays:List<String>?=null)
@Serializable data class CourseFile(val id:String,val name:String,val weekday:Int,val startPeriod:Int,val endPeriod:Int,val weeks:List<Int>,val teacher:String?=null,val location:String?=null,val color:String?=null,val notes:String?=null,val extraOnly:Boolean?=null)
@Serializable data class ChangeFile(val courseId:String,val originalDate:String,val cancelled:Boolean,val newDate:String?=null,val startPeriod:Int?=null,val endPeriod:Int?=null,val location:String?=null)
@Serializable data class ExtraFile(val courseId:String,val date:String,val startPeriod:Int,val endPeriod:Int,val location:String?=null)
@Serializable data class ScheduleFile(val schemaVersion:Int,val semester:TermFile,val periods:List<Period>,val courses:List<CourseFile>,val changes:List<ChangeFile>?=null,val extraLessons:List<ExtraFile>?=null)
data class Occurrence(val id:String,val title:String,val start:Instant,val end:Instant,val location:String="",val teacher:String="",val notes:String="",val color:String="#6F83BC",val courseID:String?=null,val originalDate:String?=null,val extraID:String?=null,val kind:String="课程",val first:Int=0,val last:Int=0,val allDay:Boolean=false)
fun <T> List<T>.upsert(item:T,key:(T)->String):List<T> = if(any{key(it)==key(item)}) map{if(key(it)==key(item))item else it} else this+item
fun String?.instant():Instant? = this?.let(Instant::parse)
