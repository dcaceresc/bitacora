package com.dccstudio.bitacora;

import android.content.Context;
import android.net.nsd.*;
import java.io.IOException;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.*;

final class HomeDiscovery {
    private static final String TYPE="_bitacora._tcp.";
    private final NsdManager manager;
    private final String name;
    private final CompletableFuture<NsdServiceInfo> found=new CompletableFuture<>();

    HomeDiscovery(Context context,String id) {
        manager=context.getSystemService(NsdManager.class);
        name="Bitacora-"+id;
    }

    private final NsdManager.RegistrationListener registration=new NsdManager.RegistrationListener() {
        public void onRegistrationFailed(NsdServiceInfo service,int error) {
            found.completeExceptionally(new IOException("No se pudo anunciar el hogar."));
        }
        public void onServiceRegistered(NsdServiceInfo service) { found.complete(service); }
        public void onServiceUnregistered(NsdServiceInfo service) {}
        public void onUnregistrationFailed(NsdServiceInfo service,int error) {}
    };

    void advertise(int port,String pin,String proof) throws Exception {
        NsdServiceInfo service=new NsdServiceInfo();
        service.setServiceName(name);
        service.setServiceType(TYPE);
        service.setPort(port);
        service.setAttribute("pin",pin);
        service.setAttribute("proof",proof);
        manager.registerService(service,NsdManager.PROTOCOL_DNS_SD,registration);
        found.get(8,TimeUnit.SECONDS);
    }

    void stop() {
        try { manager.unregisterService(registration); }
        catch (IllegalArgumentException ignored) {}
    }

    private final NsdManager.DiscoveryListener listener=new NsdManager.DiscoveryListener() {
        public void onDiscoveryStarted(String type) {}
        public void onDiscoveryStopped(String type) {}
        public void onStartDiscoveryFailed(String type,int error) { found.completeExceptionally(new IOException()); }
        public void onStopDiscoveryFailed(String type,int error) {}
        public void onServiceLost(NsdServiceInfo service) {}
        public void onServiceFound(NsdServiceInfo service) {
            if (!service.getServiceName().startsWith(name) || found.isDone()) return;
            manager.resolveService(service,new NsdManager.ResolveListener() {
                public void onResolveFailed(NsdServiceInfo info,int error) {}
                public void onServiceResolved(NsdServiceInfo info) { found.complete(info); }
            });
        }
    };

    private String field(NsdServiceInfo service,String key) throws IOException {
        byte[] value=service.getAttributes().get(key);
        if (value==null) throw new IOException();
        return new String(value,StandardCharsets.US_ASCII);
    }

    Invitation find(String id,String access,String member,String previousPin) throws Exception {
        manager.discoverServices(TYPE,NsdManager.PROTOCOL_DNS_SD,listener);
        try {
            NsdServiceInfo service=found.get(10,TimeUnit.SECONDS);
            String pin=field(service,"pin");
            if (previousPin!=null ? !previousPin.equals(pin) :
                    !HomeAccess.proof(id,access,pin).equals(field(service,"proof"))) throw new SecurityException();
            InetAddress address=service.getHost();
            if (android.os.Build.VERSION.SDK_INT>=34)
                for (InetAddress host:service.getHostAddresses())
                    if (host instanceof Inet4Address && host.isSiteLocalAddress()) { address=host; break; }
            if (!(address instanceof Inet4Address) || !address.isSiteLocalAddress()) throw new IOException();
            return new Invitation(address.getHostAddress()+"|"+pin+"|"+member);
        } finally {
            try { manager.stopServiceDiscovery(listener); } catch (IllegalArgumentException ignored) {}
        }
    }
}
