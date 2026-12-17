package com.nailong.app

import android.Manifest
import android.app.KeyguardManager
import android.content.*
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.itos.coui.theme.CouiTheme
import com.itos.coui.theme.CouiPresets
import com.itos.coui.layout.Group
import com.itos.coui.layout.Divider
import com.itos.coui.text.CouiTextKind
import com.itos.coui.dialog.Dialog
import com.itos.coui.dialog.CouiDialogAction
import com.itos.coui.navigation.NavigationBar
import com.itos.coui.navigation.CouiNavigationItem
import com.itos.coui.layout.Scaffold
import com.itos.coui.icon.Icon
import com.itos.coui.icons.CouiIcons
import kotlinx.coroutines.delay
import org.json.JSONObject
import org.json.JSONArray
import java.time.*
import java.time.format.DateTimeFormatter
import java.io.File

class MainActivity:FragmentActivity(){
    private val route=mutableStateOf("")
    private val incoming=mutableStateOf<List<Uri>>(emptyList())
    private val shared=mutableStateOf("")
    private val unlocked=mutableStateOf(false)
    private var needsUnlock=false
    override fun onCreate(state:Bundle?){super.onCreate(state);enableEdgeToEdge();read(intent);setContent{
        val model:NailongModel=viewModel();val d by model.data.collectAsStateWithLifecycle()
        val lock=d?.settings()?.optBoolean("appLock")==true
        SideEffect{needsUnlock=lock;if(lock)window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)else window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)}
        val dark=when(d?.settings()?.str("appearance")){"dark"->true;"light"->false;else->isSystemInDarkTheme()}
        val native=if(dark)CouiPresets.Dark else CouiPresets.Light
        val accent=d?.settings()?.str("accent")?.takeIf{colorOk(it)}?.let{Color(android.graphics.Color.parseColor(it))}
        CouiTheme(darkTheme=dark,colorScheme=if(accent==null)native else native.copy(accent=accent,accentOnSurface=accent,checkboxAccent=accent)){
            if(d==null)Column(Modifier.fillMaxSize().background(native.background).safeDrawingPadding().padding(24.dp)){Label("nailong",CouiTextKind.HomeTitle);Label(model.message.collectAsStateWithLifecycle().value.ifBlank{"正在打开本地数据库…"})}
            else if(lock&&!unlocked.value)Column(Modifier.fillMaxSize().background(native.background).safeDrawingPadding().padding(24.dp),verticalArrangement=Arrangement.Center){Label("nailong 已锁定",CouiTextKind.HomeTitle);Action("使用系统身份验证",primary=true){authenticate()}}
            else Workspace(model,d!!,route.value,{route.value=""},incoming.value,shared.value,{incoming.value=emptyList();shared.value=""})
        }
    }}
    private fun authenticate(){
        val prompt=BiometricPrompt(this,ContextCompat.getMainExecutor(this),object:BiometricPrompt.AuthenticationCallback(){override fun onAuthenticationSucceeded(result:BiometricPrompt.AuthenticationResult){unlocked.value=true}})
        prompt.authenticate(BiometricPrompt.PromptInfo.Builder().setTitle("解锁 nailong").setAllowedAuthenticators(androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_STRONG or androidx.biometric.BiometricManager.Authenticators.DEVICE_CREDENTIAL).build())
    }
    override fun onStop(){super.onStop();if(needsUnlock)unlocked.value=false}
    override fun onNewIntent(intent:Intent){super.onNewIntent(intent);setIntent(intent);read(intent)}
    private fun read(i:Intent){
        route.value=i.getStringExtra("route")?.takeIf{it in listOf("今天","课程","日程","笔记","任务","考试","专注","更多","新建笔记")} ?:""
        when(i.action){
            Intent.ACTION_SEND,Intent.ACTION_SEND_MULTIPLE->{incoming.value=buildList{ i.clipData?.let{c->for(x in 0 until c.itemCount)c.getItemAt(x).uri?.let{add(it)}};if(isEmpty()){@Suppress("DEPRECATION") val one=i.getParcelableExtra<Uri>(Intent.EXTRA_STREAM);if(one!=null)add(one) else {@Suppress("DEPRECATION") val many=i.getParcelableArrayListExtra<Uri>(Intent.EXTRA_STREAM);if(many!=null)addAll(many)}}}.filter{it.scheme=="content"}.distinct();shared.value=i.getStringExtra(Intent.EXTRA_TEXT)?:""}
            Intent.ACTION_VIEW->incoming.value=listOfNotNull(i.data).filter{it.scheme=="content"}
        }
    }
}
@Composable private fun Workspace(vm:NailongModel,d:JSONObject,requested:String,clearRoute:()->Unit,incoming:List<Uri>,shared:String,clearIncoming:()->Unit){
    val ctx=LocalContext.current;val s=d.settings();val zone=d.zone()
    val tabs=listOf("今天")+(s.strs("customTabs").filter{it in listOf("课程","日程","笔记","任务","考试","专注")}.distinct().take(3).ifEmpty{listOf("课程","日程","笔记")})+listOf("更多")
    var page by rememberSaveable{mutableStateOf(s.str("startupTab","今天"))}
    var editor by remember{mutableStateOf<Editor?>(null)}
    var editorKey by remember{mutableIntStateOf(0)}
    var filter by rememberSaveable{mutableStateOf(s.str("defaultTaskFilter","全部"))};var list by rememberSaveable{mutableStateOf("")}
    var search by rememberSaveable{mutableStateOf("")};var noteMode by rememberSaveable{mutableStateOf("全部")}
    var folder by rememberSaveable{mutableStateOf("")}
    var selectedDay by rememberSaveable{mutableStateOf(LocalDate.now(zone).toString())}
    var weekStart by rememberSaveable{mutableStateOf("")}
    var courseMode by rememberSaveable{mutableStateOf("周课表")}
    var paste by rememberSaveable{mutableStateOf("")};var replace by rememberSaveable{mutableStateOf(false)}
    var timerTitle by rememberSaveable{mutableStateOf("专注")};var timerMinutes by rememberSaveable{mutableStateOf("25")};var timerMode by rememberSaveable{mutableStateOf("专注")}
    var timerSubject by rememberSaveable{mutableStateOf("")};var clock by remember{mutableStateOf(Instant.now())}
    var error by remember{mutableStateOf("")}; val message by vm.message.collectAsStateWithLifecycle();val busy by vm.busy.collectAsStateWithLifecycle()
    var attachTarget by remember{mutableStateOf<Pair<String,String>?>(null)}
    var exportKind by remember{mutableStateOf("backup")};var exportNote by remember{mutableStateOf<JSONObject?>(null)};var exportWeek by remember{mutableStateOf("")}
    var restoreMerge by remember{mutableStateOf(true)};var restoreConfirm by remember{mutableStateOf(false)}
    var deviceList by remember{mutableStateOf<List<DeviceEvent>>(emptyList())};var showDevice by remember{mutableStateOf(false)}
    fun go(p:String){page=p;editor=null;search=""}
    fun edit(t:String,r:JSONObject?=null){try{editor=Editor(t,r?:newRow(t,d));editorKey++}catch(e:Exception){error=e.message?:"无法创建"}}
    val attachmentPicker=rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()){uris->
        val target=attachTarget; if(target!=null&&uris.isNotEmpty())vm.change{data->val row=data.arr(target.first).first{it.id()==target.second};val added=uris.map{vm.files.add(it)};row.setRows("attachments",row.arr("attachments")+added)}
        attachTarget=null
    }
    val schedulePicker=rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()){uri->if(uri!=null)vm.operation{old->val bytes=ctx.contentResolver.openInputStream(uri)?.use{it.readBounded(5_000_000)}?:error("文件不可读");val charset=if(bytes.size>=2&&((bytes[0].toInt() and 255)==255&&(bytes[1].toInt() and 255)==254||(bytes[0].toInt() and 255)==254&&(bytes[1].toInt() and 255)==255))Charsets.UTF_16 else Charsets.UTF_8;importSchedule(String(bytes,charset),old,replace)}}
    val restorePicker=rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()){uri->if(uri!=null)vm.restore(uri,restoreMerge)}
    val treePicker=rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()){uri->if(uri!=null)vm.action{ctx.contentResolver.takePersistableUriPermission(uri,Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION);val tree=androidx.documentfile.provider.DocumentFile.fromTreeUri(ctx,uri)?:error("目录不可用");require(tree.canWrite()){"目录不可写"};val probe=tree.createFile("text/plain","nailong-test-"+uid())?:error("目录写入失败");probe.delete();ctx.getSharedPreferences("storage",0).edit().putString("tree",uri.toString()).apply()}}
    val savePicker=rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")){uri->
        if(uri!=null){val kind=exportKind;val note=exportNote;vm.action{data->ctx.contentResolver.openOutputStream(uri,"wt")!!.use{out->when(kind){"backup"->vm.files.writeZip(data,out);"schedule"->out.write(exportSchedule(data).toString(2).toByteArray());"csv"->out.write(csv(data).toByteArray());"ics"->out.write(ics(data).toByteArray());"week"->weekPng(data,date(exportWeek.ifBlank{selectedDay}),out);"pdf"->notePdf(note!!,out);else->out.write((note!!.named()+"\n\n"+note.str("body")).toByteArray())}}}}
    }
    fun export(kind:String,filename:String,note:JSONObject?=null){exportKind=kind;exportNote=note;savePicker.launch(filename)}
    val permission=rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()){granted->if(granted)vm.refresh()else error="权限未开启，应用本地功能仍可使用"}
    val calendarPermission=rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()){granted->if(granted){runCatching{deviceEvents(ctx,date(selectedDay),zone)}.onSuccess{deviceList=it;showDevice=true}.onFailure{error=it.message?:"日历读取失败"}}else error="未授权读取系统日历"}
    LaunchedEffect(requested){if(requested.isNotBlank()){if(requested=="新建笔记"){go("笔记");edit("notes")}else go(requested);clearRoute()}}
    LaunchedEffect(Unit){while(true){clock=Instant.now();vm.tick();delay(1000)}}
    BackHandler(enabled=editor!=null||page!="今天"){if(editor!=null)editor=null else go("今天")}
    val current=editor
    val title=current?.let{names[it.table]}?:page
    val realBar=android.os.Build.VERSION.SDK_INT>=34&&page in tabs&&current==null&&s.str("tabDisplayMode")!="仅文字"
    fun tabIcon(i:Int)=i // index is mapped to the source icon in composable bar
    Scaffold(modifier=Modifier.fillMaxSize().imePadding(),bottomBar={
        if(current==null && page in tabs){
            val navIcons=tabs.map{when(it){"今天"->CouiIcons.Filled.Sun;"课程"->CouiIcons.Filled.Grid;"日程"->CouiIcons.Filled.Bell;"笔记"->CouiIcons.Outlined.Pen;"任务"->CouiIcons.Filled.AddCircle;"考试"->CouiIcons.Filled.Grid;"专注"->CouiIcons.Filled.DarkLight;else->CouiIcons.Filled.More}}
            if(realBar) NavigationBar(modifier=Modifier.padding(horizontal=12.dp,vertical=6.dp),items=tabs.mapIndexed{i,t->CouiNavigationItem(t,navIcons[i.coerceAtMost(4)])},selectedIndex=tabs.indexOf(page),showLabels=s.str("tabDisplayMode")!="仅图标",showSelectionIndicator=true,onSelection={go(tabs[it])})
            else Row(Modifier.fillMaxWidth().padding(horizontal=12.dp,vertical=8.dp),horizontalArrangement=Arrangement.spacedBy(4.dp)){tabs.forEachIndexed{i,t->if(s.str("tabDisplayMode")=="仅图标")com.itos.coui.button.Button(modifier=Modifier.weight(1f),onClick={go(t)},style=if(page==t)com.itos.coui.button.CouiButtonStyle.Primary else com.itos.coui.button.CouiButtonStyle.Secondary){Icon(imageVector=navIcons[i],contentDescription=t)} else Action(t,Modifier.weight(1f),primary=page==t){go(t)}}}
        }
    }){padding->
        Column(Modifier.fillMaxSize().padding(padding).widthIn(max=900.dp).verticalScroll(rememberScrollState()).padding(bottom=16.dp)){
            Row(Modifier.fillMaxWidth().padding(horizontal=20.dp,vertical=12.dp),verticalAlignment=Alignment.CenterVertically){
                if(current!=null||page !in tabs)Action("返回"){if(current!=null)editor=null else go("更多")}
                Label(title?:"nailong",CouiTextKind.HomeTitle,Modifier.weight(1f).padding(start=if(current!=null||page !in tabs)12.dp else 0.dp))
                val create=when(page){"今天","任务"->"studyTasks";"笔记"->"notes";"课程"->"courses";"日程"->"events";"考试"->"examRecords";else->null}
                if(current==null&&create!=null)Action("+"){edit(create)}
            }
            if(busy)Label("正在处理…",CouiTextKind.ItemSummary,Modifier.padding(horizontal=24.dp))
            if(current!=null){
                val record=d.arr(current.table).firstOrNull{it.id()==current.row.id()}?:current.row
                key(editorKey){EditPage(current.copy(row=record),d,save={r->vm.change{data->val before=data.arr(current.table).firstOrNull{it.id()==r.id()};data.upsert(current.table,r);if(current.table=="semesters")data.put("activeSemesterID",r.id());if(current.table=="studyTasks"&&r.str("status")=="已完成"&&before?.str("status")!="已完成"){r.put("status","待处理");completeTask(data,r.id())}};editor=null},delete={vm.change{data->if(current.table=="notes"&&record.str("deleted").isBlank())data.upsert("notes",record.copyJson().put("deleted",Instant.now().toString()))else data.removeRow(current.table,record.id())};editor=null},attach={attachTarget=current.table to record.id();attachmentPicker.launch(arrayOf("*/*"))},extras={r->
                    r.arr("attachments").forEach{a->Line(a.str("name"),"${a.optLong("byteCount")/1024} KB",click={runCatching{val f=vm.files.file(a.str("key"));val dest=File(ctx.cacheDir,"exports/"+uid()).apply{mkdirs()};val safe=File(a.str("name")).name.ifBlank{"attachment"};val copy=File(dest,safe);f.copyTo(copy);val uri=FileProvider.getUriForFile(ctx,ctx.packageName+".files",copy);ctx.startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(uri,ctx.contentResolver.getType(uri)?:"*/*").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))}.onFailure{error=it.message?:"没有可用的查看器"}})
                        Line("移除附件",a.str("name"),click={vm.change{data->val row=data.arr(current.table).first{it.id()==r.id()};row.setRows("attachments",row.arr("attachments").filterNot{it.id()==a.id()})}})
                    }
                    if(current.table=="notes"){NoteMedia(vm,r);Line("导出 Markdown",click={export("md","nailong-note.md",r)});Line("导出 PDF",click={export("pdf","nailong-note.pdf",r)});if(r.str("deleted").isNotBlank())Line("恢复笔记",click={vm.change{it.arr("notes").first{n->n.id()==r.id()}.remove("deleted")};editor=null})}
                    if(current.table=="studyTasks")r.strs("links").forEach{url->if(url.startsWith("https://")||url.startsWith("http://"))Line(url,click={runCatching{ctx.startActivity(Intent(Intent.ACTION_VIEW,Uri.parse(url)))}.onFailure{error="无法打开链接"}})}
                },close={editor=null})}
            } else when(page){
                "今天"->{
                    val today=clock.atZone(zone).toLocalDate();val items=dayItems(d,today)
                    Group(title=today.toString()){val active=items.firstOrNull{clock>=it.start&&clock<it.end};val next=items.firstOrNull{it.start>clock};Line(if(active!=null)"正在进行 · "+active.title else if(next!=null)"下一项 · "+next.title else "今天暂无后续安排",(active?:next)?.let{displayDate(it.start,zone)+"  "+it.location}?:"");Line("学习计时",d.optJSONObject("timerSession")?.named()?:"开始专注",click={go("专注")})}
                    Group(title="今日安排"){if(items.isEmpty())Line("没有安排");items.forEach{o->OccurrenceRow(o,zone){d.arr(o.source).firstOrNull{it.id()==if(o.courseId.isNotBlank())o.courseId else o.id}?.let{edit(o.source,it)}}}}
                    Group(title="今日任务"){val tasks=d.arr("studyTasks").filter{todayTask(it,clock,zone)};if(tasks.isEmpty())Line("没有待办任务");tasks.forEach{TaskRow(it,zone,{edit("studyTasks",it)},{vm.change{data->completeTask(data,it.id())}})};Line("新建任务",click={edit("studyTasks")})}
                }
                "课程"->{
                    val term=d.activeTerm()
                    Group(title="学期"){Choice("当前学期",d.str("activeSemesterID"),d.arr("semesters").map{it.id() to it.named()}){id->vm.change{it.put("activeSemesterID",id)};weekStart=""};Line("新建学期",click={edit("semesters")});term?.let{Line("编辑学期与节次",it.str("name"),click={edit("semesters",it)})};Line("导入课表 JSON",click={go("导入课表")})}
                    if(term!=null){
                        val a=date(term.str("startDate"));val b=date(term.str("endDate"));val today=LocalDate.now(zone);val anchor=if(today in a..b)today else a
                        val start=if(weekStart.isBlank())anchor.minusDays((anchor.dayOfWeek.value-1).toLong())else date(weekStart)
                        Group{Choice("显示方式",courseMode,listOf("周课表","主档与课次","调课加课").map{it to it}){courseMode=it}}
                        if(courseMode=="周课表"){
                            val items=occurrences(d,start.atStartOfDay(zone).toInstant(),start.plusDays(7).atStartOfDay(zone).toInstant(),false,term)
                            Group(title="第 ${week(start,a)} 周 · $start"){Row(Modifier.padding(12.dp),horizontalArrangement=Arrangement.spacedBy(8.dp)){Action("上周",Modifier.weight(1f)){weekStart=start.minusWeeks(1).toString()};Action("本周",Modifier.weight(1f)){weekStart=""};Action("下周",Modifier.weight(1f)){weekStart=start.plusWeeks(1).toString()}}
                                WeekTable(d,term,start,items){o->d.arr("courses").firstOrNull{it.id()==o.courseId}?.let{edit("courses",it)}}
                                val conflicts=items.sumOf{x->items.count{y->x.id<y.id&&x.start<y.end&&x.end>y.start}};if(conflicts>0)Line("存在 $conflicts 组时间冲突")
                            }
                        }else if(courseMode=="主档与课次"){Group(title="课程工作空间"){d.arr("courseSubjects").filter{it.str("semesterID")==term.id()}.forEach{subject->Line(subject.named(),subject.str("teacher")+" · "+subject.str("grade"),click={edit("courseSubjects",subject)});d.arr("courses").filter{it.str("subjectID")==subject.id()}.forEach{c->Line("  "+c.named(),"星期 ${c.optInt("weekday")} · ${c.str("location")}",click={edit("courses",c)})};listOf("notes","studyTasks","examRecords").forEach{t->d.arr(t).filter{it.str("subjectID")==subject.id()&&it.str("deleted").isBlank()}.forEach{r->Line("  "+r.named(),names[t]?:"",click={edit(t,r)})}}};Line("新增主档",click={edit("courseSubjects")})}}
                        else Group(title="调课、停课、额外加课"){listOf("changes","extraLessons").forEach{t->Line("新建"+names[t],click={edit(t)});d.arr(t).filter{x->d.arr("courses").any{it.id()==x.str("courseID")&&it.str("semesterID")==term.id()}}.forEach{x->Line(d.arr("courses").firstOrNull{it.id()==x.str("courseID")}?.named()?:"课程",x.str("originalDate",x.str("date"))+" → "+x.str("newDate"),click={edit(t,x)})}}}
                        Group(title="导出"){Line("课表 JSON",click={export("schedule","nailong-schedule.json")});Line("CSV",click={export("csv","nailong-schedule.csv")});Line("ICS 日历",click={export("ics","nailong-schedule.ics")});Line("本周 PNG 图片",click={exportWeek=start.toString();export("week","nailong-week.png")})}
                    }
                }
                "导入课表"->Group(title="JSON v1"){Choice("重复学期",replace.toString(),listOf("false" to "拒绝重复","true" to "替换并匹配原身份")){replace=it=="true"};Line("选择课表文件",click={schedulePicker.launch(arrayOf("application/json","text/*","application/octet-stream"))});Field("粘贴 JSON 或 Markdown 围栏",paste,{paste=it},true);Action("校验并导入",Modifier.padding(12.dp),primary=true){vm.operation{importSchedule(paste,it,replace)}};Line("加载示例",click={paste=ctx.assets.open("course-template-with-extras.json").bufferedReader().use{it.readText()}})}
                "日程"->{
                    val day=runCatching{date(selectedDay)}.getOrElse{LocalDate.now(zone)}
                    Group(title="日期"){Field("YYYY-MM-DD",selectedDay,{selectedDay=it});Row(Modifier.padding(12.dp),horizontalArrangement=Arrangement.spacedBy(8.dp)){Action("前一天",Modifier.weight(1f)){selectedDay=day.minusDays(1).toString()};Action("今天",Modifier.weight(1f)){selectedDay=LocalDate.now(zone).toString()};Action("后一天",Modifier.weight(1f)){selectedDay=day.plusDays(1).toString()}}}
                    Group(title="本地日程"){val items=dayItems(d,day);if(items.isEmpty())Line("当日没有安排");items.forEach{o->OccurrenceRow(o,zone){d.arr(o.source).firstOrNull{it.id()==if(o.courseId.isNotBlank())o.courseId else o.id}?.let{edit(o.source,it)}};Line("添加至系统日历",click={runCatching{insertCalendar(ctx,o.title,o.start,o.end,o.location)}.onFailure{error="未找到系统日历"}})}}
                    Group(title="设备日历"){Line("读取当天系统日历",click={calendarPermission.launch(Manifest.permission.READ_CALENDAR)});if(showDevice){if(deviceList.isEmpty())Line("没有系统日程");deviceList.forEach{Line(it.title,displayDate(it.start,zone)+" · "+it.location)}}}
                }
                "笔记"->{
                    Group{Field("搜索标题、正文或标签",search,{search=it});Choice("分类",noteMode,listOf("全部","收藏","废纸篓").map{it to it}){noteMode=it};Choice("文件夹",folder,listOf("" to "所有文件夹")+d.arr("folders").map{it.id() to it.named()}){folder=it};Line("管理文件夹",click={go("文件夹")})}
                    Group(title="笔记列表"){val notes=d.arr("notes").filter{n->(if(noteMode=="废纸篓")n.str("deleted").isNotBlank()else n.str("deleted").isBlank())&&(noteMode!="收藏"||n.optBoolean("favorite"))&&(folder.isBlank()||n.str("folderID")==folder)&&listOf(n.named(),n.str("body"),n.strs("tags").joinToString()).any{it.contains(search,true)}}.sortedWith(compareByDescending<JSONObject>{it.optBoolean("pinned")}.thenByDescending{it.str("modified")});if(notes.isEmpty())Line("没有笔记");notes.forEach{Line((if(it.optBoolean("pinned"))"置顶 · " else "")+it.named(),it.str("body").take(90),click={edit("notes",it)})}}
                }
                "任务"->{
                    Group{Choice("清单",list,listOf("" to "全部","none" to "未分类")+d.arr("taskListRecords").map{it.id() to it.named()}){list=it};Choice("筛选",filter,listOf("全部","未完成","已关闭").map{it to it}){filter=it};Line("管理清单",click={go("任务清单")})}
                    Group(title="任务列表"){val tasks=d.arr("studyTasks").filter{(list.isBlank()||if(list=="none")it.str("listID").isBlank()else it.str("listID")==list)&&(filter=="全部"||filter=="已关闭"&&it.closed()||filter=="未完成"&&!it.closed())};if(tasks.isEmpty())Line("没有任务");tasks.forEach{TaskRow(it,zone,{edit("studyTasks",it)},{vm.change{data->completeTask(data,it.id())}})}}
                }
                "考试"->Group(title="考试记录"){d.arr("examRecords").sortedBy{it.str("start")}.forEach{Line(it.named(),displayDate(it.instant("start"),zone)+" · "+it.str("grade"),click={edit("examRecords",it)})};Line("添加考试",click={edit("examRecords")})}
                "文件夹","任务清单"->{val t=if(page=="文件夹")"folders" else "taskListRecords";Group{Line("新建"+page,click={edit(t)});d.arr(t).forEach{Line(it.named(),click={edit(t,it)})}}}
                "专注"->{
                    val timer=d.optJSONObject("timerSession")
                    Group(title="学习计时"){if(timer!=null){val remaining=Duration.between(clock,timer.instant("end")).seconds.coerceAtLeast(0);Line(timer.named(),"%02d:%02d".format(remaining/60,remaining%60));Action("结束计时",Modifier.padding(12.dp),primary=true){vm.change{finishTimer(it)}}}
                        else{Choice("模式",timerMode,listOf("专注","课间","考试","自习").map{it to it}){timerMode=it;timerTitle=it;timerMinutes=when(it){"课间"->"10";"考试"->"90";"自习"->"45";else->"25"}};Field("标题",timerTitle,{timerTitle=it});Field("分钟（1–1440）",timerMinutes,{timerMinutes=it});Choice("关联课程",timerSubject,listOf("" to "未关联")+d.arr("courseSubjects").map{it.id() to it.named()}){timerSubject=it};Action("开始",Modifier.padding(12.dp),primary=true){vm.change{data->val min=timerMinutes.toInt();require(min in 1..1440);finishTimer(data);val now=Instant.now();data.put("timerSession",json("id" to uid(),"mode" to timerMode,"title" to timerTitle.ifBlank{timerMode},"start" to now.toString(),"end" to now.plusSeconds(min*60L).toString(),"subjectID" to timerSubject))}}}}
                    Group(title="专注历史"){val records=d.arr("focusRecords").sortedByDescending{it.str("start")};Line("累计分钟",(records.sumOf{Duration.between(it.instant("start"),it.instant("end")).seconds}/60).toString());records.forEach{Line(it.named(),displayDate(it.instant("start"),zone)+" · "+Duration.between(it.instant("start"),it.instant("end")).toMinutes()+" 分钟")}}
                }
                "更多"->Group{listOf("课程","日程","笔记","任务","考试","专注","设置","导入课表").forEach{Line(it,click={go(it)})}}
                "设置"->{
                    Group(title="外观与导航"){Choice("主题",s.str("appearance","system"),listOf("system" to "跟随系统","light" to "浅色","dark" to "深色")){v->vm.change{it.settings().put("appearance",v)}};Choice("强调色",s.str("accent","#6F83BC"),listOf("#6F83BC" to "蓝紫","#348F80" to "青绿","#A56B38" to "琥珀","#A76085" to "玫紫")){v->vm.change{it.settings().put("accent",v)}};Choice("启动页面",s.str("startupTab","今天"),listOf("今天","课程","日程","笔记","任务","考试","专注","更多").map{it to it}){v->vm.change{it.settings().put("startupTab",v)}};Choice("底栏模式",s.str("tabDisplayMode","图标+文字"),listOf("图标+文字","仅图标","仅文字").map{it to it}){v->vm.change{it.settings().put("tabDisplayMode",v)}};for(i in 0..2){val choices=listOf("课程","日程","笔记","任务","考试","专注");Choice("中间入口 ${i+1}",tabs.getOrNull(i+1)?:"",choices.map{it to it}){v->vm.change{data->val current=tabs.drop(1).dropLast(1).toMutableList();while(current.size<3)current.add(choices.first{it !in current});val idx=current.indexOf(v);if(idx>=0)current[idx]=current[i];current[i]=v;data.settings().put("customTabs",JSONArray(current))}}}}
                    Group(title="任务与时间"){Choice("默认任务筛选",s.str("defaultTaskFilter","全部"),listOf("全部","未完成","已关闭").map{it to it}){v->vm.change{it.settings().put("defaultTaskFilter",v)};filter=v};Choice("学校时区",zone.id,ZoneId.getAvailableZoneIds().sorted().map{it to it}){v->vm.change{it.settings().put("schoolTimeZone",v)}}}
                    Group(title="提醒和隐私"){Choice("课程提醒",s.optBoolean("reminders").toString(),listOf("true" to "开启","false" to "关闭")){v->vm.change{it.settings().put("reminders",v=="true")}};Choice("提前分钟",s.optInt("reminderMinutes",10).toString(),listOf(0,5,10,15,30,60).map{it.toString() to it.toString()}){v->vm.change{it.settings().put("reminderMinutes",v.toInt())}};Line("通知权限",click={permission.launch(Manifest.permission.POST_NOTIFICATIONS)});Line("精确闹钟权限","未授权时由系统近似调度；厂商可能延迟",click={runCatching{ctx.startActivity(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,Uri.parse("package:"+ctx.packageName)))}.onFailure{error="系统不提供该设置"}})
                        Choice("小组件隐私",s.optBoolean("widgetPrivate").toString(),listOf("true" to "隐藏内容","false" to "显示内容")){v->vm.change{it.settings().put("widgetPrivate",v=="true")}};Choice("应用锁",s.optBoolean("appLock").toString(),listOf("true" to "系统生物识别 / 屏幕锁","false" to "关闭")){v->if(v=="true"&&!ctx.getSystemService(KeyguardManager::class.java).isDeviceSecure)error="请先设置系统屏幕锁"else vm.change{it.settings().put("appLock",v=="true")}}}
                    Group(title="备份与恢复"){Line("导出完整 ZIP 备份",click={export("backup","nailong-backup.zip")});Line("选择持久备份目录","系统文件选择器 / 支持的云盘",click={treePicker.launch(null)});Line("立即备份到已选目录",click={vm.action{data->val u=ctx.getSharedPreferences("storage",0).getString("tree",null)?:error("先选择目录");val tree=androidx.documentfile.provider.DocumentFile.fromTreeUri(ctx,Uri.parse(u))?:error("目录不可用");val file=tree.createFile("application/zip","nailong-"+Instant.now().epochSecond+".zip")?:error("无法写入目录");try{ctx.contentResolver.openOutputStream(file.uri)!!.use{vm.files.writeZip(data,it)}}catch(e:Exception){file.delete();throw e}}});Choice("恢复方式",restoreMerge.toString(),listOf("true" to "合并（本机同 ID 优先）","false" to "覆盖全部")){restoreMerge=it=="true"};Line("导入备份 ZIP 或 iOS JSON",click={if(restoreMerge)restorePicker.launch(arrayOf("*/*"))else restoreConfirm=true})}
                    Group(title="关于"){Line("nailong 1.0.0 · build 6","Android 13+ · COUI Kit · 本地优先");Line("系统后台限制","可在系统应用信息开启通知、闹钟权限；厂商省电机制可能延迟提醒",click={ctx.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,Uri.parse("package:"+ctx.packageName)))})}
                }
            }
        }
    }
    if(error.isNotBlank()||message.isNotBlank())Dialog(title="nailong",message=error.ifBlank{message},onDismissRequest={error="";vm.message.value=""},confirmAction=CouiDialogAction("确定",{error="";vm.message.value=""}))
    if(restoreConfirm)Dialog(title="覆盖本地数据？",message="请先导出当前备份。覆盖将替换现有记录。",onDismissRequest={restoreConfirm=false},dismissAction=CouiDialogAction("取消",{restoreConfirm=false}),confirmAction=CouiDialogAction("选择备份",{restoreConfirm=false;restorePicker.launch(arrayOf("*/*"))}))
    if(incoming.isNotEmpty()||shared.isNotBlank())Dialog(title="接收分享",message="${incoming.size} 个文件 "+shared.take(120),onDismissRequest=clearIncoming,dismissAction=CouiDialogAction("取消",clearIncoming),confirmAction=CouiDialogAction("保存为笔记",{val uris=incoming.toList();val body=shared;vm.change{data->val n=newRow("notes",data);n.put("title","分享内容");n.put("body",body);n.setRows("attachments",uris.map{vm.files.add(it)});data.upsert("notes",n)};clearIncoming();go("笔记")}))
}
@Composable private fun OccurrenceRow(o:Occurrence,zone:ZoneId,click:()->Unit){Line(o.title,displayDate(o.start,zone).takeLast(5)+"–"+displayDate(o.end,zone).takeLast(5)+" · "+o.location+" · "+o.kind,click=click)}
@Composable private fun TaskRow(t:JSONObject,z:ZoneId,open:()->Unit,done:()->Unit){Line(t.named(),t.str("status","待处理")+" · "+t.str("priority","无")+" · "+displayDate(t.instant("due"),z),click=open,trailing={Action(if(t.str("status")=="已完成")"撤销" else "完成",click=done)})}
@Composable private fun WeekTable(d:JSONObject,term:JSONObject,start:LocalDate,items:List<Occurrence>,open:(Occurrence)->Unit){
    val zone=d.zone();val days=if(items.any{it.start.atZone(zone).dayOfWeek.value>=6}||d.settings().optJSONObject("timetable")?.str("days")=="seven")7 else 5
    Column(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(8.dp)){
        Row{Label("节次",modifier=Modifier.width(57.dp));repeat(days){i->Label(listOf("周一","周二","周三","周四","周五","周六","周日")[i]+"\n"+start.plusDays(i.toLong()).toString().takeLast(5),CouiTextKind.ItemSummary,Modifier.width(110.dp).padding(4.dp))}}
        term.arr("periods").forEach{p->Row{Label(p.str("number")+"\n"+p.str("start"),CouiTextKind.ItemSummary,Modifier.width(57.dp).padding(4.dp));repeat(days){i->val date=start.plusDays(i.toLong());val hits=items.filter{o->o.start.atZone(zone).toLocalDate()==date&&o.start.atZone(zone).toLocalTime().format(DateTimeFormatter.ofPattern("HH:mm"))==p.str("start")};Column(Modifier.width(110.dp).heightIn(min=62.dp).padding(3.dp),verticalArrangement=Arrangement.spacedBy(3.dp)){hits.forEach{o->val c=runCatching{Color(android.graphics.Color.parseColor(o.color))}.getOrDefault(CouiTheme.colorScheme.accent);Column(Modifier.fillMaxWidth().background(c.copy(alpha=.18f),com.itos.coui.shape.CouiShape(12.dp)).clickable{open(o)}.padding(7.dp)){Label(o.title,CouiTextKind.ItemSummary);Label(o.location,CouiTextKind.GroupFooter);Label(displayDate(o.end,zone).takeLast(5)+" 结束",CouiTextKind.GroupFooter)}}}}}}
    }
}
