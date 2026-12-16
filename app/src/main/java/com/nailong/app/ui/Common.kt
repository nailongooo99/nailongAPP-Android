@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class, androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
package com.nailong.app.ui

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nailong.app.*
import com.nailong.app.domain.*
import java.time.*
import java.time.format.DateTimeFormatter

@Composable fun NailongTheme(p:Prefs?,content:@Composable ()->Unit){
    val dark=when(p?.appearance){"dark"->true;"light"->false;else->isSystemInDarkTheme()}
    val context=LocalContext.current
    val primary=runCatching{Color(android.graphics.Color.parseColor(p?.accent?:"#6F83BC"))}.getOrDefault(Color(0xFF6F83BC))
    val scheme=if(p?.dynamicColor!=false){if(dark)dynamicDarkColorScheme(context)else dynamicLightColorScheme(context)}else if(dark)darkColorScheme(primary=primary)else lightColorScheme(primary=primary)
    MaterialTheme(colorScheme=scheme,content=content)
}
val names=linkedMapOf("home" to "今天","courses" to "课程","calendar" to "日程","notes" to "笔记","more" to "更多","tasks" to "任务","exams" to "考试","focus" to "专注","settings" to "设置","inbox" to "收件箱","search" to "搜索")
fun icon(route:String):ImageVector=when(route){"home"->Icons.Default.Today;"courses"->Icons.Default.School;"calendar"->Icons.Default.CalendarMonth;"notes"->Icons.Default.Description;"tasks"->Icons.Default.Checklist;"exams"->Icons.Default.Assignment;"focus"->Icons.Default.Timer;"settings"->Icons.Default.Settings;"inbox"->Icons.Default.Inbox;"search"->Icons.Default.Search;else->Icons.Default.MoreHoriz}
@Composable fun LockScreen(onUnlock:()->Unit,onPin:(String)->Unit,vm:MainViewModel){
    val error by vm.error.collectAsStateWithLifecycle();var pin by remember{mutableStateOf("")}
    Surface(Modifier.fillMaxSize()){Column(Modifier.fillMaxSize().safeDrawingPadding().padding(28.dp),verticalArrangement=Arrangement.Center,horizontalAlignment=Alignment.CenterHorizontally){
        Icon(Icons.Default.Lock,null,Modifier.size(48.dp));Text("nailong",style=MaterialTheme.typography.headlineLarge)
        Text("工作空间已锁定");Spacer(Modifier.height(24.dp));Button(onClick=onUnlock){Text("系统身份验证")}
        OutlinedTextField(pin,{pin=it},label={Text("独立应用密码")},visualTransformation=PasswordVisualTransformation(),singleLine=true)
        TextButton(onClick={onPin(pin);pin=""}){Text("密码解锁")};error?.let{Text(it,color=MaterialTheme.colorScheme.error)}
    }}
}
@Composable fun NailongRoot(vm:MainViewModel,activity:MainActivity,onEnableLock:()->Unit,onDisableLock:()->Unit,onPin:(String)->Unit){
    val data by vm.data.collectAsStateWithLifecycle();val error by vm.error.collectAsStateWithLifecycle();val busy by vm.busy.collectAsStateWithLifecycle()
    val incoming by vm.route.collectAsStateWithLifecycle()
    val d=data
    if(d==null){Surface(Modifier.fillMaxSize()){Column(Modifier.safeDrawingPadding().padding(24.dp),verticalArrangement=Arrangement.Center){if(error==null)CircularProgressIndicator()else{Text(error?:"");Button(onClick=vm::reload){Text("重试")}}}};return}
    var page by androidx.compose.runtime.saveable.rememberSaveable{mutableStateOf(d.settings.startupTab?.takeIf{it in names}?:"home")}
    LaunchedEffect(incoming){incoming?.let{page=it;vm.route.value=null}}
    androidx.activity.compose.BackHandler(page!="home"){page="home"}
    val tabs=listOf("home")+(d.settings.customTabs.orEmpty().filter{it in listOf("courses","calendar","notes","tasks","exams","focus")}.distinct().take(3).let{if(it.size==3)it else listOf("courses","calendar","notes")})+"more"
    val mode=d.settings.tabDisplayMode?:"图标+文字"
    val snackbar=remember{SnackbarHostState()}
    LaunchedEffect(error){error?.let{snackbar.showSnackbar(it);vm.error.value=null}}
    BoxWithConstraints(Modifier.fillMaxSize()){
        val wide=maxWidth>=600.dp
        Row(Modifier.fillMaxSize()){
            if(wide)NavigationRail(Modifier.windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Start+WindowInsetsSides.Vertical))){
                tabs.forEach{r->NavigationRailItem(selected=page==r,onClick={page=r},icon={Icon(icon(r),names[r])},label={Text(names[r]!!)})}
            }
            Scaffold(modifier=Modifier.weight(1f),snackbarHost={SnackbarHost(snackbar)},topBar={TopAppBar(title={Text(names[page]?:"nailong")},actions={if(busy)CircularProgressIndicator(Modifier.size(22.dp).padding(2.dp));IconButton(onClick={page="search"}){Icon(Icons.Default.Search,"搜索")};IconButton(onClick={page="settings"}){Icon(Icons.Default.Settings,"设置")}})},bottomBar={
                if(!wide)NavigationBar{
                    tabs.forEach{r->NavigationBarItem(selected=page==r,onClick={page=r},icon={if(mode=="仅文字")Text(names[r]!!)else Icon(icon(r),names[r])},label=if(mode=="图标+文字"){{Text(names[r]!!)}}else null)}
                }
            }){padding->
                Column(Modifier.fillMaxSize().padding(padding).imePadding().verticalScroll(rememberScrollState()).padding(horizontal=16.dp,vertical=12.dp),verticalArrangement=Arrangement.spacedBy(12.dp)){
                    when(page){
                        "home"->Home(d,vm){page=it}
                        "courses"->Courses(d,vm)
                        "calendar"->CalendarPage(d,vm)
                        "notes"->Notes(d,vm)
                        "tasks"->Tasks(d,vm)
                        "exams"->Exams(d,vm)
                        "focus"->FocusPage(d,vm)
                        "settings"->Settings(d,vm,onEnableLock,onDisableLock,onPin)
                        "inbox"->Inbox(d,vm)
                        "search"->SearchPage(d){page=it}
                        else->More{page=it}
                    }
                    Spacer(Modifier.height(20.dp))
                }
            }
        }
    }
}
@Composable fun Section(title:String,action:String?=null,onAction:()->Unit={}){
    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){Text(title,style=MaterialTheme.typography.titleLarge,modifier=Modifier.weight(1f));if(action!=null)TextButton(onClick=onAction){Text(action)}}
}
@Composable fun Panel(content:@Composable ColumnScope.()->Unit){ElevatedCard(Modifier.fillMaxWidth()){Column(Modifier.padding(16.dp),verticalArrangement=Arrangement.spacedBy(8.dp),content=content)}}
@Composable fun Field(label:String,value:String,change:(String)->Unit,multi:Boolean=false){OutlinedTextField(value,change,Modifier.fillMaxWidth(),label={Text(label)},singleLine=!multi,minLines=if(multi)3 else 1)}
@Composable fun Toggle(label:String,value:Boolean,onChange:(Boolean)->Unit){Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){Text(label,Modifier.weight(1f));Switch(value,onChange)}}
@Composable fun Choice(label:String,value:String,options:List<String>,onChange:(String)->Unit){
    var open by remember{mutableStateOf(false)}
    Box{OutlinedButton(onClick={open=true},modifier=Modifier.fillMaxWidth()){Text("$label：$value",Modifier.weight(1f));Icon(Icons.Default.ArrowDropDown,null)}
        DropdownMenu(open,{open=false}){options.forEach{x->DropdownMenuItem(text={Text(x)},onClick={onChange(x);open=false})}}
    }
}
@Composable fun Relation(label:String,id:String?,options:List<Pair<String,String>>,onChange:(String?)->Unit){
    var open by remember{mutableStateOf(false)}
    Box{OutlinedButton(onClick={open=true},modifier=Modifier.fillMaxWidth()){Text("$label：${options.find{it.first==id}?.second?:"无"}",Modifier.weight(1f));Icon(Icons.Default.ArrowDropDown,null)}
        DropdownMenu(open,{open=false}){DropdownMenuItem(text={Text("无")},onClick={onChange(null);open=false});options.forEach{x->DropdownMenuItem(text={Text(x.second)},onClick={onChange(x.first);open=false})}}
    }
}
@Composable fun Editor(title:String,close:()->Unit,save:()->Unit,content:@Composable ColumnScope.()->Unit){
    AlertDialog(onDismissRequest=close,title={Text(title)},text={Column(Modifier.heightIn(max=560.dp).verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(10.dp),content=content)},confirmButton={Button(onClick=save){Text("保存")}},dismissButton={TextButton(onClick=close){Text("取消")}})
}
@Composable fun Confirm(title:String,text:String,close:()->Unit,action:()->Unit){
    AlertDialog(onDismissRequest=close,title={Text(title)},text={Text(text)},confirmButton={Button(onClick=action){Text("确认")}},dismissButton={TextButton(onClick=close){Text("取消")}})
}
fun local(iso:String?,z:ZoneId):String=iso?.let{Instant.parse(it).atZone(z).toLocalDateTime().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm"))}.orEmpty()
fun parseLocal(s:String,z:ZoneId):String?=s.trim().takeIf{it.isNotEmpty()}?.let{iso(LocalDateTime.parse(it.replace(' ','T')).atZone(z).toInstant())}
fun fmt(o:Occurrence,z:ZoneId)=if(o.allDay)"全天" else o.start.atZone(z).toLocalTime().toString()+"–"+o.end.atZone(z).toLocalTime()
fun guard(vm:MainViewModel,block:()->Unit){try{block()}catch(e:Exception){vm.error.value=e.message?:"输入无效"}}
@Composable fun OccRow(o:Occurrence,d:Data,onClick:()->Unit={}){
    ListItem(headlineContent={Text(o.title)},supportingContent={Text(listOf(fmt(o,d.zone),o.location,o.kind).filter{it.isNotBlank()}.joinToString(" · "))},leadingContent={Icon(if(o.courseID!=null)Icons.Default.School else Icons.Default.Event,null)},modifier=Modifier.clickable(onClick=onClick))
}
@Composable fun More(go:(String)->Unit){listOf("tasks","exams","focus","inbox","search","settings","courses","calendar","notes").forEach{r->ElevatedCard(onClick={go(r)},modifier=Modifier.fillMaxWidth()){ListItem(headlineContent={Text(names[r]!!)},leadingContent={Icon(icon(r),null)},trailingContent={Icon(Icons.Default.ChevronRight,null)})}}}
