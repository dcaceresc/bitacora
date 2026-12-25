package com.dccstudio.bitacora;

import android.app.*;
import android.content.*;
import android.net.Uri;
import android.widget.*;
import java.text.DateFormat;
import java.util.*;
import org.json.*;

final class DrivePanel {
    static final int PICK=802;
    private final MainActivity activity;
    private final SharedPreferences prefs;
    private boolean running, repeat;
    private volatile boolean checked;
    private long next;
    private String status="";
    private String authEmail;
    private Uri firstFile;
    private Runnable queuedJoin;

    DrivePanel(MainActivity activity) {
        this.activity=activity;
        prefs=Store.prefs(activity);
    }

    void authorize() {
        authEmail=prefs.getString("google_email","");
        String bound=prefs.getString("driveAccount","");
        if (!bound.isEmpty() && !bound.equals(authEmail)) {
            activity.message("Usa la cuenta de Google con la que conectaste esta casa.");
            return;
        }
        if (bound.isEmpty() && !prefs.getBoolean("authorizedBefore",false) && Store.read(activity)!=null) {
            activity.confirm("Respaldar esta casa",
                    "Guardar la copia privada en "+authEmail+" y sincronizar las tareas compartidas con Drive.",
                    "Continuar",() -> DriveAuth.start(activity,authEmail));
        } else DriveAuth.start(activity,authEmail);
    }

    void granted(String email) {
        if (email==null || email.isEmpty() || !email.equals(prefs.getString("google_email",""))) return;
        String bound=prefs.getString("driveAccount","");
        if (!bound.isEmpty() && !email.equals(bound)) return;
        prefs.edit().putString("driveAccount",email).apply();
        SyncJob.schedule(activity);
        activity.driveReady();
        sync(false);
    }

    void account(LinearLayout page) {
        if (!DriveSync.enabled(activity)) {
            activity.button(page,"Activar respaldo y sincronización en Drive",true,this::authorize);
            return;
        }
        long time=prefs.getLong("backedAt",0);
        activity.label(page,time==0 ? "Drive · Sin respaldo todavía" :
                "Último respaldo · "+DateFormat.getDateTimeInstance(DateFormat.SHORT,DateFormat.SHORT)
                        .format(new Date(time)),14,activity.colors.muted);
        if (!status.isEmpty()) activity.label(page,status,14,activity.colors.muted);
        activity.button(page,"Respaldar y sincronizar ahora",true,() -> { activity.home(); sync(true); });
        activity.button(page,"Renovar permisos",false,() -> { activity.home(); authorize(); });
    }

    boolean loading() { return running; }
    String status() { return status; }

    void discover() {
        run(drive -> { drive.discover(); return ""; },ignored -> activity.chooseHome());
    }

    boolean checked() { return checked; }

    void pick() {
        firstFile=null;
        activity.confirm("Reconectar archivos anteriores",
                "Selecciona los archivos Tareas y Respuestas del hogar que ya tenías conectado.",
                "Elegir archivos",this::openFiles);
    }

    private void openFiles() {
        Intent intent=new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                .setType("*/*").putExtra(Intent.EXTRA_ALLOW_MULTIPLE,firstFile==null)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_WRITE_URI_PERMISSION|
                        Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
        activity.startActivityForResult(intent,PICK);
    }

    void result(int request,int result,Intent data) {
        if (result!=Activity.RESULT_OK || data==null) return;
        if (request==MainActivity.DRIVE_AUTH) {
            if (DriveAuth.accepted(activity,data)) granted(authEmail==null ? prefs.getString("google_email","") : authEmail);
            else activity.message("No se concedió el acceso a Drive.");
        } else if (request==PICK) {
            ClipData files=data.getClipData();
            Uri a,b;
            if (files!=null && files.getItemCount()==2) {
                a=files.getItemAt(0).getUri();
                b=files.getItemAt(1).getUri();
            } else if (data.getData()!=null) {
                if (firstFile==null) {
                    firstFile=data.getData();
                    activity.message("Ahora elige el otro archivo de la misma carpeta.");
                    openFiles();
                    return;
                }
                a=firstFile;
                b=data.getData();
            } else {
                activity.message("Selecciona los dos archivos de la invitación.");
                return;
            }
            firstFile=null;
            Runnable join=() -> run(drive -> {
                drive.join(a,b);
                return drive.sync(false);
            },null);
            if (running) queuedJoin=join;
            else join.run();
        }
    }

    void tick() {
        if (DriveSync.enabled(activity) && !running && android.os.SystemClock.elapsedRealtime()>=next)
            sync(false);
    }

    void sync(boolean manual) {
        if (!DriveSync.enabled(activity)) return;
        if (running) { repeat=true; return; }
        run(drive -> { String result=drive.sync(manual); checked=true; return result; },null);
    }

    private interface Operation { String apply(DriveSync drive) throws Exception; }
    private void run(Operation operation,java.util.function.Consumer<String> success) {
        if (running) { activity.message("Espera un momento e inténtalo otra vez."); return; }
        running=true;
        if (success!=null) status="Conectando con Drive…";
        else if (status.isEmpty()) status="Consultando Drive…";
        if (success!=null || status.startsWith("Consultando") || !checked) activity.render();
        SyncJob.worker.execute(() -> {
            try {
                if (prefs!=Store.prefs(activity)) return;
                String result=operation.apply(new DriveSync(activity));
                activity.runOnUiThread(() -> finish(success==null?result:"Lista de hogares actualizada",
                        success==null?null:() -> success.accept(result)));
            } catch (Exception failure) {
                activity.runOnUiThread(() -> finish(DriveSync.error(failure),null));
            }
        });
    }

    private void finish(String text,Runnable after) {
        running=false;
        next=android.os.SystemClock.elapsedRealtime()+20000;
        if (activity.isDestroyed() || prefs!=Store.prefs(activity) || !DriveSync.enabled(activity)) return;
        status=text;
        activity.driveUpdated();
        if (after!=null && activity.isResumedForDrive()) after.run();
        if (queuedJoin!=null) {
            Runnable join=queuedJoin;
            queuedJoin=null;
            join.run();
        } else if (repeat) { repeat=false; sync(false); }
    }
}
