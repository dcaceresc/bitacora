package com.dccstudio.bitacora;

import java.nio.charset.StandardCharsets;
import java.security.*;
import java.util.*;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.json.*;

final class HomeAccess {
    private static final String ALPHABET="ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
    private static final SecureRandom RANDOM=new SecureRandom();

    private static String random(int length) {
        StringBuilder value=new StringBuilder();
        for (int i=0;i<length;i++) value.append(ALPHABET.charAt(RANDOM.nextInt(ALPHABET.length())));
        return value.toString();
    }

    static String normalize(String value,int length) {
        String clean=Invitation.clean(value).replace("-","").toUpperCase(Locale.ROOT);
        if (clean.length()!=length || !clean.matches("["+ALPHABET+"]+"))
            throw new IllegalArgumentException(length==8?"Revisa el ID del hogar.":"Revisa el código de acceso.");
        return clean;
    }

    static String display(String value) {
        return value.replaceAll("(.{4})(?=.)","$1-");
    }

    // Only the local owner ever creates credentials. A guest view never contains access.
    static void ensure(JSONObject house) throws JSONException {
        if (!house.has("homeId")) house.put("homeId",random(8));
        if (!house.has("access")) house.put("access",random(16));
    }

    // Authenticate the advertised TLS certificate before sending anything to a discovered device.
    static String proof(String id,String access,String pin) throws GeneralSecurityException {
        Mac mac=Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(access.getBytes(StandardCharsets.US_ASCII),"HmacSHA256"));
        return Base64.getUrlEncoder().withoutPadding().encodeToString(
                mac.doFinal(("bitacora-v1|"+id+"|"+pin).getBytes(StandardCharsets.US_ASCII)));
    }

    static JSONObject join(JSONObject house,String id,String access,String name,String member) throws JSONException {
        if (!house.getString("homeId").equals(id) || !house.getString("access").equals(access))
            throw new SecurityException();
        if (!UUID.fromString(member).toString().equals(member) || name.trim().isEmpty() ||
                name.length()>64 || name.matches("(?s).*\\p{Cntrl}.*")) throw new IllegalArgumentException();
        JSONObject members=house.getJSONObject("members");
        if (members.has(member)) {
            String saved=members.getString(member);
            if (!saved.equals(name) && !saved.matches(java.util.regex.Pattern.quote(name)+" \\(\\d+\\)"))
                throw new SecurityException();
        } else {
            String candidate=name;
            int suffix=2;
            Set<String> used=new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
            Iterator<String> keys=members.keys();
            while (keys.hasNext()) used.add(members.getString(keys.next()));
            while (used.contains(candidate)) candidate=name+" ("+(suffix++)+")";
            members.put(member,candidate);
        }
        return House.sync(house,member,new JSONArray());
    }

    static void leave(JSONObject house,String member) throws JSONException {
        // The authenticated member can leave only their own membership.
        if (House.OWNER.equals(member)) throw new SecurityException();
        remove(house,"",member);
    }

    static void remove(JSONObject house,String session,String member) throws JSONException {
        JSONObject members=house.getJSONObject("members");
        if (!session.isEmpty() || !house.has("access") || House.OWNER.equals(member) || !members.has(member))
            throw new SecurityException();
        JSONArray tasks=house.getJSONArray("tasks");
        for (int i=0;i<tasks.length();i++) {
            JSONObject task=tasks.getJSONObject(i);
            if (member.equals(task.getString("key"))) task.put("key",House.OWNER);
        }
        members.remove(member);
        house.put("access",random(16));
    }
}
