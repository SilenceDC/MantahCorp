package com.silencedc.mantahcorp.client.center;

import com.silencedc.mantahcorp.center.ScreenState;
import com.silencedc.mantahcorp.client.tracking.TrackingClient;
import com.silencedc.mantahcorp.network.CenterPayloads;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;

/** Somebody works at a console. The wall of monitors shows the same page, and Shift ends it. */
public final class CenterScreen extends Screen {
    private static final int SAY_SO = 20;
    private static final int LEAST_PAUSE = 4;

    private final BlockPos console;
    private final CenterView view;
    private ScreenState told;
    private int ticks;
    private int toldAt;
    /** Another screen was opened from here, and it comes back. */
    private boolean visiting;
    private double pressedX;
    private double pressedY;
    private boolean dragged;

    CenterScreen(BlockPos console, int wide, int high, ScreenState state) {
        super(Component.translatable("block.mantahcorp.command_console"));
        this.console = console;
        view = new CenterView(state, Component.translatable("center.mantahcorp.wall", wide, high));
        view.visit = open -> {
            visiting = true;
            open.run();
        };
    }

    public CenterView view() {
        return view;
    }

    @Override
    protected void init() {
        visiting = false;
    }

    @Override
    public void tick() {
        ticks++;
        view.tick();
        if (view.showsMap()) {
            TrackingClient.readTerrain();
        }
        if (ticks - toldAt >= SAY_SO || !view.state().equals(told) && ticks - toldAt >= LEAST_PAUSE) {
            told = view.state();
            toldAt = ticks;
            PacketDistributor.sendToServer(new CenterPayloads.Working(console, told));
        }
        if (minecraft != null && minecraft.player != null && minecraft.player.distanceToSqr(console.getCenter()) > 8 * 8) {
            onClose();
        }
    }

    /** Fills the whole window, so there is no world behind it that could be blurred. */
    @Override
    public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        view.draw(graphics, width, height, mouseX, mouseY, true, new CenterView.Clip() {
            @Override
            public void begin(int left, int top, int right, int bottom) {
                graphics.enableScissor(left, top, right, bottom);
            }

            @Override
            public void end() {
                graphics.disableScissor();
            }
        });
    }

    @Override
    public boolean keyPressed(int key, int scan, int modifiers) {
        if (view.isTyping()) {
            return view.type(key) || super.keyPressed(key, scan, modifiers);
        }
        if (key == GLFW.GLFW_KEY_LEFT_SHIFT || key == GLFW.GLFW_KEY_RIGHT_SHIFT || Minecraft.getInstance().options.keyShift.matches(key, scan)) {
            onClose();
            return true;
        }
        return super.keyPressed(key, scan, modifiers);
    }

    @Override
    public boolean charTyped(char letter, int modifiers) {
        return view.type(letter);
    }

    @Override
    public boolean mouseClicked(double x, double y, int button) {
        pressedX = x;
        pressedY = y;
        dragged = false;
        view.press(x, y, button, hasControlDown());
        return true;
    }

    @Override
    public boolean mouseDragged(double x, double y, int button, double moveX, double moveY) {
        dragged |= Math.abs(x - pressedX) + Math.abs(y - pressedY) > 3;
        if (dragged) {
            view.drag(pressedX, pressedY, x, y, moveX, moveY, button);
        }
        return true;
    }

    @Override
    public boolean mouseReleased(double x, double y, int button) {
        view.release(pressedX, pressedY, x, y, button, dragged, hasControlDown());
        dragged = false;
        return true;
    }

    @Override
    public boolean mouseScrolled(double x, double y, double scrollX, double scrollY) {
        view.scroll(x, y, scrollY);
        return true;
    }

    @Override
    public void removed() {
        view.close();
        if (!visiting) {
            PacketDistributor.sendToServer(CenterPayloads.Leave.INSTANCE);
        }
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
