package com.dccstudio.bitacora;

import java.time.*;
import java.util.*;
import org.json.*;
import org.junit.Test;
import static org.junit.Assert.*;

public class ScheduleTest {
    private final ZoneId zone=ZoneId.of("America/New_York");
    private final LocalDate start=LocalDate.of(2032,2,28);

    private JSONObject task(int days,LocalDate date,int hour) throws Exception {
        long time=date.atTime(hour,0).atZone(zone).toInstant().toEpochMilli();
        JSONObject t=new JSONObject().put("due",time).put("done",false);
        if (days>0) t.put("start",time).put("days",days).put("zone",zone.getId());
        return t;
    }

    @Test public void todayIncludesOnlyScheduledEntriesInTimeOrder() throws Exception {
        JSONObject weekly=task(7,start,18);
        JSONObject once=task(0,start.plusDays(7),8);
        JSONArray tasks=new JSONArray().put(weekly).put(once).put(task(0,start,12)).put(task(3,start,10));
        LocalDate day=start.plusDays(7);
        Map<LocalDate,List<Schedule.Entry>> result=Schedule.between(tasks,day,day.plusDays(1),zone);
        assertEquals(1,result.size());
        assertEquals(2,result.get(day).size());
        assertSame(once,result.get(day).get(0).task);
        assertSame(weekly,result.get(day).get(1).task);
    }

    @Test public void calendarCountsLeapDayAndCustomPeriodsAcrossMonths() throws Exception {
        JSONArray tasks=new JSONArray().put(task(1,start,9)).put(task(3,start,12))
                .put(task(7,start,11)).put(task(0,start.plusDays(1),17));
        Map<LocalDate,List<Schedule.Entry>> result=Schedule.between(tasks,start.minusDays(3),start.plusDays(9),zone);
        assertFalse(result.containsKey(start.minusDays(1)));
        assertEquals(3,result.get(start).size());
        assertEquals(2,result.get(LocalDate.of(2032,2,29)).size());
        assertEquals(1,result.get(LocalDate.of(2032,3,1)).size());
        assertEquals(2,result.get(start.plusDays(3)).size());
        assertEquals(2,result.get(start.plusDays(7)).size());
        assertFalse(result.containsKey(start.plusDays(9)));
    }

    @Test public void projectedScheduleKeepsHourAcrossDstAndDoesNotMutateSeries() throws Exception {
        JSONObject t=task(1,start,9).put("done",true);
        long due=t.getLong("due");
        LocalDate march=LocalDate.of(2032,3,1);
        Map<LocalDate,List<Schedule.Entry>> month=Schedule.between(new JSONArray().put(t),march,march.plusMonths(1),zone);
        assertEquals(31,month.size());
        for (List<Schedule.Entry> entries:month.values()) {
            Schedule.Entry entry=entries.get(0);
            assertEquals(9,Instant.ofEpochMilli(entry.time).atZone(zone).getHour());
            assertFalse(entry.done());
        }
        assertEquals(due,t.getLong("due"));
        assertTrue(t.getBoolean("done"));
    }

    @Test public void earlierThanTodaysReminderCanBeCompleted() throws Exception {
        JSONObject t=task(1,start,11);
        long now=start.plusDays(1).atTime(7,0).atZone(zone).toInstant().toEpochMilli();
        long due=House.advance(t,now);
        assertTrue(House.finish(t,due,0,now));
        assertTrue(House.advance(t,now)>due);
        House.advance(t,due);
        assertTrue(t.getBoolean("done"));
        House.advance(t,due+86400000);
        assertFalse(t.getBoolean("done"));
    }

    @Test public void oldCompletionCannotCloseEditedSchedule() throws Exception {
        JSONObject house=House.create("Casa","Sol");
        String key=House.invite(house,"Ana");
        long due=System.currentTimeMillis()+86400000;
        House.assign(house,key,"Riego",due,1);
        JSONObject old=House.sync(house,key,new JSONArray());
        old.getJSONArray("tasks").getJSONObject(0).put("done",true);
        House.edit(house,1,"Plantas",due,7);
        JSONObject fresh=House.sync(house,key,House.completed(old));
        JSONObject t=fresh.getJSONArray("tasks").getJSONObject(0);
        assertEquals("Plantas",t.getString("title"));
        assertEquals(7,t.getInt("days"));
        assertFalse(t.getBoolean("done"));
        t.put("done",true);
        House.sync(house,key,House.completed(fresh));
        assertEquals(1,House.completed(house).length());
        House.edit(house,1,"Una vez",due+86400000,0);
        assertEquals(0,House.completed(house).length());
        assertFalse(house.getJSONArray("tasks").getJSONObject(0).has("start"));
    }

    @Test public void staleDriveFileCannotRollbackOwnerEdit() throws Exception {
        JSONObject house=House.create("Casa","Sol");
        String key=House.invite(house,"Ana");
        String channel=UUID.randomUUID().toString();
        long due=System.currentTimeMillis()+86400000;
        House.assign(house,key,"Riego",due,7);
        JSONObject stale=DriveData.assignments(house,key,channel);
        House.edit(house,1,"Plantas",due+3600000,2);
        JSONObject fresh=House.sync(house,key,new JSONArray());
        JSONObject merged=DriveData.merge(fresh,stale,DriveData.replies(channel,fresh),System.currentTimeMillis());
        assertEquals(2,merged.getJSONArray("tasks").getJSONObject(0).getInt("days"));
    }

    @Test public void completedSingleDisappearsButStillSyncs() throws Exception {
        JSONObject single=task(0,start,10).put("id",1).put("done",true);
        JSONArray tasks=new JSONArray().put(single);
        assertNull(Schedule.listed(single,Long.MAX_VALUE));
        assertTrue(Schedule.between(tasks,start,start.plusDays(1),zone).isEmpty());
        assertEquals(1,House.completed(new JSONObject().put("tasks",tasks)).length());
    }

    @Test public void countsAndCardsOnlyIncludePendingOccurrences() throws Exception {
        JSONObject daily=task(1,start,10).put("done",true);
        JSONObject once=task(0,start,13);
        JSONArray tasks=new JSONArray().put(daily).put(once).put(task(0,start,15).put("done",true));
        Map<LocalDate,List<Schedule.Entry>> days=Schedule.between(tasks,start,start.plusDays(2),zone);
        assertEquals(1,days.get(start).size());
        assertSame(once,days.get(start).get(0).task);
        assertSame(once,Schedule.listed(once,Long.MAX_VALUE).task);
        long next=House.advance(daily,daily.getLong("due"));
        Schedule.Entry listed=Schedule.listed(daily,next);
        assertSame(daily,listed.task);
        assertFalse(listed.done());
        assertEquals(next,listed.time);
        assertEquals(1,days.get(start.plusDays(1)).size());
        assertEquals(next,days.get(start.plusDays(1)).get(0).time);
    }

    @Test public void calendarStartsTodayEvenWhenReturningFromNextMonth() throws Exception {
        LocalDate today=LocalDate.of(2032,2,29);
        LocalDate march=LocalDate.of(2032,3,1);
        assertEquals(today,Schedule.visibleDate(march.minusMonths(1),today));
        assertEquals(march,Schedule.visibleDate(march,today));
        JSONArray tasks=new JSONArray().put(task(1,start,10)).put(task(0,start,12));
        Map<LocalDate,List<Schedule.Entry>> days=Schedule.between(tasks,
                Schedule.visibleDate(today.withDayOfMonth(1),today),march,zone);
        assertEquals(Collections.singleton(today),days.keySet());
    }

    @Test public void weeklySelectionHonorsStartAndSelectedWeekday() {
        LocalDate monday=LocalDate.of(2032,3,1);
        LocalDateTime now=monday.atTime(10,0);
        assertEquals("Cada lunes",Schedule.weekdayLabel(DayOfWeek.MONDAY));
        assertEquals("Cada miércoles",Schedule.weekdayLabel(DayOfWeek.WEDNESDAY));
        assertEquals(monday.atTime(11,0),
                Schedule.weeklyStart(monday,LocalTime.of(11,0),DayOfWeek.MONDAY,now));
        assertEquals(monday.plusWeeks(1).atTime(9,0),
                Schedule.weeklyStart(monday,LocalTime.of(9,0),DayOfWeek.MONDAY,now));
        assertEquals(monday.plusDays(2).atTime(9,0),
                Schedule.weeklyStart(monday.minusWeeks(3),LocalTime.of(9,0),DayOfWeek.WEDNESDAY,now));
    }

    @Test public void allSevenWeekdaysRepeatAcrossMonths() throws Exception {
        LocalDate from=LocalDate.of(2032,3,30);
        for (DayOfWeek day:DayOfWeek.values()) {
            LocalDate first=Schedule.weeklyStart(from,LocalTime.NOON,day,start.atStartOfDay()).toLocalDate();
            assertEquals(day,first.getDayOfWeek());
            assertFalse(first.isBefore(from));
            assertTrue(first.isBefore(from.plusWeeks(1)));
            JSONArray tasks=new JSONArray().put(task(7,first,12));
            Map<LocalDate,List<Schedule.Entry>> result=Schedule.between(tasks,from,from.plusWeeks(3),zone);
            assertEquals(Arrays.asList(first,first.plusWeeks(1),first.plusWeeks(2)),new ArrayList<>(result.keySet()));
        }
    }
}
