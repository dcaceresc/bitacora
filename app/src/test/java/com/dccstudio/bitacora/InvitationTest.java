package com.dccstudio.bitacora;

import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;
import javax.net.ssl.SSLHandshakeException;
import java.net.SocketTimeoutException;
import static org.junit.Assert.*;

public class InvitationTest {
    private static final String PIN = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopq";

    @Test public void copiedInviteAndReissueKeepAssignedTasks() throws Exception {
        JSONObject home = House.create("Casa", "Dueño");
        String id = House.invite(home, "Ana");
        House.assign(home, id, "Regar", System.currentTimeMillis()+60000);
        String pasted = "\u200e192.168.1.2 |" + PIN + "\n| " + id + "\u00a0";
        Invitation old = new Invitation(Invitation.clean(pasted));
        Invitation updated = new Invitation("192.168.1.3|" + PIN.replace('A','Z') + "|" + id);
        assertEquals(old.member, updated.member);
        assertNotEquals(old.pin, updated.pin);
        assertEquals("192.168.1.3", updated.host);
        assertEquals(1, House.sync(home, updated.member, new JSONArray()).getJSONArray("tasks").length());
    }

    @Test public void rejectsIncompleteCodes() {
        assertThrows(IllegalArgumentException.class, () -> new Invitation("192.168.0.2|" + PIN));
        assertThrows(IllegalArgumentException.class, () -> new Invitation("192.168.0.2|" + PIN + "|owner"));
    }

    @Test public void handshakeAndTimeoutShowDifferentInstructions() {
        String handshake = Invitation.error(new SSLHandshakeException("private"));
        assertFalse(handshake.contains("private"));
        assertNotEquals(handshake, Invitation.error(new SocketTimeoutException()));
    }
}
