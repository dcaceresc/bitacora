package com.dccstudio.bitacora;

import android.app.*;
import android.content.*;
import org.json.*;

public final class Reminder extends BroadcastReceiver {
    private static final String CHANNEL = "tasks";

    @Override public void onReceive(Context context, Intent intent) { refresh(context); }

    static boolean enabled(Context c) {
        NotificationManager nm = c.getSystemService(NotificationManager.class);
        nm.createNotificationChannel(new NotificationChannel(CHANNEL, "Tareas de la casa",
                NotificationManager.IMPORTANCE_HIGH));
        return nm.areNotificationsEnabled() &&
                nm.getNotificationChannel(CHANNEL).getImportance() != NotificationManager.IMPORTANCE_NONE;
    }

    static void refresh(Context c) {
        synchronized (Store.class) {
            try { schedule(c); } catch (JSONException e) { throw new IllegalStateException(e); }
        }
    }

    private static void schedule(Context c) throws JSONException {
        JSONObject house = Store.read(c);
        if (house == null) return;
        AlarmManager alarms = c.getSystemService(AlarmManager.class);
        NotificationManager nm = c.getSystemService(NotificationManager.class);
        PendingIntent wake = PendingIntent.getBroadcast(c, 0, new Intent(c, Reminder.class),
                PendingIntent.FLAG_IMMUTABLE);
        long now = System.currentTimeMillis(), next = Long.MAX_VALUE;
        boolean allowed = enabled(c);
        JSONArray tasks = house.getJSONArray("tasks");
        for (int i = 0; i < tasks.length(); i++) {
            JSONObject t = tasks.getJSONObject(i);
            if (!House.OWNER.equals(t.getString("key"))) continue;
            int id = t.getInt("id");
            if (t.getBoolean("done")) {
                nm.cancel(id);
                continue;
            }
            String marker = "shown."+id;
            if (Store.prefs(c).getBoolean(marker, false)) continue;
            long due = t.getLong("due");
            if (due > now) {
                next = Math.min(next, due);
            } else if (allowed) {
                PendingIntent open = PendingIntent.getActivity(c, 0, new Intent(c, MainActivity.class)
                        .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP), PendingIntent.FLAG_IMMUTABLE);
                nm.notify(id, new Notification.Builder(c, CHANNEL).setSmallIcon(R.drawable.check)
                        .setContentTitle(house.getString("name")).setContentText(t.getString("title"))
                        .setStyle(new Notification.BigTextStyle().bigText(t.getString("title")))
                        .setContentIntent(open).setAutoCancel(true).build());
                Store.prefs(c).edit().putBoolean(marker, true).apply();
            }
        }
        if (next == Long.MAX_VALUE) alarms.cancel(wake);
        else alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next, wake);
    }
}
