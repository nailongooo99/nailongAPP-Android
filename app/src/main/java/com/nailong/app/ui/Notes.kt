@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
package com.nailong.app.ui
import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.media.MediaRecorder
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.nailong.app.MainViewModel
import com.nailong.app.data.Exports
import com.nailong.app.domain.*
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.chinese.ChineseTextRecognizerOptions
import org.commonmark.node.Node
import org.commonmark.node.Code
import org.commonmark.node.SoftLineBreak
import org.commonmark.node.HardLineBreak
import org.commonmark.node.FencedCodeBlock
import org.commonmark.node.IndentedCodeBlock
import org.commonmark.node.Link
import org.commonmark.node.Image
import org.commonmark.node.Heading
import org.commonmark.node.BlockQuote
import org.commonmark.node.ThematicBreak
import org.commonmark.node.BulletList
import org.commonmark.node.OrderedList
import org.commonmark.parser.Parser
import org.commonmark.ext.gfm.tables.TablesExtension
import java.io.ByteArrayOutputStream
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.decodeFromString

@Composable fun Notes(d:Data,vm:MainViewModel){
    var query by remember{mutableStateOf("")};var folder by remember{mutableStateOf<String?>(null)};var filter by remember{mutableStateOf("全部")};var manage by remember{mutableStateOf(false)}
    var edit by remember{mutableStateOf<Note?>(null)};var limit by remember{mutableIntStateOf(40)}
    FlowRow(horizontalArrangement=Arrangement.spacedBy(8.dp)){Button(onClick={val n=Note(folderID=folder);vm.change({it.copy(notes=it.notes+n)},{edit=n})}){Text("新建笔记")};OutlinedButton(onClick={manage=true}){Text("文件夹")}}
    Field("搜索标题、正文、标签、附件",query,{query=it;limit=40})
    Choice("筛选",filter,listOf("全部","收藏","置顶","回收站")){filter=it;limit=40}
    Relation("文件夹",folder,d.folders.map{it.id to folderPath(it,d.folders)}){folder=it;limit=40}
    val items=d.notes.filter{n->(if(filter=="回收站")n.deleted!=null else n.deleted==null) && (filter!="收藏"||n.favorite) && (filter!="置顶"||n.pinned) && (folder==null||n.folderID==folder) && (n.title+" "+n.body+" "+n.tags.joinToString(" ")+" "+n.attachments.joinToString(" "){it.name}).contains(query,true)}.sortedWith(compareByDescending<Note>{it.pinned}.thenByDescending{it.modified})
    items.take(limit).forEach{n->ElevatedCard(onClick={edit=n},modifier=Modifier.fillMaxWidth()){Column(Modifier.padding(16.dp)){Text(n.title.ifBlank{"无标题"},style=MaterialTheme.typography.titleMedium);Text(n.body.take(140));Text(n.tags.joinToString(" · ")+if(n.attachments.isNotEmpty())" · ${n.attachments.size} 附件"else "",style=MaterialTheme.typography.labelMedium)}}}
    if(items.size>limit)TextButton(onClick={limit+=40}){Text("加载更多")}
    if(items.isEmpty())Text("暂无笔记")
    edit?.let{n->val current=d.notes.find{it.id==n.id};if(current!=null)NoteEditor(current,d,vm){edit=null}}
    if(manage)FolderManager(d,vm){manage=false}
}
fun folderPath(f:Folder,folders:List<Folder>):String{
    val names=mutableListOf(f.name);val seen=mutableSetOf(f.id);var p=f.parentID
    while(p!=null){val parentID=p;if(!seen.add(parentID))break;val parent=folders.find{it.id==parentID}?:break;names.add(0,parent.name);p=parent.parentID}
    return names.joinToString(" / ")
}
@Composable fun FolderManager(d:Data,vm:MainViewModel,close:()->Unit){
    var id by remember{mutableStateOf<String?>(null)};var name by remember{mutableStateOf("")};var parent by remember{mutableStateOf<String?>(null)};var remove by remember{mutableStateOf(false)}
    Editor("多级文件夹",close,{val f=Folder(id?:uid(),name.trim(),parent);vm.change({it.copy(folders=it.folders.upsert(f){x->x.id})},{id=null;name="";parent=null})}){
        d.folders.forEach{f->ListItem(headlineContent={Text(folderPath(f,d.folders))},modifier=Modifier.clickable{id=f.id;name=f.name;parent=f.parentID})}
        Field("文件夹名称",name,{name=it});Relation("父文件夹",parent,d.folders.filter{it.id!=id}.map{it.id to folderPath(it,d.folders)}){parent=it}
        TextButton(onClick={id=null;name="";parent=null}){Text("新建模式")}
        if(id!=null)TextButton(onClick={remove=true}){Text("删除文件夹")}
    }
    if(remove)Confirm("删除文件夹","子文件夹与笔记移至上一级，不删除笔记。",{remove=false}){val selected=id;val target=d.folders.find{it.id==selected};vm.change({v->v.copy(folders=v.folders.filterNot{it.id==selected}.map{if(it.parentID==selected)it.copy(parentID=target?.parentID)else it},notes=v.notes.map{if(it.folderID==selected)it.copy(folderID=target?.parentID)else it})},{remove=false;id=null;name="";parent=null})}
}
@Composable fun NoteEditor(n:Note,d:Data,vm:MainViewModel,close:()->Unit){
    val c=LocalContext.current
    val drafts=remember{c.getSharedPreferences("drafts",0)}
    var x by remember(n.id){mutableStateOf(n)}
    var body by remember(n.id){mutableStateOf(TextFieldValue(n.body))}
    var tags by remember(n.id){mutableStateOf(n.tags.joinToString(","))}
    var preview by remember{mutableStateOf(false)};var history by remember{mutableStateOf(false)};var remove by remember{mutableStateOf(false)};var draw by remember{mutableStateOf(false)};var find by remember{mutableStateOf("")};var replace by remember{mutableStateOf("")}
    val undo=remember{mutableStateListOf<String>()};val redo=remember{mutableStateListOf<String>()}
    var draft by remember(n.id){mutableStateOf(drafts.getString(n.id,null))}
    var restoredAttachments by remember(n.id){mutableStateOf<List<Attachment>?>(null)}
    var exportType by remember{mutableStateOf("md")}
    fun update(value:TextFieldValue){if(value.text!=body.text){undo.add(body.text);if(undo.size>100)undo.removeAt(0);redo.clear()};body=value;drafts.edit().putString(n.id,codec.encodeToString(x.copy(body=body.text,tags=tags.split(",","，").map{it.trim()}.filter{it.isNotBlank()}))).apply()}
    fun insert(prefix:String,suffix:String="",placeholder:String=""){
        val a=body.selection.min.coerceIn(0,body.text.length);val b=body.selection.max.coerceIn(a,body.text.length);val selected=body.text.substring(a,b).ifEmpty{placeholder}
        update(TextFieldValue(body.text.replaceRange(a,b,prefix+selected+suffix),TextRange(a+prefix.length,a+prefix.length+selected.length)))
    }
    val export=rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")){uri->if(uri!=null)vm.run{val note=x.copy(body=body.text);val kind=exportType;withContext(Dispatchers.IO){vm.services.files.write(uri,if(kind=="pdf")Exports.pdf(note)else (note.title+"\n\n"+note.body).toByteArray())}}}
    val ocr=rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()){uri->if(uri!=null)try{
        val recognizer=TextRecognition.getClient(ChineseTextRecognizerOptions.Builder().build())
        recognizer.process(InputImage.fromFilePath(c,uri)).addOnSuccessListener{insert("\n"+it.text+"\n")}.addOnFailureListener{vm.error.value=it.message?:"OCR 失败"}.addOnCompleteListener{recognizer.close()}
    }catch(e:Exception){vm.error.value=e.message}}
    fun save(){
        val current=vm.data.value?.notes?.find{it.id==n.id}?:n
        val value=x.copy(body=body.text,tags=tags.split(",","，").map{it.trim()}.filter{it.isNotBlank()}.distinct(),attachments=restoredAttachments?:current.attachments,modified=nowIso())
        val changed=value.title!=current.title || value.body!=current.body || value.tags!=current.tags || value.attachments!=current.attachments
        val revisions=if(changed)(listOf(Revision(title=current.title,body=current.body,tags=current.tags,attachments=current.attachments))+current.revisions.orEmpty()).take(30)else current.revisions
        vm.change({it.copy(notes=it.notes.upsert(value.copy(revisions=revisions)){v->v.id})},{drafts.edit().remove(n.id).apply();close()})
    }
    Editor(if(n.deleted!=null)"回收站笔记" else "笔记编辑",close,::save){
        if(draft!=null)Row{TextButton(onClick={guard(vm){val recovered=codec.decodeFromString<Note>(draft!!);x=recovered;body=TextFieldValue(recovered.body);tags=recovered.tags.joinToString(",");draft=null}}){Text("恢复草稿")};TextButton(onClick={drafts.edit().remove(n.id).apply();draft=null}){Text("丢弃草稿")}}
        Field("标题",x.title,{x=x.copy(title=it);drafts.edit().putString(n.id,codec.encodeToString(x.copy(body=body.text))).apply()})
        Field("标签（逗号分隔）",tags,{tags=it})
        Relation("文件夹",x.folderID,d.folders.map{it.id to folderPath(it,d.folders)}){x=x.copy(folderID=it)}
        Relation("课程",x.subjectID,d.subjects.map{it.id to it.name}){x=x.copy(subjectID=it,courseID=null)}
        Toggle("置顶",x.pinned){x=x.copy(pinned=it)};Toggle("收藏",x.favorite){x=x.copy(favorite=it)}
        FlowRow(horizontalArrangement=Arrangement.spacedBy(4.dp)){
            listOf("粗体" to ("**" to "**"),"斜体" to ("*" to "*"),"标题" to ("\n## " to ""), "代码" to ("`" to "`"),"清单" to ("\n- [ ] " to ""), "引用" to ("\n> " to ""), "公式" to ("$" to "$")).forEach{(label,p)->TextButton(onClick={insert(p.first,p.second,"文本")}){Text(label)}}
            TextButton(onClick={if(undo.isNotEmpty()){redo.add(body.text);body=TextFieldValue(undo.removeAt(undo.lastIndex));drafts.edit().putString(n.id,codec.encodeToString(x.copy(body=body.text))).apply()}}){Text("撤销")}
            TextButton(onClick={if(redo.isNotEmpty()){undo.add(body.text);body=TextFieldValue(redo.removeAt(redo.lastIndex));drafts.edit().putString(n.id,codec.encodeToString(x.copy(body=body.text))).apply()}}){Text("重做")}
        }
        OutlinedTextField(body,::update,Modifier.fillMaxWidth(),label={Text("Markdown 正文")},minLines=7,textStyle=TextStyle(fontFamily=FontFamily.Default))
        Toggle("Markdown 预览",preview){preview=it}
        if(preview){Markdown(body.text);body.text.lines().forEachIndexed{i,line->if(line.trimStart().startsWith("- [ ] ")||line.trimStart().startsWith("- [x] "))Row{Checkbox(line.contains("[x]"),{checked->val lines=body.text.lines().toMutableList();lines[i]=line.replaceFirst(if(checked)"[ ]"else "[x]",if(checked)"[x]"else "[ ]");update(TextFieldValue(lines.joinToString("\n")))});Text(line.substringAfter("] "))}}}
        Text("大纲",style=MaterialTheme.typography.titleMedium)
        var offset=0
        body.text.lines().forEach{line->val pos=offset;if(line.startsWith("#"))TextButton(onClick={body=body.copy(selection=TextRange(pos))}){Text(line.trimStart('#',' '))};offset+=line.length+1}
        Field("查找",find,{find=it});Field("替换",replace,{replace=it})
        Row{TextButton(onClick={val i=body.text.indexOf(find,body.selection.end.coerceAtMost(body.text.length));if(find.isNotEmpty()&&i>=0)body=body.copy(selection=TextRange(i,i+find.length))}){Text("查找下一个")};TextButton(onClick={if(find.isNotEmpty())update(TextFieldValue(body.text.replace(find,replace)))}){Text("全部替换")}}
        var link by remember{mutableStateOf<String?>(null)}
        Relation("插入笔记链接",link,d.notes.filter{it.id!=n.id && it.deleted==null}.map{it.id to it.title}){link=it;it?.let{id->insert("[${d.notes.first{v->v.id==id}.title.replace("[","［").replace("]","］")}](nailong-note://$id)")}}
        val backlinks=d.notes.filter{it.id!=n.id && it.deleted==null && it.body.contains("nailong-note://${n.id}",true)}
        Text("反向链接：${backlinks.joinToString("、"){it.title}.ifBlank{"无"}}")
        Attachments(n.attachments,vm,noteID=n.id)
        FlowRow{
            TextButton(onClick={ocr.launch(androidx.activity.result.PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))}){Text("图片 OCR")}
            TextButton(onClick={draw=true}){Text("手写")}
            TextButton(onClick={history=true}){Text("历史版本")}
            listOf("txt","md","pdf").forEach{k->TextButton(onClick={exportType=k;export.launch("nailong-note.$k")}){Text(k.uppercase())}}
        }
        Recorder(n.id,vm)
        if(n.deleted==null)TextButton(onClick={remove=true}){Text("移至回收站")}
        else Row{TextButton(onClick={vm.change({it.copy(notes=it.notes.map{v->if(v.id==n.id)v.copy(deleted=null)else v})},close)}){Text("恢复")};TextButton(onClick={remove=true}){Text("永久删除")}}
    }
    if(history)AlertDialog(onDismissRequest={history=false},title={Text("版本历史")},text={Column(Modifier.heightIn(max=450.dp).verticalScroll(rememberScrollState())){
        n.revisions.orEmpty().forEach{r->Text(local(r.date,d.zone),style=MaterialTheme.typography.titleMedium);Text("历史：${r.body.take(400)}");Text("当前：${body.text.take(400)}");TextButton(onClick={x=x.copy(title=r.title,tags=r.tags);tags=r.tags.joinToString(",");update(TextFieldValue(r.body));restoredAttachments=r.attachments;history=false}){Text("恢复此版本")};HorizontalDivider()}
    }},confirmButton={TextButton(onClick={history=false}){Text("关闭")}})
    if(remove)Confirm(if(n.deleted==null)"移至回收站"else"永久删除","请确认操作。",{remove=false}){vm.change({v->if(n.deleted==null)v.copy(notes=v.notes.map{if(it.id==n.id)it.copy(deleted=nowIso())else it})else v.copy(notes=v.notes.filterNot{it.id==n.id},studyTasks=v.tasks.map{if(it.noteID==n.id)it.copy(noteID=null)else it})},{drafts.edit().remove(n.id).apply();close()})}
    if(draw)Drawing(n.id,vm){draw=false}
}
@Composable fun Markdown(raw:String){
    val tree=remember(raw){Parser.builder().extensions(listOf(TablesExtension.create())).build().parse(raw)}
    fun flatten(node:Node):String{
        val out=StringBuilder();var child=node.firstChild
        while(child!=null){out.append(when(child){is org.commonmark.node.Text->child.literal;is Code->child.literal;is SoftLineBreak,is HardLineBreak->"\n";is FencedCodeBlock->child.literal;is IndentedCodeBlock->child.literal;is Link->flatten(child)+" ("+child.destination+")";is Image->"[图片："+flatten(child)+"]";else->flatten(child)});child=child.next}
        return out.toString()
    }
    var node=tree.firstChild
    while(node!=null){val n=node;when(n){is Heading->Text(flatten(n),style=MaterialTheme.typography.titleLarge);is FencedCodeBlock->Surface(color=MaterialTheme.colorScheme.surfaceVariant){Text(n.literal,Modifier.padding(8.dp),fontFamily=FontFamily.Monospace)};is BlockQuote->Text("│ "+flatten(n));is ThematicBreak->HorizontalDivider();is BulletList,is OrderedList->{var item=n.firstChild;while(item!=null){Text("• "+flatten(item));item=item.next}};else->Text(flatten(n))};node=n.next}
}
@Composable fun Drawing(noteID:String,vm:MainViewModel,close:()->Unit){
    val strokes=remember{mutableStateListOf<Pair<Offset,Offset>>()};var previous by remember{mutableStateOf<Offset?>(null)}
    AlertDialog(onDismissRequest=close,title={Text("手写画板")},text={
        Column{Canvas(Modifier.fillMaxWidth().height(280.dp).background(Color.White).pointerInput(Unit){detectDragGestures(onDragStart={previous=it},onDragEnd={previous=null},onDragCancel={previous=null}){change,_->val pos=change.position;previous?.let{strokes+=it to pos};previous=pos;change.consume()}}){
            strokes.forEach{drawLine(Color(0xFF263A55),it.first,it.second,strokeWidth=4f)}
        };TextButton(onClick={strokes.clear()}){Text("清空")}}
    },confirmButton={Button(onClick={vm.run{
        val copy=strokes.toList()
        val a=withContext(Dispatchers.IO){val width=(copy.maxOfOrNull{maxOf(it.first.x,it.second.x)}?:1f).toInt().coerceIn(1,3000)+20;val height=(copy.maxOfOrNull{maxOf(it.first.y,it.second.y)}?:1f).toInt().coerceIn(1,3000)+20;val bmp=Bitmap.createBitmap(width,height,Bitmap.Config.ARGB_8888);val canvas=android.graphics.Canvas(bmp);canvas.drawColor(android.graphics.Color.WHITE);val p=android.graphics.Paint(3).apply{color=android.graphics.Color.rgb(38,58,85);strokeWidth=4f};copy.forEach{canvas.drawLine(it.first.x,it.first.y,it.second.x,it.second.y,p)};val bytes=ByteArrayOutputStream().use{bmp.compress(Bitmap.CompressFormat.PNG,100,it);it.toByteArray()};bmp.recycle();vm.services.files.save(bytes.inputStream(),"drawing.png")}
        vm.services.repo.change{v->v.copy(notes=v.notes.map{if(it.id==noteID)it.copy(attachments=it.attachments+a)else it})};close()
    }}){Text("保存图片")}},dismissButton={TextButton(onClick=close){Text("取消")}})
}
@Composable fun Recorder(noteID:String,vm:MainViewModel){
    val c=LocalContext.current
    var recorder by remember{mutableStateOf<MediaRecorder?>(null)};var path by remember{mutableStateOf<File?>(null)}
    val permission=rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()){if(!it)vm.error.value="麦克风权限未授权；再次点击可录音"}
    DisposableEffect(Unit){onDispose{recorder?.let{runCatching{it.stop()};it.release()};path?.delete()}}
    TextButton(onClick={guard(vm){
        val active=recorder
        if(active==null){
            if(ContextCompat.checkSelfPermission(c,Manifest.permission.RECORD_AUDIO)!=PackageManager.PERMISSION_GRANTED){permission.launch(Manifest.permission.RECORD_AUDIO)}
            else{val f=File.createTempFile("recording",".m4a",c.cacheDir);val r=MediaRecorder(c);try{r.setAudioSource(MediaRecorder.AudioSource.MIC);r.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4);r.setAudioEncoder(MediaRecorder.AudioEncoder.AAC);r.setOutputFile(f.absolutePath);r.setMaxFileSize(99_000_000);r.prepare();r.start();path=f;recorder=r}catch(e:Exception){r.release();f.delete();throw e}}
        }else{
            val f=path?:error("录音文件不存在");try{active.stop()}finally{active.release();recorder=null;path=null}
            vm.run{try{val a=withContext(Dispatchers.IO){f.inputStream().use{vm.services.files.save(it,"recording.m4a")}};vm.services.repo.change{v->v.copy(notes=v.notes.map{if(it.id==noteID)it.copy(attachments=it.attachments+a)else it})}}finally{f.delete()}}
        }
    }}){Text(if(recorder==null)"前台录音"else"结束并保存录音")}
}
