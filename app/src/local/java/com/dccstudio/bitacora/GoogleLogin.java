package com.dccstudio.bitacora;

// Offline builds do not include the Google SDK or advertise an unusable login.
final class GoogleLogin {
    static final boolean ENABLED = false;
    static void start(MainActivity activity) {}
    static void signOut(MainActivity activity) {}
}
