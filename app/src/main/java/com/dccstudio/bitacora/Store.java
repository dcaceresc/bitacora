package com.dccstudio.bitacora;

import android.content.Context;
import android.content.SharedPreferences;
import org.json.*;

final class Store {
    static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences("house",Context.MODE_PRIVATE);
    }

    static JSONObject read(Context c) {
        try {
            String data = prefs(c).getString("data", null);
            if (data == null) return null;
            JSONObject house = new JSONObject(data);
            House.refresh(house, System.currentTimeMillis());
            return house;
        } catch (JSONException e) { throw new IllegalStateException(e); }
    }

    static void save(Context c, JSONObject data) {
        prefs(c).edit().putString("data", data.toString()).apply();
        Reminder.refresh(c);
    }
}
