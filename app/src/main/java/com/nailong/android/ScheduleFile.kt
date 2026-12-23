package com.nailong.android

import org.json.JSONArray
import org.json.JSONObject
import org.json.JSONTokener
import java.time.LocalDate
import java.time.LocalTime
import java.time.DayOfWeek
import java.time.temporal.TemporalAdjusters
import java.time.temporal.ChronoUnit
import java.nio.ByteBuffer
import java.nio.charset.CodingErrorAction
import java.io.InputStream

/** Independent iOS ScheduleFile v1, not an application backup. */
object ScheduleFile {
    const val MAX_BYTES = 5_000_000
    private fun array(j: JSONObject, key: String, max: Int, optional: Boolean = false): List<JSONObject> {
        val a = if (optional && j.isNull(key)) JSONArray() else j.getJSONArray(key)
        require(a.length() <= max) { "$key 记录过多" }
        return List(a.length()) { a.getJSONObject(it) }
    }
    private fun integer(j: JSONObject, key: String): Int {
        val v = j.get(key)
        require(v is Number && v.toDouble() == v.toInt().toDouble()) { "$key 必须是整数" }
        return v.toInt()
    }
    private fun string(j: JSONObject, key: String, fallback: String? = null): String {
        if (j.isNull(key) && fallback != null) return fallback
        return j.get(key) as? String ?: error("$key 必须是字符串")
    }
    private fun flag(j: JSONObject, key: String, fallback: Boolean = false): Boolean =
        if (j.isNull(key)) fallback else j.get(key) as? Boolean ?: error("$key 必须是布尔值")
    fun read(input: InputStream): Data = input.use {
        val bytes = it.readNBytes(MAX_BYTES + 1)
        require(bytes.size in 1..MAX_BYTES) { "文件为空或超过 5 MB" }
        val charset = if (bytes.size >= 2 && ((bytes[0] == 0xff.toByte() && bytes[1] == 0xfe.toByte()) ||
            (bytes[0] == 0xfe.toByte() && bytes[1] == 0xff.toByte()))) Charsets.UTF_16 else Charsets.UTF_8
        decode(charset.newDecoder().onMalformedInput(CodingErrorAction.REPORT)
            .onUnmappableCharacter(CodingErrorAction.REPORT).decode(ByteBuffer.wrap(bytes)).toString())
    }
    fun decode(input: String): Data {
        require(input.toByteArray(Charsets.UTF_8).size <= MAX_BYTES) { "课表超过 5 MB" }
        var text = input.trim { it.isWhitespace() || it == '\uFEFF' }
        if (text.startsWith("```")) {
            val lines = text.lines()
            require(lines.size >= 3 && lines.first().trim().lowercase() in listOf("```","```json") &&
                lines.last().trim() == "```") { "请粘贴完整 JSON 代码块" }
            text = lines.drop(1).dropLast(1).joinToString("\n").trim()
        }
        require(text.startsWith("{") && text.endsWith("}")) { "课表必须是 JSON 对象" }
        val tokener = JSONTokener(text)
        val j = tokener.nextValue() as? JSONObject ?: error("课表不是 JSON 对象")
        require(tokener.nextClean() == '\u0000' && integer(j,"schemaVersion") == 1) { "不支持的课表版本或多余内容" }
        val semester = j.getJSONObject("semester")
        val start = LocalDate.parse(string(semester,"startDate"))
        val end = LocalDate.parse(string(semester,"endDate"))
        require(end >= start && start.year in 1900..2200 && end.year in 1900..2200) { "学期日期不合法" }
        val monday = start.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        val weeks = (ChronoUnit.DAYS.between(monday,end)/7 + 1).toInt()
        require(weeks in 1..30) { "学期周数不合法" }
        val periods = array(j,"periods",20).sortedBy { integer(it,"number") }.mapIndexed { idx, p ->
            require(integer(p,"number") == idx + 1) { "节次编号必须连续" }
            Period(LocalTime.parse(string(p,"start")),LocalTime.parse(string(p,"end")))
        }
        val holidays = if (semester.isNull("holidays")) JSONArray() else semester.getJSONArray("holidays")
        require(holidays.length() <= 220) { "放假日期过多" }
        val term = Term(newId(),string(semester,"name"),start,weeks,periods,end,
            List(holidays.length()) { LocalDate.parse(holidays.getString(it)) }.toSet(),
            if (semester.isNull("schoolTimeZone")) null else string(semester,"schoolTimeZone"))
        val map = linkedMapOf<String,Course>()
        for (e in array(j,"courses",1000)) {
            val external = string(e,"id")
            require(external.isNotBlank() && external.length <= 256 && external !in map) { "课程 ID 重复或无效" }
            val w = e.getJSONArray("weeks")
            require(w.length() <= 30) { "周次过多" }
            val selected = List(w.length()) { idx ->
                val v = w.get(idx)
                require(v is Number && v.toDouble() == v.toInt().toDouble()) { "周次必须是整数" }
                v.toInt()
            }
            require(selected.distinct().size == selected.size) { "周次重复" }
            map[external] = Course(newId(),term.id,string(e,"name"),string(e,"location",""),string(e,"teacher",""),
                integer(e,"weekday"),integer(e,"startPeriod"),integer(e,"endPeriod"),1,weeks,WeekPattern.ALL,selected.toSet(),
                string(e,"color","#6F83BC"),string(e,"notes",""),flag(e,"extraOnly"))
        }
        fun course(x: JSONObject) = requireNotNull(map[string(x,"courseId")]) { "引用未知课程" }
        val changes = array(j,"changes",2000,true).map { x ->
            val c = course(x)
            val original = LocalDate.parse(string(x,"originalDate"))
            require(!x.isNull("cancelled")) { "缺少 cancelled" }
            CourseChange(c.id,original,flag(x,"cancelled"),LocalDate.parse(string(x,"newDate",original.toString())),
                if (x.isNull("startPeriod")) c.first else integer(x,"startPeriod"),
                if (x.isNull("endPeriod")) c.last else integer(x,"endPeriod"),string(x,"location",c.location))
        }
        val extras = array(j,"extraLessons",2000,true).map { x ->
            val c = course(x)
            ExtraLesson(newId(),c.id,LocalDate.parse(string(x,"date")),integer(x,"startPeriod"),integer(x,"endPeriod"),string(x,"location",c.location))
        }
        val imported = Data(listOf(term),term.id,map.values.toList(),changes=changes,extras=extras,allowConflicts=true).validated()
        return imported.copy(allowConflicts = Schedule.conflicts(imported,term).isNotEmpty())
    }
    fun encode(data: Data, term: Term = requireNotNull(data.term) { "请先设置学期" }): String {
        val courses = data.courses.filter { it.termId == term.id }
        val ids = courses.map { it.id }.toSet()
        val semester = JSONObject().put("name",term.name).put("startDate",term.start.toString())
            .put("endDate",term.end.toString()).put("holidays",JSONArray(term.holidays.sorted().map { it.toString() }))
        term.schoolZone?.let { semester.put("schoolTimeZone",it) } // optional Android extension; iOS ignores it
        return JSONObject().put("schemaVersion",1).put("semester",semester)
            .put("periods",JSONArray(term.periods.mapIndexed { n,p -> JSONObject().put("number",n+1).put("start",p.start.toString()).put("end",p.end.toString()) }))
            .put("courses",JSONArray(courses.map { c -> JSONObject().put("id",c.id).put("name",c.title).put("teacher",c.teacher)
                .put("location",c.location).put("weekday",c.day).put("startPeriod",c.first).put("endPeriod",c.last)
                .put("weeks",JSONArray((1..term.weeks).filter(c::meets))).put("color",c.color).put("notes",c.memo).put("extraOnly",c.extraOnly) }))
            .put("changes",JSONArray(data.changes.filter { it.courseId in ids }.map { x -> JSONObject().put("courseId",x.courseId)
                .put("originalDate",x.original.toString()).put("cancelled",x.cancelled).put("newDate",x.date.toString())
                .put("startPeriod",x.first).put("endPeriod",x.last).put("location",x.location) }))
            .put("extraLessons",JSONArray(data.extras.filter { it.courseId in ids }.map { x -> JSONObject().put("courseId",x.courseId)
                .put("date",x.date.toString()).put("startPeriod",x.first).put("endPeriod",x.last).put("location",x.location) })).toString(2)
    }
    /** Add only, never silently replace a matching term. */
    fun add(current: Data, incoming: Data): Data {
        val t = requireNotNull(incoming.term)
        require(current.terms.none { it.name == t.name && it.start == t.start && it.end == t.end }) { "已有相同学期；为避免误覆盖，本版本拒绝重复导入" }
        return current.copy(terms=current.terms + t,activeTerm=t.id,courses=current.courses + incoming.courses,
            changes=current.changes + incoming.changes,extras=current.extras + incoming.extras,
            allowConflicts=current.allowConflicts || incoming.allowConflicts).validated()
    }
}
