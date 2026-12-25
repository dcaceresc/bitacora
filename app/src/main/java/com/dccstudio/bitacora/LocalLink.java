package com.dccstudio.bitacora;

import android.content.Context;
import android.net.*;
import java.io.*;
import java.net.*;
import java.security.*;
import java.security.cert.CertificateException;
import java.security.cert.X509Certificate;
import java.util.Base64;
import javax.net.ssl.*;
import org.json.*;

final class LocalLink implements Closeable {
    private static final int PORT = 42371;
    private volatile ServerSocket listener;
    private volatile boolean closed;


    static InetAddress wifi(Context c) throws IOException {
        ConnectivityManager cm = c.getSystemService(ConnectivityManager.class);
        Network network = cm.getActiveNetwork();
        if (network == null) throw new NoRouteToHostException();
        NetworkCapabilities caps = cm.getNetworkCapabilities(network);
        LinkProperties link = cm.getLinkProperties(network);
        if (caps != null && caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) && link != null) {
            for (LinkAddress a : link.getLinkAddresses()) {
                InetAddress ip = a.getAddress();
                if (ip instanceof Inet4Address && ip.isSiteLocalAddress()) return ip;
            }
        }
        throw new NoRouteToHostException();
    }

    private static String pin(java.security.cert.Certificate cert) throws GeneralSecurityException {
        return Base64.getUrlEncoder().withoutPadding().encodeToString(
                MessageDigest.getInstance("SHA-256").digest(cert.getEncoded()));
    }

    void serve(Context c, Runnable changed) throws Exception {
        InetAddress ip = wifi(c);
        String id,access;
        synchronized (Store.class) {
            if (closed || !Store.prefs(c).getString("code","").isEmpty()) return;
            JSONObject home=Store.read(c);
            id=home.getString("homeId");
            access=home.getString("access");
        }
        HomeDiscovery discovery=new HomeDiscovery(c,id);
        HouseIdentity identity = HouseIdentity.load();
        SSLContext tls = SSLContext.getInstance("TLS");
        tls.init(new KeyManager[]{identity}, null, null);
        try (ServerSocket server = tls.getServerSocketFactory().createServerSocket()) {
            listener = server;
            if (closed) return;
            server.setReuseAddress(true);
            server.bind(new InetSocketAddress(ip, PORT));
            String fingerprint=pin(identity.certificate);
            discovery.advertise(PORT,fingerprint,HomeAccess.proof(id,access,fingerprint));
            changed.run();
            while (!closed) {
                try (Socket socket = server.accept()) {
                    socket.setSoTimeout(5000);
                    JSONObject request = read(socket);
                    JSONObject response;
                    boolean updated;
                    synchronized (Store.class) {
                        if (closed) return;
                        JSONObject house = Store.read(c);
                        if (house==null || !id.equals(house.optString("homeId")) ||
                                !Store.prefs(c).getString("code","").isEmpty()) return;
                        String member=request.getString("key");
                        if (request.has("access")) {
                            response=HomeAccess.join(house,request.getString("homeId"),request.getString("access"),
                                    request.getString("name"),member);
                        } else if (!id.equals(request.optString("homeId",id))) {
                            response=new JSONObject().put("otherHome",true);
                        } else if (!house.getJSONObject("members").has(member)) {
                            response=new JSONObject().put("removed",true).put("homeId",id);
                        } else if (request.optBoolean("leave")) {
                            HomeAccess.leave(house,member);
                            response=new JSONObject().put("removed",true).put("homeId",id);
                        } else {
                            response=House.sync(house,member,request.getJSONArray("done"),request.optJSONArray("creates"));
                        }
                        updated = !house.toString().equals(Store.prefs(c).getString("data",null));
                        if (updated) Store.save(c, house);
                    }
                    if (updated) changed.run();
                    write(socket, response);
                } catch (IOException | JSONException | SecurityException | IllegalArgumentException | java.time.DateTimeException badRequest) {
                    if (server.isClosed()) return;
                }
            }
        } finally { discovery.stop(); }
    }

    static JSONObject fetch(Context c, Invitation invite, JSONObject request) throws Exception {
        wifi(c);
        InetAddress ip = InetAddress.getByName(invite.host);
        if (!(ip instanceof Inet4Address) || !ip.isSiteLocalAddress()) throw new IllegalArgumentException();
        // The invitation pins the owner's self-signed certificate before sending the member key.
        X509TrustManager trust = new X509TrustManager() {
            public X509Certificate[] getAcceptedIssuers() { return new X509Certificate[0]; }
            public void checkClientTrusted(X509Certificate[] chain, String auth) throws CertificateException {
                throw new CertificateException();
            }
            public void checkServerTrusted(X509Certificate[] chain, String auth) throws CertificateException {
                try {
                    if (chain != null && chain.length > 0 && invite.pin.equals(pin(chain[0]))) return;
                } catch (GeneralSecurityException e) { throw new CertificateException(e); }
                throw new CertificateException("Casa desconocida");
            }
        };
        SSLContext tls = SSLContext.getInstance("TLS");
        tls.init(null, new TrustManager[]{trust}, null);
        try (SSLSocket socket = (SSLSocket) tls.getSocketFactory().createSocket()) {
            socket.connect(new InetSocketAddress(ip, PORT), 5000);
            socket.setSoTimeout(5000);
            socket.startHandshake();
            write(socket,request);
            return read(socket);
        }
    }

    private static JSONObject read(Socket s) throws IOException, JSONException {
        DataInputStream stream = new DataInputStream(s.getInputStream());
        int size = stream.readInt();
        if (size < 1 || size > 1048576) throw new IOException();
        byte[] bytes = new byte[size];
        stream.readFully(bytes);
        return new JSONObject(new String(bytes, "UTF-8"));
    }

    private static void write(Socket s, JSONObject data) throws IOException {
        byte[] bytes = data.toString().getBytes("UTF-8");
        DataOutputStream out = new DataOutputStream(s.getOutputStream());
        out.writeInt(bytes.length);
        out.write(bytes);
        out.flush();
    }

    public void close() {
        closed = true;

        try { if (listener != null) listener.close(); } catch (IOException ignored) {}
    }
}
