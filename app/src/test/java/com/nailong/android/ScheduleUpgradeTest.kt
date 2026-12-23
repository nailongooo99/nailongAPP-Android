package com.nailong.android

import org.junit.Assert.*
import org.junit.Test
import java.time.*

class ScheduleUpgradeTest {
    private val term = Term("t","2027春",LocalDate.parse("2027-03-01"),4,defaultPeriods(),
        LocalDate.parse("2027-03-27"),setOf(LocalDate.parse("2027-03-15")),"Asia/Shanghai")
    private val course = Course("c","t","数学","A","张",1,1,2,1,4,WeekPattern.ALL,setOf(1,3,4))
    private val base = Data(listOf(term),"t",listOf(course)).validated()

    @Test fun arbitraryWeeksHolidayAndEndDate() {
        assertEquals(listOf(LocalDate.parse("2027-03-01"),LocalDate.parse("2027-03-22")),Schedule.all(base).map { it.date })
        assertNull(term.week(LocalDate.parse("2027-03-28")))
    }
    @Test fun crossWeekMoveCancellationAndHolidayExtra() {
        val changed = base.copy(changes = listOf(
            CourseChange("c",LocalDate.parse("2027-03-01"),false,LocalDate.parse("2027-03-09"),3,4,"B"),
            CourseChange("c",LocalDate.parse("2027-03-22"),true,LocalDate.parse("2027-03-22"),1,2,"A")),
            extras = listOf(ExtraLesson("e","c",LocalDate.parse("2027-03-15"),2,2,"C"))).validated()
        val events = Schedule.all(changed)
        assertEquals(listOf(LocalDate.parse("2027-03-09"),LocalDate.parse("2027-03-15")),events.map { it.date })
        assertEquals("c:2027-03-01",events.first().key)
        assertEquals("B",events.first().course.location)
        assertEquals("extra:e",events.last().key)
        assertEquals(changed,DataCodec.decode(DataCodec.encode(changed)))
    }
    @Test fun timezoneIsSchoolTimezone() {
        val event = Schedule.all(base).first()
        val instant = Instant.parse("2027-03-01T00:00:00Z")
        assertEquals(instant,event.begins(ZoneId.of("America/Los_Angeles")))
        assertEquals(event.key,Schedule.current(base,instant.atZone(ZoneId.of("America/Los_Angeles")))?.key)
    }
    @Test fun overlapsHaveSeparateLanes() {
        val other = course.copy(id="d",title="物理",first=2,last=3)
        val data = base.copy(courses=listOf(course,other),allowConflicts=true).validated()
        val day = Schedule.on(data,term.start)
        assertEquals(2,weekCards(day).map { it.lane }.distinct().size)
        assertEquals(2,Schedule.conflicts(data,term).size)
        assertThrows(IllegalArgumentException::class.java) { data.copy(allowConflicts=false).validated() }
    }
    @Test fun invalidExceptionsAndDuplicatesRejected() {
        assertThrows(IllegalArgumentException::class.java) {
            base.copy(changes=listOf(CourseChange("c",term.start.plusDays(1),false,term.start,1,1,""))).validated()
        }
        val extra = ExtraLesson("e","c",term.start,1,1,"")
        assertThrows(IllegalArgumentException::class.java) {
            base.copy(extras=listOf(extra,extra.copy(id="f")),allowConflicts=true).validated()
        }
    }
    @Test fun independentScheduleRoundTripAndDuplicateTerm() {
        val text = ScheduleFile.encode(base)
        val incoming = ScheduleFile.decode("```json\n" + text + "\n```")
        assertEquals(Schedule.all(base).map { it.date to it.time },Schedule.all(incoming).map { it.date to it.time })
        assertEquals(term.holidays,incoming.term?.holidays)
        assertEquals(course.selectedWeeks,incoming.courses.single().selectedWeeks)
        assertThrows(IllegalArgumentException::class.java) { ScheduleFile.add(base,incoming) }
        assertThrows(Exception::class.java) { ScheduleFile.decode(DataCodec.encode(base)) }
    }
    @Test fun iosBuild6Fixture() {
        val incoming = ScheduleFile.read(requireNotNull(javaClass.getResourceAsStream("/ios-build6-schedule.json")))
        assertEquals(4,incoming.courses.size)
        assertEquals(2,incoming.changes.size)
        assertEquals(2,incoming.extras.size)
        assertEquals(1,incoming.courses.count { it.extraOnly })
        val roundTrip = ScheduleFile.decode(ScheduleFile.encode(incoming))
        assertEquals(Schedule.all(incoming).map { Triple(it.date,it.time,it.course.title) },
            Schedule.all(roundTrip).map { Triple(it.date,it.time,it.course.title) })
    }
    @Test fun legacyBackupKeepsNoteCompletionAndIds() {
        val old = """{"schema":1,"activeTerm":null,"terms":[],"courses":[],"notes":[{"id":"n","title":"原笔记","body":"正文","done":true,"updated":123}]}"""
        val loaded = DataCodec.decode(old)
        assertEquals(Note("n","原笔记","正文",true,123),loaded.notes.single())
        val deleted = loaded.copy(notes=listOf(loaded.notes.single().copy(pinned=true,favorite=true,deleted=456)))
        assertEquals(deleted,DataCodec.decode(DataCodec.encode(deleted)))
    }
}
