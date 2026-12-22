package com.silencedc.mantahcorp.client.tablet;

import com.silencedc.mantahcorp.client.tablet.TabletLayout.Rect;
import com.silencedc.mantahcorp.tablet.TabletRow.Tone;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;

/** Colors and drawing helpers shared by every tablet page. */
public final class TabletStyle {
    static final int FRAME = 0xFF232A33;
    static final int FRAME_LIGHT = 0xFF8D99A3;
    public static final int SCREEN = 0xFF0C2350;
    static final int GRID = 0xFF13316A;
    public static final int PANEL = 0xFF0F2C63;
    public static final int PANEL_LIT = 0xFF1B4A94;
    public static final int BUTTON = 0xFF143874;
    public static final int BUTTON_LIT = 0xFF2160B4;
    static final int ALARM = 0xFF7A2430;
    static final int ALARM_LIT = 0xFFB5303C;
    public static final int EDGE = 0xFF7DEBFF;
    public static final int EDGE_DIM = 0xFF2F6FB5;
    public static final int TEXT = 0xFFC5E4F7;
    public static final int TEXT_BRIGHT = 0xFFFFFFFF;
    public static final int TEXT_MUTED = 0xFF7D9CC2;

    public static final int WARNING = 0xFFFFC857;

    private static final int CORNER = 7;

    public static int color(Tone tone) {
        return switch (tone) {
            case NORMAL -> TEXT;
            case GOOD -> 0xFF6CF0A0;
            case WARNING -> WARNING;
            case ALERT -> 0xFFFF7A70;
            case MUTED -> TEXT_MUTED;
        };
    }

    /** Draws text that is shortened with an ellipsis instead of ever leaving its space. */
    public static void text(GuiGraphics graphics, Font font, Component text, int x, int y, int maxWidth, int color) {
        if (maxWidth <= 0) {
            return;
        }
        if (font.width(text) <= maxWidth) {
            graphics.drawString(font, text, x, y, color, false);
            return;
        }
        FormattedText ellipsis = FormattedText.of("...");
        FormattedText shortened = FormattedText.composite(
                font.substrByWidth(text, Math.max(0, maxWidth - font.width(ellipsis))), ellipsis);
        graphics.drawString(font, Language.getInstance().getVisualOrder(shortened), x, y, color, false);
    }

    /** The tablet body: a dark frame around a gridded screen with cut corners and a bright outline. */
    public static void tablet(GuiGraphics graphics, Rect panel) {
        chamfered(graphics, panel.x() - 4, panel.y() - 4, panel.right() + 4, panel.bottom() + 4, CORNER + 2, FRAME_LIGHT);
        chamfered(graphics, panel.x() - 3, panel.y() - 3, panel.right() + 3, panel.bottom() + 3, CORNER + 2, FRAME);
        chamfered(graphics, panel.x(), panel.y(), panel.right(), panel.bottom(), CORNER, EDGE);
        chamfered(graphics, panel.x() + 1, panel.y() + 1, panel.right() - 1, panel.bottom() - 1, CORNER, SCREEN);
        for (int x = panel.x() + 16; x < panel.right() - 2; x += 16) {
            graphics.fill(x, panel.y() + CORNER + 1, x + 1, panel.bottom() - CORNER - 1, GRID);
        }
        for (int y = panel.y() + 16; y < panel.bottom() - CORNER; y += 16) {
            graphics.fill(panel.x() + 2, y, panel.right() - 2, y + 1, GRID);
        }
    }

    /** The back of a text field. */
    public static void box(GuiGraphics graphics, Rect area) {
        graphics.fill(area.x(), area.y(), area.right(), area.bottom(), PANEL);
        graphics.fill(area.x(), area.bottom() - 1, area.right(), area.bottom(), EDGE_DIM);
    }

    private static void chamfered(GuiGraphics graphics, int left, int top, int right, int bottom, int cut, int color) {
        for (int i = 0; i < cut; i++) {
            int inset = cut - i;
            graphics.fill(left + inset, top + i, right - inset, top + i + 1, color);
            graphics.fill(left + inset, bottom - i - 1, right - inset, bottom - i, color);
        }
        graphics.fill(left, top + cut, right, bottom - cut, color);
    }

    private TabletStyle() {}
}
