package com.nailong.app

import org.json.JSONArray
import org.junit.Test
import org.junit.Assert.*
import java.time.*
import java.io.File

class DomainTest {
    private fun template(name:String="course-template-with-extras.json"):String {
        val p=listOf(File("src/main/assets",name),File("app/src/main/assets",name),File("nailong-android/app/src/main/assets",name)).first{it.isFile}
        return p.readText()
    }
    private fun data()=importSchedule(template(),emptyData(),false)
    @Test fun templateAndRoundtrip(){val d=data();assertEquals(4,d.arr("courses").size); val x=importSchedule(exportSchedule(d).toString(),emptyData(),false);assertEquals(d.arr("extraLessons").size,x.arr("extraLessons").size);assertEquals(d.arr("changes").size,x.arr("changes").size)}
    @Test fun emptyTemplate(){assertTrue(importSchedule(template("course-template-empty.json"),emptyData(),false).arr("courses").isEmpty())}
    @Test fun markdownFence(){assertEquals(3,importSchedule("```json\n"+template("course-template.json")+"\n```",emptyData(),false).arr("courses").size)}
    @Test fun duplicateRejectAndStableReplace(){val d=data();assertThrows(IllegalArgumentException::class.java){importSchedule(template(),d,false)};val x=importSchedule(template(),d,true);assertEquals(d.arr("courses").map{it.id()}.toSet(),x.arr("courses").map{it.id()}.toSet())}
    @Test fun holidayMoveExtra(){val d=data();val term=d.activeTerm()!!;val items=occurrences(d,date(term.str("startDate")).atStartOfDay(d.zone()).toInstant(),date(term.str("endDate")).plusDays(1).atStartOfDay(d.zone()).toInstant(),false);assertTrue(items.any{it.kind=="调课"});assertTrue(items.any{it.kind=="额外加课"});assertTrue(items.filter{it.kind=="课程"}.none{it.start.atZone(d.zone()).toLocalDate().toString() in term.strs("holidays")});assertEquals(items.size,items.map{it.id}.distinct().size)}
    @Test fun invalidCourseReference(){val f=parseJson(template());f.arr("extraLessons")[0].put("courseId","missing");assertThrows(IllegalStateException::class.java){importSchedule(f.toString(),emptyData(),false)}}
    @Test fun invalidWeek(){val f=parseJson(template());f.arr("courses")[0].put("weeks",JSONArray(listOf(55)));assertThrows(IllegalArgumentException::class.java){importSchedule(f.toString(),emptyData(),false)}}
    @Test fun periodOverlap(){val f=parseJson(template());f.arr("periods")[1].put("start","08:00");assertThrows(IllegalArgumentException::class.java){importSchedule(f.toString(),emptyData(),false)}}
    @Test fun dateStrict(){assertThrows(Exception::class.java){date("2026-02-30")};assertEquals(1,week(LocalDate.parse("2026-12-14"),LocalDate.parse("2026-12-16")));assertEquals(2,week(LocalDate.parse("2026-12-21"),LocalDate.parse("2026-12-16")))}
    @Test fun todayTasks(){val z=ZoneId.of("Asia/Shanghai");val now=Instant.parse("2026-12-16T09:00:00Z");assertTrue(todayTask(json("status" to "待处理"),now,z));assertTrue(todayTask(json("due" to "2026-12-15T09:00:00Z"),now,z));assertFalse(todayTask(json("due" to "2026-12-18T09:00:00Z"),now,z));assertFalse(todayTask(json("status" to "已完成"),now,z))}
    @Test fun repeatingIdempotent(){val d=emptyData();d.settings().put("schoolTimeZone","America/Los_Angeles");val t=json("id" to uid(),"title" to "复习","status" to "待处理","repetition" to "每天","due" to "2026-03-07T17:00:00Z","subtasks" to JSONArray(listOf(json("id" to uid(),"title" to "复盘","done" to true))));d.upsert("studyTasks",t);completeTask(d,t.id());assertEquals(2,d.arr("studyTasks").size);val next=d.arr("studyTasks").first{it.id()!=t.id()};assertEquals("2026-03-08T16:00:00Z",next.str("due"));assertFalse(next.arr("subtasks")[0].optBoolean("done"));completeTask(d,t.id());completeTask(d,t.id());assertEquals(2,d.arr("studyTasks").size)}
    @Test fun listRemovalPreservesTasks(){val d=emptyData();val l=json("id" to uid(),"name" to "学习");val t=json("id" to uid(),"title" to "复习","listID" to l.id());d.upsert("taskListRecords",l);d.upsert("studyTasks",t);d.removeRow("taskListRecords",l.id());assertEquals(1,d.arr("studyTasks").size);assertTrue(d.arr("studyTasks")[0].str("listID").isBlank());validate(d)}
    @Test fun folderCycleRejected(){val d=emptyData();val a=json("id" to uid(),"name" to "A");val b=json("id" to uid(),"name" to "B","parentID" to a.id());a.put("parentID",b.id());d.upsert("folders",a);d.upsert("folders",b);assertThrows(IllegalArgumentException::class.java){validate(d)}}
    @Test fun timerClamp(){val d=emptyData();val start=Instant.parse("2026-12-16T00:00:00Z");val timer=json("id" to uid(),"title" to "专注","mode" to "专注","start" to start.toString(),"end" to start.plusSeconds(60).toString());d.put("timerSession",timer);finishTimer(d,start.plusSeconds(100));finishTimer(d);assertEquals(1,d.arr("focusRecords").size);assertEquals(start.plusSeconds(60),d.arr("focusRecords")[0].instant("end"));assertFalse(d.has("timerSession"))}
    @Test fun personalProjection(){val d=emptyData();val a=Instant.parse("2026-12-16T00:00:00Z");d.upsert("studyTasks",json("id" to uid(),"title" to "复习","plannedStart" to a.toString(),"plannedMinutes" to 30));assertEquals(1,occurrences(d,a,a.plusSeconds(3600)).size);assertTrue(occurrences(d,a,a.plusSeconds(3600),false).isEmpty())}
    @Test fun subjectMasterGrouping(){val d=data();assertTrue(d.arr("courses").all{c->d.arr("courseSubjects").any{it.id()==c.str("subjectID")}})}
}
