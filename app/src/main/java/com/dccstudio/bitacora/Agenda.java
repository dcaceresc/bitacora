package com.dccstudio.bitacora;

import android.graphics.Typeface;
import android.view.*;
import android.widget.*;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;
import org.json.*;


final class Agenda {
    private final MainActivity app;
    private static final Locale ES=new Locale("es","CL");
    private static final DateTimeFormatter MONTH=DateTimeFormatter.ofPattern("MMMM yyyy",ES);
    private static final DateTimeFormatter DAY=DateTimeFormatter.ofPattern("EEEE d 'de' MMMM",ES);
    private static final DateTimeFormatter HOUR=DateTimeFormatter.ofPattern("HH:mm",ES);
    private static final DateTimeFormatter DATE=DateTimeFormatter.ofPattern("d MMM yyyy · HH:mm",ES);

    Agenda(MainActivity app) { this.app=app; }
    private int dp(int n) { return app.dp(n); }
    private String capital(String s) { return s.substring(0,1).toUpperCase(ES)+s.substring(1); }

    long show(LinearLayout page, JSONObject house,int tab,LocalDate selected,boolean owner,String info,boolean busy) {
        ZoneId zone=ZoneId.systemDefault();
        LocalDate today=LocalDate.now(zone);
        long now=System.currentTimeMillis();
        long wake=today.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli();
        JSONArray tasks=house.optJSONArray("tasks");
        JSONObject members=house.optJSONObject("members");
        List<Schedule.Entry> recurring=new ArrayList<>(), single=new ArrayList<>();
        for (int i=0;i<tasks.length();i++) {
            JSONObject t=tasks.optJSONObject(i);
            long due=t.optLong("due");
            if (due>now) wake=Math.min(wake,due);
            long following;
            try { following=House.advance(t,now); }
            catch (JSONException invalid) { throw new IllegalStateException(invalid); }
            wake=Math.min(wake,following);
            if (tab==1) {
                Schedule.Entry entry=Schedule.listed(t,following);
                if (entry!=null) (t.optInt("days")>0?recurring:single).add(entry);
            }
        }

        JSONObject directory=house.optJSONObject("directory");
        String role=owner?"Dueño":"Integrante";
        if (!owner && directory!=null && directory.has("host"))
            role+="  ·  Dueño: "+directory.optString("host");
        app.label(page,house.optString("name")+"  ·  "+role,14,app.colors.muted);
        JSONObject choices=members;
        if (!owner) {
            try {
                choices=House.recipients(house);
                JSONArray pending=House.proposals(house);
                if (pending.length()>0)
                    app.label(page,"Por sincronizar con el dueño · "+pending.length(),14,app.colors.muted);
                JSONArray outgoing=house.optJSONArray("outgoing");
                if (outgoing!=null) for (int i=0;i<outgoing.length();i++) {
                    JSONObject task=outgoing.getJSONObject(i);
                    if (house.has("directory") && !choices.has(task.getString("key")))
                        app.button(page,"Reasignar · "+task.getString("title"),false,
                                () -> app.reassign(task));
                }
            } catch (JSONException e) { throw new IllegalStateException(e); }
        }
        JSONObject recipients=choices;
        if (tab==1) {
            app.label(page,"Tareas",32,app.colors.text);
            app.button(page,"+   Nueva tarea",true,() -> app.assign(recipients,null,today));
            for (List<Schedule.Entry> group:Arrays.asList(recurring,single)) {
                if (group.isEmpty()) continue;
                group.sort(Comparator.comparingLong(e -> e.time));
                heading(page,(group==recurring?"Recurrentes":"Una sola vez")+" · "+group.size());
                for (Schedule.Entry e:group) card(page,members,e,true,owner,busy,today);
            }
            if (recurring.isEmpty() && single.isEmpty())
                app.label(page,"Sin tareas pendientes",18,app.colors.muted);
        } else {
            LocalDate day=tab==0?today:Schedule.visibleDate(selected,today);
            LocalDate first=Schedule.visibleDate(day.withDayOfMonth(1),today);
            Map<LocalDate,List<Schedule.Entry>> days=Schedule.between(tasks,first,
                    tab==0?today.plusDays(1):day.withDayOfMonth(1).plusMonths(1),zone);
            List<Schedule.Entry> entries=days.getOrDefault(day,Collections.emptyList());
            if (tab==0) {
                app.label(page,"Hoy",34,app.colors.text);
                app.label(page,capital(DAY.format(day)),17,app.colors.muted);
            } else {
                month(page,day,today,days);
                heading(page,capital(DAY.format(day))+" · "+entries.size());
            }
            app.button(page,"+   Nueva tarea",true,() -> app.assign(recipients,null,day));
            if (entries.isEmpty()) {
                LinearLayout empty=app.add(page,app.column(),18);
                empty.setBackground(app.bg(app.colors.surface));
                app.label(empty,tab==0?"Hoy no hay tareas pendientes":"Sin tareas pendientes para este día",18,app.colors.text);
                if (tab==0) app.button(empty,"Ver calendario",false,() -> app.go(2));
            }
            for (Schedule.Entry e:entries) card(page,members,e,false,owner,busy,today);
        }
        if (!info.isEmpty()) app.label(page,info,13,app.colors.muted).setPadding(0,dp(14),0,dp(8));
        return wake;
    }

    private void heading(LinearLayout page,String text) {
        app.label(page,text,20,app.colors.text).setPadding(0,dp(14),0,0);
    }

    private void card(LinearLayout page,JSONObject members,Schedule.Entry entry,boolean series,
                      boolean owner,boolean busy,LocalDate today) {
        JSONObject task=entry.task;
        LinearLayout card=app.add(page,app.column(),12);
        card.setBackground(app.bg(app.colors.surface));
        ZonedDateTime time=Instant.ofEpochMilli(entry.time).atZone(ZoneId.systemDefault());
        boolean current=entry.time==task.optLong("due");
        boolean late=current && entry.time<System.currentTimeMillis();
        String who=members.optString(task.optString("key"));
        String when=(series?DATE:HOUR).format(time);
        app.label(card,when+"   ·   "+who,14,late?app.colors.warning:app.colors.accent);
        app.label(card,task.optString("title"),20,app.colors.text);
        int interval=task.optInt("days");
        if (interval>0) {
            String frequency=interval==7 ? Schedule.weekdayLabel(time.getDayOfWeek()) : House.frequency(interval);
            app.label(card,frequency,15,app.colors.muted);
        }
        if (late) app.label(card,"Vencida",14,app.colors.warning);
        if (series && owner)
            app.button(card,interval>0?"Editar repetición":"Editar tarea",false,() -> app.assign(members,task,today));
        if (!busy && House.OWNER.equals(task.optString("key")) &&
                (current || time.toLocalDate().equals(today)) && !time.toLocalDate().isAfter(today))
            app.button(card,"Marcar como hecha",false,
                    () -> app.complete(task.optInt("id"),entry.time,task.optInt("revision")));
    }

    private TextView cell(LinearLayout row,String text,int size,int color,float weight,int height) {
        TextView v=new TextView(app);
        v.setText(text);
        v.setTextSize(size);
        v.setTextColor(color);
        v.setGravity(Gravity.CENTER);
        v.setMinHeight(dp(height));
        row.addView(v,new LinearLayout.LayoutParams(0,-2,weight));
        return v;
    }

    private void month(LinearLayout page,LocalDate selected,LocalDate today,Map<LocalDate,List<Schedule.Entry>> tasks) {
        LinearLayout head=app.add(page,new LinearLayout(app),8);
        TextView previous=cell(head,"‹",28,app.colors.accent,1,50);
        if (YearMonth.from(selected).equals(YearMonth.from(today))) previous.setVisibility(View.INVISIBLE);
        else {
            previous.setContentDescription("Mes anterior");
            previous.setOnClickListener(v -> app.selectDay(Schedule.visibleDate(selected.minusMonths(1),today)));
        }
        cell(head,capital(MONTH.format(selected)),19,app.colors.text,5,50).setTypeface(Typeface.DEFAULT_BOLD);
        TextView next=cell(head,"›",28,app.colors.accent,1,50);
        next.setContentDescription("Mes siguiente");
        next.setOnClickListener(v -> app.selectDay(selected.plusMonths(1)));

        LinearLayout grid=app.add(page,new LinearLayout(app),4);
        grid.setOrientation(LinearLayout.VERTICAL);
        grid.setPadding(dp(4),dp(6),dp(4),dp(6));
        grid.setBackground(app.bg(app.colors.surface));
        LinearLayout row=app.add(grid,new LinearLayout(app),0);
        for (String weekday:new String[]{"L","M","X","J","V","S","D"})
            cell(row,weekday,13,app.colors.muted,1,28).setTypeface(Typeface.DEFAULT_BOLD);
        LocalDate first=selected.withDayOfMonth(1);
        int blanks=first.getDayOfWeek().getValue()-1;
        int size=((blanks+first.lengthOfMonth()+6)/7)*7;
        for (int i=0;i<size;i++) {
            if (i%7==0) {
                row=app.add(grid,new LinearLayout(app),2);
                row.setBaselineAligned(false);
            }
            int number=1+i-blanks;
            if (i<blanks || number>first.lengthOfMonth()) {
                row.addView(new Space(app),new LinearLayout.LayoutParams(0,dp(60),1));
                continue;
            }
            LocalDate date=first.withDayOfMonth(number);
            int count=tasks.getOrDefault(date,Collections.emptyList()).size();
            boolean focus=date.equals(selected);
            CalendarDay box=new CalendarDay(app,number,count,focus,date.equals(today));
            row.addView(box,new LinearLayout.LayoutParams(0,dp(60),1));
            if (date.isBefore(today)) {
                box.setEnabled(false);
                box.setFocusable(false);
                box.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
                box.setAlpha(0.38f);
                continue;
            }
            box.setContentDescription((date.equals(today)?"Hoy, ":"")+DAY.format(date)+", "+
                    count+(count==1?" tarea pendiente":" tareas pendientes"));
            box.setOnClickListener(v -> app.selectDay(date));
        }
        LinearLayout legend=app.add(page,new LinearLayout(app),2);
        cell(legend,"Pendientes por día",13,app.colors.muted,5,44);
        cell(legend,"Hoy",15,app.colors.accent,1,44).setOnClickListener(v -> app.selectDay(today));
    }
}
