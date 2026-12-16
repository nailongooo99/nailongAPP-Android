package com.nailong.app.ui
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import com.nailong.app.domain.*
@Composable fun SearchPage(d:Data,go:(String)->Unit){
    var q by remember{mutableStateOf("")}
    Field("搜索课程、任务、笔记、考试、日程及附件",q,{q=it})
    if(q.isBlank()){Text("输入关键词进行本地搜索，不向系统或网络上传内容。");return}
    val results=buildList<Triple<String,String,String>>{
        d.courses.filter{(it.name+" "+it.teacher+" "+it.location+" "+it.notes).contains(q,true)}.forEach{add(Triple(it.name,"课程 · "+it.location,"courses"))}
        d.notes.filter{it.deleted==null && (it.title+" "+it.body+" "+it.tags.joinToString(" ")+" "+it.attachments.joinToString(" "){a->a.name}).contains(q,true)}.forEach{add(Triple(it.title.ifBlank{"无标题"},"笔记","notes"))}
        d.tasks.filter{(it.title+" "+it.details+" "+it.project+" "+it.attachments.joinToString(" "){a->a.name}).contains(q,true)}.forEach{add(Triple(it.title,"任务","tasks"))}
        d.exams.filter{(it.title+" "+it.location+" "+it.notes).contains(q,true)}.forEach{add(Triple(it.title,"考试","exams"))}
        d.events.filter{(it.title+" "+it.location+" "+it.notes).contains(q,true)}.forEach{add(Triple(it.title,"日程","calendar"))}
    }
    Text("${results.size} 项结果")
    results.take(100).forEach{r->ListItem(headlineContent={Text(r.first)},supportingContent={Text(r.second)},modifier=Modifier.clickable{go(r.third)})}
}
