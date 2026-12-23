package com.nailong.android

import java.time.*
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters
import java.util.UUID

fun newId(): String = UUID.randomUUID().toString()
data class Period(val start: LocalTime, val end: LocalTime)
data class Term(val id: String, val name: String, val start: LocalDate, val weeks: Int, val periods: List<Period>) {
    val monday: LocalDate get() = start.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
    val end: LocalDate get() = monday.plusWeeks(weeks.toLong()).minusDays(1)
    fun week(date: LocalDate): Int? = if (date < start || date > end) null
        else (ChronoUnit.DAYS.between(monday, date) / 7).toInt() + 1
}
enum class WeekPattern { ALL, ODD, EVEN }
data class Course(
    val id: String, val termId: String, val title: String, val location: String,
    val teacher: String, val day: Int, val first: Int, val last: Int,
    val firstWeek: Int, val lastWeek: Int, val pattern: WeekPattern
) {
    fun meets(week: Int): Boolean = week in firstWeek..lastWeek && when (pattern) {
        WeekPattern.ALL -> true
        WeekPattern.ODD -> week % 2 == 1
        WeekPattern.EVEN -> week % 2 == 0
    }
}
data class Note(val id: String, val title: String, val body: String, val done: Boolean, val updated: Long)
data class Data(
    val terms: List<Term> = emptyList(), val activeTerm: String? = null,
    val courses: List<Course> = emptyList(), val notes: List<Note> = emptyList()
) {
    val term: Term? get() = terms.firstOrNull { it.id == activeTerm }
    fun validated(): Data {
        require(terms.size <= 40 && courses.size <= 500 && notes.size <= 1500) { "数据数量超出限制" }
        fun validId(id: String) = id.length in 1..80 && id.all { it.isLetterOrDigit() || it == '-' || it == '_' }
        fun <T> unique(items: List<T>, get: (T) -> String) = items.map(get).let { ids -> ids.all(::validId) && ids.distinct().size == ids.size }
        require(unique(terms, Term::id) && unique(courses, Course::id) && unique(notes, Note::id)) { "存在无效或重复标识" }
        require(if (terms.isEmpty()) activeTerm == null else terms.any { it.id == activeTerm }) { "当前学期无效" }
        terms.forEach { t ->
            require(t.name.isNotBlank() && t.name.length <= 100) { "学期名称不能为空或过长" }
            require(t.start.year in 1900..2200 && t.weeks in 1..30 && t.periods.size in 1..20) { "日期、周数或节数不合法" }
            require(t.periods.all { it.start < it.end && it.start.second == 0 && it.end.second == 0 && it.start.nano == 0 && it.end.nano == 0 }
                && t.periods.zipWithNext().all { (a,b) -> a.end <= b.start }) { "各节须按时间顺序排列且不能重叠" }
        }
        val index = terms.associateBy { it.id }
        courses.forEach { c ->
            val t = requireNotNull(index[c.termId]) { "课程所属学期不存在" }
            require(c.title.isNotBlank() && c.title.length <= 120 && c.location.length <= 120 && c.teacher.length <= 120) { "课程名称不能为空或文字过长" }
            require(c.day in 1..7 && c.first in 1..t.periods.size && c.last in c.first..t.periods.size) { "星期或节次不合法" }
            require(c.firstWeek in 1..t.weeks && c.lastWeek in c.firstWeek..t.weeks &&
                (c.firstWeek..c.lastWeek).any { week -> c.meets(week) && t.monday.plusWeeks((week - 1).toLong()).plusDays((c.day - 1).toLong()) >= t.start }) { "周次范围不合法，或该范围内没有实际上课日期" }
        }
        // 同学期相同日期和节次不能重复占用；允许不同学期有独立课表。
        courses.groupBy { it.termId to it.day }.values.forEach { group ->
            for (i in group.indices) for (j in i + 1 until group.size) {
                val a = group[i]; val b = group[j]
                require(a.first > b.last || b.first > a.last ||
                    (maxOf(a.firstWeek,b.firstWeek)..minOf(a.lastWeek,b.lastWeek)).none { week ->
                        val term = index.getValue(a.termId)
                        a.meets(week) && b.meets(week) && term.monday.plusWeeks((week - 1).toLong()).plusDays((a.day - 1).toLong()) >= term.start
                    }) {
                    "课程冲突：${a.title} 与 ${b.title}"
                }
            }
        }
        notes.forEach {
            require(it.title.isNotBlank() && it.title.length <= 150 && it.body.length <= 12000 && it.updated >= 0) { "笔记内容不合法" }
        }
        return this
    }
}
data class Occurrence(val course: Course, val date: LocalDate, val start: LocalTime, val end: LocalTime) {
    val key: String get() = "${course.id}:${date}"
    fun begins(zone: ZoneId): Instant = date.atTime(start).atZone(zone).toInstant()
    fun finishes(zone: ZoneId): Instant = date.atTime(end).atZone(zone).toInstant()
    val time: String get() = "${start}–${end}"
}
object Schedule {
    fun on(data: Data, date: LocalDate, term: Term? = data.term): List<Occurrence> {
        val t = term ?: return emptyList()
        val week = t.week(date) ?: return emptyList()
        return data.courses.asSequence().filter { it.termId == t.id && it.day == date.dayOfWeek.value && it.meets(week) }
            .map { Occurrence(it, date, t.periods[it.first - 1].start, t.periods[it.last - 1].end) }
            .sortedBy { it.start }.toList()
    }
    fun all(data: Data): List<Occurrence> = data.term?.let { t ->
        generateSequence(t.start) { it.plusDays(1).takeIf { next -> next <= t.end } }.flatMap { on(data,it,t).asSequence() }.toList()
    } ?: emptyList()
    fun current(data: Data, now: ZonedDateTime): Occurrence? =
        on(data,now.toLocalDate()).firstOrNull { now.toInstant() >= it.begins(now.zone) && now.toInstant() < it.finishes(now.zone) }
    fun next(data: Data, now: ZonedDateTime): Occurrence? =
        all(data).firstOrNull { it.begins(now.zone) > now.toInstant() }
    fun nextBoundary(data: Data, now: ZonedDateTime, reminders: Boolean): Instant {
        val midnight = now.toLocalDate().plusDays(1).atStartOfDay(now.zone).toInstant()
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
