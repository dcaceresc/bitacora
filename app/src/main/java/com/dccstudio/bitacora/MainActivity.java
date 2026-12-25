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

    Palette colors=new Palette(Palette.Mode.SYSTEM,false);
    private int tab;
    private java.time.LocalDate selected=java.time.LocalDate.now();
    private final Agenda agenda=new Agenda(this);
    void go(int page) { tab=page; render(); }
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

    void confirm(String title,String text,String ok,Runnable action) {
        LinearLayout body=column();
        label(body,text,16,colors.muted);
        button(body,ok,true,() -> { go(tab); action.run(); });
        new AlertDialog.Builder(this).setTitle(title).setView(body).show();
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
            render();
            if (SyncJob.wifiCode(code()) && !polling) connect(code(),true);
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
    }

    void selectDay(java.time.LocalDate day) {
        selected=day;
        render();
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
            button(page,"Reconectar Wi-Fi",false,this::host);
        } else if (!busy) {
            button(page,"Sincronizar ahora",true,() -> sync(code()));
        }

        if (owner) {
            label(page,"ID del hogar · "+HomeAccess.display(h.optString("homeId")),16,GREEN);
            label(page,"Código de acceso · "+HomeAccess.display(h.optString("access")),16,GREEN);
        }

        LinearLayout tabs=add(page,new LinearLayout(this),8);
        for (String title:new String[]{"Home","Tareas","Calendario"}) {
            int index=tabs.getChildCount();
            button(tabs,title,tab==index,() -> go(index)).setLayoutParams(new LinearLayout.LayoutParams(0,-2,1));
        }
        nextRender=agenda.show(page,h,tab,selected,owner,status,busy);
    }
}
