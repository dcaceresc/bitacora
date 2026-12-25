package com.dccstudio.bitacora;

import org.json.JSONObject;
import org.junit.Test;
import static org.junit.Assert.*;

public class ReminderPlanTest {
    private static final long DUE = 1800000000000L, BEFORE = DUE - 300000L;

    private JSONObject task(int days) throws Exception {
        return new JSONObject().put("due", DUE).put("done",false)
                .put("start",DUE).put("days",days).put("zone","UTC");
    }

    @Test public void eachAlertFiresOnceEvenAfterRefresh() throws Exception {
        JSONObject t = task(0);
        assertEquals(new ReminderPlan(BEFORE,DUE,false,false), ReminderPlan.forTask(t,BEFORE-1,-1,-1));
        assertEquals(new ReminderPlan(DUE,DUE,true,true), ReminderPlan.forTask(t,BEFORE,-1,-1));
        assertEquals(new ReminderPlan(DUE,DUE,true,false), ReminderPlan.forTask(t,DUE-1,DUE,-1));
        assertEquals(new ReminderPlan(Long.MAX_VALUE,DUE,false,true), ReminderPlan.forTask(t,DUE,DUE,-1));
        assertFalse(ReminderPlan.forTask(t,DUE+1,DUE,DUE).notifyNow());
    }

    @Test public void lateSyncSkipsExpiredAdvanceWarning() throws Exception {
        assertEquals(new ReminderPlan(DUE,DUE,true,true), ReminderPlan.forTask(task(0),DUE-60000,-1,-1));
        assertEquals(new ReminderPlan(Long.MAX_VALUE,DUE,false,true), ReminderPlan.forTask(task(0),DUE+1,-1,-1));
    }

    @Test public void completingAfterWarningCancelsDeadline() throws Exception {
        JSONObject t = task(0);
        assertTrue(House.finish(t,DUE,0,BEFORE+1));
        assertEquals(new ReminderPlan(Long.MAX_VALUE,DUE,false,false), ReminderPlan.forTask(t,BEFORE+1,DUE,-1));
    }

    @Test public void warnForUpcomingRepetitionEvenWithPreviousOccurrenceStored() throws Exception {
        for (int days : new int[]{1,3,7}) for (boolean done : new boolean[]{false,true}) {
            JSONObject t = task(days).put("done",done);
            long next = DUE + days * 86400000L;
            assertEquals(next-300000, ReminderPlan.forTask(t,DUE,DUE,DUE).next());
            assertEquals(new ReminderPlan(next,next,true,true), ReminderPlan.forTask(t,next-300000,DUE,DUE));
            assertEquals(DUE,t.getLong("due"));
            assertFalse(ReminderPlan.forTask(t,next-1,next,DUE).notifyNow());
            assertTrue(ReminderPlan.forTask(t,next,next,DUE).notifyNow());
        }
    }

    @Test public void earlyCompletionOfNextOccurrenceSkipsBothAlerts() throws Exception {
        JSONObject t = task(1);
        long next = DUE + 86400000L;
        assertTrue(House.finish(t,next,0,next-600000));
        assertFalse(ReminderPlan.forTask(t,next-300000,DUE,DUE).notifyNow());
        assertEquals(next+86400000L-300000, ReminderPlan.forTask(t,next,DUE,DUE).next());
    }
}
