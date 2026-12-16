package com.nailong.app
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.nailong.app.data.Repository
import com.nailong.app.domain.*
import kotlinx.coroutines.runBlocking
import org.junit.Test
import org.junit.Assert.*
import org.junit.runner.RunWith
@RunWith(AndroidJUnit4::class)
class RepositoryTest {
    @Test fun commitAndReopen()=runBlocking {
        val c=InstrumentationRegistry.getInstrumentation().targetContext
        val repo=Repository(c)
        val term=Semester(name="extra-roundtrip-"+uid(),startDate="2026-09-01",endDate="2026-12-31")
        val course=Course(semesterID=term.id,name="extra-roundtrip",weekday=1,startPeriod=1,endPeriod=1,weeks=listOf(1))
        val extra=Extra(courseID=course.id,date="2026-09-07",startPeriod=1,endPeriod=1)
        val note=Note(title="instrumentation-"+uid())
        repo.change{it.copy(semesters=it.semesters+term,activeSemesterID=term.id,courses=it.courses+course,extraLessons=it.extras+extra,notes=it.notes+note)}
        val reopened=Repository(c)
        assertTrue(reopened.load().notes.any{it.id==note.id})
        assertTrue(reopened.load().extras.any{it.id==extra.id && it.courseID==course.id})
        try{reopened.change{it.copy(studyTasks=it.tasks+Task(title=""))};fail("invalid accepted")}catch(_:IllegalArgumentException){}
        assertTrue(reopened.load().notes.any{it.id==note.id})
        reopened.change{it.copy(notes=it.notes.filterNot{n->n.id==note.id})}
        Unit
    }
}
