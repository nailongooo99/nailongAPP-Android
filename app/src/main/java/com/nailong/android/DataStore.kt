package com.nailong.android

import android.content.Context
import android.util.AtomicFile
import java.io.File

class DataStore(context: Context) {
    private val file = AtomicFile(File(context.filesDir,"nailong-v1.json"))
    private val prefs = context.getSharedPreferences("device",Context.MODE_PRIVATE)
    // A damaged file must never be silently overwritten.
    fun load(): Data = synchronized(lock) {
        try { DataCodec.read(file.openRead()) }
        catch (e: java.io.FileNotFoundException) {
            if (file.baseFile.exists() || File(file.baseFile.path + ".bak").exists()) throw e
            Data()
        }
    }
    fun save(data: Data) = synchronized(lock) {
        val bytes = DataCodec.encode(data.validated()).toByteArray(Charsets.UTF_8)
        require(bytes.size <= DataCodec.MAX_BYTES) { "数据太大" }
        val stream = file.startWrite()
        try { stream.write(bytes); file.finishWrite(stream) }
        catch (e: Exception) { file.failWrite(stream); throw e }
    }
    var reminders: Boolean
        get() = prefs.getBoolean("reminders",false)
        set(value) { prefs.edit().putBoolean("reminders",value).apply() }
    var sync: Boolean
        get() = prefs.getBoolean("calendar_sync",false)
        set(value) { prefs.edit().putBoolean("calendar_sync",value).apply() }
    var tracking: String?
        get() = prefs.getString("tracking",null)
        set(value) { prefs.edit().putString("tracking",value).apply() }
    var reminderSent: String?
        get() = prefs.getString("reminder_sent",null)
        set(value) { prefs.edit().putString("reminder_sent",value).apply() }
    companion object { private val lock = Any() }
}
