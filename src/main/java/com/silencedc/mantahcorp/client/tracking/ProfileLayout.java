package com.silencedc.mantahcorp.client.tracking;

import com.silencedc.mantahcorp.client.tablet.TabletLayout.Rect;

/** Where everything goes on the screens for one dinosaur and one area, in GUI pixels. Tests prove that it fits every window. */
public record ProfileLayout(Rect panel, Rect header, Rect name, Rect save, Rect left, Rect right, Rect buttons) {
    static final int ROW = 18;
    static final int LINE = 11;
    private static final int GAP = 4;

    /** @param rows of buttons at the bottom */
    public static ProfileLayout compute(int screenWidth, int screenHeight, int rows) {
        int width = Math.min(screenWidth - 20, 440);
        int height = Math.min(screenHeight - 20, 260);
        Rect panel = new Rect((screenWidth - width) / 2, (screenHeight - height) / 2, width, height);
        int x = panel.x() + 10;
        int wide = width - 20;
        Rect header = new Rect(x, panel.y() + 8, wide, 12);
        Rect save = new Rect(x + wide - 64, header.bottom() + GAP, 64, 14);
        Rect name = new Rect(x, save.y(), wide - save.width() - GAP, 14);
        int buttonsTall = rows * ROW - 2;
        Rect buttons = new Rect(x, panel.bottom() - 9 - buttonsTall, wide, buttonsTall);
        int top = name.bottom() + GAP + 1;
        int tall = buttons.y() - GAP - 1 - top;
        int leftWide = Math.clamp(wide * 2 / 5, 100, 160);
        Rect left = new Rect(x, top, leftWide, tall);
        Rect right = new Rect(left.right() + 6, top, wide - leftWide - 6, tall);
        return new ProfileLayout(panel, header, name, save, left, right, buttons);
    }

    public Rect button(int row, int column, int columns) {
        int wide = (buttons.width() - (columns - 1) * GAP) / columns;
        return new Rect(buttons.x() + column * (wide + GAP), buttons.y() + row * ROW, wide, ROW - 2);
    }

    /** Lines of facts at the bottom of the left side. */
    Rect facts(int lines) {
        return new Rect(left.x(), left.bottom() - lines * LINE, left.width(), lines * LINE);
    }

    /** The space above the facts. */
    Rect figure(int lines) {
        return new Rect(left.x(), left.y(), left.width(), left.height() - lines * LINE - GAP);
    }
}
