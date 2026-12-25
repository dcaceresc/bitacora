package com.dccstudio.bitacora;

import java.time.*;
import java.time.temporal.ChronoUnit;
import java.util.*;
import org.json.*;

// Project each series onto the viewer's calendar without changing the stored occurrence.
final class Schedule {
    static final class Entry {
        final JSONObject task;
        final long time;
        Entry(JSONObject task,long time) { this.task=task; this.time=time; }
        boolean done() { return time==task.optLong("due") && task.optBoolean("done"); }
    }

    static String weekdayLabel(DayOfWeek day) {
        return "Cada " + day.getDisplayName(java.time.format.TextStyle.FULL,new Locale("es","CL"));
    }

    static LocalDateTime weeklyStart(LocalDate from, LocalTime hour, DayOfWeek weekday, LocalDateTime now) {
        LocalDate first=visibleDate(from,now.toLocalDate());
        LocalDateTime start=first.with(java.time.temporal.TemporalAdjusters.nextOrSame(weekday)).atTime(hour);
        return start.isAfter(now) ? start : start.plusWeeks(1);
    }

    static LocalDate visibleDate(LocalDate date, LocalDate today) {
        return date.isBefore(today) ? today : date;
    }

    // Keep completed series editable, but display their next occurrence.
    static Entry listed(JSONObject task, long following) {
        if (!task.optBoolean("done")) return new Entry(task,task.optLong("due"));
        return task.optInt("days") > 0 ? new Entry(task,following) : null;
    }

    static Map<LocalDate,List<Entry>> between(JSONArray tasks, LocalDate first, LocalDate end, ZoneId viewer) {
        Map<LocalDate,List<Entry>> result=new TreeMap<>();
        for (int i=0;i<tasks.length();i++) {
            JSONObject task=tasks.optJSONObject(i);
            int days=task.optInt("days");
            if (days==0 && task.optBoolean("done")) continue;
            long start=days>0 ? task.optLong("start") : task.optLong("due");
            ZoneId zone=days>0 ? ZoneId.of(task.optString("zone")) : viewer;
            ZonedDateTime anchor=Instant.ofEpochMilli(start).atZone(zone);
            LocalDate from=first.atStartOfDay(viewer).withZoneSameInstant(zone).toLocalDate();
            long offset=days>0 ? Math.max(0,ChronoUnit.DAYS.between(anchor.toLocalDate(),from)/days*days) : 0;
            while (true) {
                ZonedDateTime value=anchor.plusDays(offset).withZoneSameInstant(viewer);
                LocalDate date=value.toLocalDate();
                if (!date.isBefore(end)) break;
                long time=value.toInstant().toEpochMilli();
                if (!date.isBefore(first) && time>=task.optLong("due")) {
                    Entry entry=new Entry(task,time);
                    if (!entry.done()) result.computeIfAbsent(date,k -> new ArrayList<>()).add(entry);
                }
                if (days<=0) break;
                offset+=days;
            }
        }
        for (List<Entry> entries:result.values()) entries.sort(Comparator.comparingLong(e -> e.time));
        return result;
    }
}
