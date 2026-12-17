package com.nailong.app

import android.content.*
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Base64
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import android.app.Application
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONObject
import org.json.JSONArray
import java.io.*
import java.time.Instant
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import java.util.zip.ZipEntry

internal class Records(context:Context):SQLiteOpenHelper(context,"nailong.db",null,1) {
    override fun onCreate(db:SQLiteDatabase) {
        db.execSQL("CREATE TABLE record (kind TEXT NOT NULL, id TEXT NOT NULL, position INTEGER NOT NULL, payload TEXT NOT NULL, PRIMARY KEY(kind,id))")
        db.execSQL("CREATE INDEX record_order ON record(kind, position)")
    }
    override fun onUpgrade(db:SQLiteDatabase,oldVersion:Int,newVersion:Int) = error("需要数据库迁移")
    @Synchronized fun load():JSONObject {
        val d=emptyData()
        readableDatabase.rawQuery("SELECT kind,payload FROM record ORDER BY kind,position",null).use{ c->
            while(c.moveToNext()){
                val type=c.getString(0);val row=JSONObject(c.getString(1))
                if(type=="state")row.keys().forEach{d.put(it,row.get(it))}
                else if(type in tables)d.getJSONArray(type).put(row)
            }
        }
        return d
    }
    @Synchronized fun save(d:JSONObject) {
        validate(d)
        val db=writableDatabase
        db.beginTransaction()
        try {
            val desired=mutableMapOf<Pair<String,String>,Pair<Int,String>>()
            val state=d.copyJson().apply{tables.forEach{remove(it)}}
            desired["state" to "state"]=0 to state.toString()
            tables.forEach{t->d.arr(t).forEachIndexed{i,r->desired[t to r.id()]=i to r.toString()}}
            val existing=mutableMapOf<Pair<String,String>,Pair<Int,String>>()
            db.rawQuery("SELECT kind,id,position,payload FROM record",null).use{c->while(c.moveToNext())existing[c.getString(0) to c.getString(1)]=c.getInt(2) to c.getString(3)}
            (existing.keys-desired.keys).forEach{(t,id)->db.delete("record","kind=? AND id=?",arrayOf(t,id))}
            desired.forEach{(k,v)->if(existing[k]!=v)db.insertWithOnConflict("record",null,ContentValues().apply{put("kind",k.first);put("id",k.second);put("position",v.first);put("payload",v.second)},SQLiteDatabase.CONFLICT_REPLACE).also{check(it!=-1L)}}
            db.setTransactionSuccessful()
        } finally { db.endTransaction() }
    }
}
internal const val MAX_ATTACHMENT=100_000_000L
internal fun InputStream.copyBounded(out:OutputStream,max:Long):Long {
    var total=0L;val buffer=ByteArray(65536)
    while(true){val n=read(buffer);if(n<0)break;total+=n;require(total<=max){"文件超过大小限制"};out.write(buffer,0,n)}
    return total
}
internal fun InputStream.readBounded(max:Long)=ByteArrayOutputStream().also{copyBounded(it,max)}.toByteArray()
internal class Files(private val context:Context) {
    private val dir=File(context.filesDir,"attachments").apply{mkdirs()}
    fun file(key:String):File { require(runCatching{java.util.UUID.fromString(key).toString().equals(key,true)}.getOrDefault(false)){"附件索引无效"};return File(dir,key) }
    fun add(name:String,source:InputStream,id:String=uid()):JSONObject {
        val key=uid();val target=file(key)
        try{val n=source.use{input->target.outputStream().use{input.copyBounded(it,MAX_ATTACHMENT)}};return json("id" to id,"name" to name.take(240),"key" to key,"byteCount" to n)}
        catch(e:Exception){target.delete();throw e}
    }
    fun add(uri:Uri):JSONObject {
        val name=context.contentResolver.query(uri,arrayOf(OpenableColumns.DISPLAY_NAME),null,null,null)?.use{if(it.moveToFirst())it.getString(0)else null} ?: "附件"
        return add(name,context.contentResolver.openInputStream(uri)?:error("文件无法读取"))
    }
    fun eachAttachment(d:JSONObject,action:(JSONObject)->Unit) {
        for(t in listOf("notes","studyTasks"))for(r in d.arr(t)){
            r.arr("attachments").forEach(action)
            if(t=="notes")r.arr("revisions").forEach{it.arr("attachments").forEach(action)}
        }
    }
    fun importInline(d:JSONObject) {
        eachAttachment(d){a->
            require(a.has("data")){"备份附件缺少内联数据，请使用完整 JSON 备份或 Android ZIP"}
            val encoded=a.getString("data");require(encoded.length<=133_333_340){"附件超过 100 MB"}
            val b=add(a.str("name"),ByteArrayInputStream(Base64.decode(encoded,Base64.DEFAULT)),a.id())
            a.remove("data");a.put("key",b.getString("key"));a.put("byteCount",b.getLong("byteCount"))
        }
    }
    fun writeZip(d:JSONObject,out:OutputStream) {
        val keys=linkedMapOf<String,Long>()
        eachAttachment(d){a->val k=a.str("key");val n=a.getLong("byteCount");require(n in 0..MAX_ATTACHMENT && file(k).isFile && file(k).length()==n){"附件缺失或损坏"};require(keys.put(k,n).let{it==null||it==n}){"附件大小冲突"}}
        ZipOutputStream(out).use{z->
            z.putNextEntry(ZipEntry("manifest.json"));z.write(json("format" to "nailong-android","version" to 1,"data" to d).toString().toByteArray());z.closeEntry()
            keys.forEach{(k,n)->z.putNextEntry(ZipEntry("files/"+k));file(k).inputStream().use{require(it.copyBounded(z,n)==n)};z.closeEntry()}
        }
    }
    fun readZip(input:InputStream):JSONObject {
        val staging=File(context.cacheDir,"restore-"+uid()).apply{mkdirs()}
        try {
            var manifest:JSONObject?=null;val found=mutableMapOf<String,File>();var total=0L
            ZipInputStream(input).use{z->while(true){
                val e=z.nextEntry?:break;require(!e.isDirectory){"非法备份条目"}
                if(e.name=="manifest.json"){require(manifest==null);manifest=JSONObject(String(z.readBounded(32_000_000),Charsets.UTF_8))}
                else {require(e.name.startsWith("files/") && found.size<10000){"非法备份路径"};val k=e.name.removePrefix("files/");file(k);require(k !in found){"重复备份条目"};val f=File(staging,k);val size=f.outputStream().use{z.copyBounded(it,MAX_ATTACHMENT)};total+=size;require(total<=1_000_000_000L){"备份解压超过 1 GB"};found[k]=f}
                z.closeEntry()
            }}
            val m=manifest?:error("缺少清单");require(m.str("format")=="nailong-android" && m.optInt("version")==1){"未知备份版本"}
            val d=m.getJSONObject("data");validate(d)
            val mapped=mutableMapOf<String,JSONObject>()
            eachAttachment(d){a->val k=a.str("key");val f=found[k]?:error("缺少附件");require(f.length()==a.getLong("byteCount")){"附件长度不匹配"}}
            eachAttachment(d){a->val k=a.str("key");val f=found.getValue(k);val dest=mapped.getOrPut(k){add(a.str("name"),f.inputStream(),a.id())};a.put("key",dest.str("key"))}
            return d
        } finally { staging.deleteRecursively() }
    }
}
internal fun mergeData(local:JSONObject,incoming:JSONObject):JSONObject {
    val d=local.copyJson()
    tables.forEach{t->val existing=d.arr(t);val ids=existing.map{it.id()}.toSet();d.setRows(t,existing+incoming.arr(t).filter{it.id() !in ids})}
    if(d.str("activeSemesterID").isBlank()) d.put("activeSemesterID",incoming.opt("activeSemesterID")?:JSONObject.NULL)
    normalizeSubjects(d);validate(d);return d
}
internal class NailongModel(app:Application):AndroidViewModel(app) {
    private val context=app.applicationContext
    private val db=Records(context)
    val files=Files(context)
    private val lock=Mutex()
    private val _data=MutableStateFlow<JSONObject?>(null)
    val data=_data.asStateFlow()
    val message=MutableStateFlow("")
    val busy=MutableStateFlow(false)
    init { viewModelScope.launch { try{_data.value=withContext(Dispatchers.IO){db.load().also{validate(it)}};refresh()}catch(e:Exception){message.value="数据库读取失败：${e.message}"} } }
    fun change(block:(JSONObject)->Unit)=operation{old->old.copyJson().also(block)}
    fun operation(block:(JSONObject)->JSONObject) {
        viewModelScope.launch {
            lock.withLock {
                val old=_data.value?:return@withLock
                busy.value=true
                try{val next=withContext(Dispatchers.IO){block(old).also{normalizeSubjects(it);validate(it);db.save(it)}};_data.value=next; refresh()}
                catch(e:Exception){message.value=e.message?:"操作失败"} finally{busy.value=false}
            }
        }
    }
    fun action(block:(JSONObject)->Unit) { viewModelScope.launch{lock.withLock{busy.value=true;try{withContext(Dispatchers.IO){block(_data.value?:error("数据库未加载"))};message.value="操作完成"}catch(e:Exception){message.value=e.message?:"操作失败"}finally{busy.value=false}}} }
    fun refresh() { viewModelScope.launch(Dispatchers.IO){lock.withLock{val d=_data.value?:return@withLock;runCatching{SystemBridge.refresh(context,d)}.onFailure{message.value="提醒更新失败：${it.message}"}}} }
    fun tick(){ val t=_data.value?.optJSONObject("timerSession")?:return;if(t.instant("end")?.let{it<=Instant.now()}==true)change{finishTimer(it)} }
    fun restore(uri:Uri,merge:Boolean) = operation{old->
        val stream=context.contentResolver.openInputStream(uri)?:error("无法读取文件")
        val incoming=stream.buffered().use{b->b.mark(4);val first=b.read();val second=b.read();b.reset();if(first==80&&second==75)files.readZip(b)else{
            val j=parseJson(String(b.readBounded(64_000_000),Charsets.UTF_8));require(j.optInt("schemaVersion")==1 && j.has("data")){"非完整备份 JSON"};j.getJSONObject("data").also{validate(it);files.importInline(it)}
        }}
        incoming.remove("timerSession");incoming.settings().put("appLock",false);incoming.settings().remove("lockMethods");incoming.settings().put("calendarSync",false)
        if(merge)mergeData(old,incoming)else incoming
    }
    override fun onCleared(){db.close();super.onCleared()}
}
