package com.silencedc.mantahcorp.client.medical;

import com.silencedc.mantahcorp.client.tablet.TabletLayout.Rect;

/** Where everything goes on the scanner's screen, in GUI pixels. Tests prove that it fits every window. */
public record ScanLayout(Rect panel, Rect header, Rect figure, Rect facts, Rect advice, Rect buttons) {
    public static final int LINE = 11;
    /** Bars and lines of text next to the figure. */
    public static final int LINES = 11;
    private static final int GAP = 4;
    private static final int BUTTON = 16;

    public static ScanLayout compute(int screenWidth, int screenHeight) {
        int width = Math.min(screenWidth - 20, 380);
        int height = Math.min(screenHeight - 20, 220);
        Rect panel = new Rect((screenWidth - width) / 2, (screenHeight - height) / 2, width, height);
        int x = panel.x() + 10;
        int wide = width - 20;
        Rect header = new Rect(x, panel.y() + 8, wide, 12);
        Rect buttons = new Rect(x, panel.bottom() - 9 - BUTTON, wide, BUTTON);
        Rect advice = new Rect(x, buttons.y() - GAP - 24, wide, 24);
        int top = header.bottom() + GAP;
        int tall = advice.y() - GAP - top;
        int left = wide * 2 / 5;
        return new ScanLayout(panel, header, new Rect(x, top, left, tall), new Rect(x + left + 6, top, wide - left - 6, tall), advice, buttons);
    }

    public Rect button(int column, int columns) {
        int wide = (buttons.width() - (columns - 1) * GAP) / columns;
        return new Rect(buttons.x() + column * (wide + GAP), buttons.y(), wide, BUTTON);
    }

    public Rect line(int index) {
        return new Rect(facts.x(), facts.y() + index * LINE, facts.width(), LINE);
    }
}
