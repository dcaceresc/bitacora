package com.dccstudio.bitacora;

import java.util.UUID;
import org.json.*;
import org.junit.*;
import static org.junit.Assert.*;

public class HomeAccessTest {
    private JSONObject home;
    private String id,access;
    private final String ana=UUID.randomUUID().toString();
    private final String leo=UUID.randomUUID().toString();

    @Before public void create() throws Exception {
        home=House.create("Casa","Sol");
        id=home.getString("homeId");
        access=home.getString("access");
    }

    @Test public void migrationAndBackupKeepCredentials() throws Exception {
        home.remove("homeId");
        home.remove("access");
        HomeAccess.ensure(home);
        JSONObject copy=DriveData.restore(new JSONObject(DriveData.backup(home,"","",new JSONObject()).toString()));
        HomeAccess.ensure(copy);
        assertEquals(home.getString("homeId"),copy.getString("homeId"));
        assertEquals(home.getString("access"),copy.getString("access"));
        assertEquals(id,HomeAccess.normalize(HomeAccess.display(id),8));
        assertEquals(access,HomeAccess.normalize(HomeAccess.display(access),16));
        assertThrows(IllegalArgumentException.class,()->HomeAccess.normalize("123",8));
    }

    @Test public void discoveryBindsCertificateToHomeAndCode() throws Exception {
        String proof=HomeAccess.proof(id,access,"cert1");
        assertNotEquals(proof,HomeAccess.proof(id,access,"cert2"));
        assertNotEquals(proof,HomeAccess.proof(id,"otro","cert1"));
        assertNotEquals(proof,HomeAccess.proof("otro",access,"cert1"));
        assertEquals(proof,HomeAccess.proof(id,access,"cert1"));
    }

    @Test public void invalidRequestsCannotAddMembers() throws Exception {
        assertThrows(SecurityException.class,()->HomeAccess.join(home,"otro",access,"Ana",ana));
        assertThrows(SecurityException.class,()->HomeAccess.join(home,id,"otro","Ana",ana));
        assertThrows(IllegalArgumentException.class,()->HomeAccess.join(home,id,access,"Ana",House.OWNER));
        assertEquals(1,home.getJSONObject("members").length());
    }

    @Test public void onlyOwnerCanRemoveAndOldAccessStopsWorking() throws Exception {
        JSONObject guest=HomeAccess.join(home,id,access,"Ana",ana);
        HomeAccess.join(home,id,access,"Leo",leo);
        assertEquals(id,guest.getString("homeId"));
        assertFalse(guest.has("access"));
        assertThrows(SecurityException.class,()->HomeAccess.remove(guest,"",leo));
        assertThrows(SecurityException.class,()->HomeAccess.remove(home,ana,leo));
        assertThrows(SecurityException.class,()->HomeAccess.remove(home,"",House.OWNER));
        long due=System.currentTimeMillis()+3600000;
        House.assign(home,ana,"Paseo",due,7);
        House.assign(home,leo,"Limpieza",due);
        HomeAccess.remove(home,"",ana);
        assertNotEquals(access,home.getString("access"));
        assertEquals(id,home.getString("homeId"));
        assertThrows(SecurityException.class,()->HomeAccess.join(home,id,access,"Ana",ana));
        assertThrows(SecurityException.class,()->House.sync(home,ana,new JSONArray().put(1)));
        assertEquals(House.OWNER,home.getJSONArray("tasks").getJSONObject(0).getString("key"));
        DriveData.validate(home,false);
        JSONObject other=House.sync(home,leo,new JSONArray().put(2));
        assertEquals(1,other.getJSONArray("tasks").length());
        assertTrue(other.getJSONArray("tasks").getJSONObject(0).getBoolean("done"));
    }

    @Test public void sameNameNeverGivesAccessToSomeoneElsesTasks() throws Exception {
        HomeAccess.join(home,id,access,"Ana",ana);
        House.assign(home,ana,"Privada",System.currentTimeMillis()+60000);
        JSONObject guest=HomeAccess.join(home,id,access,"Ana",leo);
        assertEquals(0,guest.getJSONArray("tasks").length());
        assertEquals("Ana (2)",guest.getJSONObject("members").getString(House.OWNER));
        assertEquals(1,HomeAccess.join(home,id,access,"Ana",ana).getJSONArray("tasks").length());
        assertEquals(3,home.getJSONObject("members").length());
    }

    @Test public void leavingOnlyRemovesTheCurrentGuest() throws Exception {
        JSONObject guest=HomeAccess.join(home,id,access,"Ana",ana);
        assertEquals("Sol",House.recipients(guest).getString("host"));
        HomeAccess.join(home,id,access,"Leo",leo);
        House.assign(home,ana,"Riego",System.currentTimeMillis()+3600000);
        assertThrows(SecurityException.class,()->HomeAccess.leave(home,House.OWNER));
        HomeAccess.leave(home,ana);
        assertFalse(home.getJSONObject("members").has(ana));
        assertTrue(home.getJSONObject("members").has(leo));
        assertEquals("Sol",home.getJSONObject("members").getString(House.OWNER));
        assertEquals(House.OWNER,home.getJSONArray("tasks").getJSONObject(0).getString("key"));
        assertNotEquals(access,home.getString("access"));
        assertThrows(SecurityException.class,()->House.sync(home,ana,new JSONArray()));
    }
}
