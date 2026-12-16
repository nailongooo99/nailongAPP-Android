import com.nailong.app.domain.SchoolRules;
import java.time.*;
import java.util.*;
public class SchoolRulesTest {
    static int n=0;
    static void check(boolean ok,String name){if(!ok)throw new AssertionError(name);n++;}
    static void invalid(Runnable f){try{f.run();}catch(RuntimeException e){n++;return;}throw new AssertionError("invalid accepted");}
    public static void main(String[] args){
        LocalDate start=SchoolRules.date("2026-09-02"),end=SchoolRules.date("2026-12-31");
        check(SchoolRules.monday(start).equals(LocalDate.of(2026,8,31)),"Monday");
        check(SchoolRules.week(start,start)==1,"first partial week");
        check(SchoolRules.week(LocalDate.of(2026,9,7),start)==2,"second week");
        check(SchoolRules.matches(LocalDate.of(2026,9,9),start,end,3,List.of(2),false),"week match");
        check(!SchoolRules.matches(LocalDate.of(2026,9,9),start,end,3,List.of(1),false),"wrong week");
        check(!SchoolRules.matches(start,start,end,3,List.of(1),true),"extra only");
        check(!SchoolRules.matches(start.minusDays(7),start,end,3,List.of(0),false),"outside");
        check(!SchoolRules.matches(start,start,end,4,List.of(1),false),"weekday");
        check(SchoolRules.inside(start,start,end)&&SchoolRules.inside(end,start,end),"inclusive");
        invalid(()->SchoolRules.date("2026-02-29"));invalid(()->SchoolRules.date("2026-9-2"));invalid(()->SchoolRules.date("0000-01-01"));
        check(SchoolRules.date("2028-02-29").getDayOfMonth()==29,"leap day");
        invalid(()->SchoolRules.time("24:00"));invalid(()->SchoolRules.time("8:00"));invalid(()->SchoolRules.time("12:60"));
        check(SchoolRules.time("00:00").equals(LocalTime.MIDNIGHT),"midnight");
        ZoneId z=ZoneId.of("Asia/Shanghai");Instant now=Instant.parse("2026-12-16T04:00:00Z");
        Instant past=now.minusSeconds(86400),future=now.plusSeconds(86400);
        check(SchoolRules.today(now,z,null,null,"待处理"),"undated");
        check(SchoolRules.today(now,z,past,null,"进行中"),"overdue");
        check(!SchoolRules.today(now,z,past,null,"已完成"),"closed overdue");
        check(!SchoolRules.today(now,z,future,null,"待处理"),"future only");
        check(SchoolRules.today(now,z,now,null,"已完成"),"closed today");
        check(SchoolRules.today(now,z,future,past,"待处理"),"planned overdue");
        check(!SchoolRules.today(now,z,null,null,"已取消"),"cancelled undated");
        check(SchoolRules.closed("已完成")&&SchoolRules.closed("已取消")&&!SchoolRules.closed("进行中"),"status");
        check(!SchoolRules.overlaps(now,now.plusSeconds(60),now.plusSeconds(60),future),"touching intervals");
        check(SchoolRules.overlaps(now,now.plusSeconds(61),now.plusSeconds(60),future),"overlap");
        check(SchoolRules.next(now,z,"每天").equals(future),"daily");
        check(SchoolRules.next(now,z,"每周").equals(now.plusSeconds(7*86400)),"weekly");
        check(SchoolRules.next(now,z,"不重复")==null,"no repeat");
        check(SchoolRules.next(null,z,"每天")==null,"no anchor");
        ZoneId ny=ZoneId.of("America/New_York");
        Instant dst=ZonedDateTime.of(2026,3,7,9,0,0,0,ny).toInstant();
        Instant dstNext=SchoolRules.next(dst,ny,"每天");
        check(dstNext.atZone(ny).getHour()==9,"DST wall clock");
        check(Duration.between(dst,dstNext).toHours()==23,"DST duration");
        Instant jan=ZonedDateTime.of(2026,1,31,9,0,0,0,z).toInstant();
        check(SchoolRules.next(jan,z,"每月").atZone(z).getDayOfMonth()==28,"month end");
        check(SchoolRules.stopped(now,future,past).equals(now),"stop before start");
        check(SchoolRules.stopped(now,future,future.plusSeconds(1)).equals(future),"stop after end");
        check(SchoolRules.stopped(now,future,now.plusSeconds(30)).equals(now.plusSeconds(30)),"stop in range");
        for(int i=0;i<54;i++)check(SchoolRules.week(SchoolRules.monday(start).plusWeeks(i),start)==i+1,"week "+i);
        System.out.println("SchoolRules: "+n+" assertions passed");
    }
}
