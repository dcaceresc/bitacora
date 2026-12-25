package com.dccstudio.bitacora;

import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import javax.net.ssl.HttpsURLConnection;
import org.json.*;

final class DriveApi {
    private static final String ROOT = "https://www.googleapis.com/";
    private static final String FILES = "drive/v3/files";
    private final String token;
    DriveApi(String token) { this.token=token; }

    static final class Failure extends IOException {
        final int status;
        Failure(int status) { super("Drive HTTP "+status); this.status=status; }
    }

    static JSONObject read(InputStream stream) throws Exception {
        if (stream==null) throw new IOException();
        try (InputStream in=stream; ByteArrayOutputStream out=new ByteArrayOutputStream()) {
            byte[] buffer = new byte[8192];
            int count;
            while ((count=in.read(buffer))!=-1) {
                if (out.size()+count>4*1024*1024) throw new IOException("Archivo demasiado grande");
                out.write(buffer,0,count);
            }
            return new JSONObject(out.toString("UTF-8"));
        }
    }

    private JSONObject request(String method,String path,String type,String body) throws Exception {
        HttpsURLConnection http=(HttpsURLConnection)new URL(ROOT+path).openConnection();
        try {
            http.setInstanceFollowRedirects(false);
            http.setConnectTimeout(12000);
            http.setReadTimeout(20000);
            http.setUseCaches(false);
            http.setRequestMethod(method);
            http.setRequestProperty("Authorization","Bearer "+token);
            if (body!=null) {
                byte[] data=body.getBytes(StandardCharsets.UTF_8);
                if (data.length>4*1024*1024) throw new IOException("Archivo demasiado grande");
                http.setDoOutput(true);
                http.setRequestProperty("Content-Type",type);
                http.setFixedLengthStreamingMode(data.length);
                try (OutputStream out=http.getOutputStream()) { out.write(data); }
            }
            int status=http.getResponseCode();
            if (status<200 || status>=300) throw new Failure(status);
            if (status==204) return new JSONObject();
            return read(http.getInputStream());
        } finally { http.disconnect(); }
    }

    private static String path(String id) throws IOException {
        if (!id.matches("[a-zA-Z0-9_-]+")) throw new IOException();
        return FILES+"/"+id;
    }

    JSONArray backups() throws Exception {
        String query=URLEncoder.encode("name = 'bitacora-v1.json' and trashed = false","UTF-8");
        JSONArray files=new JSONArray();
        String page="";
        do {
            JSONObject response=request("GET",FILES+"?spaces=appDataFolder&q="+query+
                    "&orderBy=modifiedTime%20desc&pageSize=100&fields=nextPageToken,files(id,appProperties)"+
                    (page.isEmpty()?"":"&pageToken="+URLEncoder.encode(page,"UTF-8")),null,null);
            JSONArray batch=response.getJSONArray("files");
            for (int i=0;i<batch.length();i++) files.put(batch.getJSONObject(i));
            page=response.optString("nextPageToken","");
        } while (!page.isEmpty());
        return files;
    }

    // Restrict deletion to Bitácora backups listed in this account's private app data.
    void deleteBackup(String id) throws Exception {
        JSONArray own=backups();
        for (int i=0;i<own.length();i++) {
            if (id.equals(own.getJSONObject(i).getString("id"))) {
                request("DELETE",path(id),null,null);
                return;
            }
        }
        // Already absent, e.g. the previous deletion succeeded but its response was lost.
    }

    JSONObject get(String id) throws Exception {
        return request("GET",path(id)+"?alt=media",null,null);
    }

    String create(String name,String parent,JSONObject data) throws Exception {
        JSONObject metadata=new JSONObject().put("name",name).put("mimeType","application/json");
        metadata.put("parents",new JSONArray().put(parent));
        if (parent.equals("appDataFolder"))
            metadata.put("appProperties",new JSONObject().put("home",data.getJSONObject("house").getString("name")));
        else metadata.put("writersCanShare",false);
        String boundary="bitacora_"+java.util.UUID.randomUUID();
        String separator="--"+boundary+"\r\nContent-Type: application/json; charset=UTF-8\r\n\r\n";
        String body=separator+metadata+"\r\n"+separator+data+"\r\n--"+boundary+"--\r\n";
        return request("POST","upload/"+FILES+"?uploadType=multipart&fields=id",
                "multipart/related; boundary="+boundary,body).getString("id");
    }

    void update(String id, JSONObject data) throws Exception {
        request("PATCH","upload/"+path(id)+"?uploadType=media&fields=id","application/json",data.toString());
    }

    void revoke(String file,String email) throws Exception {
        String permissions=path(file)+"/permissions";
        JSONArray grants=request("GET",permissions+"?fields=permissions(id,emailAddress,role)&pageSize=100",
                null,null).getJSONArray("permissions");
        for (int i=0;i<grants.length();i++) {
            JSONObject grant=grants.getJSONObject(i);
            if (!email.equalsIgnoreCase(grant.optString("emailAddress")) || "owner".equals(grant.optString("role")))
                continue;
            String id=grant.getString("id");
            if (!id.matches("[a-zA-Z0-9_-]+")) throw new IOException();
            request("DELETE",permissions+"/"+id,null,null);
        }
    }
}
