package com.dccstudio.bitacora;

import org.junit.Test;
import static org.junit.Assert.*;

public class PaletteTest {
    @Test public void explicitModeOverridesSystem() {
        for (boolean dark : new boolean[]{false, true}) {
            assertEquals(dark, new Palette(Palette.Mode.SYSTEM, dark).dark);
            assertFalse(new Palette(Palette.Mode.LIGHT, dark).dark);
            assertTrue(new Palette(Palette.Mode.DARK, dark).dark);
        }
    }

    @Test public void textHasReadableContrastInBothThemes() {
        for (boolean dark : new boolean[]{false, true}) {
            Palette p = new Palette(Palette.Mode.SYSTEM, dark);
            for (int background : new int[]{p.surface, p.canvas, p.tint}) {
                contrast(p.text, background);
                contrast(p.muted, background);
                contrast(p.accent, background);
            }
            contrast(p.warning, p.surface);
            contrast(p.onAccent, p.accent);
            contrast(p.onBadge, p.badge);
        }
    }

    private static void contrast(int foreground, int background) {
        double a = luminance(foreground), b = luminance(background);
        double ratio = (Math.max(a,b) + 0.05) / (Math.min(a,b) + 0.05);
        assertTrue(String.format("%08x on %08x = %.2f", foreground, background, ratio), ratio >= 4.5);
    }

    private static double luminance(int rgb) {
        return 0.2126 * linear(rgb >> 16) + 0.7152 * linear(rgb >> 8) + 0.0722 * linear(rgb);
    }

    private static double linear(int channel) {
        double c = (channel & 255) / 255.0;
        return c <= 0.04045 ? c / 12.92 : Math.pow((c + 0.055) / 1.055, 2.4);
    }
}
