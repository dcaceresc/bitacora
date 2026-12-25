package com.dccstudio.bitacora;

import android.app.*;
import android.content.*;
import android.os.Build;
import android.text.format.DateFormat;
import java.util.Date;
import org.json.*;

public final class Reminder extends BroadcastReceiver {
    static final String CHANNEL = "task_reminders";

    static boolean exact(Context c) {
        return Build.VERSION.SDK_INT < 31 || c.getSystemService(AlarmManager.class).canScheduleExactAlarms();
    }

    @Override public void onReceive(Context context, Intent intent) { refresh(context); }

    static boolean enabled(Context c) {
        NotificationManager nm = c.getSystemService(NotificationManager.class);
        if (nm.getNotificationChannel(CHANNEL) == null) {
            NotificationChannel old = nm.getNotificationChannel("tasks");
            int importance = old == null ? NotificationManager.IMPORTANCE_HIGH : old.getImportance();
            NotificationChannel channel = new NotificationChannel(CHANNEL, "Avisos de tareas", importance);
            channel.setVibrationPattern(new long[]{0, 300, 150, 300});
            channel.enableVibration(true);
            nm.createNotificationChannel(channel);
        }
        return nm.areNotificationsEnabled() &&
                nm.getNotificationChannel(CHANNEL).getImportance() != NotificationManager.IMPORTANCE_NONE;
    }

    static void stop(Context c) {
        c.getSystemService(NotificationManager.class).cancelAll();
        c.getSystemService(AlarmManager.class).cancel(PendingIntent.getBroadcast(c,0,
                new Intent(c,Reminder.class),PendingIntent.FLAG_IMMUTABLE));
    }

    static void refresh(Context c) {
        synchronized (Store.class) {
            try { schedule(c); } catch (JSONException e) { throw new IllegalStateException(e); }
        }
    }

    private static void schedule(Context c) throws JSONException {
        JSONObject house = Store.read(c);
        if (house == null) { stop(c); return; }
        AlarmManager alarms = c.getSystemService(AlarmManager.class);
        NotificationManager nm = c.getSystemService(NotificationManager.class);
        PendingIntent wake = PendingIntent.getBroadcast(c, 0, new Intent(c, Reminder.class),
                PendingIntent.FLAG_IMMUTABLE);
        long now = System.currentTimeMillis(), next = Long.MAX_VALUE;
        boolean allowed = enabled(c);
        SharedPreferences prefs = Store.prefs(c);
        JSONArray tasks = house.getJSONArray("tasks");
        for (int i = 0; i < tasks.length(); i++) {
            JSONObject t = tasks.getJSONObject(i);
            if (!House.OWNER.equals(t.getString("key"))) continue;
            int id = t.getInt("id");
            // A guest creation changes from a temporary ID to the owner's ID after sync.
            if (t.has("request") && !t.has("creator")) id=t.optString("request").hashCode() | Integer.MIN_VALUE;
            String earlyKey = "warned."+id, dueKey = "notified."+id;
            long warned = prefs.getLong(earlyKey, -1);
            long notified = prefs.getLong(dueKey, -1);
            if (t.optInt("days") == 0 && t.optInt("revision") == 0 && prefs.getBoolean("shown."+id,false))
                notified = t.getLong("due");
            ReminderPlan plan = ReminderPlan.forTask(t, now, warned, notified);
            next = Math.min(next, plan.next());
            if (!plan.early() && (t.getBoolean("done") || t.getLong("due") > now)) {
                if (warned != -1 || notified != -1) nm.cancel(id);
                if (warned != -1) prefs.edit().remove(earlyKey).apply();
            }
            if (!allowed || !plan.notifyNow()) continue;

            String time = DateFormat.getTimeFormat(c).format(new Date(plan.occurrence()));
            String text = (plan.early() ? "Vence a las " : "Venció a las ") + time + " · " + house.getString("name");
            PendingIntent open = PendingIntent.getActivity(c, 0, new Intent(c, MainActivity.class)
                    .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP), PendingIntent.FLAG_IMMUTABLE);
            nm.notify(id, new Notification.Builder(c, CHANNEL).setSmallIcon(R.drawable.check)
                    .setContentTitle(t.getString("title")).setContentText(text)
                    .setStyle(new Notification.BigTextStyle().bigText(text))
                    .setCategory(Notification.CATEGORY_REMINDER).setOnlyAlertOnce(false)
                    .setContentIntent(open).setAutoCancel(true).build());
            prefs.edit().putLong(plan.early() ? earlyKey : dueKey, plan.occurrence()).apply();
        }
        if (next == Long.MAX_VALUE) {
            alarms.cancel(wake);
            return;
        }
        if (exact(c)) {
            try {
                alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next, wake);
                return;
            } catch (SecurityException revoked) {
                // Access can change between the permission check and scheduling.
            }
        }
        alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next, wake);
    }
}
