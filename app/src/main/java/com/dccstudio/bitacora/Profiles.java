package com.dccstudio.bitacora;

import android.content.Context;
import android.content.SharedPreferences;
import org.json.*;
import java.util.*;

// Each home has its own preferences, including invitations, reminder IDs and Drive state.
final class Profiles {
    private static SharedPreferences directory(Context c) {
        SharedPreferences index=c.getSharedPreferences("profiles",Context.MODE_PRIVATE);
        if (!index.contains("active")) {
            SharedPreferences legacy=slot(c,"house");
            boolean signedIn=legacy.contains("google_email");
            String email=legacy.getString("driveAccount",legacy.getString("google_email",""));
            boolean exists=legacy.contains("data") || !email.isEmpty();
            if (exists) {
                if (email.isEmpty()) {
                    String name="Perfil local";
                    try {
                        name=new JSONObject(legacy.getString("data","")).getJSONObject("members").getString(House.OWNER);
                    } catch (JSONException ignored) {}
                    legacy.edit().putString("localName",name).apply();
                } else legacy.edit().putString("google_email",email).apply();
            }
            index.edit().putStringSet("homes",exists ? Collections.singleton("house") : Collections.emptySet())
                    .putString("active",exists && !email.isEmpty() && legacy.contains("driveAccount")
                            && signedIn ? "house" : "").apply();
        }
        return index;
    }

    private static SharedPreferences slot(Context c,String id) {
        return c.getSharedPreferences(id.isEmpty() ? "signed-out" : id,Context.MODE_PRIVATE);
    }

    static synchronized String active(Context c) { return directory(c).getString("active",""); }
    static SharedPreferences current(Context c) { return slot(c,active(c)); }

    private static Set<String> ids(Context c) {
        return new TreeSet<>(directory(c).getStringSet("homes",Collections.emptySet()));
    }

    private static String account(SharedPreferences p) {
        return p.getString("google_email","").toLowerCase(Locale.ROOT);
    }

    static String name(Context c) {
        SharedPreferences p=current(c);
        String name=p.getString("localName",p.getString("google_name","")).trim();
        if (!name.isEmpty()) return name;
        return account(p).split("@",2)[0];
    }

    private static String add(Context c) {
        String id="home-"+UUID.randomUUID();
        Set<String> ids=ids(c);
        ids.add(id);
        directory(c).edit().putStringSet("homes",ids).apply();
        return id;
    }

    static Map<String,String> locals(Context c) {
        Map<String,String> result=new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        for (String id:ids(c)) {
            String name=slot(c,id).getString("localName","");
            if (!name.isEmpty()) result.put(name,directory(c).getString("last-local-"+name,id));
        }
        return result;
    }

    static void local(Context c,String name) {
        String id=locals(c).get(name);
        if (id==null) {
            id=add(c);
            slot(c,id).edit().putString("localName",name).apply();
        }
        select(c,id);
    }

    static void google(Context c,String email,String name,String photo) {
        String key=email.toLowerCase(Locale.ROOT);
        String id=directory(c).getString("last-google-"+key,"");
        if (id.isEmpty()) {
            for (String other:ids(c)) {
                if (key.equals(account(slot(c,other)))) { id=other; break; }
            }
        }
        if (id.isEmpty()) id=add(c);
        SharedPreferences selected=slot(c,id);
        selected.edit().putBoolean("authorizedBefore",selected.contains("driveAccount") ||
                selected.getBoolean("authorizedBefore",false))
                .putString("google_email",email).putString("google_name",name)
                .putString("photo",photo).remove("driveAccount").apply();
        select(c,id);
    }

    static Map<String,String> homes(Context c) {
        SharedPreferences here=current(c);
        Map<String,String> homes=new LinkedHashMap<>();
        for (String id:ids(c)) {
            SharedPreferences p=slot(c,id);
            if (!account(here).equals(account(p)) ||
                    !here.getString("localName","").equals(p.getString("localName",""))) continue;
            String title=p.getString("remoteName","Nuevo hogar");
            if (p.contains("data")) {
                try { title=new JSONObject(p.getString("data","")).getString("name"); }
                catch (JSONException ignored) { continue; }
            }
            homes.put(id,title);
        }
        return homes;
    }

    // Restrict management to homes that belong to the signed-in profile.
    static SharedPreferences home(Context c,String id) {
        if (active(c).isEmpty() || !homes(c).containsKey(id)) throw new SecurityException();
        return slot(c,id);
    }

    static void forget(Context c,String id) {
        SharedPreferences removed=home(c,id);
        if (id.equals(active(c))) {
            Map<String,String> remaining=homes(c);
            remaining.remove(id);
            if (remaining.isEmpty()) newHome(c);
            else select(c,remaining.keySet().iterator().next());
        }
        Set<String> all=ids(c);
        all.remove(id);
        directory(c).edit().putStringSet("homes",all).apply();
        removed.edit().clear().apply();
    }

    static void newHome(Context c) {
        String id=add(c);
        copyIdentity(c,id);
        slot(c,id).edit().putBoolean("newHome",true).apply();
        select(c,id);
    }

    static void select(Context c,String id) {
        SharedPreferences here=current(c);
        SharedPreferences p=slot(c,id);
        if (!id.isEmpty() && !active(c).isEmpty() && !id.equals(active(c)) && homes(c).containsKey(id)) {
            SharedPreferences.Editor editor=p.edit();
            for (String key:new String[]{"google_name","photo","driveAccount","localName"})
                editor.putString(key,here.getString(key,null));
            editor.apply();
        }
        SharedPreferences.Editor edit=directory(c).edit().putString("active",id);
        if (!id.isEmpty()) {
            String key=account(p).isEmpty() ? "local-"+p.getString("localName","") : "google-"+account(p);
            edit.putString("last-"+key,id);
        }
        edit.apply();
    }

    private static void copyIdentity(Context c,String id) {
        SharedPreferences here=current(c);
        SharedPreferences.Editor editor=slot(c,id).edit();
        for (String key:new String[]{"google_name","google_email","photo","driveAccount","localName"})
            editor.putString(key,here.getString(key,null));
        editor.apply();
    }

    static void registerBackups(Context c,JSONArray backups) throws JSONException {
        Set<String> known=new HashSet<>();
        for (String id:homes(c).keySet()) known.add(slot(c,id).getString("backupId",""));
        for (int i=0;i<backups.length();i++) {
            JSONObject file=backups.getJSONObject(i);
            String backup=file.getString("id");
            if (!known.add(backup)) continue;
            JSONObject props=file.optJSONObject("appProperties");
            String name=props==null ? "Hogar en Drive" : props.optString("home","Hogar en Drive");
            String id=add(c);
            copyIdentity(c,id);
            slot(c,id).edit().putString("backupId",backup).putString("remoteName",name).apply();
        }
    }
}
