package com.dccstudio.bitacora;

import org.json.*;
import java.util.UUID;
import org.junit.*;
import static org.junit.Assert.*;

public class DriveDataTest {
    private JSONObject house, tasks, replies;
    private final String channel=UUID.randomUUID().toString();
    private String member;
    private final long now=System.currentTimeMillis();

    @Before public void setup() throws Exception {
        house=House.create("Casa","Sol");
        member=House.invite(house,"Ana");
        House.assign(house,House.OWNER,"Privada",now+120000);
        House.assign(house,member,"Riego",now+60000,7);
        tasks=DriveData.assignments(house,member,channel);
        replies=DriveData.replies(channel,tasks.getJSONObject("house"));
    }

    @Test public void shareOnlyOneMembersTasks() throws Exception {
        assertFalse(tasks.toString().contains(member));
        assertFalse(tasks.toString().contains("Privada"));
        assertEquals("Sol",House.recipients(tasks.getJSONObject("house")).getString("host"));
        assertFalse(tasks.getJSONObject("house").has("access"));
        assertEquals(1,tasks.getJSONObject("house").getJSONArray("tasks").length());
        replies.getJSONArray("done").put(1).put(2);
        DriveData.receive(house,member,channel,replies);
        assertEquals(0,House.completed(house).length());
    }

    @Test public void restoreOwnerBackupIncludingMembership() throws Exception {
        JSONObject links=new JSONObject().put(member,new JSONObject().put("channel",channel));
        JSONObject packet=DriveData.backup(house,"","",links);
        JSONObject restored=DriveData.restore(new JSONObject(packet.toString()));
        assertEquals("Ana",restored.getJSONObject("members").getString(member));
        assertEquals(2,restored.getJSONArray("tasks").length());
        assertEquals(7,restored.getJSONArray("tasks").getJSONObject(1).getInt("days"));
        assertThrows(JSONException.class,()->DriveData.restore(packet.put("bitacora",99)));
    }

    @Test public void offlineEditsSurviveStaleCopyAndReachOwner() throws Exception {
        JSONObject guest=DriveData.merge(null,new JSONObject(tasks.toString()),replies,now);
        guest.getJSONArray("tasks").getJSONObject(0).put("done",true);
        House.assign(house,member,"Compras",now+180000);
        guest=DriveData.merge(guest,DriveData.assignments(house,member,channel),replies,now);
        guest=DriveData.merge(guest,tasks,replies,now);
        assertEquals(2,guest.getJSONArray("tasks").length());
        JSONObject reply=DriveData.replies(channel,guest);
        DriveData.receive(house,member,channel,reply);
        assertTrue(house.getJSONArray("tasks").getJSONObject(1).getBoolean("done"));
        House.refresh(house,now+9L*86400000);
        DriveData.receive(house,member,channel,reply);
        assertFalse(house.getJSONArray("tasks").getJSONObject(1).getBoolean("done"));
    }

    @Test public void rejectMismatchedFilesAndInvalidBackup() throws Exception {
        replies.put("channel",UUID.randomUUID().toString());
        assertThrows(JSONException.class,()->DriveData.merge(null,tasks,replies,now));
        assertThrows(JSONException.class,()->DriveData.receive(house,member,channel,replies));
        assertThrows(JSONException.class,()->DriveData.backup(house,"drive",channel,new JSONObject()));
    }

    @Test public void guestRestoresOnlyTheirData() throws Exception {
        JSONObject packet=DriveData.backup(tasks.getJSONObject("house"),"drive",channel,new JSONObject());
        JSONObject guest=DriveData.restore(new JSONObject(packet.toString()));
        assertEquals(1,guest.getJSONArray("tasks").length());
        assertEquals("Ana",guest.getJSONObject("members").getString(House.OWNER));
    }

    @Test public void driveDepartureRequiresTheMembersChannel() throws Exception {
        JSONObject leave=DriveData.document(channel,DriveData.REPLIES).put("leave",true);
        assertThrows(JSONException.class,()->DriveData.receive(house,member,UUID.randomUUID().toString(),leave));
        assertTrue(house.getJSONObject("members").has(member));
        DriveData.receive(house,member,channel,leave);
        assertFalse(house.getJSONObject("members").has(member));
        assertTrue(house.getJSONObject("members").has(House.OWNER));
    }
}
