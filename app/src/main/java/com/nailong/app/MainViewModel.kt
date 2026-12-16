package com.nailong.app
import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.nailong.app.domain.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import java.time.Instant

class MainViewModel(app:Application):AndroidViewModel(app){
    val services=app as NailongApp
    val data=services.repo.data
    val error=MutableStateFlow<String?>(null)
    val busy=MutableStateFlow(false)
    val route=MutableStateFlow<String?>(null)
    val inbox=MutableStateFlow<List<android.net.Uri>>(emptyList())
    val incomingText=MutableStateFlow<String?>(null)
    init{reload()}
    fun reload(){run{val d=services.repo.load();val next=if(d.timerSession?.end?.let{Instant.parse(it)<=Instant.now()}==true)services.repo.change{Domain.stop(it)}else d;withContext(Dispatchers.IO){SystemLinks.refresh(services,next)}}}
    fun run(block:suspend ()->Unit){
        viewModelScope.launch{
            if(busy.value){error.value="正在处理，请稍后重试";return@launch}
            busy.value=true
            try{block()}catch(e:CancellationException){throw e}catch(e:Exception){error.value=e.message?:"操作失败"}finally{busy.value=false}
        }
    }
    fun change(block:(Data)->Data):Unit=change(block,{})
    fun change(block:(Data)->Data,after:()->Unit){
        run{val next=services.repo.change(block);after();withContext(Dispatchers.IO){SystemLinks.refresh(services,next)}}
    }
    fun start(mode:String,minutes:Int,subject:String?=null){change{d->require(minutes in 1..480){"计时范围 1–480 分钟"};val now=Instant.now();Domain.stop(d,now).copy(timerSession=Timer(mode=mode,title=mode,start=iso(now),end=iso(now.plusSeconds(minutes*60L)),subjectID=subject))}}
    fun stop(){change{Domain.stop(it)}}
    fun importAttachments(uris:List<android.net.Uri>,noteId:String?,taskId:String?){
        run{
            val errors=mutableListOf<String>()
            val items=withContext(Dispatchers.IO){uris.mapNotNull{u->try{services.files.import(u)}catch(e:Exception){errors+=e.message?:"文件导入失败";null}}}
            if(items.isNotEmpty()){
                val next=services.repo.change{d->
                    if(noteId!=null){require(d.notes.any{it.id==noteId});d.copy(notes=d.notes.map{if(it.id==noteId)it.copy(attachments=it.attachments+items,modified=nowIso())else it})}
                    else if(taskId!=null){require(d.tasks.any{it.id==taskId});d.copy(studyTasks=d.tasks.map{if(it.id==taskId)it.copy(attachments=it.attachments+items)else it})}
                    else d.copy(notes=d.notes+Note(title="分享收件箱",attachments=items))
                }
                withContext(Dispatchers.IO){SystemLinks.refresh(services,next)}
            }
            if(errors.isNotEmpty())error.value=errors.joinToString("\n")
        }
    }
}
