package com.dccstudio.bitacora;

import android.app.job.*;
import android.content.*;
import org.json.*;
import java.util.concurrent.*;

public final class SyncJob extends JobService {
    static final ExecutorService worker = Executors.newSingleThreadExecutor();
    private static final int ID = 421;
    private Future<?> pending;

    static void schedule(Context c) {
        JobScheduler scheduler = c.getSystemService(JobScheduler.class);
        if (scheduler.getPendingJob(ID) != null) return;
        scheduler.schedule(new JobInfo.Builder(ID, new ComponentName(c,SyncJob.class))
                .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                .setPeriodic(15 * 60_000L).setPersisted(true).build());
    }

    static void join(Context c,String id,String access,String name,String member) throws Exception {
        SharedPreferences prefs=Store.prefs(c);
        if (Store.read(c)!=null) throw new IllegalStateException();
        LocalLink.wifi(c);
        Invitation invite=new HomeDiscovery(c,id).find(id,access,member,null);
        JSONObject view=LocalLink.fetch(c,invite,new JSONObject().put("homeId",id).put("access",access)
                .put("key",member).put("name",name));
        DriveData.validate(view,true);
        if (!id.equals(view.getString("homeId"))) throw new SecurityException();
        synchronized (Store.class) {
            if (prefs!=Store.prefs(c) || Store.read(c)!=null) throw new IllegalStateException();
            prefs.edit().remove("removed").putString("code",invite.encoded()).putString("data",view.toString()).apply();
            Reminder.refresh(c);
            schedule(c);
        }
    }

    // Serialize foreground and background requests, and never overwrite an offline edit.
    static boolean pull(Context c, String invitation) throws Exception {
        SharedPreferences prefs = Store.prefs(c);
        if (!invitation.equals(prefs.getString("code",""))) return false;
        String previous = prefs.getString("data",null);
        JSONObject local = Store.read(c);
        JSONArray done = local == null ? new JSONArray() : House.completed(local);
        Invitation target=new Invitation(invitation);
        String id=local==null?"":local.optString("homeId");
        JSONObject request=new JSONObject().put("key",target.member).put("done",done);
        if (local!=null) request.put("creates",House.proposals(local));
        if (!id.isEmpty()) request.put("homeId",id);
        JSONObject result;
        try {
            result=LocalLink.fetch(c,target,request);
        } catch (java.io.IOException offline) {
            if (id.isEmpty() || offline instanceof java.net.NoRouteToHostException) throw offline;
            target=new HomeDiscovery(c,id).find(id,null,target.member,target.pin);
            result=LocalLink.fetch(c,target,request);
            invitation=target.encoded();
        }
        if (result.optBoolean("removed") && !id.isEmpty() && id.equals(result.optString("homeId"))) {
            synchronized (Store.class) {
                if (prefs!=Store.prefs(c) || !target.member.equals(new Invitation(prefs.getString("code","")).member))
                    throw new SecurityException();
                SharedPreferences.Editor cleared=prefs.edit().remove("data").remove("code").remove("backupId")
                        .remove("lastSnapshot").remove("remoteName").remove("backedAt").remove("channel");
                for (String key:prefs.getAll().keySet())
                    if (key.startsWith("warned.") || key.startsWith("notified.") || key.startsWith("shown."))
                        cleared.remove(key);
                cleared.putBoolean("newHome",true).putBoolean("removed",true).apply();
                Reminder.stop(c);
            }
            return true;
        }
        DriveData.validate(result,true);
        if (!id.isEmpty() && !id.equals(result.optString("homeId"))) throw new SecurityException();
        House.keepPending(local,result);
        House.refresh(result,System.currentTimeMillis());
        String data = result.toString();
        synchronized (Store.class) {
            if (!java.util.Objects.equals(previous,prefs.getString("data",null)))
                throw new IllegalStateException("Cambio local pendiente");
            if (data.equals(previous) && invitation.equals(prefs.getString("code",""))) return false;
            prefs.edit().putString("code",invitation).putString("data",data).apply();
            Reminder.refresh(c);
            return true;
        }
    }

    static boolean wifiCode(String value) {
        return !value.isEmpty() && !DriveData.GUEST.equals(value);
    }

    @Override public boolean onStartJob(JobParameters params) {
        String code = Store.prefs(this).getString("code","");
        if (!wifiCode(code) && !DriveSync.enabled(this) && !Departures.pending(this)) return false;
        pending = worker.submit(() -> {
            try {
                if (wifiCode(code) && code.equals(Store.prefs(this).getString("code",""))) pull(this,code);
            } catch (Exception unavailable) { /* Retry on the next local sync. */ }
            try {
                if (DriveSync.enabled(this)) new DriveSync(this).sync(false);
            } catch (Exception unavailable) { /* Foreground sync reports authorization errors. */ }
            Departures.send(this);
            if (!Thread.currentThread().isInterrupted()) jobFinished(params,false);
        });
        return true;
    }

    @Override public boolean onStopJob(JobParameters params) {
        if (pending != null) pending.cancel(true);
        return false;
    }
}
