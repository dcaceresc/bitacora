package com.dccstudio.bitacora;

import org.json.JSONException;
import org.json.JSONObject;

record ReminderPlan(long next, long occurrence, boolean early, boolean notifyNow) {
    static final long LEAD = 5 * 60_000L;
    static final long NEVER = Long.MAX_VALUE;

    static ReminderPlan forTask(JSONObject task, long now, long warned, long notified)
            throws JSONException {
        long following = House.advance(task, now);
        long due = task.getLong("due");
        boolean pending = !task.getBoolean("done");
        // Before the next deadline the stored occurrence can still be yesterday's.
        long upcoming = pending && due > now ? due : following;
        if (upcoming != NEVER && now >= upcoming - LEAD) {
            return new ReminderPlan(upcoming, upcoming, true, warned != upcoming);
        }
        long next = upcoming == NEVER ? NEVER : upcoming - LEAD;
        return new ReminderPlan(next, due, false, pending && due <= now && notified != due);
    }
}
