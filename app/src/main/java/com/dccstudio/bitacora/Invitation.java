package com.dccstudio.bitacora;

import java.net.*;
import java.util.UUID;
import javax.net.ssl.SSLException;

final class Invitation {
    final String host, pin, member;

    Invitation(String text) {
        String[] parts = text.split("[|]", -1);
        if (parts.length != 3 || !parts[0].matches("[0-9]{1,3}([.][0-9]{1,3}){3}") ||
                !parts[1].matches("[A-Za-z0-9_-]{43}") || parts[2].length() != 36 ||
                !UUID.fromString(parts[2]).toString().equals(parts[2]))
            throw new IllegalArgumentException();
        host = parts[0];
        pin = parts[1];
        member = parts[2];
    }

    String encoded() { return host+"|"+pin+"|"+member; }

    static String clean(String text) {
        return text.replaceAll("[\\s\\p{Cf}\\p{Z}]", "");
    }

    static String error(Exception e) {
        if (e instanceof SecurityException) return "Revisa el ID del hogar y el código de acceso.";
        if (e instanceof NoRouteToHostException) return "Conecta ambos teléfonos a la misma red local.";
        if (e instanceof SSLException) return "No se pudo verificar el hogar. Revisa los datos con el dueño.";
        if (e instanceof SocketTimeoutException) return "El hogar no respondió a tiempo. Vuelve a intentarlo.";
        return "No se encontró el hogar. Verifica el ID y deja Bitácora abierta en el teléfono del dueño en la misma red.";
    }
}
