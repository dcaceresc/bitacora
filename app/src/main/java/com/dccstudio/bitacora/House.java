package com.dccstudio.bitacora;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import java.util.UUID;

final class House {
    static final String OWNER = "owner";

    static JSONObject create(String name, String owner) throws JSONException {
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
        JSONArray tasks = house.getJSONArray("tasks");
        if (title.trim().isEmpty() || !house.getJSONObject("members").has(key)
                || due <= System.currentTimeMillis()) {
            throw new IllegalArgumentException("Indica una tarea y una fecha futura.");
        }
        tasks.put(new JSONObject().put("id", tasks.length()+1).put("title", title)
                .put("due", due).put("done", false).put("key", key));
    }

    static JSONArray completed(JSONObject house) throws JSONException {
        JSONArray ids = new JSONArray();
        JSONArray tasks = house.getJSONArray("tasks");
        for (int i = 0; i < tasks.length(); i++) {
            JSONObject t = tasks.getJSONObject(i);
            if (t.getBoolean("done")) ids.put(t.getInt("id"));
        }
        return ids;
    }

    // Only completion is accepted from a member. The owner controls all other fields.
    static JSONObject sync(JSONObject house, String key, JSONArray done) throws JSONException {
        JSONObject members = house.getJSONObject("members");
        if (OWNER.equals(key) || !members.has(key)) throw new SecurityException();
        JSONArray tasks = house.getJSONArray("tasks");
        for (int i = 0; i < done.length(); i++) {
            JSONObject t = tasks.optJSONObject(done.getInt(i)-1);
            if (t != null && key.equals(t.getString("key"))) t.put("done", true);
        }
        JSONObject view = create(house.getString("name"), members.getString(key));
        for (int i = 0; i < tasks.length(); i++) {
            JSONObject t = tasks.getJSONObject(i);
            if (key.equals(t.getString("key"))) {
                JSONObject copy = new JSONObject(t.toString());
                copy.put("key", OWNER);
                view.getJSONArray("tasks").put(copy);
            }
        }
        return view;
    }
}
