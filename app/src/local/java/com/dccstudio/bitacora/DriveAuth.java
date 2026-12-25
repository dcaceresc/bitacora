package com.dccstudio.bitacora;

import android.content.*;

final class DriveAuth {
    static void start(MainActivity a,String email) {}
    static boolean accepted(MainActivity a,Intent data) { return false; }
    static String token(Context c,String email) { throw new SecurityException(); }
}
