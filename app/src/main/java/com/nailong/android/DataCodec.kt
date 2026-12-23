package com.nailong.android

import org.json.JSONArray
import org.json.JSONObject
import java.io.InputStream
import java.time.LocalDate
import java.time.LocalTime

object DataCodec {
    private fun <T> array(items: List<T>, encode: (T) -> JSONObject) = JSONArray().apply { items.forEach { put(encode(it)) } }
    private fun <T> readArray(json: JSONArray, limit: Int, decode: (JSONObject) -> T): List<T> {
        require(json.length() <= limit) { "数据数量超出限制" }
        return List(json.length()) { decode(json.getJSONObject(it)) }
    }
    fun encode(data: Data): String = JSONObject().apply {
        put("schema",2); put("allowConflicts",data.allowConflicts); put("activeTerm",data.activeTerm ?: JSONObject.NULL)
        put("terms",array(data.terms) { t -> JSONObject().apply {
            put("id",t.id); put("name",t.name); put("start",t.start.toString()); put("weeks",t.weeks)
            put("endDate",t.endDate?.toString() ?: JSONObject.NULL)
            put("holidays",JSONArray(t.holidays.map { it.toString() })); put("schoolZone",t.schoolZone ?: JSONObject.NULL)
            put("periods",array(t.periods) { p -> JSONObject().put("start",p.start.toString()).put("end",p.end.toString()) })
        } })
        put("courses",array(data.courses) { c -> JSONObject().apply {
            put("id",c.id); put("termId",c.termId); put("title",c.title); put("location",c.location); put("teacher",c.teacher)
            put("day",c.day); put("first",c.first); put("last",c.last); put("firstWeek",c.firstWeek); put("lastWeek",c.lastWeek); put("pattern",c.pattern.name)
            put("selectedWeeks",c.selectedWeeks?.let { JSONArray(it.sorted()) } ?: JSONObject.NULL)
            put("color",c.color); put("memo",c.memo); put("extraOnly",c.extraOnly)
        } })
        put("changes",array(data.changes) { x -> JSONObject().put("courseId",x.courseId).put("original",x.original.toString())
            .put("cancelled",x.cancelled).put("date",x.date.toString()).put("first",x.first).put("last",x.last).put("location",x.location) })
        put("extras",array(data.extras) { x -> JSONObject().put("id",x.id).put("courseId",x.courseId).put("date",x.date.toString())
            .put("first",x.first).put("last",x.last).put("location",x.location) })
        put("notes",array(data.notes) { n -> JSONObject().apply {
            put("id",n.id); put("title",n.title); put("body",n.body); put("done",n.done); put("updated",n.updated); put("pinned",n.pinned); put("favorite",n.favorite); put("deleted",n.deleted ?: JSONObject.NULL)
        } })
    }.toString()
    fun decode(text: String): Data {
        val j = JSONObject(text)
        require(j.getInt("schema") in 1..2) { "不支持此备份版本" }
        return Data(
            terms = readArray(j.getJSONArray("terms"),40) { t ->
                Term(t.getString("id"),t.getString("name"),LocalDate.parse(t.getString("start")),t.getInt("weeks"),
                    readArray(t.getJSONArray("periods"),20) { Period(LocalTime.parse(it.getString("start")),LocalTime.parse(it.getString("end"))) },
                    if (t.isNull("endDate")) null else LocalDate.parse(t.getString("endDate")),
                    t.optJSONArray("holidays")?.let { arr -> List(arr.length()) { LocalDate.parse(arr.getString(it)) }.toSet() } ?: emptySet(),
                    if (t.isNull("schoolZone")) null else t.getString("schoolZone"))
            },
            activeTerm = if (j.isNull("activeTerm")) null else j.getString("activeTerm"),
            courses = readArray(j.getJSONArray("courses"),1000) { c ->
                Course(c.getString("id"),c.getString("termId"),c.getString("title"),c.getString("location"),c.getString("teacher"),
                    c.getInt("day"),c.getInt("first"),c.getInt("last"),c.getInt("firstWeek"),c.getInt("lastWeek"),WeekPattern.valueOf(c.getString("pattern")),
                    c.optJSONArray("selectedWeeks")?.let { arr -> List(arr.length()) { arr.getInt(it) }.toSet() },
                    c.optString("color","#6F83BC"),c.optString("memo",""),c.optBoolean("extraOnly"))
            },
            notes = readArray(j.getJSONArray("notes"),1500) { n ->
                Note(n.getString("id"),n.getString("title"),n.getString("body"),n.getBoolean("done"),n.getLong("updated"),n.optBoolean("pinned"),n.optBoolean("favorite"),if (n.isNull("deleted")) null else n.getLong("deleted"))
            },
            changes = readArray(j.optJSONArray("changes") ?: JSONArray(),2000) { x ->
                CourseChange(x.getString("courseId"),LocalDate.parse(x.getString("original")),x.getBoolean("cancelled"),
                    LocalDate.parse(x.getString("date")),x.getInt("first"),x.getInt("last"),x.getString("location"))
            },
            extras = readArray(j.optJSONArray("extras") ?: JSONArray(),2000) { x ->
                ExtraLesson(x.getString("id"),x.getString("courseId"),LocalDate.parse(x.getString("date")),x.getInt("first"),x.getInt("last"),x.getString("location"))
            },
            allowConflicts = j.optBoolean("allowConflicts")
        ).validated()
    }
    const val MAX_BYTES = 16 * 1024 * 1024
    fun read(input: InputStream): Data = input.use {
        val bytes = it.readNBytes(MAX_BYTES + 1)
        require(bytes.size <= MAX_BYTES) { "备份文件过大" }
        decode(bytes.toString(Charsets.UTF_8))
    }
}
