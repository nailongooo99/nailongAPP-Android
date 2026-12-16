package com.nailong.app
import com.nailong.app.domain.*
import org.junit.Test
import org.junit.Assert.*
import java.time.*
import java.io.File

class DomainTest {
    private fun template(name:String)=listOf(File("src/main/assets/$name"),File("app/src/main/assets/$name")).first{it.exists()}.readText()
    @Test fun originalTemplates(){
        listOf("course-template.json","course-template-with-extras.json","course-template-empty.json").forEach{
            val d=Domain.parseSchedule(template(it));assertNotNull(d.active)
            val again=Domain.parseSchedule(Domain.schedule(d,d.active!!))
            assertEquals(d.courses.size,again.courses.size)
            assertEquals(d.changes.size,again.changes.size)
            assertEquals(d.extras.size,again.extras.size)
            assertEquals(Domain.termItems(d,d.active!!).map{it.title to it.start},Domain.termItems(again,again.active!!).map{it.title to it.start})
        }
    }
    @Test fun rejectInvalid(){assertThrows(Exception::class.java){Domain.parseSchedule(template("course-template.json").replace("\"schemaVersion\": 1","\"schemaVersion\": 99"))}}
    @Test fun fencedImport(){assertNotNull(Domain.parseSchedule("```json\n"+template("course-template.json")+"\n```").active)}
    @Test fun stableReplacement(){
        val d=Domain.parseSchedule(template("course-template.json"))
        val incoming=Domain.parseSchedule(template("course-template.json"))
        assertThrows(Exception::class.java){Domain.importSchedule(d,incoming,false)}
        val next=Domain.importSchedule(d,incoming,true)
        assertEquals(d.activeSemesterID,next.activeSemesterID)
        assertEquals(d.courses.map{it.id}.toSet(),next.courses.map{it.id}.toSet())
    }
    @Test fun repeatOnlyOnce(){
        val task=Task(title="重复",due="2026-12-16T00:00:00Z",repetition="每天")
        val d=Data(studyTasks=listOf(task),settings=Prefs(schoolTimeZone="Asia/Shanghai"))
        val first=Domain.complete(d,task.id)
        assertEquals(2,first.tasks.size);assertEquals("2026-12-17T00:00:00Z",first.tasks.last().due)
        assertEquals(2,Domain.complete(Domain.complete(first,task.id),task.id).tasks.size)
    }
    @Test fun folderCycleRejected(){
        val a=Folder("A","A","B");val b=Folder("B","B","A")
        assertThrows(Exception::class.java){Domain.validate(Data(folders=listOf(a,b)))}
    }
    @Test fun mergeKeepsLocal(){
        val a=Note(title="本机");val b=a.copy(title="导入")
        assertEquals("本机",Domain.merge(Data(notes=listOf(a)),Data(notes=listOf(b))).notes.single().title)
    }
    @Test fun timerHistory(){
        val timer=Timer(mode="专注",title="专注",start="2026-12-16T00:00:00Z",end="2026-12-16T00:25:00Z")
        val d=Domain.stop(Data(timerSession=timer),Instant.parse("2026-12-16T00:30:00Z"))
        assertNull(d.timerSession);assertEquals(timer.end,d.focus.single().end)
        assertEquals(1,Domain.stop(d).focus.size)
    }
}
