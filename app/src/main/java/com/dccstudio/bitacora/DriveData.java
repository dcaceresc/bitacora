package com.dccstudio.bitacora;

import org.json.*;
import java.util.*;

final class DriveData {
    static final String GUEST = "drive";
    static final String TASKS = "tasks";
    static final String REPLIES = "replies";

    static JSONObject document(String channel, String kind) throws JSONException {
        return new JSONObject().put("bitacora",1).put("channel",channel).put("kind",kind);
    }

    static String check(JSONObject doc, String kind) throws JSONException {
        String id = doc.getString("channel");
        if (doc.getInt("bitacora") != 1 || !kind.equals(doc.getString("kind")) ||
                !UUID.fromString(id).toString().equals(id)) throw new JSONException("Documento inválido");
        return id;
    }

    static JSONObject assignments(JSONObject house, String member, String channel) throws JSONException {
        JSONObject view = House.sync(house,member,new JSONArray());
        return document(channel,TASKS).put("house",view);
    }

    static JSONObject replies(String channel, JSONObject view) throws JSONException {
        return document(channel,REPLIES).put("done",House.completed(view)).put("creates",House.proposals(view));
    }

    static void receive(JSONObject home, String member, String channel, JSONObject reply) throws JSONException {
        if (!channel.equals(check(reply,REPLIES))) throw new JSONException("Respuesta ajena");
        if (reply.optBoolean("leave")) {
            HomeAccess.ensure(home);
            HomeAccess.leave(home,member);
        } else House.sync(home,member,reply.getJSONArray("done"),reply.optJSONArray("creates"));
    }

    static void validate(JSONObject home, boolean guest) throws JSONException {
        JSONObject members = home.getJSONObject("members");
        if (home.getString("name").trim().isEmpty() || !members.has(House.OWNER)
                || (guest && (members.length()!=1 || home.has("access")))) throw new JSONException("Casa inválida");
        JSONArray tasks = home.getJSONArray("tasks");
        Set<Integer> seen = new HashSet<>();
        for (int i=0;i<tasks.length();i++) {
            JSONObject t = tasks.getJSONObject(i);
            int id = t.getInt("id");
            if (id==0 || (id<0 && (!guest || !t.has("request"))) || !seen.add(id) || (!guest && id!=i+1) ||
                    !members.has(t.getString("key")) || t.getString("title").trim().isEmpty() ||
                    t.getLong("due")<=0 || t.optInt("days")<0 || t.optInt("days")>3650)
                throw new JSONException("Tarea inválida");
            t.getBoolean("done");
            if (t.optInt("days")>0) {
                java.time.ZoneId.of(t.getString("zone"));
                t.getLong("start");
            }
        }
    }

    // A stale Drive cache must never erase an offline completion or a newer assignment.
    static JSONObject merge(JSONObject local, JSONObject tasks, JSONObject replies, long now) throws JSONException {
        String channel = check(tasks,TASKS);
        if (!channel.equals(check(replies,REPLIES))) throw new JSONException("Archivos de distintos integrantes");
        JSONObject view = new JSONObject(tasks.getJSONObject("house").toString());
        validate(view,true);
        House.refresh(view,now);
        Map<Integer,JSONObject> byId = new HashMap<>();
        JSONArray list = view.getJSONArray("tasks");
        for (int i=0;i<list.length();i++) {
            JSONObject t = list.getJSONObject(i);
            byId.put(t.getInt("id"),t);
        }
        if (local!=null) {
            House.refresh(local,now);
            JSONArray old = local.getJSONArray("tasks");
            for (int i=0;i<old.length();i++) {
                JSONObject t=old.getJSONObject(i);
                if (t.getInt("id")<0) continue;
                JSONObject current=byId.get(t.getInt("id"));
                if (current==null) list.put(t);
                else if (t.optInt("revision")>current.optInt("revision")) {
                    list.put(listIndex(list,current),t);
                    byId.put(t.getInt("id"),t);
                } else if (t.getBoolean("done"))
                    House.finish(current,t.getLong("due"),t.optInt("revision"),now);
            }
        }
        House.keepPending(local,view);
        JSONArray done = replies.getJSONArray("done");
        for (int i=0;i<done.length();i++) {
            JSONObject entry = done.optJSONObject(i);
            JSONObject task = byId.get(entry==null ? done.getInt(i) : entry.getInt("id"));
            if (task==null) continue;
            House.accept(task,entry);
        }
        return view;
    }

    private static int listIndex(JSONArray list, JSONObject task) throws JSONException {
        for (int i=0;i<list.length();i++) if (list.getJSONObject(i)==task) return i;
        throw new JSONException("Tarea no encontrada");
    }

    static JSONObject backup(JSONObject home, String code, String channel, JSONObject links) throws JSONException {
        validate(home,!code.isEmpty());
        return new JSONObject().put("bitacora",1).put("house",home).put("code",code)
                .put("channel",channel).put("links",links);
    }

    static JSONObject restore(JSONObject backup) throws JSONException {
        if (backup.getInt("bitacora")!=1) throw new JSONException("Versión desconocida");
        String code=backup.getString("code");
        if (GUEST.equals(code)) UUID.fromString(backup.getString("channel"));
        else if (!code.isEmpty()) new Invitation(code);
        backup.getJSONObject("links");
        JSONObject home=backup.getJSONObject("house");
        validate(home,!code.isEmpty());
        return home;
    }
}
