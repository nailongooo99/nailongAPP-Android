package com.nailong.android

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.itos.coui.button.Button
import com.itos.coui.button.CouiButtonStyle
import com.itos.coui.dialog.CouiDialogAction
import com.itos.coui.dialog.CouiDialogPlacement
import com.itos.coui.dialog.Dialog
import com.itos.coui.effect.CouiFloatingRenderer
import com.itos.coui.icon.Icon
import com.itos.coui.icons.CouiIcons
import com.itos.coui.layout.*
import com.itos.coui.navigation.CouiNavigationItem
import com.itos.coui.navigation.NavigationBar
import com.itos.coui.switch.Switch
import com.itos.coui.text.CouiTextKind
import com.itos.coui.text.Text
import com.itos.coui.textfield.TextField
import com.itos.coui.theme.CouiTheme
import com.itos.coui.theme.LocalCouiTextStyle
import com.itos.coui.topappbar.LargeTopAppBar
import com.itos.coui.topappbar.TopAppBar
import kotlinx.coroutines.delay
import java.time.*
import java.time.format.DateTimeFormatter

private val tabs = listOf("主页","课程","笔记","设置")
private val weekday = listOf("周一","周二","周三","周四","周五","周六","周日")
private enum class Screen(val title: String) { ROOT(""), TERMS("学期管理"), TERM("编辑学期"), PERIODS("课表设置"), COURSE("编辑课程"), OCCURRENCE("单次课程"), EXTRA("新增补课"), SCHEDULE_IMPORT("课表导入"), NOTE("编辑笔记"), ABOUT("关于软件") }
private data class Confirmation(val title: String, val body: String, val action: () -> Unit)

@Composable
fun NailongApp(vm: MainActivity) {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var screenName by rememberSaveable { mutableStateOf(Screen.ROOT.name) }
    var editId by rememberSaveable { mutableStateOf<String?>(null) }
    var dateString by rememberSaveable { mutableStateOf(LocalDate.now().toString()) }
    var monthString by rememberSaveable { mutableStateOf(YearMonth.now().toString()) }
    var confirmation by remember { mutableStateOf<Confirmation?>(null) }
    var now by remember { mutableStateOf(ZonedDateTime.now()) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (true) { now = ZonedDateTime.now(); vm.refresh(); delay(60_000L) }
        }
    }
    val screen = Screen.valueOf(screenName)
    val date = LocalDate.parse(dateString)
    val month = YearMonth.parse(monthString)
    val state = vm.data
    val schoolNow = now.withZoneSameInstant(state.term?.schoolZone?.let(ZoneId::of) ?: now.zone)
    fun open(s: Screen,id: String? = null) { editId = id; screenName = s.name }
    fun back() { screenName = (if (screen == Screen.TERM) Screen.TERMS else Screen.ROOT).name; editId = null }
    fun saveSchedule(candidate: Data, after: () -> Unit) {
        try {
            val checked = candidate.copy(allowConflicts = true).validated()
            val oldConflicts = state.terms.flatMap { Schedule.conflicts(state,it) }.map { (a,b) -> conflictIdentity(a,b) }.toSet()
            val allConflicts = checked.terms.flatMap { Schedule.conflicts(checked,it) }
            val added = allConflicts.filter { (a,b) -> conflictIdentity(a,b) !in oldConflicts }
            val final = checked.copy(allowConflicts = allConflicts.isNotEmpty())
            if (added.isEmpty()) {
                if (vm.commit(final)) after()
            } else confirmation = Confirmation("保留课程冲突？",added.take(8).joinToString("\n") { (a,b) ->
                "${a.date} ${a.time} ${a.course.title} / ${b.time} ${b.course.title}"
            } + (if (added.size > 8) "\n共 ${added.size} 处" else ""),{
                if (vm.commit(final,confirmedConflicts = true)) after()
            })
        } catch (e: Exception) { vm.message = e.message ?: "课程数据无效" }
    }
    fun leaveEditor() {
        if (screen in listOf(Screen.TERM,Screen.PERIODS,Screen.COURSE,Screen.OCCURRENCE,Screen.EXTRA,Screen.NOTE))
            confirmation = Confirmation("放弃编辑？","尚未保存的修改将不会保留。",{ back() })
        else back()
    }
    BackHandler(screen != Screen.ROOT || tab != 0) { if (screen != Screen.ROOT) leaveEditor() else tab = 0 }
    val nav = listOf(
        CouiNavigationItem("主页",CouiIcons.Filled.Sun),
        CouiNavigationItem("课程",CouiIcons.Filled.Grid),
        CouiNavigationItem("笔记",CouiIcons.Filled.BookOpen),
        CouiNavigationItem("设置",CouiIcons.Outlined.Setting,CouiIcons.Filled.Setting)
    )
    // COUI shader construction may fail on an OEM graphics backend. Keep the UI usable with COUI buttons.
    val renderer = remember { runCatching { CouiFloatingRenderer() }.getOrNull() }
    Scaffold(
        modifier = Modifier.fillMaxSize().imePadding(),
        topBar = {
            if (screen == Screen.ROOT) LargeTopAppBar(
                title = { BasicText(tabs[tab],style = LocalCouiTextStyle.current) },
                useCouiBlur = renderer != null
            ) else TopAppBar(
                title = { BasicText(screen.title,style = LocalCouiTextStyle.current) },
                navigationIcon = {
                    Button(onClick = { leaveEditor() }, style = CouiButtonStyle.Transparent, contentPadding = PaddingValues(8.dp)) {
                        Icon(imageVector = CouiIcons.Filled.Back,contentDescription = "返回")
                    }
                }, useCouiBlur = renderer != null
            )
        },
        bottomBar = {
            if (screen == Screen.ROOT) {
                if (renderer != null) NavigationBar(renderer = renderer,items = nav,selectedIndex = tab,
                    showSelectionIndicator = true,onSelection = { tab = it })
                else Row(Modifier.fillMaxWidth().background(CouiTheme.colorScheme.background).navigationBarsPadding().padding(8.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    nav.forEachIndexed { index,item ->
                        Button(modifier = Modifier.weight(1f),onClick = { tab = index },
                            style = if (tab == index) CouiButtonStyle.Primary else CouiButtonStyle.Secondary) {
                            Label(item.title,CouiTextKind.Button)
                        }
                    }
                }
            }
        },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding),contentAlignment = Alignment.TopCenter) {
            key(screenName,tab,editId) {
                Column(Modifier.widthIn(max = 720.dp).fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 24.dp)) {
                    if (vm.readFailure != null) {
                        Group(title = "数据读取失败") {
                            Info("原始数据未被覆盖", vm.readFailure)
                            Info("导入备份并恢复","将先验证内容并要求确认",onClick = vm::importBackup)
                        }
                    } else when (screen) {
                        Screen.ROOT -> when (tab) {
                            0 -> Home(state,schoolNow,vm.tracking,vm::toggleTracking,{ tab = 1 },{ open(Screen.TERMS) },{ tab = 2 })
                            1 -> CoursesPage(state,month,date,schoolNow,
                                { monthString = it.toString(); dateString = it.atDay(1).toString() },
                                { dateString = it.toString() },
                                { dateString = schoolNow.toLocalDate().toString(); monthString = YearMonth.from(schoolNow).toString() },
                                { open(Screen.COURSE,it) },{ open(Screen.TERMS) },{ open(Screen.SCHEDULE_IMPORT) },vm::exportSchedule,{ open(Screen.OCCURRENCE,it) })
                            2 -> NotesPage(state,{ open(Screen.NOTE,it) },{ n -> vm.commit(state.copy(notes = state.notes.upsert(n) { it.id == n.id })) },{ n ->
                                confirmation = Confirmation("彻底删除笔记？","此操作无法撤销。",{ vm.commit(state.copy(notes = state.notes.filter { it.id != n.id })) })
                            })
                            3 -> SettingsPage(vm, { open(Screen.TERMS) }, { if (state.term == null) open(Screen.TERMS) else open(Screen.PERIODS,state.activeTerm) },
                                { open(Screen.ABOUT) }, { confirmation = Confirmation("清除同步课程？","只清除 nailong 自己写入的课程事件，不影响其他日历。",{ vm.clearCalendar() }) })
                        }
                        Screen.TERMS -> TermsPage(state,{ open(Screen.TERM,it) },{ vm.commit(state.copy(activeTerm = it)) })
                        Screen.TERM -> TermEditor(state,editId,{ term ->
                            val updated = state.copy(terms = state.terms.upsert(term) { it.id == term.id },activeTerm = state.activeTerm ?: term.id)
                            if (vm.commit(updated)) back()
                        },{ id ->
                            confirmation = Confirmation("删除学期？","本学期的全部课程将同时删除，笔记不受影响。",{
                                val remaining = state.terms.filter { it.id != id }
                                if (vm.commit(state.copy(terms = remaining,activeTerm = if (state.activeTerm == id) remaining.firstOrNull()?.id else state.activeTerm,
                                    courses = state.courses.filter { it.termId != id },
                                    changes = state.changes.filter { x -> state.courses.any { it.id == x.courseId && it.termId != id } },
                                    extras = state.extras.filter { x -> state.courses.any { it.id == x.courseId && it.termId != id } }))) back()
                            })
                        })
                        Screen.PERIODS -> state.term?.let { term ->
                            PeriodEditor(term) { periods ->
                                if (vm.commit(state.copy(terms = state.terms.upsert(term.copy(periods = periods)) { it.id == term.id }))) back()
                            }
                        }
                        Screen.COURSE -> CourseEditor(state,editId,date,{ course, extra ->
                            saveSchedule(state.copy(courses = state.courses.upsert(course) { it.id == course.id },
                                extras = if (extra == null) state.extras else state.extras + extra)) { back() }
                        },{ id ->
                            confirmation = Confirmation("删除课程？","该课程在当前学期的所有安排将被删除。",{
                                if (vm.commit(state.copy(courses = state.courses.filter { it.id != id },changes = state.changes.filter { it.courseId != id },extras = state.extras.filter { it.courseId != id }))) back()
                            })
                        },{ open(Screen.EXTRA,it) })
                        Screen.OCCURRENCE -> {
                            val occurrence = Schedule.all(state).firstOrNull { it.key == editId }
                            if (occurrence == null) Info("课程已不存在",onClick = { back() })
                            else OccurrenceEditor(state,occurrence,{ open(Screen.COURSE,occurrence.course.id) },
                                { candidate -> saveSchedule(candidate) { back() } })
                        }
                        Screen.EXTRA -> {
                            val course = state.courses.firstOrNull { it.id == editId }
                            if (course == null) Info("课程已不存在",onClick = { back() })
                            else ExtraEditor(state,course,date,{ candidate -> saveSchedule(candidate) { back() } })
                        }
                        Screen.NOTE -> NoteEditor(state,editId,{ note ->
                            if (vm.commit(state.copy(notes = state.notes.upsert(note) { it.id == note.id }))) back()
                        },{ id ->
                            confirmation = Confirmation("移至最近删除？","可在笔记的最近删除分类中恢复。",{
                                if (vm.commit(state.copy(notes = state.notes.map { if (it.id == id) it.copy(deleted = System.currentTimeMillis()) else it }))) back()
                            })
                        })
                        Screen.SCHEDULE_IMPORT -> ScheduleImportPage(vm)
                        Screen.ABOUT -> AboutPage()
                    }
                }
            }
        }
    }
    val placement = if (LocalConfiguration.current.screenWidthDp >= 600) CouiDialogPlacement.Center else CouiDialogPlacement.Bottom
    confirmation?.let { c -> Dialog(title = c.title,message = c.body,onDismissRequest = { confirmation = null },
        confirmAction = CouiDialogAction("确认", { confirmation = null; c.action() }),
        dismissAction = CouiDialogAction("取消", { confirmation = null }),placement = placement) }
    vm.pendingSchedule?.let { imported ->
        val term = requireNotNull(imported.term)
        val conflicts = Schedule.conflicts(imported,term)
        val summary = "${term.name}\n${term.start} 至 ${term.end}\n${term.periods.size} 节 · ${imported.courses.size} 条课程规则 · ${imported.changes.size} 条调课 · ${imported.extras.size} 条补课\n${conflicts.size} 处冲突\n" +
            conflicts.take(5).joinToString("\n") { (a,b) -> "${a.date} ${a.time} ${a.course.title} / ${b.time} ${b.course.title}" }
        Dialog(title = "确认作为新学期导入？",message = summary + "\n不会覆盖已有学期或笔记。",
            onDismissRequest = { vm.pendingSchedule = null },
            confirmAction = CouiDialogAction("确认导入", { vm.confirmSchedule() }),
            dismissAction = CouiDialogAction("取消", { vm.pendingSchedule = null }),placement = placement)
    }
    vm.pendingImport?.let { imported ->
        Dialog(title = "恢复备份？",message = "将用 ${imported.terms.size} 个学期、${imported.courses.size} 门课程、${imported.notes.size} 条笔记替换现有数据。建议先导出现有备份。设备权限设置不会被导入。",
            onDismissRequest = { vm.pendingImport = null },
            confirmAction = CouiDialogAction("恢复", { if (vm.commit(imported,restoring = true)) { screenName = Screen.ROOT.name; tab = 0; vm.message = "恢复成功" } }),
            dismissAction = CouiDialogAction("取消", { vm.pendingImport = null }),placement = placement)
    }
    vm.message?.let { msg ->
        Dialog(title = "nailong",message = msg,onDismissRequest = { vm.message = null },
            confirmAction = CouiDialogAction("知道了", { vm.message = null }),placement = placement)
    }
}

@Composable
private fun Label(text: String, kind: CouiTextKind = CouiTextKind.ItemTitle, secondary: Boolean = false, modifier: Modifier = Modifier) {
    Text(modifier = modifier,text = text,kind = kind,
        color = if (secondary) CouiTheme.colorScheme.onSurfaceVariant else androidx.compose.ui.graphics.Color.Unspecified,
        textAlign = TextAlign.Start)
}
@Composable
private fun Info(title: String, summary: String? = null, value: String? = null, onClick: (() -> Unit)? = null) {
    Item(summary = if (summary == null) null else ({ Label(summary,CouiTextKind.ItemSummary,true) }),
        trailing = {
            if (value != null) Label(value,CouiTextKind.ItemValue,true)
            if (onClick != null) Icon(imageVector = CouiIcons.Filled.Next,contentDescription = null,tint = CouiTheme.colorScheme.onSurfaceVariant,modifier = Modifier.size(16.dp))
        },onClick = onClick) { Label(title) }
}
@Composable
private fun SwitchRow(title: String, detail: String?, checked: Boolean,onChange: (Boolean) -> Unit) {
    Item(summary = if (detail == null) null else ({ Label(detail,CouiTextKind.ItemSummary,true) }),
        trailing = { Switch(modifier = Modifier.semantics { contentDescription = title },checked = checked,onCheckedChange = onChange) }) { Label(title) }
}
@Composable
private fun Action(label: String,enabled: Boolean = true, primary: Boolean = true,onClick: () -> Unit) {
    Button(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp,vertical = 6.dp),onClick = onClick,enabled = enabled,
        style = if (primary) CouiButtonStyle.Primary else CouiButtonStyle.Secondary) {
        Text(text = label,kind = CouiTextKind.Button)
    }
}
@Composable
private fun Field(label: String, value: String, change: (String) -> Unit, max: Int = 120, multiline: Boolean = false) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp,vertical = 6.dp)) {
        Label(label,CouiTextKind.GroupTitle,true,Modifier.padding(bottom = 2.dp))
        TextField(value = value,onValueChange = { if (it.length <= max) change(it) },
            modifier = Modifier.fillMaxWidth(),placeholder = label,minLines = if (multiline) 5 else 1,maxLines = if (multiline) 15 else 1)
    }
}
@Composable
private fun ErrorLine(error: String?) {
    if (error != null) Text(text = error,kind = CouiTextKind.ItemSummary,color = CouiTheme.colorScheme.accentOnSurface,
        textAlign = TextAlign.Start,modifier = Modifier.padding(horizontal = 32.dp,vertical = 8.dp))
}

@Composable
private fun Home(data: Data,now: ZonedDateTime,tracking: String?,track: (Occurrence) -> Unit,goCourses: () -> Unit,goTerms: () -> Unit,goNotes: () -> Unit) {
    val today = now.toLocalDate()
    val list = Schedule.on(data,today)
    val current = Schedule.current(data,now)
    val next = Schedule.next(data,now)
    Group(title = today.format(DateTimeFormatter.ofPattern("yyyy年M月d日")) + " · " + weekday[today.dayOfWeek.value - 1]) {
        Info(data.term?.name ?: "尚未创建学期",data.term?.week(today)?.let { "第 $it 周" } ?: "当前日期不在学期内",value = "${list.size} 门课")
        if (data.term == null) { Divider(); Info("添加学期","设置开学日期、周数和节次",onClick = goTerms) }
    }
    if (current != null) Group(title = "正在上课") {
        Info(current.course.title,"${current.time}  ${current.course.location}")
        Divider()
        Info(if (tracking == current.key) "结束实时跟踪" else "在通知中跟踪本节课","显示下课倒计时",onClick = { track(current) })
    } else if (next != null) Group(title = "下一节课") {
        Info(next.course.title,"${next.date.format(DateTimeFormatter.ofPattern("M月d日"))} · ${next.time} · ${next.course.location}")
    }
    Group(title = "今日课表") {
        if (list.isEmpty()) Info("今天没有安排","可以在课程页添加新课程",onClick = goCourses)
        else list.forEachIndexed { i,o ->
            if (i != 0) Divider()
            val status = when { o.key == current?.key -> "进行中"; o.finishes(now.zone) <= now.toInstant() -> "已结束"; else -> "未开始" }
            Info(o.course.title,"${o.time} · 第 ${o.course.first}–${o.course.last} 节\n${o.course.location}  ${o.course.teacher}",status)
        }
    }
    Group(title = "待办笔记") {
        Info("${data.notes.count { !it.done && it.deleted == null }} 条待完成", "查看和整理学习笔记",onClick = goNotes)
    }
}

@Composable
private fun CoursesPage(data: Data,month: YearMonth,selected: LocalDate,now: ZonedDateTime,changeMonth: (YearMonth) -> Unit,select: (LocalDate) -> Unit,goToday: () -> Unit,edit: (String?) -> Unit,goTerms: () -> Unit, importSchedule: () -> Unit, exportSchedule: () -> Unit, occurrence: (String) -> Unit) {
    val today = now.toLocalDate()
    var view by rememberSaveable { mutableStateOf("周课表") }
    var query by rememberSaveable { mutableStateOf("") }
    var weekDate by rememberSaveable { mutableStateOf(today.toString()) }
    var dayMode by rememberSaveable { mutableStateOf("自动") }
    Group(title = data.term?.name ?: "未设置学期") {
        if (data.term == null) Info("创建学期后添加课程",onClick = goTerms)
        else Info(data.term!!.name,"${data.term!!.start} 至 ${data.term!!.end}",onClick = goTerms)
    }
    Group {
        for (names in listOf(listOf("周课表","月历"),listOf("课程列表","管理中心"))) {
            Row(Modifier.fillMaxWidth().padding(6.dp),horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                names.forEach { name ->
                    Button(modifier = Modifier.weight(1f),onClick = { view = name },style = if (view == name) CouiButtonStyle.Primary else CouiButtonStyle.Secondary) {
                        Text(text = name,kind = CouiTextKind.Button)
                    }
                }
            }
        }
    }
    if (view == "周课表") {
        val focus = LocalDate.parse(weekDate)
        val monday = focus.minusDays((focus.dayOfWeek.value - 1).toLong())
        Group(title = "${monday} 至 ${monday.plusDays(6)} · " + (data.term?.let { term -> (0..6).firstNotNullOfOrNull { term.week(monday.plusDays(it.toLong())) } }?.let { "第 $it 周" } ?: "非教学周")) {
            Row(Modifier.fillMaxWidth().padding(8.dp).pointerInput(focus) {
                var distance = 0f
                detectHorizontalDragGestures(onDragStart = { distance = 0f },onDragEnd = {
                    if (distance > 60.dp.toPx()) weekDate = focus.minusWeeks(1).toString()
                    if (distance < -60.dp.toPx()) weekDate = focus.plusWeeks(1).toString()
                }) { change, amount -> change.consume(); distance += amount }
            },horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Button(modifier = Modifier.weight(1f),onClick = { weekDate = focus.minusWeeks(1).toString() }) { Label("上一周",CouiTextKind.Button) }
                Button(modifier = Modifier.weight(1f),onClick = { weekDate = today.toString() }) { Label("今天",CouiTextKind.Button) }
                Button(modifier = Modifier.weight(1f),onClick = { weekDate = focus.plusWeeks(1).toString() }) { Label("下一周",CouiTextKind.Button) }
            }
            var jump by rememberSaveable { mutableStateOf("") }
            Field("定位日期 YYYY-MM-DD",jump,{ jump = it },10)
            Action("定位",enabled = runCatching { LocalDate.parse(jump) }.isSuccess,primary = false) { weekDate = jump }
        }
        Group(title = "显示天数") {
            Row(Modifier.fillMaxWidth().padding(8.dp),horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                listOf("自动","五天","七天").forEach { mode ->
                    Button(modifier = Modifier.weight(1f),onClick = { dayMode = mode },
                        style = if (mode == dayMode) CouiButtonStyle.Primary else CouiButtonStyle.Secondary) { Label(mode,CouiTextKind.Button) }
                }
            }
        }
        data.term?.let { term ->
            val weekend = (5..6).any { Schedule.on(data,monday.plusDays(it.toLong())).isNotEmpty() }
            val days = if (dayMode == "七天" || weekend) 7 else 5
            if (weekend && dayMode == "五天") Group { Info("本周末有课，已自动显示七天") }
            Group {
                WeeklyGrid(data,term,monday,days,now,occurrence)
            }
        }
    }
    if (view == "月历") {
    Group {
        Column(Modifier.padding(horizontal = 10.dp,vertical = 10.dp)) {
            Row(Modifier.fillMaxWidth(),verticalAlignment = Alignment.CenterVertically,horizontalArrangement = Arrangement.SpaceBetween) {
                Button(onClick = { changeMonth(month.minusMonths(1)) },style = CouiButtonStyle.Transparent,contentPadding = PaddingValues(8.dp)) {
                    Icon(imageVector = CouiIcons.Filled.Back,contentDescription = "上个月")
                }
                Text(text = month.format(DateTimeFormatter.ofPattern("yyyy年M月")),kind = CouiTextKind.TopBar)
                Button(onClick = { changeMonth(month.plusMonths(1)) },style = CouiButtonStyle.Transparent,contentPadding = PaddingValues(8.dp)) {
                    Icon(imageVector = CouiIcons.Filled.Next,contentDescription = "下个月")
                }
            }
            Row(Modifier.fillMaxWidth()) {
                weekday.forEach { Text(text = it.takeLast(1),kind = CouiTextKind.ItemSummary,color = CouiTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,modifier = Modifier.weight(1f).padding(vertical = 8.dp)) }
            }
            val first = month.atDay(1)
            val start = first.minusDays((first.dayOfWeek.value - 1).toLong())
            for (week in 0..5) Row(Modifier.fillMaxWidth()) {
                for (day in 0..6) {
                    val date = start.plusDays((week * 7 + day).toLong())
                    val occurrences = Schedule.on(data,date)
                    val count = occurrences.size
                    val selectedCell = selected == date
                    val color = when {
                        selectedCell -> CouiTheme.colorScheme.onAccent
                        date == today -> CouiTheme.colorScheme.accentOnSurface
                        YearMonth.from(date) != month -> CouiTheme.colorScheme.onSurfaceVariant
                        else -> CouiTheme.colorScheme.onSurface
                    }
                    Column(Modifier.weight(1f).height(50.dp).clip(CircleShape)
                        .background(if (selectedCell) CouiTheme.colorScheme.controlAccent else androidx.compose.ui.graphics.Color.Transparent)
                        .selectable(selected = selectedCell,role = Role.Button,onClick = { if (YearMonth.from(date) != month) changeMonth(YearMonth.from(date)); select(date) })
                        .semantics { contentDescription = "${date.monthValue}月${date.dayOfMonth}日，${count}门课" },
                        horizontalAlignment = Alignment.CenterHorizontally,verticalArrangement = Arrangement.Center) {
                        Text(text = date.dayOfMonth.toString(),kind = CouiTextKind.ItemTitle,color = color,textAlign = TextAlign.Center)
                        if (count > 0) Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                            occurrences.distinctBy { it.course.color }.take(3).forEach { o ->
                                Box(Modifier.padding(top = 2.dp).size(5.dp).clip(CircleShape).background(
                                    if (selectedCell) color else androidx.compose.ui.graphics.Color(android.graphics.Color.parseColor(o.course.color))))
                            }
                        } else if (date in (data.term?.holidays ?: emptySet()))
                            Text(text = "休",kind = CouiTextKind.ItemSummary,color = color)
                        else Spacer(Modifier.height(7.dp))
                    }
                }
            }
            Button(modifier = Modifier.align(Alignment.CenterHorizontally),onClick = goToday) { Text(text = "回到今天",kind = CouiTextKind.Button) }
        }
    }
    val rows = Schedule.on(data,selected)
    Group(title = selected.format(DateTimeFormatter.ofPattern("M月d日")) + " · " + weekday[selected.dayOfWeek.value-1]) {
        if (rows.isEmpty()) Info("当天暂无课程")
        else rows.forEachIndexed { i,o ->
            if (i != 0) Divider()
            Info(o.course.title,"${o.time} · 第 ${o.course.first}–${o.course.last} 节\n${o.course.location}  ${o.course.teacher}",onClick = { occurrence(o.key) })
        }
    }
    }
    Action("添加课程",enabled = data.term != null) { edit(null) }
    val all = data.courses.filter { it.termId == data.activeTerm }.sortedWith(compareBy({ it.day },{ it.first }))
    if (view == "课程列表" || view == "管理中心") {
        Group { Field("搜索课程",query,{ query = it }) }
    }
    if (view == "管理中心") Group(title = "课表文件") {
        Info("导入独立课表 JSON","支持文件或粘贴 iOS 格式",onClick = importSchedule)
        Info("导出当前学期 JSON","不包含笔记或应用备份",onClick = if (data.term != null) exportSchedule else null)
        Info("学期管理",onClick = goTerms)
    }
    if (view in listOf("课程列表","管理中心")) Group(title = "本学期全部课程") {
        all.filter { it.title.contains(query,true) || it.teacher.contains(query,true) || it.location.contains(query,true) }.forEachIndexed { i,c ->
            if (i != 0) Divider()
            Info(c.title,"${weekday[c.day-1]} · 第 ${c.first}–${c.last} 节 · ${if (c.extraOnly) "仅补课" else (1..(data.term?.weeks ?: 0)).filter(c::meets).joinToString(",") + " 周"}",onClick = { edit(c.id) })
        }
    }
}
private fun patternLabel(pattern: WeekPattern) = when (pattern) { WeekPattern.ALL -> "每周"; WeekPattern.ODD -> "单周"; WeekPattern.EVEN -> "双周" }

@Composable
private fun NotesPage(data: Data, edit: (String?) -> Unit,update: (Note) -> Unit, purge: (Note) -> Unit) {
    var search by rememberSaveable { mutableStateOf("") }
    var hideDone by rememberSaveable { mutableStateOf(false) }
    var category by rememberSaveable { mutableStateOf("全部") }
    Group {
        TextField(value = search,onValueChange = { search = it.take(100) },placeholder = "搜索笔记",
            leading = { Icon(imageVector = CouiIcons.Outlined.Search,contentDescription = null) })
        Row(Modifier.fillMaxWidth().padding(8.dp),horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            listOf("全部","收藏","最近删除").forEach { name ->
                Button(modifier = Modifier.weight(1f),onClick = { category = name },
                    style = if (category == name) CouiButtonStyle.Primary else CouiButtonStyle.Secondary) { Label(name,CouiTextKind.Button) }
            }
        }
        if (category != "最近删除") SwitchRow("仅显示未完成",null,hideDone) { hideDone = it }
    }
    val notes = data.notes.filter { (if (category == "最近删除") it.deleted != null else it.deleted == null && (!hideDone || !it.done) && (category != "收藏" || it.favorite)) &&
        (it.title.contains(search,true) || it.body.contains(search,true)) }
        .sortedWith(compareByDescending<Note> { it.pinned }.thenBy { it.done }.thenByDescending { it.updated })
    Group(title = "笔记 · ${notes.size}") {
        if (notes.isEmpty()) Info("没有匹配的笔记")
        notes.forEachIndexed { i,n ->
            if (i != 0) Divider()
            Item(summary = { Text(text = n.body.ifBlank { "无正文" },kind = CouiTextKind.ItemSummary,
                color = CouiTheme.colorScheme.onSurfaceVariant,maxLines = 2,overflow = TextOverflow.Ellipsis) },
                onClick = if (n.deleted == null) ({ edit(n.id) }) else null) {
                Text(text = (if (n.pinned) "置顶 · " else "") + (if (n.favorite) "收藏 · " else "") +
                    (if (n.done) "已完成 · " else "") + n.title,kind = CouiTextKind.ItemTitle,maxLines = 2,overflow = TextOverflow.Ellipsis)
            }
            Info("最后修改",value = Instant.ofEpochMilli(n.updated).atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")))
            if (n.deleted != null) {
                Info("恢复笔记",onClick = { update(n.copy(deleted = null)) })
                Info("彻底删除",onClick = { purge(n) })
            } else {
                SwitchRow("标记完成",null,n.done) { update(n.copy(done = it,updated = System.currentTimeMillis())) }
            }
        }
    }
    if (category != "最近删除") Action("新建笔记") { edit(null) }
}

@Composable
private fun SettingsPage(vm: MainActivity,terms: () -> Unit,periods: () -> Unit,about: () -> Unit,clearCalendar: () -> Unit) {
    // accessVersion invalidates permission summaries when returning from system screens.
    @Suppress("UNUSED_VARIABLE") val access = vm.accessVersion
    Group(title = "课程设置") {
        Info("学期管理","创建、编辑和切换学期",vm.data.term?.name,onClick = terms)
        Divider()
        Info("课表设置","设置每节课的起止时间",vm.data.term?.let { "${it.periods.size} 节" },onClick = periods)
    }
    Group(title = "系统集成",footer = "同步只从 nailong 写入系统的独立课程日历。关闭同步不会删除旧事件；可手动清除。") {
        SwitchRow("系统日历同步",vm.calendarStatus,vm.sync,vm::setCalendarSync)
        Divider()
        Info("立即同步",if (CalendarSync.permitted(vm)) "将当前学期同步到系统日历" else "需要系统日历权限",onClick = vm::syncNow)
        Divider()
        Info("清除已同步课程","不会删除其他日历中的事件",onClick = clearCalendar)
    }
    Group(title = "实时提醒",footer = "开课前约10分钟提醒；上课期间可从主页手动开始倒计时。Android 16 及支持的设备可请求原生实时活动展示。") {
        SwitchRow("课程提醒",if (ReminderEngine.allowed(vm)) "通知权限已开启" else "系统通知尚未允许",vm.reminders,vm::changeReminders)
        Divider()
        Info("通知权限设置","管理通知、锁屏及实时活动展示",onClick = vm::openNotificationSettings)
        Divider()
        Info("准时提醒权限",if (vm.exactAllowed()) "已允许精确闹钟" else "未允许时使用普通闹钟，可能延迟",onClick = vm::openExactSettings)
    }
    Group(title = "桌面小组件",footer = "桌面由系统控制刷新频率；课表修改、上课、下课时会请求刷新。") {
        Info("添加今日课程小组件","查看今日课程、正在上课和下一节",onClick = vm::pinWidget)
        Divider()
        Info("刷新小组件",onClick = { vm.refresh(); vm.message = "已请求刷新，实际显示由桌面系统决定。" })
    }
    Group(title = "数据与备份",footer = "备份是可读 JSON 文件，包含课程和笔记，请妥善保管。恢复将替换现有数据，并要求二次确认。") {
        Info("导出数据",if (vm.busy) "正在处理…" else "保存到自选位置",onClick = vm::exportBackup)
        Divider()
        Info("导入备份与恢复",if (vm.busy) "正在处理…" else "选择 nailong JSON 备份",onClick = vm::importBackup)
    }
    Group(title = "其他") { Info("关于软件",value = BuildConfig.VERSION_NAME,onClick = about) }
}
@Composable
private fun TermsPage(data: Data,edit: (String?) -> Unit,activate: (String) -> Unit) {
    Group(title = "当前学期") {
        Info(data.term?.name ?: "无学期",data.term?.let { "${it.start} 至 ${it.end}" })
    }
    Group(title = "全部学期") {
        if (data.terms.isEmpty()) Info("还没有学期","添加后即可设置课表")
        data.terms.forEachIndexed { i,t ->
            if (i != 0) Divider()
            Info(t.name,"${t.start} · ${t.weeks} 周 · ${data.courses.count { it.termId == t.id }} 门课",
                if (t.id == data.activeTerm) "当前" else null,onClick = { edit(t.id) })
            if (t.id != data.activeTerm) Info("设为当前学期",onClick = { activate(t.id) })
        }
    }
    Action("新建学期") { edit(null) }
}
@Composable
private fun TermEditor(data: Data,id: String?,save: (Term) -> Unit,delete: (String) -> Unit) {
    val old = data.terms.firstOrNull { it.id == id }
    var name by rememberSaveable { mutableStateOf(old?.name ?: "") }
    var start by rememberSaveable { mutableStateOf(old?.start?.toString() ?: LocalDate.now().toString()) }
    var weeks by rememberSaveable { mutableStateOf(old?.weeks?.toString() ?: "18") }
    var endDate by rememberSaveable { mutableStateOf(old?.endDate?.toString() ?: "") }
    var holidays by rememberSaveable { mutableStateOf(old?.holidays?.sorted()?.joinToString("\n") ?: "") }
    var zone by rememberSaveable { mutableStateOf(old?.schoolZone ?: "") }
    var error by rememberSaveable { mutableStateOf<String?>(null) }
    Group(title = "基本信息",footer = "开学日所在的自然周为第1周（周一开始）。开学日之前不排课。") {
        Field("学期名称",name,{ name = it },100)
        Divider()
        Field("开学日期 · YYYY-MM-DD",start,{ start = it },10)
        Divider()
        Field("学期周数 · 1–30",weeks,{ weeks = it },2)
        Field("结束日期（可留空）",endDate,{ endDate = it },10)
        Field("放假日期（每行 YYYY-MM-DD）",holidays,{ holidays = it },2400,true)
        Field("学校时区（如 Asia/Shanghai，留空随设备）",zone,{ zone = it },80)
    }
    ErrorLine(error)
    Action("保存学期") {
        try {
            val date = LocalDate.parse(start.trim())
            val count = weeks.toIntOrNull() ?: kotlin.error("请输入有效周数")
            val term = Term(old?.id ?: newId(),name.trim(),date,count,old?.periods ?: defaultPeriods(),
                endDate.trim().takeIf { it.isNotEmpty() }?.let(LocalDate::parse),
                holidays.lines().map { it.trim() }.filter { it.isNotEmpty() }.map(LocalDate::parse).toSet(),
                zone.trim().takeIf { it.isNotEmpty() })
            data.copy(terms = data.terms.upsert(term) { it.id == term.id },activeTerm = data.activeTerm ?: term.id).validated()
            error = null; save(term)
        } catch (e: Exception) { error = e.message ?: "请检查学期信息" }
    }
    if (old != null) Action("删除学期",primary = false) { delete(old.id) }
}
@Composable
private fun PeriodEditor(term: Term,save: (List<Period>) -> Unit) {
    var count by rememberSaveable { mutableIntStateOf(term.periods.size) }
    val start = rememberSaveable { mutableStateOf(term.periods.map { it.start.toString() }.toTypedArray()) }
    val end = rememberSaveable { mutableStateOf(term.periods.map { it.end.toString() }.toTypedArray()) }
    var error by rememberSaveable { mutableStateOf<String?>(null) }
    Group(title = term.name,footer = "每节课的结束时间必须晚于开始时间，下一节不能早于上一节结束。课程的连续节次按首节开始到末节结束计算。") {
        Item(trailing = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Button(onClick = { count--; start.value = start.value.copyOfRange(0,count); end.value = end.value.copyOfRange(0,count) },
                    enabled = count > 1,style = CouiButtonStyle.Secondary) { Text(text = "−",kind = CouiTextKind.Button) }
                Label(count.toString(),modifier = Modifier.padding(horizontal = 10.dp))
                Button(onClick = {
                    val last = runCatching { LocalTime.parse(end.value.last()) }.getOrNull()
                    val nextStart = last?.plusMinutes(10)
                    val nextEnd = nextStart?.plusMinutes(45)
                    val good = last != null && nextStart != null && nextEnd != null && nextStart > last && nextEnd > nextStart
                    start.value = start.value + if (good) nextStart.toString() else ""
                    end.value = end.value + if (good) nextEnd.toString() else ""
                    count++
                },enabled = count < 20,style = CouiButtonStyle.Secondary) { Text(text = "+",kind = CouiTextKind.Button) }
            }
        }) { Label("每日节数") }
    }
    for (i in 0 until count) Group(title = "第 ${i+1} 节") {
        Field("开始时间 · HH:mm",start.value[i],{ value -> start.value = start.value.copyOf().also { it[i] = value } },5)
        Divider()
        Field("结束时间 · HH:mm",end.value[i],{ value -> end.value = end.value.copyOf().also { it[i] = value } },5)
    }
    ErrorLine(error)
    Action("保存课表时间") {
        try {
            val periods = List(count) { i -> Period(LocalTime.parse(start.value[i]),LocalTime.parse(end.value[i])) }
            require(periods.all { it.start < it.end } && periods.zipWithNext().all { (a,b) -> a.end <= b.start }) { "开始和结束时间必须按顺序且不能重叠。" }
            error = null; save(periods)
        } catch (e: Exception) { error = "时间格式为 HH:mm。 ${e.message ?: ""}" }
    }
}
@Composable
private fun CourseEditor(data: Data,id: String?,date: LocalDate,save: (Course, ExtraLesson?) -> Unit,delete: (String) -> Unit, addExtra: (String) -> Unit) {
    val old = data.courses.firstOrNull { it.id == id }
    val term = data.terms.firstOrNull { it.id == (old?.termId ?: data.activeTerm) } ?: return
    var name by rememberSaveable { mutableStateOf(old?.title ?: "") }
    var location by rememberSaveable { mutableStateOf(old?.location ?: "") }
    var teacher by rememberSaveable { mutableStateOf(old?.teacher ?: "") }
    var day by rememberSaveable { mutableIntStateOf(old?.day ?: date.dayOfWeek.value) }
    var first by rememberSaveable { mutableStateOf(old?.first?.toString() ?: "1") }
    var last by rememberSaveable { mutableStateOf(old?.last?.toString() ?: "1") }
    var selectedWeeks by rememberSaveable { mutableStateOf((1..term.weeks).filter { old?.meets(it) ?: true }.toIntArray()) }
    var color by rememberSaveable { mutableStateOf(old?.color ?: "#6F83BC") }
    var memo by rememberSaveable { mutableStateOf(old?.memo ?: "") }
    var standalone by rememberSaveable { mutableStateOf(old?.extraOnly ?: false) }
    var extraDate by rememberSaveable { mutableStateOf(date.coerceIn(term.start,term.end).toString()) }
    var error by rememberSaveable { mutableStateOf<String?>(null) }
    Group(title = term.name) {
        Field("课程名称",name,{ name = it })
        Divider()
        Field("上课地点",location,{ location = it })
        Divider()
        Field("任课教师",teacher,{ teacher = it })
        Field("课程颜色 #RRGGBB",color,{ color = it },7)
        Field("课程备注",memo,{ memo = it },12000,true)
    }
    if (old == null) Group(title = "课程类型") {
        SwitchRow("仅指定日期上课", "独立临时课程或补课，不生成正常周次。",standalone) { standalone = it }
    }
    if (standalone && old == null) Group { Field("实际日期 YYYY-MM-DD",extraDate,{ extraDate = it },10) }
    if (!standalone) Group(title = "上课日期") {
        for (row in listOf(1..4,5..7)) Row(Modifier.fillMaxWidth().padding(6.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            row.forEach { d ->
                Button(modifier = Modifier.weight(1f),onClick = { day = d },
                    style = if (day == d) CouiButtonStyle.Primary else CouiButtonStyle.Secondary,contentPadding = PaddingValues(4.dp)) {
                    Text(text = weekday[d-1],kind = CouiTextKind.Button)
                }
            }
        }
    }
    Group(title = "节次 · 共 ${term.periods.size} 节") {
        Field("开始节次",first,{ first = it },2)
        Divider()
        Field("结束节次",last,{ last = it },2)
    }
    if (!standalone) Group(title = "上课周次 · 共 ${term.weeks} 周") {
        for (names in listOf(listOf("全选","单周"),listOf("双周","清空"))) Row(Modifier.fillMaxWidth().padding(6.dp),horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            names.forEach { label ->
                Button(modifier = Modifier.weight(1f),onClick = {
                    selectedWeeks = when(label) {
                        "全选" -> (1..term.weeks).toList().toIntArray()
                        "单周" -> (1..term.weeks).filter { it % 2 == 1 }.toIntArray()
                        "双周" -> (1..term.weeks).filter { it % 2 == 0 }.toIntArray()
                        else -> intArrayOf()
                    }
                },style = CouiButtonStyle.Secondary) { Label(label,CouiTextKind.Button) }
            }
        }
        (1..term.weeks).chunked(5).forEach { row ->
            Row(Modifier.fillMaxWidth().padding(6.dp),horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                row.forEach { w ->
                    Button(modifier = Modifier.weight(1f),onClick = {
                        selectedWeeks = if (w in selectedWeeks) selectedWeeks.filter { it != w }.toIntArray() else selectedWeeks + w
                    },style = if (w in selectedWeeks) CouiButtonStyle.Primary else CouiButtonStyle.Secondary,contentPadding = PaddingValues(4.dp)) {
                        Label(w.toString(),CouiTextKind.Button)
                    }
                }
            }
        }
    }
    ErrorLine(error)
    Action("保存课程") {
        try {
            fun number(text: String) = text.trim().toIntOrNull() ?: kotlin.error("请输入有效数字")
            val actual = if (standalone && old == null) LocalDate.parse(extraDate.trim()) else null
            val c = Course(old?.id ?: newId(),term.id,name.trim(),location.trim(),teacher.trim(),actual?.dayOfWeek?.value ?: day,
                number(first),number(last),1,term.weeks,WeekPattern.ALL,if (standalone) emptySet() else selectedWeeks.toSet(),color.trim(),memo,standalone)
            val extra = actual?.let { ExtraLesson(newId(),c.id,it,c.first,c.last,c.location) }
            data.copy(courses = data.courses.upsert(c) { it.id == c.id },
                extras = if (extra == null) data.extras else data.extras + extra,allowConflicts = true).validated()
            error = null; save(c,extra)
        } catch (e: Exception) { error = e.message ?: "请检查课程信息" }
    }
    if (old != null) {
        Action("新增指定日期补课（使用已保存课程）",primary = false) { addExtra(old.id) }
        Action("删除课程",primary = false) { delete(old.id) }
    }
}
@Composable
private fun NoteEditor(data: Data,id: String?,save: (Note) -> Unit,delete: (String) -> Unit) {
    val old = data.notes.firstOrNull { it.id == id }
    var title by rememberSaveable { mutableStateOf(old?.title ?: "") }
    var body by rememberSaveable { mutableStateOf(old?.body ?: "") }
    var done by rememberSaveable { mutableStateOf(old?.done ?: false) }
    var pinned by rememberSaveable { mutableStateOf(old?.pinned ?: false) }
    var favorite by rememberSaveable { mutableStateOf(old?.favorite ?: false) }
    Group(title = "笔记") {
        Field("标题",title,{ title = it },150)
        Divider()
        Field("内容",body,{ body = it },12000,true)
        Divider()
        SwitchRow("标记已完成",null,done) { done = it }
        SwitchRow("置顶",null,pinned) { pinned = it }
        SwitchRow("收藏",null,favorite) { favorite = it }
    }
    Action("保存笔记",enabled = title.isNotBlank()) { save(Note(old?.id ?: newId(),title.trim(),body,done,System.currentTimeMillis(),pinned,favorite,old?.deleted)) }
    if (old != null) Action("删除笔记",primary = false) { delete(old.id) }
}
@Composable
private fun AboutPage() {
    Group(title = "应用信息") {
        Info("nailong","个人课程日历与待办管理")
        Divider()
        Info("当前版本",value = BuildConfig.VERSION_NAME)
        Divider()
        Info("软件包名","com.nailong.android")
        Divider()
        Info("最低系统","Android 15（API 35）")
    }
    Group(title = "开发与许可") {
        Info("开发方式","nailong 应用代码由 ChatGPT 辅助生成。")
        Divider()
        Info("界面组件","使用用户提供的 COUI-Kit 源码，保留原许可及第三方声明。")
        Divider()
        Info("隐私","课程与笔记保存在本机；未接入联网服务。系统日历仅在授权和启用后同步。")
    }
}

@Composable
private fun ScheduleImportPage(vm: MainActivity) {
    var text by remember { mutableStateOf("") }
    Group(title = "独立课表文件",footer = "支持 iOS 课表 schemaVersion 1、UTF-8 / UTF-16 BOM 以及单组 Markdown JSON 代码围栏。不是完整备份。") {
        Info("从本地文件导入",onClick = vm::importSchedule)
        Field("粘贴 JSON 文本",text,{ text = it },5_000_000,true)
        Action("校验并预览",enabled = !vm.busy && text.isNotBlank()) { vm.parseSchedule(text) }
    }
    Group(title = "AI 导入辅助") {
        fun copy(value: String) {
            val clipboard = vm.getSystemService(android.content.ClipboardManager::class.java)
            clipboard?.setPrimaryClip(android.content.ClipData.newPlainText("课表 JSON",value))
            vm.message = "已复制"
        }
        Info("复制标准示例",onClick = { copy(vm.assets.open("course-template-with-extras.json").bufferedReader().use { it.readText() }) })
        Info("复制 AI 提示词",onClick = {
            val example = vm.assets.open("course-template-with-extras.json").bufferedReader().use { it.readText() }
            copy("请将我提供的课程表转换为下面的 nailong schemaVersion 1 JSON 格式。只输出 JSON，使用 YYYY-MM-DD、HH:mm、周一=1、周日=7，weeks 列出实际周次。调课和补课分别写入 changes 与 extraLessons；不确定的信息不要编造。\n" + example)
        })
    }
}

@Composable
private fun OccurrenceEditor(data: Data, o: Occurrence, editRule: () -> Unit, save: (Data) -> Unit) {
    val extra = data.extras.firstOrNull { "extra:${it.id}" == o.key }
    val original = if (extra == null) LocalDate.parse(o.key.substringAfterLast(':')) else o.date
    var date by rememberSaveable { mutableStateOf(o.date.toString()) }
    var first by rememberSaveable { mutableStateOf(o.course.first.toString()) }
    var last by rememberSaveable { mutableStateOf(o.course.last.toString()) }
    var room by rememberSaveable { mutableStateOf(o.course.location) }
    var cancelled by rememberSaveable { mutableStateOf(false) }
    var error by rememberSaveable { mutableStateOf<String?>(null) }
    Group(title = o.course.title,footer = "此处仅修改这一课次，不影响其他周次。") {
        Info(if (extra == null) "原始课程日期" else "补课",value = original.toString())
        Info("任课教师",o.course.teacher.ifBlank { "未填写" })
        if (o.course.memo.isNotBlank()) Info("课程备注",o.course.memo)
        Info("编辑整个课程规则",onClick = editRule)
        Field("实际日期 YYYY-MM-DD",date,{ date = it },10)
        Field("开始节次",first,{ first = it },2)
        Field("结束节次",last,{ last = it },2)
        Field("上课地点",room,{ room = it })
        SwitchRow(if (extra == null) "停课" else "取消本次补课",null,cancelled) { cancelled = it }
    }
    ErrorLine(error)
    Action("保存本次调整") {
        try {
            val day = if (cancelled) o.date else LocalDate.parse(date.trim())
            val a = if (cancelled) o.course.first else first.toInt()
            val b = if (cancelled) o.course.last else last.toInt()
            val candidate = if (extra != null) {
                if (cancelled) data.copy(extras = data.extras.filter { it.id != extra.id })
                else data.copy(extras = data.extras.upsert(extra.copy(date=day,first=a,last=b,location=room)) { it.id == extra.id })
            } else {
                val change = CourseChange(o.course.id,original,cancelled,day,a,b,room)
                data.copy(changes = data.changes.upsert(change) { it.courseId == change.courseId && it.original == original })
            }
            candidate.copy(allowConflicts = true).validated()
            save(candidate)
        } catch (e: Exception) { error = e.message ?: "请检查日期和节次" }
    }
}
@Composable
private fun ExtraEditor(data: Data, course: Course, initial: LocalDate, save: (Data) -> Unit) {
    val term = data.terms.first { it.id == course.termId }
    var date by rememberSaveable { mutableStateOf(initial.coerceIn(term.start,term.end).toString()) }
    var first by rememberSaveable { mutableStateOf(course.first.toString()) }
    var last by rememberSaveable { mutableStateOf(course.last.toString()) }
    var room by rememberSaveable { mutableStateOf(course.location) }
    var error by rememberSaveable { mutableStateOf<String?>(null) }
    Group(title = course.title,footer = "补课独立于正常周次，节假日也会显示。") {
        Field("补课日期 YYYY-MM-DD",date,{ date = it },10)
        Field("开始节次",first,{ first = it },2)
        Field("结束节次",last,{ last = it },2)
        Field("上课地点",room,{ room = it })
    }
    ErrorLine(error)
    Action("保存补课") {
        try {
            val lesson = ExtraLesson(newId(),course.id,LocalDate.parse(date.trim()),first.toInt(),last.toInt(),room)
            val candidate = data.copy(extras=data.extras + lesson)
            candidate.copy(allowConflicts = true).validated()
            save(candidate)
        } catch (e: Exception) { error = e.message ?: "请检查日期和节次" }
    }
}

@Composable
private fun WeeklyGrid(data: Data,term: Term,monday: LocalDate,days: Int,now: ZonedDateTime,open: (String) -> Unit) {
    val cellHeight = 108.dp
    val laneWidth = 110.dp
    val headerHeight = 58.dp
    val rows = term.periods.size
    val plans = remember(data,monday,days) { (0 until days).map { day ->
        weekCards(Schedule.on(data,monday.plusDays(day.toLong())))
    } }
    Row(Modifier.fillMaxWidth().padding(4.dp)) {
        Column(Modifier.width(55.dp)) {
            Spacer(Modifier.height(headerHeight))
            term.periods.forEachIndexed { index, period ->
                val active = now.toLocalDate() in monday..monday.plusDays((days-1).toLong()) &&
                    now.toLocalTime() >= period.start && now.toLocalTime() < period.end
                Column(Modifier.fillMaxWidth().height(cellHeight).padding(vertical = 4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(text = "${index+1}",kind = CouiTextKind.ItemTitle,
                        color = if (active) CouiTheme.colorScheme.accentOnSurface else CouiTheme.colorScheme.onSurface)
                    Label(period.start.toString(),CouiTextKind.ItemSummary,true)
                    Label(period.end.toString(),CouiTextKind.ItemSummary,true)
                }
            }
        }
        Row(Modifier.weight(1f).horizontalScroll(rememberScrollState()),horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            plans.forEachIndexed { index, cards ->
                val date = monday.plusDays(index.toLong())
                val lanes = (cards.maxOfOrNull { it.lane } ?: 0) + 1
                val width = laneWidth * lanes.toFloat()
                Column(Modifier.width(width)) {
                    Column(Modifier.height(headerHeight).fillMaxWidth(),horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(text = weekday[index],kind = CouiTextKind.ItemTitle,
                            color = if (date == now.toLocalDate()) CouiTheme.colorScheme.accentOnSurface else CouiTheme.colorScheme.onSurface)
                        Label("${date.monthValue}/${date.dayOfMonth}" + if (date in term.holidays) " · 休" else "",CouiTextKind.ItemSummary,true)
                    }
                    Box(Modifier.fillMaxWidth().height(cellHeight * rows.toFloat())) {
                        // Subtle period separators use the existing COUI foreground color.
                        for (r in 0 until rows) Box(Modifier.offset(y = cellHeight * r.toFloat()).fillMaxWidth().height(1.dp)
                            .background(CouiTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.14f)))
                        cards.forEach { card ->
                            val o = card.occurrence
                            val current = now.toInstant() >= o.begins(now.zone) && now.toInstant() < o.finishes(now.zone)
                            Button(modifier = Modifier.offset(x = laneWidth * card.lane.toFloat(),y = cellHeight * (o.course.first-1).toFloat())
                                .width(laneWidth).height(cellHeight * (o.course.last-o.course.first+1).toFloat()).padding(2.dp),
                                onClick = { open(o.key) },style = if (current) CouiButtonStyle.Primary else CouiButtonStyle.Secondary,
                                contentPadding = PaddingValues(6.dp)) {
                                Column(Modifier.fillMaxWidth()) {
                                    Box(Modifier.size(7.dp).clip(CircleShape).background(androidx.compose.ui.graphics.Color(android.graphics.Color.parseColor(o.course.color))))
                                    Text(text = o.course.title,kind = CouiTextKind.ItemTitle,maxLines = 3,overflow = TextOverflow.Ellipsis)
                                    Text(text = o.course.location,kind = CouiTextKind.ItemSummary,maxLines = 2,overflow = TextOverflow.Ellipsis)
                                    if (current) Label("进行中",CouiTextKind.ItemSummary)
                                }
                            }
                        }
                        if (date == now.toLocalDate()) {
                            val currentPeriod = term.periods.indexOfFirst { now.toLocalTime() >= it.start && now.toLocalTime() < it.end }
                            if (currentPeriod >= 0) {
                                val p = term.periods[currentPeriod]
                                val fraction = Duration.between(p.start,now.toLocalTime()).toMillis().toFloat() /
                                    Duration.between(p.start,p.end).toMillis().toFloat()
                                Box(Modifier.offset(y = cellHeight * (currentPeriod+fraction)).fillMaxWidth().height(2.dp)
                                    .background(CouiTheme.colorScheme.accent))
                            }
                        }
                    }
                }
            }
        }
    }
}
