package com.silencedc.mantahcorp.client.tablet;

import com.silencedc.mantahcorp.client.tablet.TabletLayout.Rect;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;

import java.util.function.IntConsumer;
import java.util.function.IntFunction;

/** A slider for whole numbers in the tablet's style. */
public final class TabletSlider extends AbstractSliderButton {
    private final int least;
    private final int most;
    private final IntFunction<Component> label;
    private final IntConsumer moved;
    private final Runnable released;

    /** {@code moved} hears every step, and {@code released} only the end of a drag. */
    public TabletSlider(Rect area, int least, int most, int now, IntFunction<Component> label, IntConsumer moved, Runnable released) {
        super(area.x(), area.y(), area.width(), area.height(), CommonComponents.EMPTY, (double) (now - least) / (most - least));
        this.least = least;
        this.most = most;
        this.label = label;
        this.moved = moved;
        this.released = released;
        updateMessage();
    }

    private int number() {
        return least + (int) Math.round(value * (most - least));
    }

    @Override
    protected void updateMessage() {
        setMessage(label.apply(number()));
    }

    @Override
    protected void applyValue() {
        moved.accept(number());
    }

    @Override
    public void onRelease(double mouseX, double mouseY) {
        super.onRelease(mouseX, mouseY);
        released.run();
    }

    @Override
    public boolean keyPressed(int key, int scan, int modifiers) {
        boolean used = super.keyPressed(key, scan, modifiers);
        if (used) {
            released.run();
        }
        return used;
    }

    @Override
    public void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        boolean lit = active && isHoveredOrFocused();
        graphics.fill(getX(), getY(), getX() + width, getY() + height, TabletStyle.PANEL);
        int filled = getX() + (int) (value * (width - 3));
        graphics.fill(getX(), getY(), filled, getY() + height, lit ? TabletStyle.BUTTON_LIT : TabletStyle.BUTTON);
        graphics.fill(filled, getY(), filled + 3, getY() + height, active ? TabletStyle.EDGE : TabletStyle.EDGE_DIM);
        // A dark edge, because the handle can stand behind the words.
        for (int i = -1; i <= 1; i += 2) {
            TabletStyle.text(graphics, Minecraft.getInstance().font, getMessage(), getX() + 7 + i, getY() + (height - 8) / 2, width - 12, TabletStyle.SCREEN);
            TabletStyle.text(graphics, Minecraft.getInstance().font, getMessage(), getX() + 7, getY() + (height - 8) / 2 + i, width - 12, TabletStyle.SCREEN);
        }
        TabletStyle.text(graphics, Minecraft.getInstance().font, getMessage(), getX() + 7, getY() + (height - 8) / 2, width - 12,
                active ? TabletStyle.TEXT_BRIGHT : TabletStyle.TEXT_MUTED);
    }
}
