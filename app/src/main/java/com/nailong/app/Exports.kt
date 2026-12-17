package com.nailong.app

import android.graphics.*
import android.graphics.pdf.PdfDocument
import org.json.JSONObject
import java.io.OutputStream
import java.time.*
import java.time.format.DateTimeFormatter

internal fun termItems(d:JSONObject):List<Occurrence> {
    val s=d.activeTerm()?:error("请先选择学期");val z=d.zone()
    return occurrences(d,date(s.str("startDate")).atStartOfDay(z).toInstant(),date(s.str("endDate")).plusDays(1).atStartOfDay(z).toInstant(),false,s)
}
internal fun quoteCsv(s:String):String { val safe=if(s.trimStart().firstOrNull() in listOf('=','+','-','@')||s.firstOrNull() in listOf('\t','\r'))"'"+s else s;return "\""+safe.replace("\"","\"\"")+"\"" }
internal fun csv(d:JSONObject):String = "\uFEFF"+(listOf(listOf("课程","教师","教室","开始","结束","类型"))+termItems(d).map{listOf(it.title,it.teacher,it.location,displayDate(it.start,d.zone()),displayDate(it.end,d.zone()),it.kind)}).joinToString("\r\n"){it.joinToString(","){v->quoteCsv(v)}}+"\r\n"
internal fun ics(d:JSONObject):String {
    val fmt=DateTimeFormatter.ofPattern("uuuuMMdd'T'HHmmss'Z'").withZone(ZoneOffset.UTC)
    fun esc(s:String)=s.replace("\\","\\\\").replace("\r\n","\\n").replace("\n","\\n").replace("\r","\\n").replace(";","\\;").replace(",","\\,")
    fun fold(s:String):String{val result=StringBuilder();var bytes=0;s.codePoints().forEach{cp->val ch=String(Character.toChars(cp));val n=ch.toByteArray().size;if(bytes+n>75){result.append("\r\n ");bytes=1};result.append(ch);bytes+=n};return result.toString()}
    val rows=mutableListOf("BEGIN:VCALENDAR","VERSION:2.0","PRODID:-//nailong//Schedule 1.0//CN","CALSCALE:GREGORIAN")
    termItems(d).forEach{o->rows+=listOf("BEGIN:VEVENT","UID:"+esc(o.id)+"@nailong.local","DTSTAMP:"+fmt.format(Instant.now()),"DTSTART:"+fmt.format(o.start),"DTEND:"+fmt.format(o.end),"SUMMARY:"+esc(o.title),"LOCATION:"+esc(o.location),"DESCRIPTION:"+esc(o.teacher),"END:VEVENT")}
    rows+="END:VCALENDAR";return rows.joinToString("\r\n"){fold(it)}+"\r\n"
}
internal fun notePdf(n:JSONObject,out:OutputStream){
    val doc=PdfDocument();val paint=Paint(Paint.ANTI_ALIAS_FLAG).apply{textSize=13f;color=Color.BLACK}
    try{
        val lines=mutableListOf<String>();(n.named()+"\n\n"+n.str("body")).lines().forEach{line->if(line.isEmpty())lines.add("")else{var pos=0;while(pos<line.length){val count=paint.breakText(line,pos,line.length,true,510f,null).coerceAtLeast(1);lines.add(line.substring(pos,pos+count));pos+=count}}}
        lines.chunked(44).forEachIndexed{i,chunk->val page=doc.startPage(PdfDocument.PageInfo.Builder(595,842,i+1).create());page.canvas.drawColor(Color.WHITE);chunk.forEachIndexed{j,line->page.canvas.drawText(line,42f,48f+j*17f,paint)};doc.finishPage(page)};doc.writeTo(out)
    }finally{doc.close()}
}
internal fun weekPng(d:JSONObject,day:LocalDate,out:OutputStream){
    val term=d.activeTerm()?:error("请先选择学期");val start=day.minusDays((day.dayOfWeek.value-1).toLong());val zone=d.zone();val periods=term.arr("periods")
    val items=occurrences(d,start.atStartOfDay(zone).toInstant(),start.plusWeeks(1).atStartOfDay(zone).toInstant(),false,term)
    val bitmap=Bitmap.createBitmap(1400,160+periods.size*100,Bitmap.Config.ARGB_8888)
    val canvas=Canvas(bitmap);canvas.drawColor(Color.WHITE);val paint=Paint(Paint.ANTI_ALIAS_FLAG).apply{color=Color.rgb(36,38,42);textSize=28f}
    try{canvas.drawText("nailong · "+term.named(),32f,48f,paint);paint.textSize=22f;canvas.drawText(start.toString(),32f,83f,paint)
        repeat(7){i->canvas.drawText(start.plusDays(i.toLong()).toString().takeLast(5),140f+i*176f,135f,paint)}
        periods.forEachIndexed{j,p->val y=150f+j*100;canvas.drawText(p.str("number")+" "+p.str("start"),12f,y+24,paint);repeat(7){i->val x=140f+i*176f;val hit=items.filter{o->o.start.atZone(zone).toLocalDate()==start.plusDays(i.toLong())&&o.start.atZone(zone).toLocalTime().toString().take(5)==p.str("start")};hit.firstOrNull()?.let{o->paint.color=runCatching{Color.parseColor(o.color)}.getOrDefault(Color.LTGRAY);paint.alpha=64;canvas.drawRoundRect(x,y,x+168,y+94,13f,13f,paint);paint.alpha=255;paint.color=Color.rgb(36,38,42);paint.textSize=22f;canvas.drawText(o.title.take(7),x+6,y+28,paint);paint.textSize=17f;canvas.drawText(o.location.take(9),x+6,y+52,paint);if(hit.size>1)canvas.drawText("+"+(hit.size-1)+" 冲突",x+6,y+76,paint)};paint.textSize=22f}}
        require(bitmap.compress(Bitmap.CompressFormat.PNG,100,out))
    }finally{bitmap.recycle()}
}
