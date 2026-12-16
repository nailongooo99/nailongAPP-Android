package com.nailong.app.ui
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nailong.app.domain.*
import java.time.*
import kotlinx.coroutines.delay

@Composable fun TimetableGrid(d:Data,s:Semester,monday:LocalDate,count:Int,items:Map<LocalDate,List<Occurrence>>,onClick:(Occurrence)->Unit){
    fun minute(t:LocalTime)=t.hour*60+t.minute
    val first=minute(SchoolRules.time(s.periods.first().start));val last=minute(SchoolRules.time(s.periods.last().end))
    val scale=when(d.theme.density){"compact"->0.85f;"comfortable"->1.55f;else->1.1f}
    val height=((last-first)*scale).dp
    val width=if(d.theme.density=="compact")104.dp else 132.dp
    val family=when(d.theme.font){"monospaced"->FontFamily.Monospace;"serif"->FontFamily.Serif;else->FontFamily.Default}
    var now by remember{mutableStateOf(ZonedDateTime.now(d.zone))}
    LaunchedEffect(d.zone){while(true){now=ZonedDateTime.now(d.zone);delay(60_000)}}
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(3.dp)){
        Column(Modifier.width(52.dp)){Text("节次",Modifier.height(36.dp));Box(Modifier.height(height)){
            s.periods.forEach{p->val y=(minute(SchoolRules.time(p.start))-first)*scale;Column(Modifier.offset(y=y.dp)){Text("${p.number}",style=MaterialTheme.typography.labelMedium);Text(p.start,style=MaterialTheme.typography.labelSmall)}}
        }}
        (0 until count).forEach{i->
            val day=monday.plusDays(i.toLong());val list=items[day].orEmpty().sortedBy{it.start}
            val lanes=mutableListOf<Instant>();val positions=list.map{o->var lane=lanes.indexOfFirst{it<=o.start};if(lane<0){lane=lanes.size;lanes+=o.end}else lanes[lane]=o.end;o to lane}
            val n=lanes.size.coerceAtLeast(1);val laneWidth=width/n.toFloat()
            Column(Modifier.width(width)){
                Text("周${"一二三四五六日"[i]} ${day.monthValue}/${day.dayOfMonth}",Modifier.height(36.dp),style=MaterialTheme.typography.labelLarge)
                Box(Modifier.width(width).height(height).background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha=.3f))){
                    s.periods.forEach{p->HorizontalDivider(Modifier.offset(y=((minute(SchoolRules.time(p.start))-first)*scale).dp),color=MaterialTheme.colorScheme.outlineVariant)}
                    positions.forEach{(o,lane)->
                        val start=minute(o.start.atZone(d.zone).toLocalTime());val end=minute(o.end.atZone(d.zone).toLocalTime())
                        val tint=runCatching{Color(android.graphics.Color.parseColor(o.color))}.getOrDefault(MaterialTheme.colorScheme.primary)
                        val container=when(d.theme.card){"solid"->MaterialTheme.colorScheme.secondaryContainer;"outline"->MaterialTheme.colorScheme.surface;else->tint.copy(alpha=.16f)}
                        Card(onClick={onClick(o)},modifier=Modifier.offset(x=laneWidth*lane.toFloat(),y=((start-first)*scale).dp).width(laneWidth).height(((end-start)*scale).coerceAtLeast(22f).dp),colors=CardDefaults.cardColors(containerColor=container)){
                            Column(Modifier.padding(4.dp)){Text(o.title,fontSize=d.theme.fontSize.toFloat().sp,fontFamily=family,maxLines=2,overflow=TextOverflow.Ellipsis);Text(o.location,fontSize=(d.theme.fontSize-1).toFloat().sp,maxLines=1,overflow=TextOverflow.Ellipsis)}
                        }
                    }
                    val m=minute(now.toLocalTime())
                    if(d.theme.nowLine && now.toLocalDate()==day && m in first..last)HorizontalDivider(Modifier.offset(y=((m-first)*scale).dp),thickness=2.dp,color=MaterialTheme.colorScheme.primary)
                }
            }
        }
    }
}
