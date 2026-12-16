package com.nailong.app.domain;
import java.time.*;
import java.time.temporal.TemporalAdjusters;
import java.time.temporal.ChronoUnit;
import java.util.*;

public final class SchoolRules {
    private SchoolRules() {}
    public static LocalDate date(String value) {
        if (!value.matches("[0-9]{4}-[0-9]{2}-[0-9]{2}")) throw new IllegalArgumentException("日期格式须为 YYYY-MM-DD");
        LocalDate d = LocalDate.parse(value);
        if (d.getYear() < 1) throw new IllegalArgumentException("日期无效");
        return d;
    }
    public static LocalTime time(String value) {
        if (!value.matches("[0-9]{2}:[0-9]{2}")) throw new IllegalArgumentException("时间格式须为 HH:mm");
        return LocalTime.parse(value);
    }
    public static LocalDate monday(LocalDate d) { return d.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)); }
    public static int week(LocalDate day, LocalDate start) { return (int) ChronoUnit.WEEKS.between(monday(start), monday(day)) + 1; }
    public static boolean inside(LocalDate d, LocalDate start, LocalDate end) { return !d.isBefore(start) && !d.isAfter(end); }
    public static boolean matches(LocalDate d, LocalDate start, LocalDate end, int weekday, List<Integer> weeks, boolean extraOnly) {
        return !extraOnly && inside(d,start,end) && d.getDayOfWeek().getValue()==weekday && weeks.contains(week(d,start));
    }
    public static boolean overlaps(Instant a, Instant b, Instant c, Instant d) { return a.isBefore(d) && c.isBefore(b); }
    public static boolean closed(String status) { return status.equals("已完成") || status.equals("已取消"); }
    public static boolean today(Instant now, ZoneId zone, Instant due, Instant planned, String status) {
        LocalDate day=now.atZone(zone).toLocalDate();
        Instant start=day.atStartOfDay(zone).toInstant(), end=day.plusDays(1).atStartOfDay(zone).toInstant();
        for (Instant x: new Instant[]{due,planned}) if(x!=null && !x.isBefore(start) && x.isBefore(end)) return true;
        return !closed(status) && ((due==null && planned==null) || (due!=null && due.isBefore(start)) || (planned!=null && planned.isBefore(start)));
    }
    public static Instant next(Instant x, ZoneId zone, String repeat) {
        if (x==null) return null;
        ZonedDateTime z=x.atZone(zone);
        switch(repeat) {
            case "每天": return z.plusDays(1).toInstant();
            case "每周": return z.plusWeeks(1).toInstant();
            case "每月": return z.plusMonths(1).toInstant();
            default: return null;
        }
    }
    public static Instant stopped(Instant start, Instant end, Instant now) {
        return now.isBefore(start)?start:(now.isAfter(end)?end:now);
    }
}
