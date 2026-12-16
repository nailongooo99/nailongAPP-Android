package com.nailong.app.data
import android.content.Context
import android.net.Uri
import androidx.documentfile.provider.DocumentFile
import com.nailong.app.domain.*
import kotlinx.serialization.json.*
import kotlinx.serialization.decodeFromString
import java.time.Instant

object IosFolder {
    private val dateKeys=setOf("created","modified","deleted","date","start","end","due","plannedStart","plannedEnd","exportedAt")
    private fun convert(e:JsonElement,key:String?=null):JsonElement=when(e){
        is JsonObject->JsonObject(e.mapValues{(k,v)->convert(v,k)})
        is JsonArray->JsonArray(e.map{convert(it,if(key=="reminders")"due" else null)})
        is JsonPrimitive->if(key in dateKeys && !e.isString && e.doubleOrNull!=null)JsonPrimitive(iso(Instant.ofEpochSecond(978307200L+e.double.toLong())))else e
        else->e
    }
    fun read(c:Context,files:Files,uri:Uri):Data{
        val root=DocumentFile.fromTreeUri(c,uri)?:error("无法打开 iOS 备份目录")
        val manifest=root.findFile("manifest.json")?:error("请选择包含 manifest.json 的 .backup 目录")
        val source=codec.parseToJsonElement(files.text(manifest.uri,80_000_000)).jsonObject
        require(source["version"]?.jsonPrimitive?.int==1){"iOS 文件夹备份版本不支持"}
        val metadata=convert(source.getValue("metadata")).jsonObject.toMutableMap()
        val dir=root.findFile("files")?:error("备份附件目录不存在")
        val cached=mutableMapOf<String,Attachment>()
        fun attachment(v:JsonElement):JsonElement{
            val a=v.jsonObject;val key=a.getValue("key").jsonPrimitive.content
            require(key.matches(Regex("[0-9A-Fa-f-]{36}"))){"附件索引无效"}
            val id=a.getValue("id").jsonPrimitive.content;val name=a.getValue("name").jsonPrimitive.content
            val size=a.getValue("byteCount").jsonPrimitive.long
            require(size in 0..100_000_000)
            val stored=cached.getOrPut(key){
                val f=dir.findFile(key)?:error("附件缺失：$name")
                require(f.isFile)
                val result=c.contentResolver.openInputStream(f.uri)?.use{files.save(it,name,id)}?:error("附件无法读取")
                require(result.byteCount==size){"附件大小不符：$name"};result
            }
            require(stored.byteCount==size){"附件索引冲突"}
            return codec.encodeToJsonElement(Attachment.serializer(),stored.copy(id=id,name=name))
        }
        fun attachments(e:JsonElement?)=JsonArray(e?.jsonArray.orEmpty().map(::attachment))
        metadata["notes"]=JsonArray(source["notes"]?.jsonArray.orEmpty().map{entry->
            val env=entry.jsonObject;val n=convert(env.getValue("note")).jsonObject.toMutableMap()
            n["attachments"]=attachments(env["attachments"])
            n["revisions"]=JsonArray(env["revisions"]?.jsonArray.orEmpty().map{r->
                val obj=r.jsonObject;val rev=convert(obj.getValue("revision")).jsonObject.toMutableMap()
                obj["attachments"]?.takeUnless{it==JsonNull}?.let{rev["attachments"]=attachments(it)}
                JsonObject(rev)
            });JsonObject(n)
        })
        metadata["studyTasks"]=JsonArray(source["tasks"]?.jsonArray.orEmpty().map{entry->
            val env=entry.jsonObject;val t=convert(env.getValue("task")).jsonObject.toMutableMap();t["attachments"]=attachments(env["attachments"]);JsonObject(t)
        })
        val d=codec.decodeFromJsonElement(Data.serializer(),JsonObject(metadata))
        return Domain.validate(Domain.normalize(d.copy(timerSession=null,settings=d.settings.copy(appLock=false,lockMethods=null,calendarSync=false))))
    }
}
