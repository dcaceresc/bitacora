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
}
