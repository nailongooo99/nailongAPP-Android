package com.nailong.android

import org.junit.Assert.*
import org.junit.Test
import java.time.*

class ModelTest {
    private val term = Term("t","春季学期",LocalDate.parse("2026-03-04"),4,defaultPeriods())
    private val monday = Course("c","t","高等数学","A101","张老师",1,1,2,1,4,WeekPattern.EVEN)
    private val data = Data(listOf(term),"t",listOf(monday),listOf(Note("n","复习","第一章",false,1L))).validated()
    @Test fun weekUsesMondayAndStartCutoff() {
        assertNull(term.week(LocalDate.parse("2026-03-02")))
        assertEquals(1,term.week(LocalDate.parse("2026-03-04")))
        assertEquals(2,term.week(LocalDate.parse("2026-03-09")))
        assertEquals(LocalDate.parse("2026-03-29"),term.end)
        assertNull(term.week(term.end.plusDays(1)))
    }
    @Test fun evenWeeksAndMultiPeriod() {
        assertTrue(Schedule.on(data,LocalDate.parse("2026-03-02")).isEmpty())
        assertTrue(Schedule.on(data,LocalDate.parse("2026-03-16")).isEmpty())
        val events = Schedule.all(data)
        assertEquals(2,events.size)
        assertEquals(LocalTime.parse("08:00"),events.first().start)
        assertEquals(LocalTime.parse("09:40"),events.first().end)
        assertEquals(LocalDate.parse("2026-03-23"),events.last().date)
    }
    @Test fun currentIncludesStartNotEnd() {
        val zone = ZoneId.of("Asia/Shanghai")
        val start = LocalDate.parse("2026-03-09").atTime(8,0).atZone(zone)
        assertEquals("c",Schedule.current(data,start)?.course?.id)
        assertNull(Schedule.current(data,start.plusMinutes(100)))
        assertEquals(LocalDate.parse("2026-03-23"),Schedule.next(data,start.plusMinutes(100))?.date)
        assertEquals(start.minusMinutes(10).toInstant(),Schedule.nextBoundary(data,start.minusMinutes(11),true))
    }
    @Test fun conflictingClassesRejectedButOddEvenAllowed() {
        val other = monday.copy(id = "c2",title = "物理",pattern = WeekPattern.ODD)
        data.copy(courses = listOf(monday,other)).validated()
        assertThrows(IllegalArgumentException::class.java) { data.copy(courses = listOf(monday,other.copy(pattern = WeekPattern.ALL))).validated() }
    }
    @Test fun cannotShrinkPeriodsOrWeeksBelowExistingCourses() {
        assertThrows(IllegalArgumentException::class.java) { data.copy(terms = listOf(term.copy(periods = term.periods.take(1)))).validated() }
        assertThrows(IllegalArgumentException::class.java) { data.copy(terms = listOf(term.copy(weeks = 1))).validated() }
    }
    @Test fun rejectsMissingTermAndDuplicateIds() {
        assertThrows(IllegalArgumentException::class.java) { data.copy(activeTerm = "missing").validated() }
        assertThrows(IllegalArgumentException::class.java) { data.copy(courses = listOf(monday,monday)).validated() }
    }
    @Test fun rejectsOverlappingPeriods() {
        assertThrows(IllegalArgumentException::class.java) {
            data.copy(terms = listOf(term.copy(periods = listOf(Period(LocalTime.of(8,0),LocalTime.of(9,0)),Period(LocalTime.of(8,59),LocalTime.of(10,0)))))).validated()
        }
    }
    @Test fun backupRoundTripAndVersion() {
        assertEquals(data,DataCodec.decode(DataCodec.encode(data)))
        assertEquals(Data(),DataCodec.decode(DataCodec.encode(Data())))
        assertThrows(IllegalArgumentException::class.java) { DataCodec.decode(DataCodec.encode(data).replace("\"schema\":2","\"schema\":3")) }
    }
    @Test fun noConflictBeforeOpeningDate() {
        val a = monday.copy(firstWeek = 1,lastWeek = 2,pattern = WeekPattern.ALL)
        val b = monday.copy(id = "c2",title = "物理",firstWeek = 1,lastWeek = 3,pattern = WeekPattern.ODD)
        data.copy(courses = listOf(a,b)).validated()
    }
    @Test fun rejectsCourseBeforeFirstDayOfTerm() {
        assertThrows(IllegalArgumentException::class.java) {
            data.copy(courses = listOf(monday.copy(firstWeek = 1,lastWeek = 1,pattern = WeekPattern.ALL))).validated()
        }
    }
    @Test fun switchingTermDoesNotMixCourses() {
        val other = term.copy(id = "t2",name = "秋季")
        val changed = data.copy(terms = listOf(term,other),activeTerm = other.id).validated()
        assertTrue(Schedule.all(changed).isEmpty())
        assertEquals(2,Schedule.all(changed.copy(activeTerm = term.id)).size)
    }
}
