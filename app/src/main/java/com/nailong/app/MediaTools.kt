package com.nailong.app

import android.Manifest
import android.media.MediaRecorder
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.chinese.ChineseTextRecognizerOptions
import com.itos.coui.dialog.Dialog
import com.itos.coui.dialog.CouiDialogAction
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File

@Composable internal fun NoteMedia(vm:NailongModel,note:JSONObject){
    val ctx=LocalContext.current
    var message by remember{mutableStateOf("")}
    var drawing by remember{mutableStateOf(false)}
    var recorder by remember{mutableStateOf<MediaRecorder?>(null)}
    var audio by remember{mutableStateOf<File?>(null)}
    val id=note.id()
    fun appendAttachment(name:String,bytes:ByteArray){
        vm.change{d->val n=d.arr("notes").first{it.id()==id};n.setRows("attachments",n.arr("attachments")+vm.files.add(name,ByteArrayInputStream(bytes)))}
    }
    fun startAudio(){
        runCatching{val file=File(ctx.cacheDir,"record-"+uid()+".m4a");val r=MediaRecorder(ctx);try{r.setAudioSource(MediaRecorder.AudioSource.MIC);r.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4);r.setAudioEncoder(MediaRecorder.AudioEncoder.AAC);r.setOutputFile(file.absolutePath);r.setMaxFileSize(MAX_ATTACHMENT);r.prepare();r.start();audio=file;recorder=r}catch(e:Exception){r.release();file.delete();throw e}}.onFailure{message=it.message?:"录音失败"}
    }
    val mic=rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()){if(it)startAudio()else message="未授权麦克风"}
    val ocr=rememberLauncherForActivityResult(ActivityResultContracts.GetContent()){uri->if(uri!=null){
        runCatching{
            val image=InputImage.fromFilePath(ctx,uri)
            val client=TextRecognition.getClient(ChineseTextRecognizerOptions.Builder().build())
            client.process(image).addOnSuccessListener{result->vm.change{d->val n=d.arr("notes").first{it.id()==id};n.setRows("revisions",(n.arr("revisions")+json("id" to uid(),"date" to java.time.Instant.now().toString(),"title" to n.named(),"body" to n.str("body"),"tags" to (n.optJSONArray("tags")?:org.json.JSONArray()),"attachments" to (n.optJSONArray("attachments")?:org.json.JSONArray()))).takeLast(50));n.put("body",n.str("body")+"\n\n"+result.text);n.put("modified",java.time.Instant.now().toString())}}.addOnFailureListener{message=it.message?:"文字识别失败"}.addOnCompleteListener{client.close()}
        }.onFailure{message=it.message?:"图片不可读"}
    }}
    DisposableEffect(Unit){onDispose{recorder?.let{runCatching{it.stop()};it.release()};audio?.delete()}}
    Line("图片转文字（OCR）","识别中文和英文，追加至已保存正文",click={ocr.launch("image/*")})
    Line(if(recorder==null)"开始前台录音" else "结束录音并附加",click={
        val r=recorder
        if(r==null)mic.launch(Manifest.permission.RECORD_AUDIO)
        else{val file=audio;recorder=null;audio=null;try{r.stop();if(file!=null)vm.change{d->try{val n=d.arr("notes").first{it.id()==id};n.setRows("attachments",n.arr("attachments")+vm.files.add("录音.m4a",file.inputStream()))}finally{file.delete()}}}catch(e:Exception){file?.delete();message=e.message?:"录音太短"}finally{r.release()}}
    })
    Line("手写画板","使用触控笔或手指绘制并保存 PNG",click={drawing=true})
    if(drawing){
        val paths=remember{mutableStateListOf<Pair<Offset,Offset>>()};var last by remember{mutableStateOf(Offset.Zero)};var size by remember{mutableStateOf(androidx.compose.ui.geometry.Size(1f,1f))}
        Dialog(title="手写画板",onDismissRequest={drawing=false},dismissAction=CouiDialogAction("取消",{drawing=false}),confirmAction=CouiDialogAction("保存",{
            val w=size.width.toInt().coerceIn(1,1600);val h=size.height.toInt().coerceIn(1,1600);val b=android.graphics.Bitmap.createBitmap(w,h,android.graphics.Bitmap.Config.ARGB_8888)
            val canvas=android.graphics.Canvas(b);canvas.drawColor(android.graphics.Color.WHITE);val p=android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply{color=android.graphics.Color.rgb(35,49,66);strokeWidth=3f;strokeCap=android.graphics.Paint.Cap.ROUND};paths.forEach{(a,z)->canvas.drawLine(a.x*w/size.width,a.y*h/size.height,z.x*w/size.width,z.y*h/size.height,p)};val out=ByteArrayOutputStream();b.compress(android.graphics.Bitmap.CompressFormat.PNG,100,out);b.recycle();appendAttachment("手写.png",out.toByteArray());drawing=false
        })){
            Canvas(Modifier.fillMaxWidth().height(280.dp).background(Color.White).pointerInput(Unit){detectDragGestures(onDragStart={p->last=p},onDrag={change,_->val pos=change.position;paths.add(last to pos);last=pos;change.consume()})}){size=this.size;paths.forEach{(a,b)->drawLine(Color(0xFF233142),a,b,3.dp.toPx())}}
            Action("清空",Modifier.padding(8.dp)){paths.clear()}
        }
    }
    if(message.isNotBlank())Dialog(title="媒体工具",message=message,onDismissRequest={message=""},confirmAction=CouiDialogAction("确定",{message=""}))
}
