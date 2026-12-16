package com.nailong.app.data
import com.nailong.app.domain.*
import java.time.*
import java.time.format.DateTimeFormatter
import android.graphics.*
import android.graphics.pdf.PdfDocument
import java.io.ByteArrayOutputStream

object Exports {
    private fun csvCell(s:String):String {
        val safe=if(s.firstOrNull() in listOf('=','+','-','@','\t','\r'))"'$s" else s
        return "\""+safe.replace("\"","\"\"")+"\""
    }
    fun csv(d:Data,s:Semester):ByteArray{
        val rows=listOf(listOf("课程","教师","教室","日期","开始","结束","节次","备注"))+Domain.termItems(d,s).map{listOf(it.title,it.teacher,it.location,it.start.atZone(d.zone).toLocalDate().toString(),it.start.atZone(d.zone).toLocalTime().toString(),it.end.atZone(d.zone).toLocalTime().toString(),"${it.first}-${it.last}",it.notes)}
        return ("\uFEFF"+rows.joinToString("\r\n"){it.joinToString(","){v->csvCell(v)}}+"\r\n").toByteArray()
    }
    private fun esc(s:String)=s.replace("\\","\\\\").replace("\r\n","\\n").replace("\n","\\n").replace("\r","\\n").replace(";","\\;").replace(",","\\,")
    private fun fold(s:String):String{
        val lines=mutableListOf<String>();var line="";var size=0
        s.codePoints().forEach{cp->val x=String(Character.toChars(cp));val n=x.toByteArray().size;if(size+n>75){lines+=line;line=" ";size=1};line+=x;size+=n}
        return (lines+line).joinToString("\r\n")
    }
    fun ics(d:Data,s:Semester):ByteArray{
        val fmt=DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss'Z'").withZone(ZoneOffset.UTC)
        val rows=mutableListOf("BEGIN:VCALENDAR","VERSION:2.0","PRODID:-//nailong//Schedule 1.0//CN","CALSCALE:GREGORIAN")
        Domain.termItems(d,s).forEach{rows+=listOf("BEGIN:VEVENT","UID:${it.id}@nailong.local","DTSTAMP:${fmt.format(Instant.now())}","DTSTART:${fmt.format(it.start)}","DTEND:${fmt.format(it.end)}","SUMMARY:${esc(it.title)}","LOCATION:${esc(it.location)}","DESCRIPTION:${esc(it.teacher+"\n"+it.notes)}","END:VEVENT")}
        return ((rows+"END:VCALENDAR").joinToString("\r\n"){fold(it)}+"\r\n").toByteArray()
    }
    fun pdf(note:Note):ByteArray{
        val doc=PdfDocument();val paint=Paint(Paint.ANTI_ALIAS_FLAG).apply{textSize=12f;color=Color.BLACK}
        val lines=mutableListOf<String>()
        (note.title+"\n\n"+note.body).lines().forEach{raw->
            var rest=raw
            if(rest.isEmpty())lines+=""
            while(rest.isNotEmpty()){var n=paint.breakText(rest,true,510f,null).coerceAtLeast(1);if(n<rest.length && Character.isHighSurrogate(rest[n-1]))n++;lines+=rest.take(n);rest=rest.drop(n)}
        }
        try{lines.chunked(42).forEachIndexed{i,page->val p=doc.startPage(PdfDocument.PageInfo.Builder(595,842,i+1).create());page.forEachIndexed{j,line->p.canvas.drawText(line,42f,48f+j*18f,paint)};doc.finishPage(p)}
            return ByteArrayOutputStream().use{doc.writeTo(it);it.toByteArray()}
        }finally{doc.close()}
    }
    fun weekImage(d:Data,day:LocalDate):ByteArray{
        val start=SchoolRules.monday(day);val bitmap=Bitmap.createBitmap(1400,1000,Bitmap.Config.ARGB_8888);val canvas=Canvas(bitmap);canvas.drawColor(Color.WHITE)
        val p=Paint(Paint.ANTI_ALIAS_FLAG).apply{color=Color.rgb(30,45,70);textSize=30f}
        canvas.drawText("nailong · "+(d.active?.name?:"周课表"),30f,48f,p)
        for(i in 0..6){val x=30f+i*195;val date=start.plusDays(i.toLong());p.textSize=23f;canvas.drawText(date.toString(),x,95f,p)
            Domain.day(d,date).filter{it.courseID!=null}.take(12).forEachIndexed{j,o->val y=120f+j*68;p.color=Color.rgb(230,237,251);canvas.drawRoundRect(x,y,x+185,y+62,10f,10f,p);p.color=Color.rgb(30,45,70);p.textSize=20f;canvas.drawText(o.title.take(9),x+8,y+24,p);p.textSize=17f;canvas.drawText(o.start.atZone(d.zone).toLocalTime().toString()+" "+o.location.take(7),x+8,y+48,p)}
        }
        return ByteArrayOutputStream().use{bitmap.compress(Bitmap.CompressFormat.PNG,100,it);bitmap.recycle();it.toByteArray()}
    }
}
