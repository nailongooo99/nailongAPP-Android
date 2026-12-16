package com.nailong.app.data

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Base64
import androidx.core.content.FileProvider
import androidx.documentfile.provider.DocumentFile
import com.nailong.app.domain.*
import java.io.*
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import kotlinx.serialization.encodeToString
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.intOrNull

class Files(private val c:Context){
    private val dir=File(c.filesDir,"attachments").apply{mkdirs()}
    private val limit=100_000_000L
    private val backupLimit=160_000_000L
    fun bounded(input:InputStream,out:OutputStream,max:Long):Long{
        val buffer=ByteArray(65536);var total=0L
        while(true){val n=input.read(buffer);if(n<0)break;total+=n;require(total<=max){"文件超过大小限制"};out.write(buffer,0,n)}
        return total
    }
    fun read(uri:Uri,max:Long=5_000_000):ByteArray=c.contentResolver.openInputStream(uri)?.use{input->ByteArrayOutputStream().use{bounded(input,it,max);it.toByteArray()}}?:error("无法打开文件")
    fun text(uri:Uri,max:Long=5_000_000):String{
        val b=read(uri,max)
        return if(b.size>=2 && ((b[0]==0xff.toByte() && b[1]==0xfe.toByte()) || (b[0]==0xfe.toByte() && b[1]==0xff.toByte())))b.toString(Charsets.UTF_16) else b.toString(Charsets.UTF_8)
    }
    fun name(uri:Uri):String=c.contentResolver.query(uri,arrayOf(OpenableColumns.DISPLAY_NAME),null,null,null)?.use{if(it.moveToFirst())it.getString(0) else null}?: "文件"
    // 附件采用独立随机键和流式复制；旧版本引用的文件不会被覆盖。
    fun save(input:InputStream,name:String,id:String=uid()):Attachment{
        val key=uid();val target=File(dir,key)
        try{val n=target.outputStream().use{bounded(input,it,limit)};return Attachment(id,name,key=key,byteCount=n)}
        catch(e:Exception){target.delete();throw e}
    }
    fun import(uri:Uri)=c.contentResolver.openInputStream(uri)?.use{save(it,name(uri))}?:error("无法读取附件")
    fun file(a:Attachment):File{
        val key=a.key?:error("附件索引缺失")
        require(key.matches(Regex("[0-9A-Fa-f-]{36}"))){"无效附件索引"}
        return File(dir,key).also{require(it.isFile && it.length()==a.byteCount){"附件缺失或大小不符：${a.name}"}}
    }
    fun shareFile(a:Attachment):Uri{
        val folder=File(c.cacheDir,"shared/"+uid()).apply{mkdirs()}
        val name=a.name.replace(Regex("[/\\\\\\p{Cntrl}]"),"_").take(120).let{if(it.isBlank()||it=="."||it=="..")"attachment" else it}
        val target=File(folder,name);file(a).copyTo(target)
        return FileProvider.getUriForFile(c,c.packageName+".files",target)
    }
    fun write(uri:Uri,bytes:ByteArray){c.contentResolver.openOutputStream(uri,"wt")?.use{it.write(bytes)}?:error("无法写入文件")}
    private fun map(d:Data,fn:(Attachment)->Attachment)=d.copy(notes=d.notes.map{n->n.copy(attachments=n.attachments.map(fn),revisions=n.revisions?.map{r->r.copy(attachments=r.attachments?.map(fn))})},studyTasks=d.tasks.map{it.copy(attachments=it.attachments.map(fn))})
    private fun all(d:Data)=d.notes.flatMap{it.attachments+it.revisions.orEmpty().flatMap{r->r.attachments.orEmpty()}}+d.tasks.flatMap{it.attachments}
    fun portable(d:Data):String{
        var total=0L
        val result=map(d){a->val f=file(a);total+=f.length();require(total<=50_000_000){"内联 JSON 附件总量超过 50 MB，请使用文件夹备份"};a.copy(data=Base64.encodeToString(f.readBytes(),Base64.NO_WRAP),key=null,byteCount=0)}
        return codec.encodeToString(Backup(data=result.copy(timerSession=null,settings=result.settings.copy(calendarSync=false,appLock=false,lockMethods=null))))
    }
    fun readPortable(raw:String):Data{
        require(codec.parseToJsonElement(raw).jsonObject["schemaVersion"]?.jsonPrimitive?.intOrNull==1){"备份版本无效"}
        val b=codec.decodeFromString<Backup>(raw);require(b.schemaVersion==1){"备份版本不支持"}
        val created=mutableListOf<Attachment>()
        try{
            val d=map(b.data){a->val rawData=a.data?:error("备份缺少附件数据");require(rawData.length<=134_000_004);val bytes=Base64.decode(rawData,Base64.DEFAULT);save(bytes.inputStream(),a.name,a.id).also{created+=it}}
            return Domain.validate(Domain.normalize(d.copy(timerSession=null,settings=d.settings.copy(appLock=false,lockMethods=null,calendarSync=false))))
        }catch(e:Exception){created.forEach{it.key?.let{k->File(dir,k).delete()}};throw e}
    }
    fun remember(uri:Uri){
        val flags=android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION or android.content.Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        c.contentResolver.takePersistableUriPermission(uri,flags)
        val folder=DocumentFile.fromTreeUri(c,uri)?:error("目录不可用")
        val probe=folder.createFile("text/plain","nailong-probe-"+uid())?:error("目录不可写")
        try{write(probe.uri,"nailong".toByteArray())}finally{probe.delete()}
        c.getSharedPreferences("local",0).edit().putString("backupFolder",uri.toString()).apply()
    }
    fun selected():Uri=Uri.parse(c.getSharedPreferences("local",0).getString("backupFolder",null)?:error("请先选择备份目录"))
    fun folderBackup(d:Data,uri:Uri=selected()):String{
        val folder=DocumentFile.fromTreeUri(c,uri)?:error("目录不可用")
        val name="nailong-"+System.currentTimeMillis()+"-"+uid().take(8)+".backup.zip"
        val doc=folder.createFile("application/zip",name)?:error("无法创建备份")
        try{
            val stream=c.contentResolver.openOutputStream(doc.uri,"wt")?:error("无法写入备份")
            ZipOutputStream(BufferedOutputStream(stream)).use{zip->
                val meta=codec.encodeToString(Backup(data=d.copy(timerSession=null,settings=d.settings.copy(appLock=false,lockMethods=null,calendarSync=false)))).toByteArray()
                require(meta.size<=backupLimit)
                zip.putNextEntry(ZipEntry("manifest.json"));zip.write(meta);zip.closeEntry()
                all(d).distinctBy{it.key}.forEach{a->zip.putNextEntry(ZipEntry("files/"+a.key));file(a).inputStream().use{bounded(it,zip,limit)};zip.closeEntry()}
            }
            return doc.name?:name
        }catch(e:Exception){doc.delete();throw e}
    }
    // 限制条目、路径、单文件和解压总量，拒绝 Zip Slip 与重复条目。
    fun readZip(uri:Uri):Data{
        val temp=File(c.cacheDir,"restore-"+uid()).apply{mkdirs()}
        val made=mutableListOf<Attachment>()
        try{
            var total=0L;val seen=mutableSetOf<String>()
            ZipInputStream(c.contentResolver.openInputStream(uri)?:error("无法打开备份")).use{zip->
                while(true){val e=zip.nextEntry?:break;val n=e.name
                    require(!e.isDirectory && seen.add(n) && seen.size<=10001 && (n=="manifest.json" || n.matches(Regex("files/[0-9A-Fa-f-]{36}")))){"备份路径或条目无效"}
                    val f=File(temp,n.substringAfterLast('/'))
                    total+=f.outputStream().use{bounded(zip,it,if(n=="manifest.json")backupLimit else limit)}
                    require(total<=1_000_000_000L){"备份解压总量超过 1 GB"};zip.closeEntry()
                }
            }
            val b=codec.decodeFromString<Backup>(File(temp,"manifest.json").readText());require(b.schemaVersion==1)
            Domain.validate(b.data)
            val keys=mutableMapOf<String,Attachment>()
            val d=map(b.data){a->
                val k=a.key?:error("缺少附件索引");require(k.matches(Regex("[0-9A-Fa-f-]{36}")))
                val f=File(temp,k);require(f.isFile && f.length()==a.byteCount){"备份附件损坏"}
                val stored=keys.getOrPut(k){f.inputStream().use{save(it,a.name,a.id)}.also{made+=it}}
                stored.copy(id=a.id,name=a.name)
            }
            return Domain.validate(Domain.normalize(d.copy(timerSession=null,settings=d.settings.copy(appLock=false,lockMethods=null,calendarSync=false))))
        }catch(e:Exception){made.forEach{it.key?.let{k->File(dir,k).delete()}};throw e}finally{temp.deleteRecursively()}
    }
    fun latestRecovery():Data {
        val folder=File(c.filesDir,"recovery")
        val f=folder.listFiles()?.filter{it.name.endsWith(".json")}?.maxByOrNull{it.lastModified()}?:error("没有恢复点")
        val b=codec.decodeFromString<Backup>(f.readText());require(b.schemaVersion==1);all(b.data).forEach{file(it)};return Domain.validate(b.data)
    }
    fun safety(d:Data){
        val folder=File(c.filesDir,"recovery").apply{mkdirs()}
        val target=File(folder,"before-restore-"+uid()+".json")
        val tmp=File(folder,target.name+".tmp")
        tmp.writeText(codec.encodeToString(Backup(data=d)))
        require(tmp.renameTo(target)){"无法建立恢复点"}
    }
}
