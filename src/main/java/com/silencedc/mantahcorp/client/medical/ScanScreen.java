package com.silencedc.mantahcorp.client.medical;

import com.silencedc.mantahcorp.client.tablet.TabletButton;
import com.silencedc.mantahcorp.client.tablet.TabletLayout.Rect;
import com.silencedc.mantahcorp.client.tablet.TabletStyle;
import com.silencedc.mantahcorp.client.tracking.HologramFigures;
import com.silencedc.mantahcorp.client.tracking.TrackingClient;
import com.silencedc.mantahcorp.medical.ScanReport;
import com.silencedc.mantahcorp.medical.Triage;
import com.silencedc.mantahcorp.medical.Vitals;
import com.silencedc.mantahcorp.network.TabletPayloads.Perform;
import com.silencedc.mantahcorp.tablet.TabletAction;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.util.Mth;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.Locale;

/** The result of one scan: the figure of the dinosaur, everything about its body, and what to do. */
public final class ScanScreen extends Screen {
    private static final int SWEEP = 60;

    private final ScanReport report;
    private ScanLayout layout;

    public ScanScreen(ScanReport report) {
        super(text("title"));
        this.report = report;
    }

    public ScanReport report() {
        return report;
    }

    @Override
    protected void init() {
        layout = ScanLayout.compute(width, height);
        TabletButton help = addRenderableWidget(new TabletButton(layout.button(0, 3), Component.translatable("tablet.mantahcorp.action.medical_dispatch"), () -> {
            PacketDistributor.sendToServer(new Perform(TabletAction.MEDICAL_DISPATCH, report.id()));
            onClose();
        }));
        help.active = report.registered() && (report.care().isEmpty() || report.care().equals("waiting") || report.care().equals("dismissed"));
        TabletButton profile = addRenderableWidget(new TabletButton(layout.button(1, 3), Component.translatable("tablet.mantahcorp.action.dinosaur_profile"), () -> {
            onClose();
            TrackingClient.openDinosaur(report.id());
        }));
        profile.active = report.registered();
        addRenderableWidget(new TabletButton(layout.button(2, 3), Component.translatable("tablet.mantahcorp.profile.done"), this::onClose));
    }

    @Override
    public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        TabletStyle.tablet(graphics, layout.panel());
        Rect h = layout.header();
        Component name = report.registered() ? Component.literal(report.name() + "  " + report.tag()) : text("unregistered");
        TabletStyle.text(graphics, font, name, h.x(), h.y() + 2, h.width() / 2, TabletStyle.TEXT_BRIGHT);
        Component species = Component.literal(report.speciesName());
        int wide = Math.min(font.width(species), h.width() / 2 - 6);
        TabletStyle.text(graphics, font, species, h.right() - wide, h.y() + 2, wide, TabletStyle.EDGE);
        figure(graphics, partialTick);
        facts(graphics);
        advice(graphics);
    }

    private int color() {
        return switch (report.vitals().triage()) {
            case HEALTHY -> 0xFF5CE07A;
            case SCRATCHED -> 0xFFB7E05C;
            case LIGHT -> 0xFFFFC24A;
            case SERIOUS -> 0xFFFF8A3D;
            case CRITICAL -> 0xFFFF4A44;
        };
    }

    /** A line of light goes up and down over the figure. */
    private void figure(GuiGraphics graphics, float partialTick) {
        Rect f = layout.figure();
        graphics.fill(f.x(), f.y(), f.right(), f.bottom(), 0x80103A7A);
        if (minecraft.level == null) {
            return;
        }
        float time = minecraft.level.getGameTime() % 72000 + partialTick;
        int c = color();
        HologramFigures.of(report.species(), minecraft.level).ifPresent(figure -> HologramFigures.draw(graphics, figure, f.x() + f.width() / 2F, f.bottom() - 8,
                f.width() - 10, f.height() - 16, time * 0.02F, Mth.lerp(0.5F, 0.4F, (c >> 16 & 255) / 255F), Mth.lerp(0.5F, 0.85F, (c >> 8 & 255) / 255F),
                Mth.lerp(0.5F, 1, (c & 255) / 255F)));
        float part = Mth.abs(time % (2 * SWEEP) / SWEEP - 1);
        int y = f.y() + 2 + (int) ((f.height() - 6) * part);
        graphics.fillGradient(f.x() + 2, Math.max(f.y(), y - 7), f.right() - 2, y, 0x004FE3FF, 0x504FE3FF);
        graphics.fill(f.x() + 2, y, f.right() - 2, y + 1, 0xFFB6F6FF);
        graphics.fill(f.x(), f.bottom() - 1, f.right(), f.bottom(), TabletStyle.EDGE_DIM);
    }

    private void facts(GuiGraphics graphics) {
        Vitals v = report.vitals();
        bar(graphics, 0, Component.translatable("tablet.mantahcorp.profile.health", one(v.health()), one(v.maxHealth())), v.fraction(), color());
        bar(graphics, 1, text("fed", v.energy()), v.energy() / 100F, 0xFF9A7A2A);
        bar(graphics, 2, text("water", v.water()), v.water() / 100F, 0xFF2E7FC0);
        line(graphics, 3, text("condition", Component.translatable("tablet.mantahcorp.triage." + v.triage().name().toLowerCase(Locale.ROOT))), color());
        line(graphics, 4, text("age", v.days(), text(v.male() ? "male" : v.pregnant() ? "pregnant" : "female")), TabletStyle.TEXT);
        line(graphics, 5, text("growth", report.growth(), report.stage().isEmpty() ? "-" : Character.toUpperCase(report.stage().charAt(0)) + report.stage().substring(1)), TabletStyle.TEXT);
        line(graphics, 6, Component.translatable("tablet.mantahcorp.profile." + (v.asleep() ? "is_asleep" : "is_awake")), TabletStyle.TEXT);
        line(graphics, 7, ailments(v), v.ill() ? TabletStyle.WARNING : TabletStyle.TEXT);
        line(graphics, 8, Component.translatable("tablet.mantahcorp.profile." + (report.tracked() ? "is_tracked" : "not_tracked")), TabletStyle.TEXT);
        line(graphics, 9, report.chip().equals("none") ? Component.translatable("tablet.mantahcorp.profile.no_chip")
                : Component.translatable("tablet.mantahcorp.profile.chip", Component.translatable("tablet.mantahcorp.status." + report.chip())), TabletStyle.TEXT);
        line(graphics, 10, report.care().isEmpty() ? text("no_care") : text("in_care", Component.translatable("tablet.mantahcorp.status.care_" + report.care())), TabletStyle.TEXT);
    }

    private static Component ailments(Vitals v) {
        MutableComponent list = Component.empty();
        for (String ailment : v.ailments()) {
            add(list, Component.translatable(ailment));
        }
        if (v.starving()) {
            add(list, text("starving"));
        }
        if (v.dehydrated()) {
            add(list, text("dehydrated"));
        }
        return list.getSiblings().isEmpty() ? text("no_illness") : text("illness", list);
    }

    private static void add(MutableComponent list, Component next) {
        if (!list.getSiblings().isEmpty()) {
            list.append(", ");
        }
        list.append(next);
    }

    private void advice(GuiGraphics graphics) {
        Rect a = layout.advice();
        int color = color();
        graphics.fill(a.x(), a.y(), a.right(), a.bottom(), TabletStyle.PANEL);
        graphics.fill(a.x(), a.y(), a.x() + 2, a.bottom(), color);
        TabletStyle.text(graphics, font, text(report.needsAttention() ? "attention" : report.vitals().triage() == Triage.HEALTHY ? "fine" : "nearly_fine"),
                a.x() + 7, a.y() + 3, a.width() - 12, color);
        TabletStyle.text(graphics, font, text("advice_" + report.advice()), a.x() + 7, a.y() + 13, a.width() - 12, TabletStyle.TEXT_BRIGHT);
    }

    private void line(GuiGraphics graphics, int index, Component text, int color) {
        Rect l = layout.line(index);
        if (l.bottom() <= layout.facts().bottom() + 1) {
            TabletStyle.text(graphics, font, text, l.x() + 1, l.y() + 1, l.width() - 2, color);
        }
    }

    private void bar(GuiGraphics graphics, int index, Component text, float full, int color) {
        Rect l = layout.line(index);
        graphics.fill(l.x(), l.y(), l.right(), l.bottom() - 1, TabletStyle.PANEL);
        graphics.fill(l.x(), l.y(), l.x() + (int) (l.width() * Mth.clamp(full, 0, 1)), l.bottom() - 1, (color & 0xFFFFFF) | 0xA0000000);
        TabletStyle.text(graphics, font, text, l.x() + 3, l.y() + 1, l.width() - 6, TabletStyle.TEXT_BRIGHT);
    }

    /** Small ones have so little health that halves matter. */
    private static String one(float value) {
        return value >= 20 || value == Math.round(value) ? Integer.toString(Math.round(value)) : "%.1f".formatted(Locale.ROOT, value);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    private static MutableComponent text(String key, Object... args) {
        return Component.translatable("tablet.mantahcorp.scan." + key, args);
    }
}
