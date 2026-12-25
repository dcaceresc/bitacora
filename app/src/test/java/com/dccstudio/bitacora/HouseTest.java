package com.dccstudio.bitacora;

import org.json.*;
import org.junit.Test;
import static org.junit.Assert.*;

public class HouseTest {
    private final long future = System.currentTimeMillis()+3600000;

    @Test public void separatesMembersAndOwner() throws Exception {
        JSONObject home = House.create("Casa", "Paz");
        String ana = House.invite(home,"Ana");
        String leo = House.invite(home,"Leo");
        House.assign(home,ana,"Regar",future);
        House.assign(home,leo,"Lavar",future);
        House.assign(home,House.OWNER,"Cocinar",future);
        JSONObject view = House.sync(home,ana,new JSONArray().put(2).put(3));
        assertEquals(1,view.getJSONArray("tasks").length());
        assertEquals("Regar",view.getJSONArray("tasks").getJSONObject(0).getString("title"));
        assertFalse(view.toString().contains(leo));
        assertFalse(view.toString().contains(ana));
        assertEquals(0,House.completed(home).length());
        assertThrows(SecurityException.class, () -> House.sync(home,"owner",new JSONArray()));
        assertThrows(SecurityException.class, () -> House.sync(home,"unknown",new JSONArray()));
    }

    @Test public void offlineCompletionSurvivesRetriesAndNewAssignments() throws Exception {
        JSONObject home = House.create("Casa","Paz");
        String ana = House.invite(home,"Ana");
        House.assign(home,House.OWNER,"Lavar",future);
        House.assign(home,ana,"Regar",future);
        JSONObject offline = House.sync(home,ana,new JSONArray());
        offline.getJSONArray("tasks").getJSONObject(0).put("done",true);
        assertEquals(0,House.completed(home).length());
        House.assign(home,ana,"Cocinar",future);
        for (int i=0;i<2;i++) {
            JSONObject result = House.sync(home,ana,House.completed(offline));
            assertEquals(2,result.getJSONArray("tasks").length());
            assertEquals("[2]",House.completed(result).toString());
        }
        assertEquals("[2]",House.completed(House.sync(home,ana,new JSONArray())).toString());
    }

    @Test public void rejectsInvalidAssignments() throws Exception {
        JSONObject home = House.create("Casa","Paz");
        assertThrows(IllegalArgumentException.class, () -> House.invite(home,"paz"));
        assertThrows(IllegalArgumentException.class, () -> House.assign(home,"other","Regar",future));
        assertThrows(IllegalArgumentException.class, () -> House.assign(home,House.OWNER," ",future));
        assertThrows(IllegalArgumentException.class, () -> House.assign(home,House.OWNER,"Regar",1));
    }

    @Test public void weeklyCompletionDoesNotLeakIntoNextOccurrence() throws Exception {
        JSONObject home = House.create("Casa","Paz");
        String key = House.invite(home,"Ana");
        House.assign(home,key,"Lavar",future,7);
        JSONObject first = House.sync(home,key,new JSONArray());
        first.getJSONArray("tasks").getJSONObject(0).put("done",true);
        JSONArray done = House.completed(first);
        House.sync(home,key,done);
        JSONObject task = home.getJSONArray("tasks").getJSONObject(0);
        long next = House.advance(task,future);
        House.refresh(home,next-1);
        assertTrue(task.getBoolean("done"));
        House.refresh(home,next);
        assertEquals(next,task.getLong("due"));
        House.sync(home,key,done);
        House.sync(home,key,new JSONArray().put(1));
        assertFalse(task.getBoolean("done"));
    }

    @Test public void customIntervalSkipsMissedDaysAndKeepsLocalHour() throws Exception {
        java.time.ZonedDateTime start = java.time.ZonedDateTime.of(2032,3,12,9,30,0,0,
                java.time.ZoneId.of("America/New_York"));
        long due = start.toInstant().toEpochMilli();
        JSONObject t = new JSONObject().put("start",due).put("due",due).put("days",3)
                .put("zone",start.getZone().getId()).put("done",true);
        long next = House.advance(t,start.plusDays(10).toInstant().toEpochMilli());
        assertEquals(start.plusDays(9).toInstant().toEpochMilli(),t.getLong("due"));
        assertEquals(start.plusDays(12).toInstant().toEpochMilli(),next);
        assertFalse(t.getBoolean("done"));
    }

    @Test public void oneTimeTaskStaysDoneAndInvalidIntervalIsRejected() throws Exception {
        JSONObject home = House.create("Casa","Paz");
        House.assign(home,House.OWNER,"Lavar",future);
        JSONObject task = home.getJSONArray("tasks").getJSONObject(0).put("done",true);
        assertEquals(Long.MAX_VALUE,House.advance(task,future+86400000L));
        assertTrue(task.getBoolean("done"));
        assertThrows(IllegalArgumentException.class, () -> House.assign(home,House.OWNER,"X",future,-1));
        assertThrows(IllegalArgumentException.class, () -> House.assign(home,House.OWNER,"X",future,3651));
    }

    @Test public void repeatedPullsReceiveOnlyNewAssignmentsForThisMember() throws Exception {
        JSONObject home = House.create("Casa","Paz");
        String key = House.invite(home,"Ana");
        JSONObject last = House.sync(home,key,new JSONArray());
        House.assign(home,House.OWNER,"Privada",future);
        House.assign(home,key,"Regar",future,2);
        for (int i=0; i<3; i++) {
            last = House.sync(home,key,House.completed(last));
            assertEquals(1,last.getJSONArray("tasks").length());
            assertEquals(2,last.getJSONArray("tasks").getJSONObject(0).getInt("days"));
        }
    }
}
