package com.silencedc.mantahcorp.client.tablet;

import com.silencedc.mantahcorp.client.tablet.TabletLayout.Rect;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.network.chat.Component;

/** A flat button in the tablet's style. Selected buttons are lit. */
public final class TabletButton extends AbstractButton {
    private final Runnable action;
    public boolean selected;
    /** Drawn in red, for actions that stop everything. */
    public boolean alarm;

    public TabletButton(Rect area, Component label, Runnable action) {
        super(area.x(), area.y(), area.width(), area.height(), label);
        this.action = action;
    }

    @Override
    public void onPress() {
        action.run();
    }

    @Override
    protected void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        boolean lit = active && (selected || isHoveredOrFocused());
        graphics.fill(getX(), getY(), getX() + width, getY() + height, alarm && active ? lit ? TabletStyle.ALARM_LIT : TabletStyle.ALARM : lit ? TabletStyle.BUTTON_LIT : TabletStyle.BUTTON);
        graphics.fill(getX(), getY(), getX() + 2, getY() + height, selected ? TabletStyle.EDGE : TabletStyle.EDGE_DIM);
        int color = !active ? TabletStyle.TEXT_MUTED : lit ? TabletStyle.TEXT_BRIGHT : TabletStyle.TEXT;
        TabletStyle.text(graphics, Minecraft.getInstance().font, getMessage(),
                getX() + 7, getY() + (height - 8) / 2, width - 10, color);
    }

    @Override
    protected void updateWidgetNarration(NarrationElementOutput output) {
        defaultButtonNarrationText(output);
    }
}
