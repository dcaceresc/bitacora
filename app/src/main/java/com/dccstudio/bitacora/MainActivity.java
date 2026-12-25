package com.dccstudio.bitacora;

import android.app.*;
import android.content.*;
import android.graphics.drawable.GradientDrawable;
import android.os.*;
import android.provider.Settings;
import android.text.InputFilter;
import android.view.*;
import android.widget.*;
import java.text.SimpleDateFormat;
import java.util.*;
import org.json.*;

public final class MainActivity extends Activity {
    static final int DRIVE_AUTH = 801;
    private static final int SCAN_HOME=803;
    private EditText scannedId,scannedAccess;
    private DrivePanel drive;
    Palette colors;
    private Palette.Mode mode;
    private boolean reopenSettings;
    private LinearLayout page;
    private LocalLink link;
    private String hostedAccess;
    private boolean active, busy, polling;
    private long nextRender = Long.MAX_VALUE;
    private final Runnable autoSync = new Runnable() {
        @Override public void run() {
            if (!active) return;
            if (System.currentTimeMillis() >= nextRender) render();
            if (!busy && !polling && SyncJob.wifiCode(code())) connect(code(),true);
            if (!busy) drive.tick();
            handler.postDelayed(this,8000);
        }
    };
    private boolean openJoin;
    private LinearLayout memberList;
    private TextView availability;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable stopHosting = () -> {
        if (link != null) link.close();
        link = null;
        hostedAccess=null;
    };
    private String status = "";
    private final SimpleDateFormat date = new SimpleDateFormat("EEE d MMM · HH:mm", new Locale("es","CL"));

    int dp(int n) { return Math.round(getResources().getDisplayMetrics().density * n); }

    GradientDrawable bg(int color) {
        GradientDrawable d = new GradientDrawable();
        d.setCornerRadius(dp(18));
        d.setColor(color);
        return d;
    }

    LinearLayout column() {
        LinearLayout v = new LinearLayout(this);
        v.setOrientation(LinearLayout.VERTICAL);
        v.setPadding(dp(20), dp(16), dp(20), dp(16));
        return v;
    }

    <T extends View> T add(LinearLayout parent, T v, int gap) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1,-2);
        p.topMargin = dp(gap);
        parent.addView(v,p);
        return v;
    }

    TextView label(LinearLayout parent, String s, int size, int color) {
        TextView t = add(parent, new TextView(this), 6);
        t.setText(s);
        t.setTextColor(color);
        t.setTextSize(size);
        if (size >= 19 || size == 13) t.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        return t;
    }

    Button button(LinearLayout parent, String s, boolean primary, Runnable action) {
        Button b = add(parent, new Button(this), 12);
        b.setText(s);
        b.setAllCaps(false);
        b.setMinHeight(dp(50));
        b.setBackground(bg(primary ? colors.accent : colors.tint));
        b.setTextColor(primary ? colors.onAccent : colors.accent);
        b.setOnClickListener(v -> action.run());
        return b;
    }

    EditText input(LinearLayout parent, String hint, int length) {
        EditText e = add(parent, new EditText(this), 10);
        e.setTextColor(colors.text);
        e.setHintTextColor(colors.muted);
        e.setSingleLine();
        e.setHint(hint);
        e.setFilters(new InputFilter[]{new InputFilter.LengthFilter(length)});
        return e;
    }

    private Navigation navigation;
    private LinearLayout bar;
    private ScrollView scroll;
    private boolean switching;
    private boolean signedIn() { return !Profiles.active(this).isEmpty(); }

    // Switch only after pending writes finish. No active home is exposed on the login screen.
    private void change(Runnable select, boolean requestDrive) {
        change(select,requestDrive,null);
    }

    private interface BeforeChange { void run() throws Exception; }

    private void change(Runnable select,boolean requestDrive,BeforeChange prepare) {
        if (switching) return;
        switching=true;
        handler.removeCallbacks(autoSync);
        stopHosting.run();
        screens.clear();
        memberList=null;
        availability=null;
        tab=0;
        selected=java.time.LocalDate.now();
        render();
        SyncJob.worker.execute(() -> {
            String failure;
            try {
                if (prepare!=null) prepare.run();
                synchronized (Store.class) {
                    Reminder.stop(this);
                    select.run();
                    Reminder.refresh(this);
                }
                failure=null;
            } catch (Exception e) {
                if (prepare==null) throw new IllegalStateException(e);
                failure="No se pudo quitar el hogar. Revisa la conexión y los permisos de Drive.";
            }
            final String error=failure;
            runOnUiThread(() -> {
                if (isDestroyed()) return;
                if (error!=null) message(error);
                status="";

                busy=polling=switching=false;
                drive=new DrivePanel(this);
                navigation=new Navigation(this);
                navigation.header(bar);
                scroll.scrollTo(0,0);
                render();
                if (requestDrive) drive.authorize();
                else if (active) startHome();
                if (openJoin) { openJoin=false; join(); }
                if (prepare!=null && error==null) {
                    message("Hogar retirado de tu perfil.");
                    if (Departures.pending(this)) SyncJob.worker.execute(() -> Departures.send(getApplicationContext()));
                }
            });
        });
    }

    void profile(String email,String name,android.net.Uri photo) {
        if (isDestroyed()) return;
        if (email==null) change(() -> Profiles.select(this,""),false);
        else change(() -> Profiles.google(this,email,name,photo==null?null:photo.toString()),true);
    }

    void logout() {
        if (Store.prefs(this).contains("google_email") && GoogleLogin.ENABLED) GoogleLogin.signOut(this);
        else profile(null,null,null);
    }

    void localAccounts() {
        Map<String,String> locals=Profiles.locals(this);
        List<String> choices=new ArrayList<>(locals.keySet());
        choices.add("+  Crear perfil local");
        choices("Cuentas sin conexión",choices,i -> {
            if (i<locals.size()) {
                String id=locals.get(choices.get(i));
                change(() -> Profiles.select(this,id),false);
                return;
            }
            LinearLayout body=column();
            label(body,"Este perfil y sus hogares se guardan solo en este teléfono.",15,colors.muted);
            EditText name=input(body,"Tu nombre",32);
            form("Crear perfil local",body,"Continuar",() -> {
                String user=value(name);
                if (locals.containsKey(user)) throw new IllegalArgumentException("Ya existe ese perfil.");
                change(() -> Profiles.local(this,user),false);
            });
        });
    }

    void home() { go(0); }

    void chooseHome() {
        LinearLayout body=column();
        Map<String,String> homes=Profiles.homes(this);
        homes.forEach((id,name) -> {
            SharedPreferences prefs=Profiles.home(this,id);
            boolean current=id.equals(Profiles.active(this));
            boolean guest=!prefs.getString("code","").isEmpty();
            boolean loaded=prefs.contains("data");
            boolean remote=!loaded && prefs.contains("backupId");
            LinearLayout card=add(body,column(),10);
            card.setBackground(bg(colors.surface));
            label(card,name,20,colors.text);
            String role=loaded?(guest?"Integrante":"Dueño"):(remote?"Respaldo en Drive":"Sin configurar");
            label(card,role+(current?" · Actual":""),14,colors.muted);
            button(card,current?"Ir al inicio":"Abrir hogar",false,() -> {
                if (current) home();
                else change(() -> Profiles.select(this,id),false);
            });
            // A remote-only backup must be opened first to determine the user's role.
            if (remote || (!loaded && current && homes.size()==1)) return;
            String action=guest?"Desvincularme":loaded?"Eliminar hogar":"Quitar de la lista";
            Button remove=button(card,action,false,() -> confirmRemoval(id,name,guest,loaded,action));
            remove.setTextColor(colors.warning);
        });
        if (Store.read(this)!=null)
            button(body,"+  Crear o unirme a otro hogar",true,() -> change(() -> Profiles.newHome(this),false));
        if (DriveSync.enabled(this))
            button(body,"Buscar hogares en Drive",false,() -> { go(tab); drive.discover(); });
        showScreen("Cambiar hogar",body);
    }

    private void confirmRemoval(String id,String name,boolean guest,boolean loaded,String action) {
        SharedPreferences target=Profiles.home(this,id);
        String code=target.getString("code","");
        boolean isGuest=!code.isEmpty();
        if (guest!=isGuest || loaded!=target.contains("data")) {
            message("El hogar cambió. Abre Cambiar hogar otra vez.");
            return;
        }
        String detail=!loaded?"Se quitará esta entrada vacía.":
                guest?"Saldrás de este hogar y perderás las tareas sin sincronizar. Al recibir el aviso, el dueño se hará cargo de tus tareas. Los demás integrantes conservarán su acceso.":
                "Se eliminarán este hogar, sus tareas y sus invitaciones. Los integrantes dejarán de sincronizar. Las copias que ya tengan en sus teléfonos no se borrarán a distancia.";
        if (target.contains("google_email") && loaded)
            detail+=" También se eliminará el respaldo de este hogar en tu Drive, si existe.";
        LinearLayout body=column();
        label(body,name,23,colors.text);
        label(body,detail+" Esta acción no se puede deshacer.",16,colors.muted);
        Button remove=button(body,action,false,() -> change(() -> Profiles.forget(this,id),false,() -> {
            SharedPreferences latest=Profiles.home(this,id);
            if (!code.equals(latest.getString("code","")) || loaded!=latest.contains("data")
                    || (!loaded && latest.contains("backupId"))) throw new SecurityException();
            if (latest.contains("backupId")) new DriveSync(this).deleteBackup(latest);
            if (guest) Departures.enqueue(this,id,latest);
        }));
        remove.setTextColor(colors.warning);
        button(body,"Cancelar",false,this::back);
        showScreen(guest?"Salir del hogar":"Confirmar eliminación",body);
    }

    private void exactAlarmSettings() {
        if (Build.VERSION.SDK_INT < 31) return;
        try {
            startActivity(new Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
                    android.net.Uri.parse("package:" + getPackageName())));
        } catch (ActivityNotFoundException e) {
            message("En Ajustes de Android, busca Alarmas y recordatorios y activa Bitácora.");
        }
    }

    void settings() {
        LinearLayout body=column();
        label(body,"Apariencia",19,colors.text);
        RadioGroup options=add(body,new RadioGroup(this),6);
        for (String title:new String[]{"Usar tema del sistema","Claro","Oscuro"}) radio(options,title);
        options.check(options.getChildAt(mode.ordinal()).getId());
        options.setOnCheckedChangeListener((group,id) -> {
            if (id==View.NO_ID) return;
            Palette.Mode next=Palette.Mode.values()[group.indexOfChild(group.findViewById(id))];
            if (next==mode) return;
            getSharedPreferences("appearance",MODE_PRIVATE).edit().putString("mode",next.name()).apply();
            reopenSettings=true;
            recreate();
        });
        label(body,"Cuenta y avisos",19,colors.text).setPadding(0,dp(14),0,0);
        label(body,"Avisos con vibración 5 minutos antes y al vencer cada tarea pendiente.",15,colors.muted);
        Reminder.enabled(this);
        button(body,"Sonido y vibración",false,() -> startActivity(
                new Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS)
                        .putExtra(Settings.EXTRA_APP_PACKAGE,getPackageName())
                        .putExtra(Settings.EXTRA_CHANNEL_ID,Reminder.CHANNEL)));
        if (Build.VERSION.SDK_INT >= 31)
            button(body,"Alarmas y recordatorios",false,this::exactAlarmSettings);
        if (Store.prefs(this).contains("google_email")) drive.account(body);
        else label(body,"Perfil local · Los datos quedan en este teléfono.",15,colors.muted);
        button(body,"Notificaciones",false,() -> startActivity(
                new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                        .putExtra(Settings.EXTRA_APP_PACKAGE,getPackageName())));
        if (Store.read(this)!=null) {
            if (code().isEmpty()) button(body,"Reconectar hogar",false,() -> { home(); host(); });
            else if (SyncJob.wifiCode(code())) button(body,"Sincronizar ahora",false,() -> { home(); sync(code()); });
        }
        showScreen("Configuración",body);
    }

    private final Deque<LinearLayout> screens=new ArrayDeque<>();
    private LinearLayout bottom;
    private int tab;
    private java.time.LocalDate selected=java.time.LocalDate.now();
    private Agenda agenda;

    private void hideKeyboard() {
        getSystemService(android.view.inputmethod.InputMethodManager.class)
                .hideSoftInputFromWindow(scroll.getWindowToken(),0);
    }

    void go(int destination) {
        hideKeyboard();
        screens.clear();
        tab=destination;
        render();
        scroll.scrollTo(0,0);
    }

    private void back() {
        if (!screens.isEmpty()) {
            hideKeyboard();
            screens.pop();
            render();
            scroll.scrollTo(0,0);
        } else if (tab!=0) home();
        else finishAfterTransition();
    }

    @Override public void onBackPressed() { back(); }

    private boolean menuOpen() {
        return !screens.isEmpty() && Boolean.TRUE.equals(screens.peek().getTag());
    }

    void toggleMenu() {
        if (menuOpen()) back();
        else navigation.open();
    }

    void showScreen(String title,LinearLayout body) {
        hideKeyboard();
        LinearLayout screen=column();
        if (menuOpen()) screens.pop();
        screen.setTag(title.isEmpty());
        if (!title.isEmpty()) label(screen,title,27,colors.text);
        body.setPadding(0,dp(8),0,dp(12));
        screen.addView(body,-1,-2);
        screens.push(screen);
        render();
        scroll.scrollTo(0,0);
    }

    void confirm(String title,String text,String ok,Runnable action) {
        LinearLayout body=column();
        label(body,text,16,colors.muted);
        button(body,ok,true,() -> { go(tab); action.run(); });
        showScreen(title,body);
    }

    private void choices(String title,List<String> names,java.util.function.IntConsumer action) {
        LinearLayout body=column();
        for (int i=0;i<names.size();i++) {
            int index=i;
            button(body,names.get(i),false,() -> action.accept(index));
        }
        showScreen(title,body);
    }

    private JSONObject ownerHome() throws JSONException {
        synchronized (Store.class) {
            JSONObject home=Store.read(this);
            if (home==null || !code().isEmpty()) throw new SecurityException();
            if (!home.has("homeId") || !home.has("access")) {
                HomeAccess.ensure(home);
                Store.save(this,home);
            }
            return home;
        }
    }

    void household() {
        JSONObject h=Store.read(this);
        if (h==null) { home(); return; }
        LinearLayout body=column();
        label(body,h.optString("name"),23,colors.text);
        if (code().isEmpty()) {
            memberList=add(body,new LinearLayout(this),4);
            memberList.setOrientation(LinearLayout.VERTICAL);
            updateMembers(h);
        } else label(body,"Eres integrante de este hogar.",16,colors.muted);
        button(body,"Invitar / Unirse",true,this::invitations);
        showScreen("Mi hogar",body);
    }

    private void updateMembers(JSONObject h) {
        if (memberList==null || h==null || !code().isEmpty()) return;
        memberList.removeAllViews();
        JSONObject members=h.optJSONObject("members");
        label(memberList,members.optString(House.OWNER)+" · Dueño",17,colors.accent);
        members.keys().forEachRemaining(key -> {
            if (House.OWNER.equals(key)) return;
            String name=members.optString(key);
            button(memberList,"Quitar a "+name,false,() -> confirm("Quitar integrante",
                    name+" perderá el acceso. Sus tareas pasarán a ti y cambiará el código del hogar.",
                    "Quitar integrante",() -> removeMember(key)));
        });
    }

    private void removeMember(String key) {
        try {
            synchronized (Store.class) {
                JSONObject h=ownerHome();
                HomeAccess.remove(h,code(),key);
                Store.save(this,h);
            }
            host();
            drive.sync(false);
            household();
            message("Integrante eliminado. El código de acceso cambió.");
        } catch (JSONException | SecurityException e) { message("No se pudo quitar al integrante."); }
    }

    void invitations() {
        JSONObject h=Store.read(this);
        if (h==null) {
            if (DriveSync.enabled(this) && !drive.checked() && !Store.prefs(this).getBoolean("newHome",false)) {
                message("Espera a que termine la consulta de Drive.");
                return;
            }
            join();
            return;
        }
        LinearLayout body=column();
        label(body,h.optString("name"),23,colors.text);
        if (code().isEmpty()) {
            try { h=ownerHome(); }
            catch (JSONException e) { message("No se pudo preparar el hogar."); return; }
            if (link==null) host();
            label(body,"ID del hogar",15,colors.muted);
            label(body,HomeAccess.display(h.optString("homeId")),24,colors.accent).setTextIsSelectable(true);
            label(body,"Código de acceso",15,colors.muted);
            label(body,HomeAccess.display(h.optString("access")),20,colors.text).setTextIsSelectable(true);
            showQr(body,h.optString("homeId"),h.optString("access"));
            label(body,"Comparte ambos datos en privado. Mantén Bitácora abierta y los dos teléfonos en la misma red.",15,colors.muted);
            availability=label(body,status,14,colors.muted);
            button(body,"Ver integrantes",false,this::household);
        } else label(body,"Solo el dueño puede dar acceso al hogar.",16,colors.muted);
        button(body,"Unirme a otro hogar",true,() -> {
            if (switching || busy) return;
            openJoin=true;
            change(() -> Profiles.newHome(this),false);
        });
        showScreen("Invitar / Unirse",body);
    }

    private void showQr(LinearLayout body,String id,String access) {
        try {
            int size=dp(220);
            com.google.zxing.common.BitMatrix matrix=new HomeQr(id,access).encode(size);
            int[] pixels=new int[size*size];
            for (int y=0;y<size;y++) for (int x=0;x<size;x++)
                pixels[y*size+x]=matrix.get(x,y)?android.graphics.Color.BLACK:android.graphics.Color.WHITE;
            ImageView image=add(body,new ImageView(this),12);
            image.setImageBitmap(android.graphics.Bitmap.createBitmap(pixels,size,size,android.graphics.Bitmap.Config.ARGB_8888));
            image.setAdjustViewBounds(true);
            image.setMaxHeight(size);
            image.setContentDescription("QR de acceso al hogar");
            label(body,"En el otro teléfono, pulsa Unirme a un hogar y luego Escanear QR.",15,colors.muted);
        } catch (com.google.zxing.WriterException | IllegalArgumentException e) {
            label(body,"QR no disponible. Usa los datos de arriba.",15,colors.muted);
        }
    }

    void driveGranted(String email) { drive.granted(email); }
    void driveReady() {
        handler.removeCallbacks(autoSync);
        if (active) handler.postDelayed(autoSync,8000);
    }
    boolean isResumedForDrive() { return active && !switching; }

    void driveUpdated() {
        if (switching) return;
        render();
        if (active && Store.read(this)!=null) {
            askNotifications();
            if (code().isEmpty()) {
                if (link==null) host();
                else refreshHostedAccess();
            }
        }
    }

    @Override protected void onActivityResult(int request,int result,Intent data) {
        super.onActivityResult(request,result,data);
        if (request==SCAN_HOME) {
            if (result==RESULT_OK && data!=null && signedIn() && Store.read(this)==null) {
                if (scannedId==null || !scannedId.isAttachedToWindow()) join();
                scannedId.setText(HomeAccess.display(data.getStringExtra("id")));
                scannedAccess.setText(data.getStringExtra("access"));
                message("QR leído. Pulsa Unirme para confirmar.");
            }
            return;
        }
        drive.result(request,result,data);
    }

    void message(String s) { Toast.makeText(this,s,Toast.LENGTH_LONG).show(); }
    private String code() { return Store.prefs(this).getString("code",""); }

    @Override protected void onCreate(Bundle state) {
        mode=Palette.Mode.valueOf(getSharedPreferences("appearance",MODE_PRIVATE).getString("mode","SYSTEM"));
        int nightMask=getResources().getConfiguration().uiMode & android.content.res.Configuration.UI_MODE_NIGHT_MASK;
        colors=new Palette(mode,nightMask==android.content.res.Configuration.UI_MODE_NIGHT_YES);
        if (colors.dark) setTheme(android.R.style.Theme_Material_NoActionBar);
        super.onCreate(state);
        getWindow().setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(colors.canvas));
        View decor=getWindow().getDecorView();
        int icons=View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
        int flags=decor.getSystemUiVisibility();
        decor.setSystemUiVisibility(colors.dark ? flags & ~icons : flags | icons);
        getWindow().setStatusBarColor(colors.canvas);
        getWindow().setNavigationBarColor(colors.surface);
        drive = new DrivePanel(this);
        navigation=new Navigation(this);
        LinearLayout root=new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setFitsSystemWindows(true);
        root.setBackgroundColor(colors.canvas);
        if (Build.VERSION.SDK_INT>=29) root.setForceDarkAllowed(false);
        bar=new LinearLayout(this);
        navigation.header(bar);
        root.addView(bar,-1,-2);
        scroll=new ScrollView(this);
        page=column();
        scroll.addView(page);
        root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        bottom=new LinearLayout(this);
        root.addView(bottom,-1,-2);
        agenda=new Agenda(this);
        if (state!=null) {
            tab=state.getInt("tab",0);
            selected=java.time.LocalDate.ofEpochDay(state.getLong("day",selected.toEpochDay()));
        }
        setContentView(root);
        if (state!=null && state.getBoolean("settings") && signedIn()) settings();
        if (Build.VERSION.SDK_INT>=33) getOnBackInvokedDispatcher().registerOnBackInvokedCallback(
                android.window.OnBackInvokedDispatcher.PRIORITY_DEFAULT,this::back);
    }

    @Override protected void onSaveInstanceState(Bundle state) {
        state.putBoolean("settings",reopenSettings);
        state.putInt("tab",tab);
        state.putLong("day",selected.toEpochDay());
        super.onSaveInstanceState(state);
    }

    @Override protected void onStart() {
        super.onStart();
        handler.removeCallbacks(stopHosting);
        active = true;
        if (!switching) startHome();
    }

    private void startHome() {
        handler.removeCallbacks(autoSync);
        if (!signedIn() || (Store.prefs(this).contains("google_email") && !DriveSync.enabled(this))) {
            render();
            return;
        }
        drive.tick();
        handler.postDelayed(autoSync,8000);
        render();
        if (Store.read(this) != null) {
            if (code().isEmpty()) {
                if (link == null) host();
            } else if (SyncJob.wifiCode(code())) {
                SyncJob.schedule(this);
                sync(code());
            }
        }
    }

    @Override protected void onResume() {
        super.onResume();
        Reminder.refresh(this);
        if (Store.read(this) != null) render();
    }

    @Override protected void onStop() {
        active = false;
        handler.removeCallbacks(autoSync);
        stopHosting.run();
        super.onStop();
    }

    @Override protected void onDestroy() {
        handler.removeCallbacks(stopHosting);
        screens.clear();
        memberList=null;
        availability=null;
        tab=0;
        selected=java.time.LocalDate.now();
        stopHosting.run();
        super.onDestroy();
    }

    private boolean refreshHostedAccess() {
        JSONObject h=Store.read(this);
        if (h==null || Objects.equals(hostedAccess,h.optString("access"))) return false;
        if (availability!=null && availability.isAttachedToWindow()) home();
        updateMembers(h);
        host();
        message("Un integrante salió del hogar. El código de acceso cambió.");
        return true;
    }

    private void host() {
        if (!active || !code().isEmpty() || Store.read(this)==null) return;
        try { hostedAccess=ownerHome().getString("access"); }
        catch (JSONException e) { message("No se pudo preparar el hogar."); return; }
        if (link != null) link.close();
        LocalLink current = new LocalLink();
        link = current;
        status = "Conectando a la red local…";
        if (availability!=null) availability.setText(status);
        render();
        new Thread(() -> {
            try {
                current.serve(getApplicationContext(), () -> runOnUiThread(() -> {
                    if (link != current) return;
                    if (refreshHostedAccess()) {
                        drive.sync(false);
                        return;
                    }
                    status = "Hogar disponible en la red local.";
                    if (availability!=null) availability.setText(status);
                    updateMembers(Store.read(this));
                    render();
                }));
            } catch (Exception e) {
                runOnUiThread(() -> {
                    if (link != current) return;
                    status = e instanceof java.net.NoRouteToHostException
                            ? Invitation.error(e) : "No se pudo abrir la casa en la red (" +
                            e.getClass().getSimpleName() + "). Pulsa Reconectar hogar.";
                    link = null;
                    if (availability!=null) availability.setText(status);
                    render();
                });
            }
        }).start();
    }

    private void sync(String invitation) {
        if (SyncJob.wifiCode(invitation) && invitation.equals(code())) connect(invitation,false);
    }

    private void connect(String invitation, boolean automatic) {
        if (busy) return;
        if (automatic) polling = true;
        else {
            busy = true;
            status = "Sincronizando…";
            render();
        }
        SyncJob.worker.execute(() -> {
            try {
                boolean changed = SyncJob.pull(getApplicationContext(),invitation);
                SyncJob.schedule(getApplicationContext());
                runOnUiThread(() -> {
                    if (isDestroyed()) return;
                    if (automatic) polling = false;
                    else busy = false;
                    if (automatic && (busy || (!changed && status.startsWith("Actualización automática")))) return;
                    if (Store.prefs(this).getBoolean("removed",false)) {
                        screens.clear();
                        home();
                        return;
                    }
                    status = "Actualización automática · "+date.format(new Date());
                    render();
                    if (active && !automatic) askNotifications();
                });
            } catch (Exception e) {
                runOnUiThread(() -> {
                    if (isDestroyed()) return;
                    if (automatic) {
                        polling = false;
                        if (busy || !status.startsWith("Actualización automática")) return;
                        status = "Sin conexión · Reintentando automáticamente";
                    } else {
                        busy = false;
                        status = Invitation.error(e);
                    }
                    render();
                });
            }
        });
    }

    private void askNotifications() {
        if (Build.VERSION.SDK_INT >= 33 && !Reminder.enabled(this) &&
                !Store.prefs(this).getBoolean("asked",false)) {
            Store.prefs(this).edit().putBoolean("asked",true).apply();
            requestPermissions(new String[]{android.Manifest.permission.POST_NOTIFICATIONS},1);
        }
    }

    @Override public void onRequestPermissionsResult(int id, String[] permissions, int[] results) {
        super.onRequestPermissionsResult(id, permissions, results);
        Reminder.refresh(this);
        render();
    }

    interface Action { void run() throws JSONException; }

    void form(String title, LinearLayout body, String ok, Action action) {
        button(body,ok,true,() -> {
            LinearLayout current=screens.peek();
            try {
                synchronized (Store.class) { action.run(); }
                if (screens.peek()==current) go(tab);
            } catch (IllegalArgumentException e) { message(e.getMessage()); }
            catch (JSONException e) { message("No se pudo guardar el cambio."); }
        });
        showScreen(title,body);
    }

    private String value(EditText field) {
        String s = field.getText().toString().trim();
        if (s.isEmpty()) throw new IllegalArgumentException("Completa todos los campos.");
        return s;
    }

    private void create() {
        LinearLayout body = column();
        EditText home = input(body,"Nombre de la casa",40);
        EditText name = input(body,"Tu nombre",32);
        name.setText(Profiles.name(this));
        form("Crear casa",body,"Crear",() -> {
            JSONObject created=House.create(value(home),value(name));
            Store.prefs(this).edit().remove("removed").apply();
            Store.save(this,created);
            host();
            drive.sync(false);
            askNotifications();
        });
    }

    private void join() {
        LinearLayout body=column();
        label(body,"Pide ambos datos al dueño. Deben estar en la misma red con Bitácora abierta.",16,colors.muted);
        button(body,"Escanear QR",false,() -> startActivityForResult(new Intent(this,ScanActivity.class),SCAN_HOME));
        EditText homeId=input(body,"ID del hogar",20);
        EditText secret=input(body,"Código de acceso",36);
        scannedId=homeId;
        scannedAccess=secret;
        homeId.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS);
        secret.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD);
        TextView feedback=label(body,"",15,colors.muted);
        Map<String,String> attempts=new HashMap<>();
        button(body,"Unirme",true,() -> {
            if (busy || switching || Store.read(this)!=null) return;
            String id,access;
            try {
                id=HomeAccess.normalize(value(homeId),8);
                access=HomeAccess.normalize(value(secret),16);
            } catch (IllegalArgumentException e) { message(e.getMessage()); return; }
            String member=attempts.computeIfAbsent(id,k -> UUID.randomUUID().toString());
            String name=Profiles.name(this);
            busy=true;
            hideKeyboard();
            feedback.setText("Buscando hogar…");
            SyncJob.worker.execute(() -> {
                try {
                    SyncJob.join(getApplicationContext(),id,access,name,member);
                    runOnUiThread(() -> {
                        busy=false;
                        if (switching || isDestroyed()) return;
                        status="Hogar conectado";
                        home();
                        askNotifications();
                        drive.sync(false);
                    });
                } catch (Exception e) {
                    runOnUiThread(() -> {
                        busy=false;
                        feedback.setText(Invitation.error(e));
                        render();
                    });
                }
            });
        });
        showScreen("Unirme a un hogar",body);
    }

    void reassign(JSONObject task) {
        JSONObject house=Store.read(this);
        if (house==null || !house.has("directory")) return;
        String owner=house.optJSONObject("directory").optString("host","el dueño");
        confirm("El responsable ya no está en el hogar",
                "Puedes enviar «"+task.optString("title")+"» a "+owner+".","Asignar a "+owner,() -> {
            synchronized (Store.class) {
                try {
                    JSONObject h=Store.read(this);
                    if (h==null || code().isEmpty() || !h.has("outgoing")) return;
                    JSONArray outgoing=h.getJSONArray("outgoing");
                    for (int i=0;i<outgoing.length();i++) {
                        JSONObject t=outgoing.getJSONObject(i);
                        if (task.optString("request").equals(t.optString("request"))) t.put("key","host");
                    }
                    Store.save(this,h);
                    render();
                    drive.sync(false);
                } catch (JSONException e) { message("No se pudo reasignar la tarea."); }
            }
        });
    }

    void assign(JSONObject members,JSONObject original,java.time.LocalDate day) {
        LinearLayout body=column();
        label(body,"Tarea",14,colors.muted);
        EditText title=input(body,"¿Qué hay que hacer?",140);
        if (original!=null) title.setText(original.optString("title"));
        List<String> keys=new ArrayList<>();
        RadioGroup people=new RadioGroup(this);
        if (original==null) {
            label(body,"Responsable",14,colors.muted);
            add(body,people,4);
            members.keys().forEachRemaining(key -> {
                keys.add(key);
                radio(people,members.optString(key)+(House.OWNER.equals(key)?" (yo)":"host".equals(key)?" (dueño)":""));
            });
            people.check(people.getChildAt(0).getId());
        } else {
            label(body,"Responsable · "+members.optString(original.optString("key")),15,colors.muted);
        }

        java.time.ZoneId zone=java.time.ZoneId.systemDefault();
        java.time.LocalDateTime initial=original==null ?
                (day.equals(java.time.LocalDate.now()) ? java.time.LocalDateTime.now().plusHours(1) : day.atTime(9,0))
                : java.time.Instant.ofEpochMilli(original.optLong("due")).atZone(zone).toLocalDateTime();
        java.time.LocalDate[] chosen={initial.toLocalDate()};
        java.time.format.DateTimeFormatter format=java.time.format.DateTimeFormatter.ofPattern(
                "EEE d MMM yyyy",new Locale("es","CL"));
        TextView dateLabel=label(body,"Fecha del aviso",14,colors.muted);
        Button dateButton=button(body,format.format(chosen[0]),false,() -> {});
        CalendarView picker=add(body,new CalendarView(this),6);
        picker.setFirstDayOfWeek(Calendar.MONDAY);
        picker.setDate(initial.atZone(zone).toInstant().toEpochMilli());
        picker.setVisibility(View.GONE);
        dateButton.setOnClickListener(v -> picker.setVisibility(picker.getVisibility()==View.VISIBLE?View.GONE:View.VISIBLE));
        label(body,"Hora del aviso · 24 horas",14,colors.muted);
        LinearLayout time=add(body,new LinearLayout(this),4);
        EditText hour=timePart(time,"Hora",initial.getHour());
        TextView colon=new TextView(this);
        colon.setText(":");
        colon.setTextSize(21);
        time.addView(colon);
        EditText minute=timePart(time,"Minutos",initial.getMinute());
        label(body,"Repetición",14,colors.muted);
        RadioGroup repeat=add(body,new RadioGroup(this),4);
        for(String option:new String[]{"No se repite","Todos los días","Cada semana","Cada X días"})
            radio(repeat,option);
        RadioGroup weekdays=add(body,new RadioGroup(this),4);
        weekdays.setPadding(dp(16),0,0,0);
        for (java.time.DayOfWeek weekday:java.time.DayOfWeek.values())
            radio(weekdays,Schedule.weekdayLabel(weekday));
        weekdays.check(weekdays.getChildAt(chosen[0].getDayOfWeek().getValue()-1).getId());
        TextView preview=label(body,"",15,colors.accent);
        EditText interval=input(body,"Número de días (1 a 3650)",4);
        interval.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
        int days=original==null?0:original.optInt("days");
        int position=days==0?0:days==1?1:days==7?2:3;
        if (position==3) interval.setText(String.valueOf(days));
        java.util.function.Supplier<java.time.LocalDateTime> scheduledTime=() -> {
            java.time.LocalTime clock=java.time.LocalTime.of(number(hour,0,23,"Hora entre 00 y 23."),
                    number(minute,0,59,"Minutos entre 00 y 59."));
            java.time.LocalDateTime requested=chosen[0].atTime(clock);
            if (repeat.getCheckedRadioButtonId()!=repeat.getChildAt(2).getId()) return requested;
            int index=weekdays.indexOfChild(weekdays.findViewById(weekdays.getCheckedRadioButtonId()));
            java.time.DayOfWeek weekday=java.time.DayOfWeek.of(index+1);
            // A title-only edit must preserve the current completion and series anchor.
            if (days==7 && requested.equals(initial.withSecond(0).withNano(0)) && weekday==initial.getDayOfWeek())
                return requested;
            return Schedule.weeklyStart(chosen[0],clock,weekday,java.time.LocalDateTime.now(zone));
        };
        Runnable updatePreview=() -> {
            if (weekdays.getVisibility()!=View.VISIBLE) return;
            try {
                preview.setText("Fecha programada · "+format.format(scheduledTime.get()));
            } catch (IllegalArgumentException invalid) {
                preview.setText("Revisa la hora del aviso.");
            }
        };
        android.text.TextWatcher clockWatcher=new android.text.TextWatcher() {
            public void beforeTextChanged(CharSequence s,int start,int count,int after) {}
            public void onTextChanged(CharSequence s,int start,int before,int count) {}
            public void afterTextChanged(android.text.Editable s) { updatePreview.run(); }
        };
        hour.addTextChangedListener(clockWatcher);
        minute.addTextChangedListener(clockWatcher);
        picker.setOnDateChangeListener((v,y,m,d) -> {
            chosen[0]=java.time.LocalDate.of(y,m+1,d);
            dateButton.setText(format.format(chosen[0]));
            picker.setVisibility(View.GONE);
            updatePreview.run();
        });
        weekdays.setOnCheckedChangeListener((group,id) -> updatePreview.run());
        repeat.setOnCheckedChangeListener((group,id) -> {
            boolean weekly=id==repeat.getChildAt(2).getId();
            dateLabel.setText(weekly?"Repetir a partir de":"Fecha del aviso");
            weekdays.setVisibility(weekly?View.VISIBLE:View.GONE);
            preview.setVisibility(weekly?View.VISIBLE:View.GONE);
            interval.setVisibility(id==repeat.getChildAt(3).getId()?View.VISIBLE:View.GONE);
            updatePreview.run();
        });
        repeat.check(repeat.getChildAt(position).getId());
        if (days>0) label(body,"Los cambios de fecha o frecuencia se aplican a toda la serie.",14,colors.muted);
        form(original==null?"Nueva tarea":"Editar tarea",body,original==null?"Asignar":"Guardar cambios",() -> {
            int every=switch(repeat.indexOfChild(repeat.findViewById(repeat.getCheckedRadioButtonId()))) {
                case 1 -> 1;
                case 2 -> 7;
                case 3 -> number(interval,1,3650,"Indica entre 1 y 3650 días.");
                default -> 0;
            };
            java.time.LocalDateTime localTime=scheduledTime.get();
            if (zone.getRules().getValidOffsets(localTime).isEmpty())
                throw new IllegalArgumentException("Esa hora no existe por el cambio de horario.");
            long due=localTime.atZone(zone).toInstant().toEpochMilli();
            JSONObject h=Store.read(this);
            if (original==null) {
                String key=keys.get(people.indexOfChild(people.findViewById(people.getCheckedRadioButtonId())));
                if (h==null) throw new IllegalArgumentException("El hogar ya no está disponible.");
                if (code().isEmpty()) House.assign(h,key,value(title),due,every);
                else {
                    House.propose(h,key,value(title),due,every);
                    message("Tarea guardada. Se enviará al sincronizar con el dueño.");
                }
            } else {
                int id=original.getInt("id");
                JSONObject current=h.getJSONArray("tasks").getJSONObject(id-1);
                if (current.optInt("revision")!=original.optInt("revision") ||
                        current.optLong("due")!=original.optLong("due"))
                    throw new IllegalArgumentException("La tarea cambió. Vuelve a abrirla.");
                if (initial.withSecond(0).withNano(0).equals(localTime)) due=original.getLong("due");
                House.edit(h,id,value(title),due,every);
            }
            Store.save(this,h);
            if (tab==2) selected=localTime.toLocalDate();
            if (tab==0 && !localTime.toLocalDate().equals(java.time.LocalDate.now())) {
                selected=localTime.toLocalDate();
                tab=2;
            }
            if (SyncJob.wifiCode(code()) && !polling) connect(code(),true);
            drive.sync(false);
        });
    }

    private void radio(RadioGroup group,String text) {
        RadioButton option=new RadioButton(this);
        option.setId(View.generateViewId());
        option.setText(text);
        option.setTextColor(colors.text);
        option.setMinHeight(dp(46));
        group.addView(option);
    }

    private EditText timePart(LinearLayout row,String description,int value) {
        EditText field=new EditText(this);
        field.setTextColor(colors.text);
        field.setContentDescription(description);
        field.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
        field.setFilters(new InputFilter[]{new InputFilter.LengthFilter(2)});
        field.setText(String.format(Locale.ROOT,"%02d",value));
        field.setSelectAllOnFocus(true);
        field.setGravity(Gravity.CENTER);
        row.addView(field,new LinearLayout.LayoutParams(0,-2,1));
        return field;
    }

    private int number(EditText field,int min,int max,String error) {
        try {
            int parsed=Integer.parseInt(field.getText().toString());
            if (parsed>=min && parsed<=max) return parsed;
        } catch (NumberFormatException ignored) {}
        throw new IllegalArgumentException(error);
    }

    void complete(int id,long due,int revision) {
        if (busy) return;
        synchronized (Store.class) {
            try {
                JSONObject h = Store.read(this);
                JSONArray tasks = h.getJSONArray("tasks");
                for (int i = 0; i < tasks.length(); i++) {
                    JSONObject t = tasks.getJSONObject(i);
                    if (t.getInt("id")==id && House.OWNER.equals(t.getString("key")))
                        House.finish(t,due,revision,System.currentTimeMillis());
                }
                Store.save(this,h);
            } catch (JSONException e) { message("No se pudo completar la tarea."); }
        }
        if (SyncJob.wifiCode(code())) sync(code());
        else render();
        drive.sync(false);
    }

    void selectDay(java.time.LocalDate day) {
        selected=day;
        render();
    }

    void render() {
        if (!screens.isEmpty() && !switching && page.getChildCount()==1 && page.getChildAt(0)==screens.peek()) return;
        nextRender = Long.MAX_VALUE;
        page.removeAllViews();
        boolean showMenu=!switching && signedIn() &&
                (!Store.prefs(this).contains("google_email") || DriveSync.enabled(this));
        bar.setVisibility(showMenu ? View.VISIBLE : View.GONE);
        navigation.menuState(menuOpen());
        bottom.setVisibility(View.GONE);
        if (!screens.isEmpty() && !switching) {
            page.setPadding(0,0,0,0);
            page.addView(screens.peek(),-1,-2);
            if (showMenu && Store.read(this)!=null) navigation.tabs(bottom,-1);
            return;
        }
        page.setPadding(dp(20),dp(12),dp(20),dp(24));
        if (switching) {
            label(page,"Preparando tu perfil…",18,colors.muted);
            return;
        }
        if (!signedIn()) {
            navigation.welcome(page);
            return;
        }
        boolean cloud=DriveSync.enabled(this);
        if (Store.prefs(this).contains("google_email") && !cloud) {
            label(page,"Bitácora",34,colors.accent);
            label(page,"Conecta tu Google Drive",25,colors.text);
            label(page,"Recupera tu hogar y tus tareas con "+Store.prefs(this).getString("google_email","")+".",16,colors.muted);
            if (GoogleLogin.ENABLED) button(page,"Dar permiso a Drive",true,drive::authorize);
            else label(page,"Instala la versión con Google para acceder a este perfil.",16,colors.muted);
            button(page,"Cerrar sesión",false,this::logout);
            return;
        }
        JSONObject h = Store.read(this);
        if (h == null) {
            if (cloud && !drive.checked() && !Store.prefs(this).getBoolean("newHome",false)) {
                label(page,"Buscando tu hogar",25,colors.text);
                label(page,drive.status(),16,colors.muted);
                if (drive.loading()) add(page,new ProgressBar(this),24);
                else button(page,"Reintentar",true,() -> drive.sync(false));
                return;
            }
            label(page,"Hola, "+Profiles.name(this),30,colors.text);
            if (Store.prefs(this).getBoolean("removed",false))
                label(page,"El dueño quitó tu acceso al hogar.",17,colors.warning);
            label(page,"Crea tu hogar o únete con un ID y un código de acceso.",17,colors.muted);
            if (!busy) {
                button(page,"Crear hogar",true,this::create);
                button(page,"Unirme a un hogar",false,this::join);
            }
            label(page,cloud?drive.status():status,15,colors.muted);
            return;
        }
        navigation.tabs(bottom,tab);
        String info=cloud ? drive.status() : status;
        if (cloud && !status.isEmpty() && !DriveData.GUEST.equals(code())) info=status+"\n"+info;
        if (cloud && DriveData.GUEST.equals(code()) && !Store.prefs(this).contains("taskUri"))
            button(page,"Reconectar archivos de Drive",true,drive::pick);
        if (!Reminder.enabled(this)) button(page,"Activar notificaciones",false,() -> startActivity(
                new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                        .putExtra(Settings.EXTRA_APP_PACKAGE,getPackageName())));
        else if (!Reminder.exact(this))
            button(page,"Permitir avisos puntuales",false,this::exactAlarmSettings);
        nextRender=agenda.show(page,h,tab,selected,code().isEmpty(),info,busy);
    }
}
