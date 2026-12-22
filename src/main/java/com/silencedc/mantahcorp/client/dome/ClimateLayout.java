package com.silencedc.mantahcorp.client.dome;

import com.silencedc.mantahcorp.client.tablet.TabletLayout.Rect;

/** Where everything on the climate screen goes, in GUI pixels. Tests prove that it fits every window. */
public record ClimateLayout(Rect panel, Rect header, Rect temperature, Rect pictures, Rect status, Rect controls, int row) {
    static final int ROWS = 7;
    private static final int GAP = 3;

    public static ClimateLayout compute(int screenWidth, int screenHeight) {
        int width = Math.min(screenWidth - 20, 420);
        int height = Math.min(screenHeight - 20, 240);
        Rect panel = new Rect((screenWidth - width) / 2, (screenHeight - height) / 2, width, height);
        Rect header = new Rect(panel.x() + 10, panel.y() + 8, width - 20, 12);
        int top = header.bottom() + 6;
        int tall = panel.bottom() - 9 - top;
        Rect temperature = new Rect(panel.x() + 10, top, 14, tall);
        Rect pictures = new Rect(temperature.right() + 8, top, Math.clamp(width / 4, 76, 104), tall);
        int left = pictures.right() + 8;
        int row = Math.min((tall - 14) / ROWS, 24);
        int controlsTall = ROWS * row - 2;
        Rect controls = new Rect(left, panel.bottom() - 9 - controlsTall, panel.right() - 10 - left, controlsTall);
        Rect status = new Rect(left, top, controls.width(), controls.y() - 4 - top);
        return new ClimateLayout(panel, header, temperature, pictures, status, controls, row);
    }

    public Rect picture(int index, int count) {
        int tall = (pictures.height() - (count - 1) * GAP) / count;
        return new Rect(pictures.x(), pictures.y() + index * (tall + GAP), pictures.width(), tall);
    }

    /** One cell of a row of controls with this many equal columns. */
    public Rect control(int row, int column, int columns) {
        int wide = (controls.width() - (columns - 1) * GAP) / columns;
        return new Rect(controls.x() + column * (wide + GAP), controls.y() + row * this.row, wide, this.row - 2);
    }
}
