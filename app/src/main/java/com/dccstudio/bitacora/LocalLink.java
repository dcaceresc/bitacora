package com.dccstudio.bitacora;

import android.content.Context;
import android.net.*;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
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
    private static final String ALIAS = "bitacora";
    private volatile ServerSocket listener;
    private volatile boolean closed;
    private volatile String prefix;

    static InetAddress wifi(Context c) throws IOException {
        ConnectivityManager cm = c.getSystemService(ConnectivityManager.class);
        Network network = cm.getActiveNetwork();
        NetworkCapabilities caps = cm.getNetworkCapabilities(network);
        LinkProperties link = cm.getLinkProperties(network);
        if (caps != null && caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) && link != null) {
            for (LinkAddress a : link.getLinkAddresses()) {
                InetAddress ip = a.getAddress();
                if (ip instanceof Inet4Address && ip.isSiteLocalAddress()) return ip;
            }
        }
        throw new IOException("Conéctate a la red Wi-Fi de la casa.");
    }

    private static String pin(java.security.cert.Certificate cert) throws GeneralSecurityException {
        return Base64.getUrlEncoder().withoutPadding().encodeToString(
                MessageDigest.getInstance("SHA-256").digest(cert.getEncoded()));
    }

    String invitation(String key) {
        return prefix == null ? null : prefix + key;
    }

    void serve(Context c, Runnable changed) throws Exception {
        InetAddress ip = wifi(c);
        KeyStore keys = KeyStore.getInstance("AndroidKeyStore");
        keys.load(null);
        if (!keys.containsAlias(ALIAS)) {
            KeyPairGenerator gen = KeyPairGenerator.getInstance("EC", "AndroidKeyStore");
            gen.initialize(new KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_SIGN)
                    .setDigests(KeyProperties.DIGEST_SHA256, KeyProperties.DIGEST_SHA384,
                            KeyProperties.DIGEST_SHA512).build());
            gen.generateKeyPair();
        }
        KeyManagerFactory km = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm());
        km.init(keys, null);
        SSLContext tls = SSLContext.getInstance("TLS");
        tls.init(km.getKeyManagers(), null, null);
        try (ServerSocket server = tls.getServerSocketFactory().createServerSocket()) {
            listener = server;
            if (closed) return;
            server.setReuseAddress(true);
            server.bind(new InetSocketAddress(ip, PORT));
            prefix = ip.getHostAddress()+"|"+pin(keys.getCertificate(ALIAS))+"|";
            changed.run();
            while (!closed) {
                try (Socket socket = server.accept()) {
                    socket.setSoTimeout(5000);
                    JSONObject request = read(socket);
                    JSONObject response;
                    synchronized (Store.class) {
                        if (closed) return;
                        JSONObject house = Store.read(c);
                        response = House.sync(house, request.getString("key"), request.getJSONArray("done"));
                        Store.save(c, house);
                    }
                    changed.run();
                    write(socket, response);
                } catch (IOException | JSONException | SecurityException badRequest) {
                    if (server.isClosed()) return;
                }
            }
        } finally { prefix = null; }
    }

    static JSONObject fetch(Context c, String code, JSONArray done) throws Exception {
        String[] parts = code.split("[|]", -1);
        if (parts.length != 3 || !parts[0].matches("[0-9.]{7,15}") ||
                !parts[1].matches("[A-Za-z0-9_-]{43}") || !parts[2].matches("[a-f0-9-]{36}"))
            throw new IllegalArgumentException("Revisa la invitación.");
        wifi(c);
        InetAddress ip = InetAddress.getByName(parts[0]);
        if (!(ip instanceof Inet4Address) || !ip.isSiteLocalAddress()) throw new IOException();
        // The invitation pins the owner's self-signed certificate before sending the member key.
        X509TrustManager trust = new X509TrustManager() {
            public X509Certificate[] getAcceptedIssuers() { return new X509Certificate[0]; }
            public void checkClientTrusted(X509Certificate[] chain, String auth) throws CertificateException {
                throw new CertificateException();
            }
            public void checkServerTrusted(X509Certificate[] chain, String auth) throws CertificateException {
                try {
                    if (chain != null && chain.length > 0 && parts[1].equals(pin(chain[0]))) return;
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
            write(socket, new JSONObject().put("key", parts[2]).put("done", done));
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
        prefix = null;
        try { if (listener != null) listener.close(); } catch (IOException ignored) {}
    }
}
