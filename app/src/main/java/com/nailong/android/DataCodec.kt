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
        put("schema",1); put("activeTerm",data.activeTerm ?: JSONObject.NULL)
        put("terms",array(data.terms) { t -> JSONObject().apply {
            put("id",t.id); put("name",t.name); put("start",t.start.toString()); put("weeks",t.weeks)
            put("periods",array(t.periods) { p -> JSONObject().put("start",p.start.toString()).put("end",p.end.toString()) })
        } })
        put("courses",array(data.courses) { c -> JSONObject().apply {
            put("id",c.id); put("termId",c.termId); put("title",c.title); put("location",c.location); put("teacher",c.teacher)
            put("day",c.day); put("first",c.first); put("last",c.last); put("firstWeek",c.firstWeek); put("lastWeek",c.lastWeek); put("pattern",c.pattern.name)
        } })
        put("notes",array(data.notes) { n -> JSONObject().apply {
            put("id",n.id); put("title",n.title); put("body",n.body); put("done",n.done); put("updated",n.updated)
        } })
    }.toString()
    fun decode(text: String): Data {
        val j = JSONObject(text)
        require(j.getInt("schema") == 1) { "不支持此备份版本" }
        return Data(
            terms = readArray(j.getJSONArray("terms"),40) { t ->
                Term(t.getString("id"),t.getString("name"),LocalDate.parse(t.getString("start")),t.getInt("weeks"),
                    readArray(t.getJSONArray("periods"),20) { Period(LocalTime.parse(it.getString("start")),LocalTime.parse(it.getString("end"))) })
            },
            activeTerm = if (j.isNull("activeTerm")) null else j.getString("activeTerm"),
            courses = readArray(j.getJSONArray("courses"),500) { c ->
                Course(c.getString("id"),c.getString("termId"),c.getString("title"),c.getString("location"),c.getString("teacher"),
                    c.getInt("day"),c.getInt("first"),c.getInt("last"),c.getInt("firstWeek"),c.getInt("lastWeek"),WeekPattern.valueOf(c.getString("pattern")))
            },
            notes = readArray(j.getJSONArray("notes"),1500) { n ->
                Note(n.getString("id"),n.getString("title"),n.getString("body"),n.getBoolean("done"),n.getLong("updated"))
            }
        ).validated()
    }
    const val MAX_BYTES = 16 * 1024 * 1024
    fun read(input: InputStream): Data = input.use {
        val bytes = it.readNBytes(MAX_BYTES + 1)
        require(bytes.size <= MAX_BYTES) { "备份文件过大" }
        decode(bytes.toString(Charsets.UTF_8))
    }
}
