@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
package com.nailong.app.ui
import android.Manifest
import android.app.AlarmManager
import android.content.Intent
import android.net.Uri
import android.provider.Settings as AndroidSettings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.nailong.app.*
import com.nailong.app.domain.*
import java.time.ZoneId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable fun Settings(d:Data,vm:MainViewModel,onEnableLock:()->Unit,onDisableLock:()->Unit,onPin:(String)->Unit){
    val c=LocalContext.current
    val p=d.settings
    fun set(fn:(Prefs)->Prefs){vm.change{it.copy(settings=fn(it.settings))}}
    var zone by remember(p.schoolTimeZone){mutableStateOf(p.schoolTimeZone?:ZoneId.systemDefault().id)}
    var lead by remember(p.reminderMinutes){mutableStateOf(p.reminderMinutes.toString())}
    var accent by remember(p.accent){mutableStateOf(p.accent)}
    var pin by remember{mutableStateOf("")}
    var restoreUri by remember{mutableStateOf<Uri?>(null)}
    var zipRestore by remember{mutableStateOf(false)}
    var iosRestore by remember{mutableStateOf(false)}
    var recovery by remember{mutableStateOf(false)}
    var overwrite by remember{mutableStateOf(false)}
    var folderName by remember{mutableStateOf(runCatching{vm.services.files.selected().toString()}.getOrNull())}
    val notification=rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()){vm.reload();if(!it)vm.error.value="未授权通知，计时和本地功能仍可使用"}
    val folder=rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()){uri->if(uri!=null)vm.run{withContext(Dispatchers.IO){vm.services.files.remember(uri)};folderName=uri.toString()}}
    val export=rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")){uri->if(uri!=null)vm.run{val data=vm.services.repo.load();withContext(Dispatchers.IO){vm.services.files.write(uri,vm.services.files.portable(data).toByteArray())};vm.error.value="JSON 备份已导出"}}
    val restore=rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()){uri->if(uri!=null)restoreUri=uri}
    val iosFolder=rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()){uri->if(uri!=null)restoreUri=uri}
    Section("外观与导航")
    Panel{
        Choice("主题",p.appearance,listOf("system","light","dark")){set{v->v.copy(appearance=it)}}
        Toggle("Material You 动态取色",p.dynamicColor){set{v->v.copy(dynamicColor=it)}}
        Field("自定义主题色 #RRGGBB",accent,{accent=it});TextButton(onClick={set{it.copy(accent=accent,dynamicColor=false)}}){Text("应用主题色")}
        Choice("启动默认页面",p.startupTab?:"home",names.keys.toList()){set{v->v.copy(startupTab=it)}}
        Choice("底栏显示",p.tabDisplayMode?:"图标+文字",listOf("图标+文字","仅图标","仅文字")){set{v->v.copy(tabDisplayMode=it)}}
        val tabs=p.customTabs?.takeIf{it.size==3}?:listOf("courses","calendar","notes")
        tabs.forEachIndexed{i,r->Choice("中间入口 ${i+1}",r,listOf("courses","calendar","notes","tasks","exams","focus")){selected->val new=tabs.toMutableList();val old=new.indexOf(selected);if(old>=0)new[old]=r;new[i]=selected;set{it.copy(customTabs=new)}}}
        TextButton(onClick={set{it.copy(customTabs=null,startupTab=null,tabDisplayMode=null)}}){Text("恢复默认导航")}
        Choice("任务默认显示",p.defaultTaskFilter?:"全部",listOf("全部","未完成","已关闭")){set{v->v.copy(defaultTaskFilter=it)}}
    }
    Section("学校时区与课表")
    Panel{
        Field("IANA 时区（例如 Asia/Shanghai）",zone,{zone=it});Button(onClick={guard(vm){ZoneId.of(zone);set{it.copy(schoolTimeZone=zone)}}}){Text("保存学校时区")}
        Choice("周课表天数",d.theme.days,listOf("auto","five","seven")){set{v->v.copy(timetable=d.theme.copy(days=it))}}
        Choice("课表密度",d.theme.density,listOf("auto","compact","comfortable")){set{v->v.copy(timetable=d.theme.copy(density=it))}}
        Choice("课表字体",d.theme.font,listOf("system","rounded","serif","monospaced")){set{v->v.copy(timetable=d.theme.copy(font=it))}}
        Choice("卡片样式",d.theme.card,listOf("soft","outline","solid")){set{v->v.copy(timetable=d.theme.copy(card=it))}}
        Toggle("自动课程颜色",d.theme.automaticColors){set{v->v.copy(timetable=d.theme.copy(automaticColors=it))}}
        Toggle("当前时间线",d.theme.nowLine){set{v->v.copy(timetable=d.theme.copy(nowLine=it))}}
        Text("课表字号 ${d.theme.fontSize.toInt()} sp")
        Row{TextButton(onClick={set{it.copy(timetable=d.theme.copy(fontSize=(d.theme.fontSize-1).coerceAtLeast(8.0)))}}){Text("缩小")};TextButton(onClick={set{it.copy(timetable=d.theme.copy(fontSize=(d.theme.fontSize+1).coerceAtMost(18.0)))}}){Text("放大")}}
    }
    Section("通知与系统")
    Panel{
        Toggle("课程提醒",p.reminders){set{v->v.copy(reminders=it)}}
        Field("提前分钟（0–120）",lead,{lead=it});TextButton(onClick={guard(vm){val n=lead.toInt();set{it.copy(reminderMinutes=n)}}}){Text("保存提醒时间")}
        Button(onClick={notification.launch(Manifest.permission.POST_NOTIFICATIONS)}){Text("通知权限")}
        Text(if(c.getSystemService(AlarmManager::class.java).canScheduleExactAlarms())"精确闹钟已允许" else "未允许精确闹钟：系统可能延迟提醒")
        OutlinedButton(onClick={guard(vm){c.startActivity(Intent(AndroidSettings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,Uri.parse("package:"+c.packageName)))}}){Text("精确闹钟设置")}
        OutlinedButton(onClick={guard(vm){c.startActivity(Intent(AndroidSettings.ACTION_APPLICATION_DETAILS_SETTINGS,Uri.parse("package:"+c.packageName)))}}){Text("系统应用设置")}
        Toggle("小组件隐藏详情",p.widgetPrivate){set{v->v.copy(widgetPrivate=it)}}
        Text("桌面长按添加 nailong 小组件；快捷设置编辑面板添加 nailong 专注。通知与小组件由系统调度，部分品牌可能延迟。")
    }
    Section("隐私与应用锁")
    Panel{
        Text(if(p.appLock)"应用锁已启用" else "应用锁未启用")
        Button(onClick=if(p.appLock)onDisableLock else onEnableLock){Text(if(p.appLock)"验证后关闭应用锁" else "启用系统验证")}
        OutlinedTextField(pin,{pin=it},label={Text("独立应用密码（至少 6 位）")},singleLine=true,visualTransformation=androidx.compose.ui.text.input.PasswordVisualTransformation())
        TextButton(onClick={guard(vm){require(pin.length in 6..64){"密码长度 6–64"};onPin(pin);pin=""}}){Text("验证后设置密码")}
        Text("应用锁保护应用界面；不是数据库独立加密。开启后小组件隐藏详情。")
    }
    Section("备份与恢复")
    Panel{
        Text("JSON 兼容 iOS 完整备份；大型附件请使用 Android ZIP 文件夹备份。云盘需提供 Android 文件访问接口。")
        OutlinedButton(onClick={export.launch("nailong-backup.json")}){Text("导出完整 JSON")}
        OutlinedButton(onClick={folder.launch(null)}){Text("选择备份文件夹")}
        Text(folderName?:"未选择目录",style=MaterialTheme.typography.bodySmall)
        Button(onClick={vm.run{val data=vm.services.repo.load();val name=withContext(Dispatchers.IO){vm.services.files.folderBackup(data)};vm.error.value="备份已写入：$name"}}){Text("立即文件夹备份")}
        Toggle("覆盖恢复（默认合并）",overwrite){overwrite=it}
        OutlinedButton(onClick={iosRestore=false;zipRestore=false;restore.launch(arrayOf("application/json","text/*","application/octet-stream"))}){Text("导入完整 JSON")}
        OutlinedButton(onClick={iosRestore=false;zipRestore=true;restore.launch(arrayOf("application/zip","application/octet-stream"))}){Text("导入 Android ZIP 备份")}
        OutlinedButton(onClick={iosRestore=true;iosFolder.launch(null)}){Text("导入 iOS .backup 文件夹")}
        TextButton(onClick={recovery=true}){Text("恢复最近的本地恢复点")}
        Text("覆盖恢复前建立本地恢复点；合并时同 ID 保留本机记录。")
    }
    restoreUri?.let{uri->Confirm("确认${if(overwrite)"覆盖恢复"else"合并"}","先验证备份；失败不会覆盖数据库。",{restoreUri=null}){
        val replace=overwrite;val zipped=zipRestore;val ios=iosRestore;restoreUri=null
        vm.run{
            val current=vm.services.repo.load()
            val incoming=withContext(Dispatchers.IO){if(ios)com.nailong.app.data.IosFolder.read(c,vm.services.files,uri)else if(zipped)vm.services.files.readZip(uri)else vm.services.files.readPortable(vm.services.files.text(uri,80_000_000))}
            if(replace)withContext(Dispatchers.IO){vm.services.files.safety(current)}
            val next=vm.services.repo.change{old->if(replace)incoming.copy(settings=incoming.settings.copy(appLock=old.settings.appLock,lockMethods=old.settings.lockMethods))else Domain.merge(old,incoming)}
            SystemLinks.refresh(c,next);vm.error.value="恢复完成"
        }
    }}
    if(recovery)Confirm("恢复本地恢复点","将当前数据另存恢复点后替换。",{recovery=false}){recovery=false;vm.run{val current=vm.services.repo.load();val restored=withContext(Dispatchers.IO){val value=vm.services.files.latestRecovery();vm.services.files.safety(current);value};val next=vm.services.repo.change{old->restored.copy(settings=restored.settings.copy(appLock=old.settings.appLock,lockMethods=old.settings.lockMethods))};SystemLinks.refresh(c,next)}}
    Section("关于")
    Panel{Text("nailong",style=MaterialTheme.typography.headlineSmall);Text("1.0.0 (Build 1) · Android 原生迁移候选版");Text("@nailong");Text("Android 13+ · Kotlin · Jetpack Compose · Material 3");Text("尚需 GitHub Actions 编译与真机验收。")}
}
@Composable fun Inbox(d:Data,vm:MainViewModel){
    val uris by vm.inbox.collectAsStateWithLifecycle()
    val text by vm.incomingText.collectAsStateWithLifecycle()
    Text("系统分享收件箱")
    if(uris.isEmpty() && text==null)Text("暂无待处理内容。可从其他应用分享文件或链接。")
    uris.forEach{Text(it.toString().take(160))}
    text?.let{Text(it.take(1000))}
    if(uris.isNotEmpty())Button(onClick={vm.importAttachments(uris,null,null)}){Text("保存为笔记附件")}
    if(text!=null){
        Button(onClick={val value=text.orEmpty();vm.change({it.copy(notes=it.notes+Note(title="分享笔记",body=value))},{vm.incomingText.value=null})}){Text("保存文字或链接")}
        OutlinedButton(onClick={guard(vm){val incoming=Domain.parseSchedule(text.orEmpty());vm.change({Domain.importSchedule(it,incoming,false)},{vm.incomingText.value=null})}}){Text("作为新课表导入")}
    }
    if(uris.size==1)OutlinedButton(onClick={val uri=uris.first();vm.run{val raw=withContext(Dispatchers.IO){vm.services.files.text(uri)};val incoming=Domain.parseSchedule(raw);val next=vm.services.repo.change{Domain.importSchedule(it,incoming,false)};SystemLinks.refresh(vm.services,next);vm.inbox.value=emptyList()}}){Text("作为新课表导入")}
    TextButton(onClick={vm.inbox.value=emptyList();vm.incomingText.value=null}){Text("清空收件箱")}
}
