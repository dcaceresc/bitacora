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

    @Test public void guestAssignsToAllWithoutSeeingCredentialsOrOtherTasks() throws Exception {
        JSONObject home=House.create("Casa","Sol");
        String ana=House.invite(home,"Ana"), leo=House.invite(home,"Leo");
        House.assign(home,leo,"Privada",future);
        JSONObject local=House.sync(home,ana,new JSONArray());
        JSONObject choices=House.recipients(local);
        assertEquals(3,choices.length());
        String recipient=null;
        for (var refs=choices.keys(); refs.hasNext();) {
            String ref=refs.next();
            if ("Leo".equals(choices.getString(ref))) {
                recipient=ref;
                break;
            }
        }
        assertNotNull(recipient);
        assertNotEquals(leo,recipient);
        House.propose(local,recipient,"Riego",future,7);
        House.propose(local,"host","Compra",future,0);
        House.propose(local,House.OWNER,"Leer",future,1);
        assertEquals(1,local.getJSONArray("tasks").length());
        JSONArray sent=House.proposals(local);
        House.sync(home,ana,new JSONArray(),sent);
        JSONObject result=House.sync(home,ana,new JSONArray(),sent);
        House.keepPending(local,result);
        assertEquals(0,House.proposals(result).length());
        assertEquals(4,home.getJSONArray("tasks").length());
        assertEquals(1,result.getJSONArray("tasks").length());
        assertFalse(result.toString().contains("Privada"));
        assertFalse(result.toString().contains(ana));
        assertFalse(result.toString().contains(leo));
        JSONObject purchase=home.getJSONArray("tasks").getJSONObject(3);
        assertEquals("Compra",purchase.getString("title"));
        assertEquals(House.OWNER,purchase.getString("key"));
        JSONObject other=House.sync(home,leo,new JSONArray());
        assertFalse(other.toString().contains(ana));
        assertEquals(7,other.getJSONArray("tasks").getJSONObject(1).getInt("days"));
        DriveData.validate(home,false);
        DriveData.validate(result,true);
    }

    @Test public void offlineGuestCompletionSurvivesBackupAndOwnerIdChange() throws Exception {
        JSONObject home=House.create("Casa","Sol");
        String ana=House.invite(home,"Ana");
        JSONObject local=House.sync(home,ana,new JSONArray());
        House.propose(local,House.OWNER,"Leer",future,1);
        local.getJSONArray("tasks").getJSONObject(0).put("done",true);
        assertEquals(0,House.completed(local).length());
        JSONObject backup=DriveData.backup(local,"drive",java.util.UUID.randomUUID().toString(),new JSONObject());
        local=DriveData.restore(new JSONObject(backup.toString()));
        House.assign(home,House.OWNER,"Otra",future);
        JSONObject result=House.sync(home,ana,House.completed(local),House.proposals(local));
        assertEquals(2,result.getJSONArray("tasks").getJSONObject(0).getInt("id"));
        assertTrue(result.getJSONArray("tasks").getJSONObject(0).getBoolean("done"));
        assertFalse(home.getJSONArray("tasks").getJSONObject(0).getBoolean("done"));
    }

    @Test public void guestCannotForgeCompletionOrEditAnotherPersonsTask() throws Exception {
        JSONObject home=House.create("Casa","Sol");
        String ana=House.invite(home,"Ana");
        JSONObject local=House.sync(home,ana,new JSONArray());
        House.propose(local,"host","Compra",future,0);
        JSONArray sent=House.proposals(local);
        sent.getJSONObject(0).put("done",true).put("id",55);
        House.sync(home,ana,new JSONArray(),sent);
        sent.getJSONObject(0).put("title","Cambio");
        House.sync(home,ana,new JSONArray().put(1),sent);
        JSONObject task=home.getJSONArray("tasks").getJSONObject(0);
        assertEquals(1,task.getInt("id"));
        assertEquals("Compra",task.getString("title"));
        assertFalse(task.getBoolean("done"));
        HomeAccess.remove(home,"",ana);
        assertThrows(SecurityException.class,()->House.sync(home,ana,new JSONArray(),sent));
    }

    @Test public void pendingTasksStayUntilAcknowledged() throws Exception {
        JSONObject home=House.create("Casa","Sol");
        String ana=House.invite(home,"Ana");
        String channel=java.util.UUID.randomUUID().toString();
        JSONObject old=DriveData.assignments(home,ana,channel);
        JSONObject local=House.sync(home,ana,new JSONArray());
        House.propose(local,"host","Compra",future,0);
        House.propose(local,House.OWNER,"Riego",future,7);
        JSONObject replies=DriveData.replies(channel,local);
        JSONObject stale=DriveData.merge(local,old,replies,System.currentTimeMillis());
        assertEquals(2,House.proposals(stale).length());
        DriveData.receive(home,ana,channel,replies);
        DriveData.receive(home,ana,channel,replies);
        JSONObject fresh=DriveData.merge(stale,DriveData.assignments(home,ana,channel),replies,System.currentTimeMillis());
        assertEquals(2,home.getJSONArray("tasks").length());
        assertEquals(0,House.proposals(fresh).length());
        assertEquals(1,fresh.getJSONArray("tasks").length());
    }
}
