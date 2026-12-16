package com.nailong.app.data

import android.content.Context
import androidx.room.*
import com.nailong.app.domain.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.encodeToString
import kotlinx.serialization.decodeFromString

@Entity(tableName="records",primaryKeys=["kind","id"])
data class Record(val kind:String,val id:String,val position:Int,val payload:String)
@Dao interface Records {
    @Query("SELECT * FROM records ORDER BY kind, position") suspend fun all():List<Record>
    @Upsert suspend fun upsert(rows:List<Record>)
    @Delete suspend fun delete(rows:List<Record>)
}
@Database(entities=[Record::class],version=1,exportSchema=true)
abstract class NailongDb:RoomDatabase(){abstract fun records():Records}
class Repository(context:Context){
    private val db=Room.databaseBuilder(context.applicationContext,NailongDb::class.java,"nailong.db").build()
    private val mutex=Mutex()
    private val _data=MutableStateFlow<Data?>(null)
    val data=_data.asStateFlow()
    suspend fun load():Data=mutex.withLock {
        _data.value ?: withContext(Dispatchers.IO){Domain.validate(decode(db.records().all()))}.also{_data.value=it}
    }
    // 串行化写入，Room 事务仅更新变化的记录；提交成功后才发布新状态。
    suspend fun change(block:(Data)->Data):Data=mutex.withLock {
        withContext(Dispatchers.IO){
            val previous=db.records().all()
            val old=_data.value?:decode(previous)
            val next=Domain.validate(Domain.normalize(block(old)))
            val rows=encode(next)
            val map=rows.associateBy{it.kind to it.id}
            val oldMap=previous.associateBy{it.kind to it.id}
            db.withTransaction{
                val removed=previous.filter{(it.kind to it.id) !in map}
                val changed=rows.filter{oldMap[it.kind to it.id]!=it}
                if(removed.isNotEmpty())db.records().delete(removed)
                if(changed.isNotEmpty())db.records().upsert(changed)
            }
            _data.value=next
            next
        }
    }
    private fun encode(d:Data):List<Record> = buildList {
        add(Record("state","state",0,codec.encodeToString(d.copy(semesters=emptyList(),courses=emptyList(),changes=emptyList(),extraLessons=null,events=emptyList(),folders=emptyList(),notes=emptyList(),courseSubjects=null,studyTasks=null,taskListRecords=null,examRecords=null,focusRecords=null))))
        fun <T> rows(kind:String,list:List<T>,id:(T)->String,encode:(T)->String){list.forEachIndexed{i,x->add(Record(kind,id(x),i,encode(x)))}}
        rows("semester",d.semesters,{it.id},{codec.encodeToString(it)})
        rows("course",d.courses,{it.id},{codec.encodeToString(it)})
        rows("subject",d.subjects,{it.id},{codec.encodeToString(it)})
        rows("change",d.changes,{it.id},{codec.encodeToString(it)})
        d.extras.forEachIndexed { index, item -> add(Record("extra", item.id, index, codec.encodeToString(item))) }
        rows("event",d.events,{it.id},{codec.encodeToString(it)})
        rows("folder",d.folders,{it.id},{codec.encodeToString(it)})
        rows("note",d.notes,{it.id},{codec.encodeToString(it)})
        rows("task",d.tasks,{it.id},{codec.encodeToString(it)})
        rows("list",d.lists,{it.id},{codec.encodeToString(it)})
        rows("exam",d.exams,{it.id},{codec.encodeToString(it)})
        rows("focus",d.focus,{it.id},{codec.encodeToString(it)})
    }
    private inline fun <reified T> List<Record>.of(kind:String):List<T> = filter{it.kind==kind}.map{codec.decodeFromString<T>(it.payload)}
    private fun decode(r:List<Record>):Data{
        val s=r.of<Data>("state").singleOrNull()?:Data()
        return s.copy(semesters=r.of("semester"),courses=r.of("course"),courseSubjects=r.of("subject"),changes=r.of("change"),extraLessons=r.of<Extra>("extra"),events=r.of("event"),folders=r.of("folder"),notes=r.of("note"),studyTasks=r.of("task"),taskListRecords=r.of("list"),examRecords=r.of("exam"),focusRecords=r.of("focus"))
    }
}
