package com.nailong.android

import java.time.*
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters
import java.util.UUID

fun newId(): String = UUID.randomUUID().toString()
data class Period(val start: LocalTime, val end: LocalTime)
data class Term(val id: String, val name: String, val start: LocalDate, val weeks: Int, val periods: List<Period>,
    val endDate: LocalDate? = null, val holidays: Set<LocalDate> = emptySet(), val schoolZone: String? = null) {
    val monday: LocalDate get() = start.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
    val end: LocalDate get() = endDate ?: monday.plusWeeks(weeks.toLong()).minusDays(1)
    val zone: ZoneId get() = schoolZone?.let(ZoneId::of) ?: ZoneId.systemDefault()
    fun week(date: LocalDate): Int? = if (date < start || date > end) null
        else (ChronoUnit.DAYS.between(monday, date) / 7).toInt() + 1
}
enum class WeekPattern { ALL, ODD, EVEN }
data class Course(
    val id: String, val termId: String, val title: String, val location: String,
    val teacher: String, val day: Int, val first: Int, val last: Int,
    val firstWeek: Int, val lastWeek: Int, val pattern: WeekPattern, val selectedWeeks: Set<Int>? = null,
    val color: String = "#6F83BC", val memo: String = "", val extraOnly: Boolean = false
) {
    fun meets(week: Int): Boolean = !extraOnly && (selectedWeeks?.contains(week) ?: (week in firstWeek..lastWeek && when (pattern) {
        WeekPattern.ALL -> true
        WeekPattern.ODD -> week % 2 == 1
        WeekPattern.EVEN -> week % 2 == 0
    }))
}
data class CourseChange(val courseId: String, val original: LocalDate, val cancelled: Boolean,
    val date: LocalDate, val first: Int, val last: Int, val location: String)
data class ExtraLesson(val id: String, val courseId: String, val date: LocalDate, val first: Int, val last: Int, val location: String)
data class Note(val id: String, val title: String, val body: String, val done: Boolean, val updated: Long,
    val pinned: Boolean = false, val favorite: Boolean = false, val deleted: Long? = null)
data class Data(
    val terms: List<Term> = emptyList(), val activeTerm: String? = null,
    val courses: List<Course> = emptyList(), val notes: List<Note> = emptyList(),
    val changes: List<CourseChange> = emptyList(), val extras: List<ExtraLesson> = emptyList(),
    val allowConflicts: Boolean = false
) {
    val term: Term? get() = terms.firstOrNull { it.id == activeTerm }
    fun validated(): Data {
        require(terms.size <= 40 && courses.size <= 1000 && notes.size <= 1500 && changes.size <= 2000 && extras.size <= 2000) { "数据数量超出限制" }
        fun validId(id: String) = id.length in 1..80 && id.all { it.isLetterOrDigit() || it == '-' || it == '_' }
        fun <T> unique(items: List<T>, get: (T) -> String) = items.map(get).let { ids -> ids.all(::validId) && ids.distinct().size == ids.size }
        require(unique(terms, Term::id) && unique(courses, Course::id) && unique(notes, Note::id)) { "存在无效或重复标识" }
        require(if (terms.isEmpty()) activeTerm == null else terms.any { it.id == activeTerm }) { "当前学期无效" }
        terms.forEach { t ->
            require(t.name.isNotBlank() && t.name.length <= 100) { "学期名称不能为空或过长" }
            require(t.start.year in 1900..2200 && t.weeks in 1..30 && t.periods.size in 1..20) { "日期、周数或节数不合法" }
            require(t.end >= t.start && t.end <= t.monday.plusWeeks(t.weeks.toLong()).minusDays(1) &&
                t.end >= t.monday.plusWeeks((t.weeks - 1).toLong())) { "学期结束日期或周数无效" }
            require(t.holidays.all { it in t.start..t.end }) { "放假日期不在学期内" }
            t.schoolZone?.let { ZoneId.of(it) }
            require(t.periods.all { it.start < it.end && it.start.second == 0 && it.end.second == 0 && it.start.nano == 0 && it.end.nano == 0 }
                && t.periods.zipWithNext().all { (a,b) -> a.end <= b.start }) { "各节须按时间顺序排列且不能重叠" }
        }
        val index = terms.associateBy { it.id }
        courses.forEach { c ->
            val t = requireNotNull(index[c.termId]) { "课程所属学期不存在" }
            require(c.title.isNotBlank() && c.title.length <= 120 && c.location.length <= 120 && c.teacher.length <= 120) { "课程名称不能为空或文字过长" }
            require(c.day in 1..7 && c.first in 1..t.periods.size && c.last in c.first..t.periods.size) { "星期或节次不合法" }
            require(c.firstWeek in 1..t.weeks && c.lastWeek in c.firstWeek..t.weeks) { "周次范围不合法" }
            require(c.selectedWeeks?.all { it in 1..t.weeks } != false) { "周次不合法" }
            require(c.color.matches(Regex("#[0-9a-fA-F]{6}")) && c.memo.length <= 12000) { "课程颜色或备注无效" }
            require(c.extraOnly || (1..t.weeks).any { week ->
                c.meets(week) && t.monday.plusWeeks((week - 1).toLong()).plusDays((c.day - 1).toLong()) in t.start..t.end
            }) { "课程没有有效上课日期" }
        }
        val courseIndex = courses.associateBy { it.id }
        require(changes.map { it.courseId to it.original }.distinct().size == changes.size && unique(extras, ExtraLesson::id)) { "调课或补课重复" }
        changes.forEach { x ->
            val c = requireNotNull(courseIndex[x.courseId]) { "调课引用未知课程" }
            val t = index.getValue(c.termId)
            require(t.week(x.original)?.let(c::meets) == true && x.original.dayOfWeek.value == c.day) { "原课程日期无效" }
            require(x.date in t.start..t.end && x.first in 1..t.periods.size && x.last in x.first..t.periods.size && x.location.length <= 120) { "调课日期或节次无效" }
        }
        require(extras.map { listOf(it.courseId,it.date,it.first,it.last,it.location) }.distinct().size == extras.size) { "补课安排重复" }
        extras.forEach { x ->
            val c = requireNotNull(courseIndex[x.courseId]) { "补课引用未知课程" }
            val t = index.getValue(c.termId)
            require(x.date in t.start..t.end && x.first in 1..t.periods.size && x.last in x.first..t.periods.size && x.location.length <= 120) { "补课日期或节次无效" }
        }
        if (!allowConflicts) {
            val clash = terms.asSequence().flatMap { Schedule.conflicts(this, it).asSequence() }.firstOrNull()
            require(clash == null) { "课程冲突：${clash?.first?.course?.title} 与 ${clash?.second?.course?.title}" }
        }
        notes.forEach {
            require(it.title.isNotBlank() && it.title.length <= 150 && it.body.length <= 12000 && it.updated >= 0) { "笔记内容不合法" }
        }
        return this
    }
}
data class Occurrence(val course: Course, val date: LocalDate, val start: LocalTime, val end: LocalTime, val sourceKey: String? = null, val schoolZone: ZoneId? = null) {
    val key: String get() = sourceKey ?: "${course.id}:${date}"
    fun begins(zone: ZoneId): Instant = date.atTime(start).atZone(schoolZone ?: zone).toInstant()
    fun finishes(zone: ZoneId): Instant = date.atTime(end).atZone(schoolZone ?: zone).toInstant()
    val time: String get() = "${start}–${end}"
}
object Schedule {
    fun on(data: Data, date: LocalDate, term: Term? = data.term): List<Occurrence> {
        val t = term ?: return emptyList()
        val week = t.week(date) ?: return emptyList()
        val courses = data.courses.filter { it.termId == t.id }.associateBy { it.id }
        val changes = data.changes.filter { it.courseId in courses }
        fun occurrence(c: Course, first: Int, last: Int, location: String, key: String? = null) =
            Occurrence(c.copy(first = first, last = last, location = location), date,
                t.periods[first - 1].start, t.periods[last - 1].end, key, t.schoolZone?.let(ZoneId::of))
        val ordinary = if (date in t.holidays) emptyList() else courses.values.filter { c ->
            c.day == date.dayOfWeek.value && c.meets(week) && changes.none { it.courseId == c.id && it.original == date }
        }.map { occurrence(it, it.first, it.last, it.location) }
        val moved = changes.filter { !it.cancelled && it.date == date }.map {
            occurrence(courses.getValue(it.courseId), it.first, it.last, it.location, "${it.courseId}:${it.original}")
        }
        val extra = data.extras.filter { it.courseId in courses && it.date == date }.map {
            occurrence(courses.getValue(it.courseId), it.first, it.last, it.location, "extra:${it.id}")
        }
        return (ordinary + moved + extra).sortedWith(compareBy({ it.start }, { it.key }))
    }
    fun all(data: Data, term: Term? = data.term): List<Occurrence> = term?.let { t ->
        generateSequence(t.start) { it.plusDays(1).takeIf { next -> next <= t.end } }.flatMap { on(data,it,t).asSequence() }.toList()
    } ?: emptyList()
    fun conflicts(data: Data, term: Term): List<Pair<Occurrence, Occurrence>> {
        val results = mutableListOf<Pair<Occurrence, Occurrence>>()
        for (day in all(data,term).groupBy { it.date }.values) {
            for (i in day.indices) {
                val a = day[i]
                for (j in i + 1 until day.size) {
                    val b = day[j]
                    if (b.start >= a.end) break
                    if (a.start < b.end) {
                        require(results.size < 10_000) { "课程冲突过多，请先检查课表" }
                        results.add(a to b)
                    }
                }
            }
        }
        return results
    }
    fun current(data: Data, now: ZonedDateTime): Occurrence? =
        on(data,now.withZoneSameInstant(data.term?.schoolZone?.let(ZoneId::of) ?: now.zone).toLocalDate()).firstOrNull { now.toInstant() >= it.begins(now.zone) && now.toInstant() < it.finishes(now.zone) }
    fun next(data: Data, now: ZonedDateTime): Occurrence? =
        all(data).firstOrNull { it.begins(now.zone) > now.toInstant() }
    fun nextBoundary(data: Data, now: ZonedDateTime, reminders: Boolean): Instant {
        val local = now.withZoneSameInstant(data.term?.schoolZone?.let(ZoneId::of) ?: now.zone)
        val midnight = local.toLocalDate().plusDays(1).atStartOfDay(local.zone).toInstant()
        val instant = now.toInstant()
        return (all(data).flatMap { o ->
            val begin = o.begins(now.zone)
            if (reminders) listOf(begin.minusSeconds(600), begin, o.finishes(now.zone))
            else listOf(begin, o.finishes(now.zone))
        } + midnight).filter { it > instant }.minOrNull() ?: midnight
    }
}
fun defaultPeriods(): List<Period> = listOf(
    "08:00" to "08:45", "08:55" to "09:40", "10:00" to "10:45", "10:55" to "11:40",
    "14:00" to "14:45", "14:55" to "15:40", "16:00" to "16:45", "16:55" to "17:40"
).map { (a,b) -> Period(LocalTime.parse(a),LocalTime.parse(b)) }
fun <T> List<T>.upsert(value: T, predicate: (T) -> Boolean): List<T> =
    if (any(predicate)) map { if (predicate(it)) value else it } else this + value

fun conflictIdentity(a: Occurrence,b: Occurrence): Set<String> =
    setOf("${a.key}:${a.date}:${a.start}:${a.end}", "${b.key}:${b.date}:${b.start}:${b.end}")

data class WeekCard(val occurrence: Occurrence, val lane: Int)
/** Assign each overlapping lesson its own lane; adjacent lessons can reuse a lane. */
fun weekCards(occurrences: List<Occurrence>): List<WeekCard> {
    val ends = mutableListOf<LocalTime>()
    return occurrences.sortedWith(compareBy({ it.start },{ it.end },{ it.key })).map { o ->
        val available = ends.indexOfFirst { it <= o.start }
        val lane = if (available >= 0) available else ends.size
        if (available >= 0) ends[lane] = o.end else ends.add(o.end)
        WeekCard(o,lane)
    }
}
