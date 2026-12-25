package com.dccstudio.bitacora;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import java.util.*;
import java.nio.charset.StandardCharsets;
import java.time.*;
import java.time.temporal.ChronoUnit;

final class House {
    static final String OWNER = "owner";

    static JSONObject create(String name, String owner) throws JSONException {
        JSONObject home=view(name,owner);
        HomeAccess.ensure(home);
        return home;
    }

    private static JSONObject view(String name,String owner) throws JSONException {
        return new JSONObject().put("name", name).put("members", new JSONObject().put(OWNER, owner))
                .put("tasks", new JSONArray());
    }

    static String invite(JSONObject house, String name) throws JSONException {
        JSONObject members = house.getJSONObject("members");
        JSONArray keys = members.names();
        for (int i = 0; i < keys.length(); i++) {
            if (name.equalsIgnoreCase(members.getString(keys.getString(i)))) {
                throw new IllegalArgumentException("Ya existe alguien con ese nombre.");
            }
        }
        String key = UUID.randomUUID().toString();
        members.put(key, name);
        return key;
    }

    static void assign(JSONObject house, String key, String title, long due) throws JSONException {
        assign(house, key, title, due, 0);
    }

    static void assign(JSONObject house, String key, String title, long due, int days) throws JSONException {
        if (days < 0 || days > 3650) throw new IllegalArgumentException("Usa un intervalo de 1 a 3650 días.");
        JSONArray tasks = house.getJSONArray("tasks");
        if (title.trim().isEmpty() || !house.getJSONObject("members").has(key)
                || due <= System.currentTimeMillis()) {
            throw new IllegalArgumentException("Indica una tarea y una fecha futura.");
        }
        tasks.put(task(tasks.length()+1,key,title,due,days,ZoneId.systemDefault()));
    }

    private static JSONObject task(int id,String key,String title,long due,int days,ZoneId zone) throws JSONException {
        JSONObject task = new JSONObject().put("id",id).put("title",title)
                .put("due",due).put("done",false).put("key",key);
        if (days>0) task.put("days",days).put("start",due).put("zone",zone.getId());
        return task;
    }

    static void edit(JSONObject home,int id,String title,long due,int days) throws JSONException {
        JSONObject task=home.getJSONArray("tasks").getJSONObject(id-1);
        if (task.getInt("id")!=id || title.trim().isEmpty()) throw new IllegalArgumentException("Revisa el título.");
        if (days<0 || days>3650) throw new IllegalArgumentException("Usa un intervalo de 1 a 3650 días.");
        boolean moved=due!=task.getLong("due");
        if (moved && due<=System.currentTimeMillis()) throw new IllegalArgumentException("Elige una fecha futura.");
        if (moved || days!=task.optInt("days")) {
            task.put("revision",task.optInt("revision")+1);
            if (moved) task.put("done",false);
            task.put("due",due);
            if (days>0) task.put("days",days).put("start",due).put("zone",ZoneId.systemDefault().getId());
            else {
                task.remove("days");
                task.remove("zone");
                task.remove("start");
            }
        }
        task.put("title",title.trim());
    }

    // A task for today can be completed before the reminder, even if yesterday is still current.
    static boolean finish(JSONObject task,long due,int revision,long now) throws JSONException {
        if (revision!=task.optInt("revision")) return false;
        if (due!=task.getLong("due")) {
            if (task.optInt("days")<=0 || due!=advance(task,now) || due-now>86400000L) return false;
            task.put("due",due);
        }
        task.put("done",true);
        return true;
    }

    static void accept(JSONObject task, JSONObject entry) throws JSONException {
        if (entry==null) {
            if (task.optInt("days")==0 && task.optInt("revision")==0) task.put("done",true);
        } else finish(task,entry.getLong("due"),entry.optInt("revision"),System.currentTimeMillis());
    }

    // Keep one current occurrence per series. Anchor the wall clock to the owner's zone.
    static long advance(JSONObject task, long now) throws JSONException {
        int days = task.optInt("days");
        if (days <= 0) return Long.MAX_VALUE;
        ZoneId zone = ZoneId.of(task.getString("zone"));
        ZonedDateTime start = Instant.ofEpochMilli(task.getLong("start")).atZone(zone);
        LocalDate today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate();
        long elapsed = Math.max(0, ChronoUnit.DAYS.between(start.toLocalDate(), today));
        long offset = elapsed / days * days;
        if (offset > 0 && start.plusDays(offset).toInstant().toEpochMilli() > now) offset -= days;
        long due = start.plusDays(offset).toInstant().toEpochMilli();
        if (due > task.getLong("due")) task.put("due", due).put("done",false);
        long next=start.plusDays(offset+days).toInstant().toEpochMilli();
        return next==task.getLong("due") ? start.plusDays(offset+2L*days).toInstant().toEpochMilli() : next;
    }

    static void refresh(JSONObject house, long now) throws JSONException {
        JSONArray tasks = house.getJSONArray("tasks");
        for (int i=0; i<tasks.length(); i++) advance(tasks.getJSONObject(i), now);
    }

    static String frequency(int days) {
        if (days == 1) return "Todos los días";
        if (days == 7) return "Cada semana";
        return "Cada " + days + " días";
    }

    static JSONArray completed(JSONObject house) throws JSONException {
        JSONArray ids = new JSONArray();
        JSONArray tasks = house.getJSONArray("tasks");
        for (int i = 0; i < tasks.length(); i++) {
            JSONObject t = tasks.getJSONObject(i);
            if (!t.getBoolean("done") || t.getInt("id")<0) continue;
            if (t.optInt("days") > 0 || t.optInt("revision")>0)
                ids.put(new JSONObject().put("id", t.getInt("id")).put("due",t.getLong("due"))
                        .put("revision",t.optInt("revision")));
            else ids.put(t.getInt("id"));
        }
        return ids;
    }

    // Member keys are bearer credentials. Only public references leave the owner's phone.
    private static String reference(String member,String viewer) {
        if (member.equals(viewer)) return OWNER; // "owner" in a guest view means the local user.
        if (member.equals(OWNER)) return "host";
        return UUID.nameUUIDFromBytes(("recipient:"+member).getBytes(StandardCharsets.UTF_8)).toString();
    }

    static JSONObject recipients(JSONObject view) throws JSONException {
        JSONObject choices=new JSONObject(view.getJSONObject("members").toString());
        JSONObject directory=view.optJSONObject("directory");
        if (directory!=null) {
            Iterator<String> keys=directory.keys();
            while (keys.hasNext()) {
                String ref=keys.next();
                choices.put(ref,directory.getString(ref));
            }
        }
        return choices;
    }

    static void propose(JSONObject view,String ref,String title,long due,int days) throws JSONException {
        if (!recipients(view).has(ref) || title.trim().isEmpty() || title.length()>140 ||
                due<=System.currentTimeMillis() || days<0 || days>3650)
            throw new IllegalArgumentException("Revisa la tarea, el responsable y la fecha.");
        String request=UUID.randomUUID().toString();
        int temporary=-1;
        JSONArray tasks=view.getJSONArray("tasks");
        for (int i=0;i<tasks.length();i++) temporary=Math.min(temporary,tasks.getJSONObject(i).getInt("id")-1);
        JSONObject proposed=task(temporary,ref,title,due,days,ZoneId.systemDefault()).put("request",request);
        enqueue(view,proposed);
    }

    static JSONArray proposals(JSONObject view) throws JSONException {
        JSONArray result=new JSONArray();
        for (String field:new String[]{"tasks","outgoing"}) {
            JSONArray tasks=view.optJSONArray(field);
            if (tasks==null) continue;
            for (int i=0;i<tasks.length();i++) {
                JSONObject t=tasks.getJSONObject(i);
                if (t.getInt("id")<0) result.put(t);
            }
        }
        return result;
    }

    // Keep offline creations until the owner acknowledges their UUID, including across retries.
    static void keepPending(JSONObject local,JSONObject view) throws JSONException {
        if (local==null) return;
        JSONObject accepted=view.optJSONObject("accepted");
        JSONArray pending=proposals(local);
        for (int i=0;i<pending.length();i++) {
            JSONObject proposal=pending.getJSONObject(i);
            String request=proposal.getString("request");
            if (accepted!=null && accepted.has(request)) {
                if (proposal.getBoolean("done") && OWNER.equals(proposal.getString("key"))) {
                    JSONArray tasks=view.getJSONArray("tasks");
                    for (int j=0;j<tasks.length();j++) {
                        JSONObject t=tasks.getJSONObject(j);
                        if (request.equals(t.optString("request")))
                            finish(t,proposal.getLong("due"),0,System.currentTimeMillis());
                    }
                }
                continue;
            }
            enqueue(view,proposal);
        }
    }

    private static void enqueue(JSONObject view,JSONObject proposal) throws JSONException {
        String field=OWNER.equals(proposal.getString("key"))?"tasks":"outgoing";
        if (!view.has(field)) view.put(field,new JSONArray());
        view.getJSONArray(field).put(proposal);
    }

    static JSONObject sync(JSONObject house,String key,JSONArray done) throws JSONException {
        return sync(house,key,done,null);
    }

    static JSONObject sync(JSONObject house,String key,JSONArray done,JSONArray creates) throws JSONException {
        JSONObject members = house.getJSONObject("members");
        if (OWNER.equals(key) || !members.has(key)) throw new SecurityException();
        JSONObject directory=new JSONObject();
        Map<String,String> targets=new HashMap<>();
        Iterator<String> keys=members.keys();
        while (keys.hasNext()) {
            String member=keys.next();
            String ref=reference(member,key);
            targets.put(ref,member);
            if (!member.equals(key)) directory.put(ref,members.getString(member));
        }
        JSONArray tasks = house.getJSONArray("tasks");
        JSONObject accepted=new JSONObject();
        for (int i=0;i<tasks.length();i++) {
            JSONObject t=tasks.getJSONObject(i);
            if (key.equals(t.optString("creator"))) accepted.put(t.getString("request"),t.getInt("id"));
        }
        if (creates!=null) for (int i=0;i<creates.length();i++) {
            JSONObject proposal=creates.getJSONObject(i);
            String request=proposal.getString("request");
            if (!UUID.fromString(request).toString().equals(request)) throw new IllegalArgumentException();
            JSONObject created;
            if (accepted.has(request)) {
                created=tasks.getJSONObject(accepted.getInt(request)-1);
            } else {
                String target=targets.get(proposal.getString("key"));
                if (target==null) continue; // The recipient has left the home.
                String title=proposal.getString("title").trim();
                int days=proposal.optInt("days");
                long start=proposal.getLong(days==0?"due":"start");
                if (title.isEmpty() || title.length()>140 || days<0 || days>3650 || start<=0)
                    throw new IllegalArgumentException("Tarea inválida.");
                ZoneId zone=days==0 ? ZoneId.systemDefault() : ZoneId.of(proposal.getString("zone"));
                created=task(tasks.length()+1,target,title,start,days,zone)
                        .put("creator",key).put("request",request);
                advance(created,System.currentTimeMillis());
                tasks.put(created);
                accepted.put(request,created.getInt("id"));
            }
            if (key.equals(created.getString("key")) && proposal.optBoolean("done"))
                finish(created,proposal.getLong("due"),0,System.currentTimeMillis());
        }
        for (int i = 0; i < done.length(); i++) {
            JSONObject occurrence = done.optJSONObject(i);
            int id = occurrence == null ? done.getInt(i) : occurrence.getInt("id");
            JSONObject t = tasks.optJSONObject(id-1);
            if (t == null || !key.equals(t.getString("key"))) continue;
            accept(t,occurrence);
        }
        JSONObject view = view(house.getString("name"), members.getString(key));
        view.put("directory",directory).put("accepted",accepted);
        if (house.has("homeId")) view.put("homeId",house.getString("homeId"));
        for (int i = 0; i < tasks.length(); i++) {
            JSONObject t = tasks.getJSONObject(i);
            if (key.equals(t.getString("key"))) {
                JSONObject copy = new JSONObject(t.toString());
                if (!key.equals(copy.optString("creator"))) copy.remove("request");
                copy.remove("creator");
                copy.put("key", OWNER);
                view.getJSONArray("tasks").put(copy);
            }
        }
        return view;
    }
}
