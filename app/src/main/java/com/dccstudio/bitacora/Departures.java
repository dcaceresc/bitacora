package com.dccstudio.bitacora;

import android.content.Context;
import android.content.SharedPreferences;
import android.net.Uri;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import org.json.*;

// Serialized on SyncJob.worker. A guest can leave even when the owner's phone is offline.
final class Departures {
    private static SharedPreferences queue(Context c) {
        return c.getSharedPreferences("pending-departures",Context.MODE_PRIVATE);
    }

    static boolean pending(Context c) { return !queue(c).getAll().isEmpty(); }

    static void enqueue(Context c,String id,SharedPreferences home) throws JSONException {
        String code=home.getString("code","");
        if (code.isEmpty()) return;
        JSONObject notice=new JSONObject().put("code",code)
                .put("homeId",new JSONObject(home.getString("data","{}")).optString("homeId"));
        if (DriveData.GUEST.equals(code)) {
            notice.put("channel",home.getString("channel","")).put("uri",home.getString("replyUri",""));
        }
        queue(c).edit().putString(id,notice.toString()).apply();
        SyncJob.schedule(c);
    }

    static void send(Context c) {
        for (Map.Entry<String,?> entry:queue(c).getAll().entrySet()) {
            try {
                JSONObject notice=new JSONObject((String)entry.getValue());
                String code=notice.getString("code");
                if (DriveData.GUEST.equals(code)) {
                    String uri=notice.getString("uri");
                    if (uri.isEmpty()) continue;
                    JSONObject reply=DriveData.document(notice.getString("channel"),DriveData.REPLIES)
                            .put("done",new JSONArray()).put("leave",true);
                    try (OutputStream out=c.getContentResolver().openOutputStream(Uri.parse(uri),"wt")) {
                        if (out==null) continue;
                        out.write(reply.toString().getBytes(StandardCharsets.UTF_8));
                    }
                } else {
                    Invitation target=new Invitation(code);
                    String homeId=notice.getString("homeId");
                    JSONObject request=new JSONObject().put("key",target.member).put("leave",true)
                            .put("done",new JSONArray());
                    if (!homeId.isEmpty()) request.put("homeId",homeId);
                    JSONObject result;
                    try {
                        result=LocalLink.fetch(c,target,request);
                    } catch (java.io.IOException offline) {
                        if (homeId.isEmpty() || offline instanceof java.net.NoRouteToHostException) continue;
                        target=new HomeDiscovery(c,homeId).find(homeId,null,target.member,target.pin);
                        result=LocalLink.fetch(c,target,request);
                    }
                    if (!result.optBoolean("removed") ||
                            (!homeId.isEmpty() && !homeId.equals(result.optString("homeId")))) continue;
                }
                queue(c).edit().remove(entry.getKey()).apply();
            } catch (Exception offline) { /* Retry when the network or the owner returns. */ }
        }
    }
}
