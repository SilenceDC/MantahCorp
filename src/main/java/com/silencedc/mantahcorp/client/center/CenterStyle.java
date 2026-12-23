package com.silencedc.mantahcorp.client.center;

import com.silencedc.mantahcorp.tablet.TabletRow.Tone;

/** Colors of the command center: graphite, with amber for what is chosen and cyan for what is alive. */
final class CenterStyle {
    static final int BACK = 0xFF0B0E11;
    static final int BAR = 0xFF1A2026;
    static final int PANEL = 0xFF12171B;
    static final int PANEL_LIT = 0xFF212A31;
    static final int BUTTON = 0xFF1D252B;
    static final int BUTTON_LIT = 0xFF33404A;
    static final int LINE = 0xFF2C3740;
    static final int TEXT = 0xFFD3DCE2;
    static final int BRIGHT = 0xFFFFFFFF;
    static final int MUTED = 0xFF7D8C97;
    static final int AMBER = 0xFFFFB23E;
    static final int CYAN = 0xFF53D6E6;
    static final int GREEN = 0xFF5FD68A;
    static final int RED = 0xFFFF5A4E;
    static final int RED_DARK = 0xFF5A1D1C;

    static int color(Tone tone) {
        return switch (tone) {
            case NORMAL -> CYAN;
            case GOOD -> GREEN;
            case WARNING -> AMBER;
            case ALERT -> RED;
            case MUTED -> MUTED;
        };
    }

    private CenterStyle() {}
}
