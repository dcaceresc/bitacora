package com.dccstudio.bitacora;

import android.content.*;
import android.net.Uri;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import org.json.*;

// All network operations run on SyncJob.worker. Never hold the store lock during I/O.
final class DriveSync {
    private final Context context;
    private final SharedPreferences prefs;
    private final String email;
    private final DriveApi api;

    static boolean enabled(Context c) {
        SharedPreferences p=Store.prefs(c);
        return GoogleLogin.ENABLED && !p.getString("driveAccount","").isEmpty()
                && p.getString("driveAccount","").equals(p.getString("google_email",""));
    }

    DriveSync(Context c) throws Exception {
        context=c.getApplicationContext();
        prefs=Store.prefs(context);
        email=prefs.getString("driveAccount","");
        check();
        api=new DriveApi(DriveAuth.token(context,email));
    }

    private void check() {
        if (prefs!=Store.prefs(context) || !enabled(context) || !email.equals(prefs.getString("driveAccount",""))) throw new SecurityException();
    }

    void deleteBackup(SharedPreferences target) throws Exception {
        check();
        if (!email.equalsIgnoreCase(target.getString("google_email",""))) throw new SecurityException();
        String id=target.getString("backupId","");
        if (!id.isEmpty()) api.deleteBackup(id);
    }

    private JSONObject links() throws JSONException {
        return new JSONObject(prefs.getString("driveLinks","{}"));
    }

    // Keep the last successful backup separate from current edits.
    private void backup(boolean force) throws Exception {
        check();
        JSONObject home=Store.read(context);
        if (home==null) return;
        JSONObject payload=DriveData.backup(home,prefs.getString("code",""),
                prefs.getString("channel",""),links());
        String snapshot=payload.toString();
        if (!force && snapshot.equals(prefs.getString("lastSnapshot",""))) return;
        String id=prefs.getString("backupId","");
        payload.put("saved",System.currentTimeMillis());
        if (id.isEmpty()) {
            if (!prefs.getBoolean("newHome",false) && api.backups().length()>0) throw new Conflict();
            id=api.create("bitacora-v1.json","appDataFolder",payload);
        } else {
            api.update(id,payload);
        }
        prefs.edit().putString("backupId",id).putString("lastSnapshot",snapshot)
                .putLong("backedAt",payload.getLong("saved")).apply();
    }

    static final class Conflict extends IOException {}
    static final class WrongFiles extends IOException {}

    private boolean restoreIfEmpty() throws Exception {
        if (Store.read(context)!=null) return false;
        if (prefs.getBoolean("newHome",false)) return false;
        String id=prefs.getString("backupId","");
        JSONArray backups=null;
        if (id.isEmpty()) {
            backups=api.backups();
            if (backups.length()==0) return false;
            id=backups.getJSONObject(0).getString("id");
        }
        JSONObject payload=api.get(id);
        JSONObject home=DriveData.restore(payload);
        House.refresh(home,System.currentTimeMillis());
        synchronized (Store.class) {
            check();
            if (Store.read(context)!=null) throw new Conflict();
            long saved=payload.getLong("saved");
            payload.remove("saved");
            prefs.edit().putString("backupId",id).putString("data",home.toString())
                    .putString("code",payload.getString("code")).putString("channel",payload.getString("channel"))
                    .putString("driveLinks",payload.getJSONObject("links").toString())
                    .putLong("backedAt",saved).putString("lastSnapshot",payload.toString()).apply();
            if (backups!=null) Profiles.registerBackups(context,backups);
            Reminder.refresh(context);
        }
        return true;
    }

    private void publish(String key,JSONObject link) throws Exception {
        check();
        String channel=link.getString("channel");
        JSONObject reply=api.get(link.getString("replies"));
        JSONObject tasks;
        synchronized (Store.class) {
            JSONObject home=Store.read(context);
            String before=home.toString();
            DriveData.receive(home,key,channel,reply);
            if (!before.equals(home.toString())) Store.save(context,home);
            if (!home.getJSONObject("members").has(key)) return;
            tasks=DriveData.assignments(home,key,channel);
        }
        String marker="published."+channel;
        if (!tasks.toString().equals(prefs.getString(marker,""))) {
            api.update(link.getString("tasks"),tasks);
            prefs.edit().putString(marker,tasks.toString()).apply();
        }
    }

    private JSONObject readFile(Uri uri) throws Exception {
        if (!"content".equals(uri.getScheme())) throw new WrongFiles();
        return DriveApi.read(context.getContentResolver().openInputStream(uri));
    }

    void join(Uri first,Uri second) throws Exception {
        check();
        JSONObject a=readFile(first), b=readFile(second);
        boolean ordered=DriveData.TASKS.equals(a.optString("kind"));
        JSONObject tasks=ordered?a:b, replies=ordered?b:a;
        String channel=DriveData.check(tasks,DriveData.TASKS);
        String current=prefs.getString("channel","");
        if (!current.isEmpty() && !current.equals(channel)) throw new WrongFiles();
        Uri readUri=ordered?first:second, writeUri=ordered?second:first;
        ContentResolver resolver=context.getContentResolver();
        resolver.takePersistableUriPermission(readUri,Intent.FLAG_GRANT_READ_URI_PERMISSION);
        resolver.takePersistableUriPermission(writeUri,Intent.FLAG_GRANT_READ_URI_PERMISSION |
                Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
        synchronized (Store.class) {
            check();
            JSONObject local=Store.read(context);
            String code=prefs.getString("code","");
            if (local!=null && code.isEmpty()) throw new Conflict();
            if (local!=null && !DriveData.GUEST.equals(code)) {
                JSONObject remote=tasks.getJSONObject("house");
                if (!local.getString("name").equals(remote.getString("name")) ||
                        !local.getJSONObject("members").getString(House.OWNER).equals(
                        remote.getJSONObject("members").getString(House.OWNER))) throw new WrongFiles();
            }
            JSONObject view=DriveData.merge(local,tasks,replies,System.currentTimeMillis());
            prefs.edit().putString("code",DriveData.GUEST).putString("channel",channel)
                    .putString("taskUri",readUri.toString()).putString("replyUri",writeUri.toString())
                    .putString("data",view.toString()).apply();
            Reminder.refresh(context);
        }
    }

    private void guest() throws Exception {
        String read=prefs.getString("taskUri",""), write=prefs.getString("replyUri","");
        if (read.isEmpty() || write.isEmpty()) throw new WrongFiles();
        Uri replyUri=Uri.parse(write);
        JSONObject tasks=readFile(Uri.parse(read)), replies=readFile(replyUri);
        String channel=prefs.getString("channel","");
        if (!channel.equals(DriveData.check(tasks,DriveData.TASKS))) throw new WrongFiles();
        JSONObject response;
        synchronized (Store.class) {
            check();
            JSONObject view=DriveData.merge(Store.read(context),tasks,replies,System.currentTimeMillis());
            if (!view.toString().equals(prefs.getString("data",""))) Store.save(context,view);
            response=DriveData.replies(channel,view);
        }
        if (!response.toString().equals(replies.toString())) {
            try (OutputStream out=context.getContentResolver().openOutputStream(replyUri,"wt")) {
                if (out==null) throw new IOException();
                out.write(response.toString().getBytes(StandardCharsets.UTF_8));
            }
        }
    }

    void discover() throws Exception {
        JSONArray files=api.backups();
        check();
        Profiles.registerBackups(context,files);
    }

    String sync(boolean manual) throws Exception {
        boolean restored=restoreIfEmpty();
        if (Store.read(context)==null) return "Drive conectado · Aún no hay una copia";
        backup(manual && !restored);
        Exception problem=null;
        String code=prefs.getString("code","");
        if (code.isEmpty()) {
            JSONObject all=links();
            Iterator<String> keys=all.keys();
            while (keys.hasNext()) {
                String key=keys.next();
                try {
                    JSONObject link=all.getJSONObject(key);
                    if (Store.read(context).getJSONObject("members").has(key)) {
                        publish(key,link);
                    } else {
                        // Older versions granted access to a folder and its response file.
                        // Retry revocation after an offline removal without publishing again.
                        String address=link.getString("email");
                        api.revoke(link.getString("folder"),address);
                        api.revoke(link.getString("replies"),address);
                        JSONObject remaining=links();
                        remaining.remove(key);
                        prefs.edit().putString("driveLinks",remaining.toString())
                                .remove("published."+link.getString("channel")).apply();
                    }
                } catch (Exception failure) { problem=failure; }
            }
        } else if (DriveData.GUEST.equals(code)) {
            guest();
        }
        backup(false);
        if (problem!=null) throw problem;
        return restored ? "Casa restaurada desde Drive" : "Drive al día";
    }

    static String error(Exception e) {
        if (e instanceof Conflict) return "Hay otra copia en Drive. Se conservaron ambas casas sin sobrescribirlas.";
        if (e instanceof WrongFiles || e instanceof JSONException)
            return "Selecciona juntos Tareas y Respuestas de la misma invitación en Drive.";
        if (e instanceof DriveApi.Failure) {
            int n=((DriveApi.Failure)e).status;
            if (n==403) return "Drive rechazó el acceso. Revisa la API de Drive y los permisos de la cuenta.";
            if (n==404) return "No se encontró el archivo en Drive. Comprueba la papelera y los permisos.";
            if (n==401) return "Vuelve a autorizar Google Drive.";
            return "Error de Google Drive ("+n+"). Intenta sincronizar otra vez.";
        }
        if (e instanceof SecurityException) return "Revisa la autorización de Drive y el acceso a los archivos compartidos.";
        return "Drive pendiente · Revisa internet. La copia local se conserva.";
    }
}
