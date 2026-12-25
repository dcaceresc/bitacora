package com.dccstudio.bitacora;

final class Palette {
    enum Mode { SYSTEM, LIGHT, DARK }

    final boolean dark;
    final int canvas, surface, text, muted, accent, onAccent, tint, divider, warning, badge, onBadge;

    Palette(Mode mode, boolean systemDark) {
        dark = mode == Mode.DARK || (mode == Mode.SYSTEM && systemDark);
        canvas = dark ? 0xff101917 : 0xfff5f6f0;
        surface = dark ? 0xff1b2926 : 0xffffffff;
        text = dark ? 0xffedf6f1 : 0xff192e2a;
        muted = dark ? 0xffb4c8c0 : 0xff536860;
        accent = dark ? 0xff79dec1 : 0xff006956;
        onAccent = dark ? 0xff082e25 : 0xffffffff;
        tint = dark ? 0xff21483e : 0xffdceee5;
        divider = dark ? 0xff3c514b : 0xffdde6df;
        warning = dark ? 0xffffa68f : 0xffa33e28;
        badge = dark ? 0xffffcb80 : 0xffffddac;
        onBadge = 0xff603309;
    }
}
