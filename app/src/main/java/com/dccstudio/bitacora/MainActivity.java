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
    private static final int INK = 0xff192e2a, GREEN = 0xff006956, MUTED = 0xff536860;
    private static final int PALE = 0xffdceee5, WHITE = 0xffffffff;
    private LinearLayout page;
    private LocalLink link;
    private boolean active, busy, polling;
    private long nextRender = Long.MAX_VALUE;
    private final Runnable autoSync = new Runnable() {
        @Override public void run() {
            if (!active) return;
            if (System.currentTimeMillis() >= nextRender) render();
            if (!busy && !polling && SyncJob.wifiCode(code())) connect(code(),true);
            handler.postDelayed(this,8000);
        }
    };
    private final Handler handler = new Handler(Looper.getMainLooper());
    private String status = "";
    private final SimpleDateFormat date = new SimpleDateFormat("EEE d MMM · HH:mm", new Locale("es","CL"));

    private int dp(int n) { return Math.round(getResources().getDisplayMetrics().density * n); }

    private GradientDrawable bg(int color) {
        GradientDrawable d = new GradientDrawable();
        d.setCornerRadius(dp(18));
        d.setColor(color);
        return d;
    }

    private LinearLayout column() {
        LinearLayout v = new LinearLayout(this);
        v.setOrientation(LinearLayout.VERTICAL);
        v.setPadding(dp(20), dp(16), dp(20), dp(16));
        return v;
    }

    private <T extends View> T add(LinearLayout parent, T v, int gap) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1,-2);
        p.topMargin = dp(gap);
        parent.addView(v,p);
        return v;
    }

    private TextView label(LinearLayout parent, String s, int size, int color) {
        TextView t = add(parent, new TextView(this), 6);
        t.setText(s);
        t.setTextColor(color);
        t.setTextSize(size);
        if (size >= 19 || size == 13) t.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        return t;
    }

    private Button button(LinearLayout parent, String s, boolean primary, Runnable action) {
        Button b = add(parent, new Button(this), 12);
        b.setText(s);
        b.setAllCaps(false);
        b.setMinHeight(dp(50));
        b.setBackground(bg(primary ? GREEN : PALE));
        b.setTextColor(primary ? WHITE : GREEN);
        b.setOnClickListener(v -> action.run());
        return b;
    }

    private EditText input(LinearLayout parent, String hint, int length) {
        EditText e = add(parent, new EditText(this), 10);
        e.setSingleLine();
        e.setHint(hint);
        e.setFilters(new InputFilter[]{new InputFilter.LengthFilter(length)});
        return e;
    }

    private void message(String s) { Toast.makeText(this,s,Toast.LENGTH_LONG).show(); }
    private String code() { return Store.prefs(this).getString("code",""); }

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        ScrollView scroll = new ScrollView(this);
        scroll.setFitsSystemWindows(true);
        page = column();
        scroll.addView(page);
        setContentView(scroll);
    }

    @Override protected void onStart() {
        super.onStart();
        active = true;
        handler.postDelayed(autoSync,8000);
        render();
        if (Store.read(this) != null) {
            if (code().isEmpty()) host();
            else sync(code());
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
        if (link != null) link.close();
        link = null;
        super.onStop();
    }

    private void host() {
        try { ownerHome(); } catch (JSONException e) { message("Revisa el hogar."); return; }
        if (link != null) link.close();
        LocalLink current = new LocalLink();
        link = current;
        status = "Conectando a la red local…";
        render();
        new Thread(() -> {
            try {
                current.serve(getApplicationContext(), () -> runOnUiThread(() -> {
                    if (link != current) return;
                    status = "Casa disponible en Wi-Fi · Mantén Bitácora abierta para sincronizar.";
                    render();
                }));
            } catch (Exception e) {
                runOnUiThread(() -> {
                    if (link != current) return;
                    status = "Casa sin conexión. Revisa la red Wi-Fi y vuelve a intentar.";
                    link = null;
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
                        render();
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

    private interface Action { void run() throws JSONException; }

    private void form(String title, LinearLayout body, String ok, Action action) {
        AlertDialog dialog = new AlertDialog.Builder(this).setTitle(title).setView(body)
                .setNegativeButton("Cancelar",null).setPositiveButton(ok,null).show();
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            try {
                synchronized (Store.class) { action.run(); }
                dialog.dismiss();
            } catch (IllegalArgumentException e) { message(e.getMessage()); }
            catch (JSONException e) { message("No se pudo guardar el cambio."); }
        });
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
        form("Crear casa",body,"Crear",() -> {
            Store.save(this,House.create(value(home),value(name)));
            host();
            askNotifications();
        });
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

    private void join() {
        LinearLayout body=column();
        label(body,"Pide ambos datos al dueño. Deben estar en la misma red con Bitácora abierta.",16,MUTED);
        EditText homeId=input(body,"ID del hogar",20);
        EditText secret=input(body,"Código de acceso",36);
        homeId.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS);
        secret.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD);
        EditText person=input(body,"Tu nombre",32);
        Map<String,String> attempts=new HashMap<>();
        form("Unirme a un hogar",body,"Unirme",() -> {
            String id,access;
            try {
                id=HomeAccess.normalize(value(homeId),8);
                access=HomeAccess.normalize(value(secret),16);
            } catch (IllegalArgumentException e) { message(e.getMessage()); return; }
            String member=attempts.computeIfAbsent(id,k -> UUID.randomUUID().toString());
            String name=value(person);
            busy=true;
            SyncJob.worker.execute(() -> {
                try {
                    SyncJob.join(getApplicationContext(),id,access,name,member);
                    runOnUiThread(() -> {
                        busy=false;
                        if (isDestroyed()) return;
                        status="Hogar conectado";
                        render();
                        askNotifications();
                    });
                } catch (Exception e) {
                    runOnUiThread(() -> {
                        busy=false;
                        message(Invitation.error(e));
                        render();
                    });
                }
            });
        });
    }

    private void assign(JSONObject members) {
        LinearLayout body = column();
        EditText title = input(body,"¿Qué hay que hacer?",140);
        List<String> keys = new ArrayList<>(), names = new ArrayList<>();
        members.keys().forEachRemaining(k -> {
            keys.add(k);
            names.add(members.optString(k)+(House.OWNER.equals(k) ? " (yo)" : ""));
        });
        Spinner people = add(body,new Spinner(this),12);
        people.setMinimumHeight(dp(48));
        people.setAdapter(new ArrayAdapter<>(this,android.R.layout.simple_spinner_dropdown_item,names));
        Calendar when = Calendar.getInstance();
        when.add(Calendar.HOUR_OF_DAY,1);
        when.set(Calendar.SECOND,0);
        when.set(Calendar.MILLISECOND,0);
        label(body,"Recordar el",14,MUTED);
        Button picker = button(body,date.format(when.getTime()),false,() -> {});
        picker.setOnClickListener(v -> new DatePickerDialog(this,(d,y,m,day) ->
            new TimePickerDialog(this,(clock,h,min) -> {
                when.set(y,m,day,h,min);
                picker.setText(date.format(when.getTime()));
            },when.get(Calendar.HOUR_OF_DAY),when.get(Calendar.MINUTE),true).show(),
            when.get(Calendar.YEAR),when.get(Calendar.MONTH),when.get(Calendar.DAY_OF_MONTH)).show());
        form("Nueva tarea",body,"Asignar",() -> {
            JSONObject h = Store.read(this);
            House.assign(h,keys.get(people.getSelectedItemPosition()),value(title),when.getTimeInMillis());
            Store.save(this,h);
            render();
        });
    }

    private void complete(int id) {
        if (busy) return;
        synchronized (Store.class) {
            try {
                JSONObject h = Store.read(this);
                JSONArray tasks = h.getJSONArray("tasks");
                for (int i = 0; i < tasks.length(); i++) {
                    JSONObject t = tasks.getJSONObject(i);
                    if (t.getInt("id") == id && House.OWNER.equals(t.getString("key")))
                        t.put("done",true);
                }
                Store.save(this,h);
            } catch (JSONException e) { message("No se pudo completar la tarea."); }
        }
        if (code().isEmpty()) render();
        else sync(code());
    }

    private void render() {
        page.removeAllViews();
        label(page,"BITÁCORA",13,GREEN).setLetterSpacing(0.18f);
        JSONObject h = Store.read(this);
        if (h == null) {
            label(page,"Tu casa, en equipo",32,INK);
            label(page,"Reparte las tareas y recibe un aviso cuando sea hora de hacerlas.",18,MUTED);
            if (!busy) {
                button(page,"Crear una casa",true,this::create);
                button(page,"Unirme a un hogar",false,this::join);
            }
            label(page,status,15,MUTED);
            return;
        }
        boolean owner = code().isEmpty();
        JSONObject members = h.optJSONObject("members");
        label(page,h.optString("name"),32,INK);
        label(page,members.optString(House.OWNER)+(owner ? " · Dueño" : " · Integrante"),16,MUTED);
        label(page,status,14,MUTED);
        if (!Reminder.enabled(this)) {
            button(page,"Activar notificaciones",false,() -> startActivity(
                    new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                            .putExtra(Settings.EXTRA_APP_PACKAGE,getPackageName())));
        }
        if (owner) {
            button(page,"+   Asignar tarea",true,() -> assign(members));
            button(page,"Reconectar Wi-Fi",false,this::host);
        } else if (!busy) {
            button(page,"Sincronizar ahora",true,() -> sync(code()));
        }

        JSONArray tasks = h.optJSONArray("tasks");
        List<JSONObject> sorted = new ArrayList<>();
        int pending = 0;
        for (int i=0;i<tasks.length();i++) {
            JSONObject t = tasks.optJSONObject(i);
            sorted.add(t);
            if (!t.optBoolean("done")) pending++;
        }
        sorted.sort(Comparator.comparing((JSONObject t) -> t.optBoolean("done"))
                .thenComparingLong(t -> t.optLong("due")));
        if (owner) {
            label(page,"ID del hogar · "+HomeAccess.display(h.optString("homeId")),16,GREEN);
            label(page,"Código de acceso · "+HomeAccess.display(h.optString("access")),16,GREEN);
        }

        label(page,"Pendientes · "+pending,21,INK).setPadding(0,dp(18),0,0);
        if (pending == 0) label(page,"Todo al día",16,MUTED);
        int i = 0;
        for (JSONObject t : sorted) {
            if (i++ == pending) label(page,"Hechas · "+(sorted.size()-pending),21,INK)
                    .setPadding(0,dp(18),0,0);
            LinearLayout card = add(page,column(),12);
            card.setBackground(bg(WHITE));
            String key = t.optString("key");
            boolean done = t.optBoolean("done");
            long due = t.optLong("due");
            boolean late = !done && due <= System.currentTimeMillis();
            label(card,members.optString(key),13,GREEN);
            label(card,t.optString("title"),19,done ? MUTED : INK);
            label(card,(done ? "Hecha · " : late ? "Vencida · " : "")+date.format(new Date(due)),
                    15,late ? 0xffa23c20 : MUTED);
            if (!busy && !done && House.OWNER.equals(key))
                button(card,"Marcar como hecha",false,() -> complete(t.optInt("id")));
        }
    }
}
