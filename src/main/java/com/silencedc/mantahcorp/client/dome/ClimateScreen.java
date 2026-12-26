package com.silencedc.mantahcorp.client.dome;

import com.silencedc.mantahcorp.MantahCorp;
import com.silencedc.mantahcorp.client.tablet.TabletButton;
import com.silencedc.mantahcorp.client.tablet.TabletLayout.Rect;
import com.silencedc.mantahcorp.client.tablet.TabletSlider;
import com.silencedc.mantahcorp.client.tablet.TabletStyle;
import com.silencedc.mantahcorp.dome.Climate;
import com.silencedc.mantahcorp.dome.ClimatePreset;
import com.silencedc.mantahcorp.dome.DomeRecord;
import com.silencedc.mantahcorp.dome.DomeWeather;
import com.silencedc.mantahcorp.network.DomePayloads.Change;
import com.silencedc.mantahcorp.network.DomePayloads.ChangeDome;
import com.silencedc.mantahcorp.network.DomePayloads.SetClimate;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FastColor;
import net.minecraft.util.Mth;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Locale;
import java.util.UUID;

/** The climate of one dome: a temperature bar, a picture for each landscape, and the finer controls. */
public final class ClimateScreen extends Screen {
    private static final int PICTURE_WIDTH = 160;
    private static final int PICTURE_HEIGHT = 90;
    private static final int COLD = 0xFF2F7BFF;
    private static final int MILD = 0xFF8A5CF0;
    private static final int HOT = 0xFFFF3B4E;

    private final UUID dome;
    /** The screen to return to, if it was opened from the tablet. */
    @Nullable
    private final Screen parent;
    private ClimateLayout layout;
    private Climate climate;
    /** What the server last said, to notice when somebody else changes it. */
    private Climate known;
    private boolean sky;
    private boolean supports;
    private final boolean net;
    private boolean holograms;
    private boolean draggingTemperature;
    private boolean sureToRemove;

    /** Two rows of buttons. Every kind of weather has to be in one of them. */
    static final List<List<DomeWeather>> WEATHER = List.of(List.of(DomeWeather.CLEAR, DomeWeather.RAIN, DomeWeather.THUNDERSTORM, DomeWeather.FOG),
            List.of(DomeWeather.SNOW, DomeWeather.BLIZZARD, DomeWeather.SANDSTORM));

    ClimateScreen(DomeRecord dome, @Nullable Screen parent) {
        super(Component.literal(dome.name()));
        this.dome = dome.id();
        this.parent = parent;
        this.climate = dome.climate();
        this.known = dome.climate();
        this.sky = dome.sky();
        this.supports = dome.supports();
        this.net = dome.net();
        this.holograms = dome.holograms();
    }

    public UUID dome() {
        return dome;
    }

    @Override
    protected void init() {
        layout = ClimateLayout.compute(width, height);
        for (int row = 0; row < WEATHER.size(); row++) {
            List<DomeWeather> kinds = WEATHER.get(row);
            for (int i = 0; i < kinds.size(); i++) {
                DomeWeather kind = kinds.get(i);
                TabletButton button = new TabletButton(layout.control(row, i, kinds.size()), text("weather_" + name(kind)), () -> change(climate.with(kind)));
                button.selected = climate.weather() == kind;
                addRenderableWidget(button);
            }
        }
        addRenderableWidget(new TabletSlider(layout.control(2, 0, 1), 0, 100, climate.humidity(), value -> text("humidity", value),
                value -> climate = climate.withHumidity(value), this::send));
        addRenderableWidget(new TabletSlider(layout.control(3, 0, 1), 0, 100, climate.light(), value -> text("light", value),
                value -> climate = climate.withLight(value), this::send));
        TabletSlider time = new TabletSlider(layout.control(4, 0, 1), 0, 95, climate.time() / 250, value -> climate.worldClock() ? text("time_outside") : text("time", clock(value * 250)),
                value -> climate = climate.withClock(false, value * 250), this::send);
        time.active = !climate.worldClock();
        addRenderableWidget(time);

        TabletButton clock = new TabletButton(layout.control(5, 0, 3), text(climate.worldClock() ? "clock_outside" : "clock_own"),
                () -> change(climate.withClock(!climate.worldClock(), climate.time())));
        clock.selected = !climate.worldClock();
        addRenderableWidget(clock);
        TabletButton screens = new TabletButton(layout.control(5, 1, 3), text(net ? "sky_real" : sky ? "sky_on" : "sky_off"),
                () -> PacketDistributor.sendToServer(new ChangeDome(dome, sky ? Change.SKY_OFF : Change.SKY_ON)));
        screens.selected = sky;
        addRenderableWidget(screens);
        TabletButton bars = new TabletButton(layout.control(5, 2, 3), text(supports ? "supports_on" : "supports_off"),
                () -> PacketDistributor.sendToServer(new ChangeDome(dome, supports ? Change.SUPPORTS_OFF : Change.SUPPORTS_ON)));
        bars.selected = supports;
        addRenderableWidget(bars);
        TabletButton panels = new TabletButton(layout.control(6, 0, 3), text(holograms ? "holograms_on" : "holograms_off"),
                () -> PacketDistributor.sendToServer(new ChangeDome(dome, holograms ? Change.HOLOGRAMS_OFF : Change.HOLOGRAMS_ON)));
        panels.selected = holograms;
        addRenderableWidget(panels);
        if (net) {
            // The sky and the weather are the real ones.
            children().forEach(child -> {
                if (child instanceof AbstractWidget widget) {
                    widget.active = false;
                }
            });
        }
        TabletButton remove = new TabletButton(layout.control(6, 1, 3), text(sureToRemove ? "remove_sure" : "remove"), this::remove);
        remove.alarm = true;
        addRenderableWidget(remove);
        addRenderableWidget(new TabletButton(layout.control(6, 2, 3), text("done"), this::onClose));
    }

    private void remove() {
        if (sureToRemove) {
            PacketDistributor.sendToServer(new ChangeDome(dome, Change.REMOVE));
            onClose();
        } else {
            sureToRemove = true;
            rebuildWidgets();
        }
    }

    private void change(Climate to) {
        climate = to;
        send();
        rebuildWidgets();
    }

    private void send() {
        PacketDistributor.sendToServer(new SetClimate(dome, climate));
    }

    @Override
    public void tick() {
        DomeRecord now = ClientDomes.dome(dome).orElse(null);
        if (now == null || now.stage() == DomeRecord.Stage.REMOVING) {
            onClose();
        } else if ((!now.climate().equals(known) || now.sky() != sky || now.supports() != supports || now.holograms() != holograms) && !isDragging() && !draggingTemperature) {
            known = now.climate();
            climate = known;
            sky = now.sky();
            supports = now.supports();
            holograms = now.holograms();
            rebuildWidgets();
        }
    }

    // --- Mouse ---

    @Override
    public boolean mouseClicked(double x, double y, int button) {
        if (button == 0 && !net) {
            Rect bar = layout.temperature();
            if (new Rect(bar.x() - 4, bar.y(), bar.width() + 8, bar.height()).contains(x, y)) {
                draggingTemperature = true;
                heat(y);
                return true;
            }
            ClimatePreset[] presets = ClimatePreset.values();
            for (int i = 0; i < presets.length; i++) {
                if (layout.picture(i, presets.length).contains(x, y)) {
                    change(climate.with(presets[i]));
                    return true;
                }
            }
        }
        return super.mouseClicked(x, y, button);
    }

    @Override
    public boolean mouseDragged(double x, double y, int button, double dx, double dy) {
        if (draggingTemperature) {
            heat(y);
            return true;
        }
        return super.mouseDragged(x, y, button, dx, dy);
    }

    @Override
    public boolean mouseReleased(double x, double y, int button) {
        if (draggingTemperature) {
            draggingTemperature = false;
            send();
            return true;
        }
        return super.mouseReleased(x, y, button);
    }

    private void heat(double y) {
        double up = 1 - Mth.clamp((y - layout.temperature().y()) / (layout.temperature().height() - 1), 0, 1);
        climate = climate.withTemperature(Climate.COLDEST + (int) Math.round(up * (Climate.WARMEST - Climate.COLDEST)));
    }

    // --- Drawing ---

    @Override
    public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        TabletStyle.tablet(graphics, layout.panel());
        Rect header = layout.header();
        Component heading = text("heading", title);
        TabletStyle.text(graphics, font, heading, header.x(), header.y() + 2, header.width() - 60, TabletStyle.TEXT_BRIGHT);
        Component degrees = text("degrees", climate.temperature());
        int wide = font.width(degrees);
        TabletStyle.text(graphics, font, degrees, header.right() - wide, header.y() + 2, wide, temperatureColor(climate.temperature()));
        drawTemperature(graphics);

        ClimatePreset[] presets = ClimatePreset.values();
        for (int i = 0; i < presets.length; i++) {
            drawPicture(graphics, layout.picture(i, presets.length), presets[i], mouseX, mouseY);
        }
        DomeWeather falling = climate.sky();
        Rect status = layout.status();
        DomeRecord now = ClientDomes.dome(dome).orElse(null);
        Component first = now != null && now.stage() == DomeRecord.Stage.BUILDING ? text("still_building") : !sky ? text("sky_is_off") : text("now", text("weather_" + name(falling)));
        TabletStyle.text(graphics, font, first, status.x(), status.y() + 2, status.width(), TabletStyle.EDGE);
        if (falling != climate.weather() && status.height() >= 22) {
            TabletStyle.text(graphics, font, text("turned_" + name(falling), text("weather_" + name(climate.weather()))), status.x(), status.y() + 13, status.width(), TabletStyle.TEXT_MUTED);
        }
    }

    private void drawTemperature(GuiGraphics graphics) {
        Rect bar = layout.temperature();
        graphics.fill(bar.x() - 1, bar.y() - 1, bar.right() + 1, bar.bottom() + 1, TabletStyle.EDGE);
        int middle = bar.y() + bar.height() / 2;
        graphics.fillGradient(bar.x(), bar.y(), bar.right(), middle, HOT, MILD);
        graphics.fillGradient(bar.x(), middle, bar.right(), bar.bottom(), MILD, COLD);
        for (int degrees = Climate.COLDEST; degrees <= Climate.WARMEST; degrees += 10) {
            int y = heightOf(degrees);
            graphics.fill(bar.right() - (degrees == 0 ? 8 : 4), y, bar.right(), y + 1, 0xB0FFFFFF);
        }
        int y = heightOf(climate.temperature());
        graphics.fill(bar.x() - 3, y - 1, bar.right() + 3, y + 2, 0xFFFFFFFF);
    }

    private int heightOf(int degrees) {
        Rect bar = layout.temperature();
        return bar.bottom() - 1 - (degrees - Climate.COLDEST) * (bar.height() - 1) / (Climate.WARMEST - Climate.COLDEST);
    }

    private static int temperatureColor(int degrees) {
        float t = (degrees - Climate.COLDEST) / (float) (Climate.WARMEST - Climate.COLDEST);
        return t < 0.5F ? FastColor.ARGB32.lerp(t * 2, 0xFF7FB0FF, 0xFFD9C8FF) : FastColor.ARGB32.lerp(t * 2 - 1, 0xFFD9C8FF, 0xFFFF8088);
    }

    private void drawPicture(GuiGraphics graphics, Rect area, ClimatePreset preset, int mouseX, int mouseY) {
        boolean chosen = climate.preset() == preset;
        boolean lit = chosen || area.contains(mouseX, mouseY);
        graphics.fill(area.x() - 1, area.y() - 1, area.right() + 1, area.bottom() + 1, lit ? TabletStyle.EDGE : TabletStyle.EDGE_DIM);
        // Cut to the shape of the frame, never stretched.
        int shown = Math.min(PICTURE_HEIGHT, PICTURE_WIDTH * area.height() / area.width());
        graphics.blit(picture(preset), area.x(), area.y(), area.width(), area.height(), 0, PICTURE_HEIGHT - shown - (PICTURE_HEIGHT - shown) / 4F, PICTURE_WIDTH, shown, PICTURE_WIDTH, PICTURE_HEIGHT);
        if (!lit) {
            graphics.fill(area.x(), area.y(), area.right(), area.bottom(), 0x600C2350);
        }
        graphics.fill(area.x(), area.bottom() - 11, area.right(), area.bottom(), 0xB00C2350);
        TabletStyle.text(graphics, font, text("preset_" + name(preset)), area.x() + 4, area.bottom() - 9, area.width() - 6, chosen ? TabletStyle.TEXT_BRIGHT : TabletStyle.TEXT);
    }

    private static ResourceLocation picture(ClimatePreset preset) {
        return MantahCorp.id("textures/gui/climate_" + name(preset) + ".png");
    }

    private static String clock(int time) {
        int minutes = time * 60 / 1000 + 6 * 60;
        return "%02d:%02d".formatted(minutes / 60 % 24, minutes % 60);
    }

    private static String name(Enum<?> value) {
        return value.name().toLowerCase(Locale.ROOT);
    }

    static Component text(String key, Object... args) {
        return Component.translatable("tablet.mantahcorp.dome." + key, args);
    }

    @Override
    public void onClose() {
        minecraft.setScreen(parent);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
