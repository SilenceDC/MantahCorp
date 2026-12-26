package com.silencedc.mantahcorp.client.tracking;

import com.silencedc.mantahcorp.access.AccessLevel;
import com.silencedc.mantahcorp.client.tablet.TabletButton;
import com.silencedc.mantahcorp.client.tablet.TabletLayout.Rect;
import com.silencedc.mantahcorp.client.tablet.TabletStyle;
import com.silencedc.mantahcorp.core.FacilityPos;
import com.silencedc.mantahcorp.facility.Areas;
import com.silencedc.mantahcorp.network.TabletPayloads.Perform;
import com.silencedc.mantahcorp.network.TabletPayloads.ViewSection;
import com.silencedc.mantahcorp.network.TrackingPayloads.Rename;
import com.silencedc.mantahcorp.network.TrackingPayloads.Transfer;
import com.silencedc.mantahcorp.tablet.TabletAction;
import com.silencedc.mantahcorp.tablet.TabletSection;
import com.silencedc.mantahcorp.tracking.DinosaurProfile;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.util.Mth;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Consumer;

/** Everything about one dinosaur: its figure, how it is, where it has been, and where it belongs. */
public final class ProfileScreen extends Screen {
    private static final int LINES = 7;

    private final UUID dinosaur;
    @Nullable
    private final Screen parent;
    private ProfileLayout layout;
    @Nullable
    private DinosaurProfile profile;
    @Nullable
    private MapView map;
    private final ScrollList areas = new ScrollList();
    private boolean choosing;
    private EditBox name;
    private String typed = "";
    private TabletButton save;
    private TabletButton move;
    private TabletButton bring;
    private TabletButton sedate;
    private TabletButton medical;
    private TabletButton quarantine;
    private boolean subscribed;

    ProfileScreen(UUID dinosaur, @Nullable Screen parent) {
        super(text("title"));
        this.dinosaur = dinosaur;
        this.parent = parent;
    }

    public boolean isLoaded() {
        return profile != null;
    }

    @Override
    protected void init() {
        layout = ProfileLayout.compute(width, height, 2);
        name = nameBox(layout.name(), typed, text -> {
            typed = text;
            refresh();
        });
        addRenderableWidget(name);
        save = addRenderableWidget(new TabletButton(layout.save(), text("rename"), () -> PacketDistributor.sendToServer(new Rename(false, dinosaur, typed))));
        move = addRenderableWidget(new TabletButton(layout.button(0, 0, 3), text("move"), () -> {
            choosing = !choosing;
            refresh();
        }));
        addRenderableWidget(new TabletButton(layout.button(1, 2, 3), text("done"), this::onClose));
        bring = addRenderableWidget(new TabletButton(layout.button(1, 0, 3), Component.translatable("tablet.mantahcorp.action.dinosaur_bring_me"),
                () -> PacketDistributor.sendToServer(new Perform(TabletAction.DINOSAUR_BRING_ME, dinosaur))));
        sedate = addRenderableWidget(new TabletButton(layout.button(0, 1, 3), Component.translatable("tablet.mantahcorp.action.dinosaur_sedate"),
                () -> PacketDistributor.sendToServer(new Perform(TabletAction.DINOSAUR_SEDATE, dinosaur))));
        medical = addRenderableWidget(new TabletButton(layout.button(0, 2, 3), Component.empty(),
                () -> PacketDistributor.sendToServer(new Perform(isDead() ? TabletAction.DINOSAUR_REMOVE : TabletAction.MEDICAL_DISPATCH, dinosaur))));
        quarantine = addRenderableWidget(new TabletButton(layout.button(1, 1, 3), Component.empty(),
                () -> PacketDistributor.sendToServer(new Perform(isStaying() ? TabletAction.MEDICAL_RETURN : TabletAction.MEDICAL_QUARANTINE, dinosaur))));
        if (map == null) {
            map = new MapView(layout.right());
            aim();
        } else {
            map.place(layout.right());
        }
        areas.place(layout.right());
        if (!subscribed) {
            subscribed = true;
            PacketDistributor.sendToServer(new ViewSection(Optional.of(TabletSection.DINOSAURS), Optional.of(dinosaur)));
        }
        refresh();
    }

    static EditBox nameBox(Rect area, String value, Consumer<String> responder) {
        EditBox box = new EditBox(Minecraft.getInstance().font, area.x() + 4, area.y() + 3, area.width() - 8, area.height() - 4, text("name"));
        box.setBordered(false);
        box.setMaxLength(Areas.MAX_NAME);
        box.setValue(value);
        box.setResponder(responder);
        return box;
    }

    void show(Optional<DinosaurProfile> update) {
        if (update.isEmpty()) {
            onClose(); // Somebody took it off the list.
            return;
        }
        if (!update.get().id().equals(dinosaur)) {
            return;
        }
        boolean first = profile == null;
        // Never overwrite what somebody is typing.
        boolean untouched = first || typed.equals(profile.name());
        profile = update.get();
        if (untouched && !typed.equals(profile.name())) {
            typed = profile.name();
            name.setValue(typed);
        }
        map.showTrail(profile.trail());
        if (first) {
            aim();
        }
        List<ScrollList.Line> lines = new ArrayList<>();
        lines.add(new ScrollList.Line(text("no_area"), Component.empty(), TabletStyle.TEXT_MUTED, profile.area().isEmpty()));
        for (DinosaurProfile.AreaChoice choice : profile.areas()) {
            lines.add(new ScrollList.Line(Component.literal(choice.name()), text("population", choice.population()), TabletStyle.EDGE,
                    profile.area().filter(choice.id()::equals).isPresent()));
        }
        areas.show(lines);
        refresh();
    }

    /** Shows the whole trail, or at least the last place. */
    private void aim() {
        if (map == null || profile == null) {
            return;
        }
        FacilityPos last = profile.position();
        double minX = last.x();
        double maxX = last.x();
        double minZ = last.z();
        double maxZ = last.z();
        for (FacilityPos pos : profile.trail()) {
            if (pos.dimension().equals(last.dimension())) {
                minX = Math.min(minX, pos.x());
                maxX = Math.max(maxX, pos.x());
                minZ = Math.min(minZ, pos.z());
                maxZ = Math.max(maxZ, pos.z());
            }
        }
        map.fit(minX, minZ, maxX, maxZ);
    }

    private void refresh() {
        if (quarantine == null) {
            return;
        }
        save.active = profile != null && !typed.isBlank() && !typed.equals(profile.name()) && profile.access().allows(AccessLevel.STAFF);
        move.active = profile != null && profile.body().alive() && profile.access().allows(AccessLevel.SECURITY);
        bring.active = move.active;
        sedate.active = move.active && !profile.body().asleep();
        // The button for help makes room for the only thing that is left to do.
        medical.active = profile != null && profile.access().allows(AccessLevel.SECURITY);
        medical.alarm = isDead();
        medical.setMessage(Component.translatable("tablet.mantahcorp.action." + (isDead() ? "dinosaur_remove" : "medical_dispatch")));
        quarantine.active = move.active;
        quarantine.setMessage(Component.translatable("tablet.mantahcorp.action." + (isStaying() ? "medical_return" : "medical_quarantine")));
        move.selected = choosing;
        move.setMessage(text(choosing ? "back_to_map" : "move"));
    }

    private boolean isDead() {
        return profile != null && !profile.body().alive();
    }

    /** In recovery or quarantine. */
    private boolean isStaying() {
        return profile != null && (profile.status().equals("care_recovering") || profile.status().equals("care_quarantined") || profile.status().equals("care_ready"));
    }

    @Override
    public void tick() {
        TerrainMap.tick(TerrainMap.SURFACE);
    }

    // --- Drawing ---

    @Override
    public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        TabletStyle.tablet(graphics, layout.panel());
        Rect header = layout.header();
        TabletStyle.box(graphics, layout.name());
        if (profile == null) {
            TabletStyle.text(graphics, font, Component.translatable("tablet.mantahcorp.connecting"), header.x(), header.y() + 2, header.width(), TabletStyle.TEXT_MUTED);
            return;
        }
        Component heading = text("heading", profile.tag(), profile.speciesName());
        TabletStyle.text(graphics, font, heading, header.x(), header.y() + 2, header.width() * 2 / 3, TabletStyle.TEXT_BRIGHT);
        Component status = Component.translatable("tablet.mantahcorp.status." + profile.status());
        int wide = Math.min(font.width(status), header.width() / 3 - 6);
        TabletStyle.text(graphics, font, status, header.right() - wide, header.y() + 2, wide, TabletStyle.EDGE);
        facts(graphics);
        if (choosing) {
            areas.render(graphics, font, text("choose_area"), Component.empty(), mouseX, mouseY);
        } else {
            drawMap(graphics);
        }
        figure(graphics, partialTick);
    }

    private void drawMap(GuiGraphics graphics) {
        map.render(graphics, font, -1, -1, null);
        Rect a = map.area();
        dot(graphics);
        Component below = profile.tracked() ? position(profile.position()) : text("no_transmitter");
        graphics.fill(a.x(), a.bottom() - 11, a.right(), a.bottom(), 0xC00A1630);
        TabletStyle.text(graphics, font, below, a.x() + 3, a.bottom() - 9, a.width() - 6, profile.tracked() ? TabletStyle.TEXT : TabletStyle.WARNING);
    }

    private void dot(GuiGraphics graphics) {
        Rect a = map.area();
        int x = (int) map.projection().screenX(profile.position().x());
        int y = (int) map.projection().screenY(profile.position().z());
        if (a.contains(x - 3, y - 3) && a.contains(x + 3, y + 3)) {
            graphics.fill(x - 3, y - 3, x + 4, y + 4, 0xFF0A1630);
            graphics.fill(x - 2, y - 2, x + 3, y + 3, 0xFFFFE08A);
        }
    }

    private void facts(GuiGraphics graphics) {
        DinosaurProfile.Body body = profile.body();
        Rect f = layout.facts(LINES);
        float health = body.maxHealth() <= 0 ? 0 : Mth.clamp(body.health() / body.maxHealth(), 0, 1);
        bar(graphics, f, 0, text("health", Math.round(body.health()), Math.round(body.maxHealth())), health, health < 0.35F ? 0xFFB5303C : 0xFFB98A2A);
        Component growth = body.stage().isEmpty() ? text("growth", body.growth())
                : text("growth_stage", body.growth(), Character.toUpperCase(body.stage().charAt(0)) + body.stage().substring(1));
        bar(graphics, f, 1, growth, body.growth() / 100F, 0xFF2E7FC0);
        line(graphics, f, 2, text("area", profile.areaName().map(Component::literal).orElseGet(() -> text("no_area"))));
        DinosaurProfile.Mind mind = profile.mind();
        boolean feels = mind.on() && body.alive();
        // A chip also sends where it is.
        Component device = profile.chip().equals("none") ? text(profile.tracked() ? "is_tracked" : "not_tracked") : text("chip", Component.translatable("tablet.mantahcorp.status." + profile.chip()));
        Component state = text(!body.alive() ? "is_dead" : body.asleep() ? "is_asleep" : "is_awake");
        line(graphics, f, 3, feels ? text("mood", state, Component.translatable("tablet.mantahcorp.behavior.level_" + mind.level()), mind.stress()) : state);
        line(graphics, f, 4, device);
        line(graphics, f, 5, feels ? text("mind", Component.translatable(mind.likes().isEmpty() ? "tablet.mantahcorp.behavior.water" : "tablet.mantahcorp.dome.preset_" + mind.likes()),
                Component.translatable("tablet.mantahcorp.behavior.is_" + mind.character())) : profile.chip().equals("none") ? text("no_chip") : Component.empty());
        long ago = minecraft.level == null ? 0 : Math.max(0, minecraft.level.getGameTime() - profile.lastSeen()) / 1200;
        line(graphics, f, 6, ago < 1 ? text("seen_now") : text("seen_ago", ago));
    }

    private void line(GuiGraphics graphics, Rect facts, int index, Component text) {
        TabletStyle.text(graphics, font, text, facts.x() + 1, facts.y() + index * ProfileLayout.LINE + 1, facts.width() - 2, TabletStyle.TEXT);
    }

    private void bar(GuiGraphics graphics, Rect facts, int index, Component text, float full, int color) {
        int y = facts.y() + index * ProfileLayout.LINE;
        graphics.fill(facts.x(), y, facts.right(), y + ProfileLayout.LINE - 1, TabletStyle.PANEL);
        graphics.fill(facts.x(), y, facts.x() + (int) (facts.width() * full), y + ProfileLayout.LINE - 1, color);
        TabletStyle.text(graphics, font, text, facts.x() + 3, y + 1, facts.width() - 6, TabletStyle.TEXT_BRIGHT);
    }

    private void figure(GuiGraphics graphics, float partialTick) {
        Rect f = layout.figure(LINES);
        graphics.fill(f.x(), f.y(), f.right(), f.bottom(), 0x80103A7A);
        graphics.fill(f.x(), f.bottom() - 1, f.right(), f.bottom(), TabletStyle.EDGE_DIM);
        if (minecraft.level == null) {
            return;
        }
        float turn = (minecraft.level.getGameTime() % 72000 + partialTick) * 0.02F;
        HologramFigures.of(profile.species(), minecraft.level).ifPresent(figure -> HologramFigures.draw(graphics, figure,
                f.x() + f.width() / 2F, f.bottom() - 7, f.width() - 8, f.height() - 14, turn,
                profile.body().alive() ? 0.49F : 0.7F, profile.body().alive() ? 0.92F : 0.75F, profile.body().alive() ? 1 : 0.78F));
    }

    static Component position(FacilityPos p) {
        return Component.literal("%d, %d, %d".formatted((int) Math.floor(p.x()), (int) Math.floor(p.y()), (int) Math.floor(p.z())));
    }

    // --- Mouse ---

    @Override
    public boolean mouseClicked(double x, double y, int button) {
        if (choosing && button == 0 && profile != null) {
            int index = areas.at(x, y);
            if (index >= 0) {
                PacketDistributor.sendToServer(new Transfer(dinosaur, index == 0 ? Optional.empty() : Optional.of(profile.areas().get(index - 1).id())));
                choosing = false;
                refresh();
                return true;
            }
        }
        return super.mouseClicked(x, y, button);
    }

    @Override
    public boolean mouseDragged(double x, double y, int button, double dx, double dy) {
        if (!choosing && map.area().contains(x, y)) {
            map.drag(dx, dy);
            return true;
        }
        return super.mouseDragged(x, y, button, dx, dy);
    }

    @Override
    public boolean mouseScrolled(double x, double y, double scrollX, double scrollY) {
        if (choosing) {
            return areas.scrolled(x, y, scrollY);
        }
        if (map.area().contains(x, y)) {
            map.zoom((int) Math.signum(scrollY), x, y);
            return true;
        }
        return super.mouseScrolled(x, y, scrollX, scrollY);
    }

    @Override
    public void removed() {
        subscribed = false;
        map.close();
        PacketDistributor.sendToServer(new ViewSection(Optional.empty()));
    }

    @Override
    public void onClose() {
        minecraft.setScreen(parent);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    static MutableComponent text(String key, Object... args) {
        return Component.translatable("tablet.mantahcorp.profile." + key, args);
    }
}
