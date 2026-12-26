package com.silencedc.mantahcorp.client.center;

import com.silencedc.mantahcorp.access.AccessLevel;
import com.silencedc.mantahcorp.center.CameraRecord;
import com.silencedc.mantahcorp.center.CenterOrder;
import com.silencedc.mantahcorp.center.CenterOrder.Kind;
import com.silencedc.mantahcorp.center.Contact;
import com.silencedc.mantahcorp.center.FeedPicture;
import com.silencedc.mantahcorp.center.IncidentReport;
import com.silencedc.mantahcorp.center.Overview;
import com.silencedc.mantahcorp.center.ScreenState;
import com.silencedc.mantahcorp.center.ScreenState.Page;
import com.silencedc.mantahcorp.client.dome.DomeScreens;
import com.silencedc.mantahcorp.client.tablet.TabletLayout.Rect;
import com.silencedc.mantahcorp.client.tracking.TrackingClient;
import com.silencedc.mantahcorp.network.CenterPayloads;
import com.silencedc.mantahcorp.network.TabletPayloads.Perform;
import com.silencedc.mantahcorp.network.TrackingPayloads.Bring;
import com.silencedc.mantahcorp.robot.BarrierLine;
import com.silencedc.mantahcorp.security.UnitType;
import com.silencedc.mantahcorp.tablet.TabletAction;
import com.silencedc.mantahcorp.tablet.TabletRow.Tone;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.util.StringUtil;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

/**
 * The interface of the command center. The same code draws it in the window of whoever works at a console and
 * on walls of monitors, where nothing can be pressed and that room is used to show more.
 */
public final class CenterView {
    /** How to draw only inside a rectangle, which differs between a window and a picture. */
    interface Clip {
        void begin(int left, int top, int right, int bottom);

        void end();
    }

    /** What the next click on the map means. */
    private enum Tool { NONE, MOVE, PATROL, BARRIER, DISPATCH, BRING }

    private enum Field { SEARCH, CAMERA, UNIT }

    private record Command(Component label, boolean active, boolean chosen, boolean alarm, Runnable act) {
        Command(Component label, boolean active, Runnable act) {
            this(label, active, false, false, act);
        }
    }

    private ScreenState state;
    private final Component wall;
    private final CenterMap map = new CenterMap();
    private final Set<UUID> units = new LinkedHashSet<>();
    @Nullable
    private UUID incident;
    @Nullable
    private UUID dinosaur;
    @Nullable
    private UUID area;
    @Nullable
    private UnitType kind;
    private Tool tool = Tool.NONE;
    private final List<BlockPos> route = new ArrayList<>();
    private final Map<String, Double> scrolls = new HashMap<>();
    private final Map<String, Rect> lists = new HashMap<>();
    @Nullable
    private Field typing;
    private String typed = "";
    private String search = "";
    @Nullable
    private double[] box;
    private int age;
    private Painter p;
    private Overview o;
    private boolean compact;
    /** Runs something that opens another screen. */
    Consumer<Runnable> visit = Runnable::run;

    CenterView(ScreenState state, Component wall) {
        this.state = state;
        this.wall = wall;
    }

    ScreenState state() {
        return state;
    }

    void show(ScreenState state) {
        this.state = state;
    }

    boolean showsMap() {
        return state.page() == Page.MAP || state.page() == Page.OVERVIEW;
    }

    void tick() {
        age++;
    }

    void close() {
        map.close();
    }

    public void open(Page page) {
        state = new ScreenState(page, state.x(), state.z(), state.scale(), state.camera());
        tool = Tool.NONE;
        route.clear();
        typing = null;
        search = "";
    }

    /** For the tour that takes pictures. */
    public void lookAt(double x, double z, double scale) {
        state = new ScreenState(state.page(), x, z, scale, state.camera());
    }

    public void watch(UUID camera) {
        state = new ScreenState(Page.CAMERAS, state.x(), state.z(), state.scale(), Optional.of(camera));
    }

    public void choose(UUID unit) {
        units.add(unit);
    }

    private void find(BlockPos pos) {
        open(Page.MAP);
        state = new ScreenState(Page.MAP, pos.getX() + 0.5, pos.getZ() + 0.5, Math.min(state.scale(), 0.5), state.camera());
    }

    private static Component t(String key, Object... args) {
        return Component.translatable("center.mantahcorp." + key, args);
    }

    private static Component status(String key) {
        return Component.translatable("tablet.mantahcorp.status." + key);
    }

    private boolean can(AccessLevel level) {
        return o.access().allows(level);
    }

    private static void send(CenterOrder order) {
        PacketDistributor.sendToServer(new CenterPayloads.Order(order));
    }

    private static void perform(TabletAction action, UUID target) {
        PacketDistributor.sendToServer(new Perform(action, target));
    }

    // --- Drawing ---

    void draw(GuiGraphics graphics, int width, int height, double mouseX, double mouseY, boolean interactive, Clip clip) {
        p = new Painter(graphics, Minecraft.getInstance().font, clip, mouseX, mouseY, interactive);
        CenterLayout layout = CenterLayout.compute(width, height);
        compact = layout.compact();
        lists.clear();
        map.hide();
        graphics.fill(0, 0, width, height, CenterStyle.BACK);
        o = CenterClient.overview();
        if (o == null) {
            p.textMiddle(t("connecting"), new Rect(0, 0, width, height), CenterStyle.MUTED);
            return;
        }
        forget();
        bar(layout.bar());
        if (!compact) {
            p.fill(layout.rail(), CenterStyle.PANEL);
            for (Page page : Page.values()) {
                Rect at = layout.nav(page.ordinal(), Page.values().length);
                boolean here = page == state.page();
                p.fill(at, here ? 0xFF2C2517 : p.hovers(at) ? CenterStyle.PANEL_LIT : CenterStyle.PANEL);
                graphics.fill(at.x(), at.y(), at.x() + 2, at.bottom(), here ? CenterStyle.AMBER : CenterStyle.LINE);
                p.text(title(page), at.x() + 6, at.y() + (at.height() - 8) / 2, at.width() - 8, here ? CenterStyle.AMBER : CenterStyle.TEXT);
                p.zone(at, add -> open(page));
            }
        }
        Rect body = layout.body();
        switch (state.page()) {
            case OVERVIEW -> overview(body);
            case MAP -> map(body);
            case FLEET -> fleet(body);
            case CAMERAS -> cameras(body);
            case EMERGENCY -> emergency(body);
            case DOMES -> domes(body);
            case DINOSAURS -> dinosaurs(body);
        }
        if (box != null) {
            Rect chosen = new Rect((int) Math.min(box[0], box[2]), (int) Math.min(box[1], box[3]), (int) Math.abs(box[2] - box[0]), (int) Math.abs(box[3] - box[1]));
            p.fill(chosen, 0x30FFB23E);
            p.frame(chosen, CenterStyle.AMBER);
        }
    }

    /** What is gone cannot stay chosen. */
    private void forget() {
        units.removeIf(id -> o.units().stream().noneMatch(u -> u.id().equals(id)));
        if (incident != null && o.incidents().stream().noneMatch(c -> c.dinosaur().equals(incident))) {
            incident = null;
        }
        if (dinosaur != null && o.dinosaurs().stream().noneMatch(d -> d.id().equals(dinosaur))) {
            dinosaur = null;
        }
        if (area != null && o.areas().stream().noneMatch(a -> a.id().equals(area))) {
            area = null;
        }
    }

    private static Component title(Page page) {
        return t("page." + page.name().toLowerCase(Locale.ROOT));
    }

    private void bar(Rect bar) {
        long alarms = alarms();
        boolean bad = alarms > 0 || o.lockdown();
        p.fill(bar, bad ? 0xFF3A1716 : CenterStyle.BAR);
        p.graphics.fill(0, bar.bottom() - 1, bar.right(), bar.bottom(), bad ? CenterStyle.RED : CenterStyle.AMBER);
        long minutes = (o.time() % 24000) * 60 / 1000 + 6 * 60;
        Component clock = Component.literal("%02d:%02d".formatted(minutes / 60 % 24, minutes % 60));
        int right = p.textRight(clock, bar.right() - 5, 3, 40, CenterStyle.TEXT) - 8;
        Component situation = o.lockdown() ? t("lockdown") : alarms > 0 ? t("alarms", alarms) : t("all_secure");
        if (!compact) {
            Component access = Component.translatable("tablet.mantahcorp.access." + o.access().name().toLowerCase(Locale.ROOT));
            right = p.interactive ? p.textRight(access, right, 3, 90, CenterStyle.MUTED) - 8 : right;
        }
        right = p.textRight(situation, right, 3, bar.width() / 2, bad ? CenterStyle.RED : CenterStyle.GREEN) - 8;
        Component heading = !compact ? t("title") : p.interactive ? Component.literal("< ").append(title(state.page())).append(" >") : title(state.page());
        int titleWidth = Math.min(right - 6, p.font.width(heading));
        p.text(heading, 6, 3, titleWidth, CenterStyle.BRIGHT);
        if (compact && p.interactive) {
            // Small screens have no list of pages. The left and right half of the bar turn them.
            p.zone(new Rect(0, 0, bar.width() / 2, bar.height()), add -> open(Page.values()[(state.page().ordinal() + Page.values().length - 1) % Page.values().length]));
            p.zone(new Rect(bar.width() / 2, 0, bar.width() / 2, bar.height()), add -> open(Page.values()[(state.page().ordinal() + 1) % Page.values().length]));
        }
        if (p.interactive && !wall.getString().isEmpty()) {
            Component hint = t("exit", wall);
            if (p.font.width(hint) < right - titleWidth - 16) {
                p.text(hint, titleWidth + 16, 3, right - titleWidth - 16, CenterStyle.MUTED);
            }
        }
    }

    private long alarms() {
        return o.incidents().stream().filter(Overview.Case::alarming).count();
    }

    /** Lists scroll. On a wall the rest is counted instead. */
    private <T> void list(String key, Rect room, int row, List<T> items, Component empty, BiConsumer<T, Rect> draw) {
        if (room.height() < 8) {
            return;
        }
        lists.put(key, room);
        if (items.isEmpty()) {
            p.text(empty, room.x() + 4, room.y() + 3, room.width() - 8, CenterStyle.MUTED);
            return;
        }
        int most = Math.max(0, items.size() * row - room.height());
        double scroll = Math.clamp(scrolls.getOrDefault(key, 0.0), 0, p.interactive ? most : 0);
        scrolls.put(key, scroll);
        int wide = room.width() - (most > 0 && p.interactive ? 4 : 0);
        p.begin(room);
        for (int i = (int) scroll / row; i < items.size() && i * row - scroll < room.height(); i++) {
            draw.accept(items.get(i), new Rect(room.x(), room.y() + i * row - (int) scroll, wide, row - 2));
        }
        if (most > 0 && !p.interactive) {
            Component more = t("more", items.size() - room.height() / row);
            int left = room.right() - p.font.width(more) - 4;
            p.graphics.fill(left - 3, room.bottom() - 10, room.right(), room.bottom(), CenterStyle.BAR);
            p.text(more, left, room.bottom() - 9, 60, CenterStyle.AMBER);
        }
        p.end();
        if (most > 0 && p.interactive) {
            int thumb = Math.max(10, room.height() * room.height() / (room.height() + most));
            int top = room.y() + (int) ((room.height() - thumb) * scroll / most);
            p.graphics.fill(room.right() - 2, room.y(), room.right(), room.bottom(), CenterStyle.LINE);
            p.graphics.fill(room.right() - 2, top, room.right(), top + thumb, CenterStyle.AMBER);
        }
    }

    private void row(Rect at, int color, boolean chosen, Painter.Act act) {
        p.fill(at, chosen ? 0xFF2C2517 : p.hovers(at) ? CenterStyle.PANEL_LIT : CenterStyle.PANEL);
        p.graphics.fill(at.x(), at.y(), at.x() + 2, at.bottom(), chosen ? CenterStyle.AMBER : color);
        p.zone(at, act);
    }

    /** Title and status above, and details below if there is room. */
    private void words(Rect at, Component title, Component status, int color, Component detail) {
        int left = p.textRight(status, at.right() - 4, at.y() + 2, at.width() / 2, color);
        p.text(title, at.x() + 6, at.y() + 2, left - at.x() - 10, CenterStyle.BRIGHT);
        if (at.height() >= 18) {
            p.text(detail, at.x() + 6, at.y() + 11, at.width() - 10, CenterStyle.MUTED);
        }
    }

    /** Puts buttons at the bottom of an area and returns what is left above. */
    private Rect commands(Rect room, List<Command> commands) {
        if (!p.interactive) {
            return room;
        }
        int high = CenterLayout.gridHeight(room, commands.size());
        Rect grid = new Rect(room.x(), room.bottom() - high, room.width(), high);
        for (int i = 0; i < commands.size(); i++) {
            Command c = commands.get(i);
            p.button(CenterLayout.cell(grid, i), c.label, c.active, c.chosen, c.alarm, add -> c.act.run());
        }
        return new Rect(room.x(), room.y(), room.width(), room.height() - high - CenterLayout.GAP);
    }

    // --- Pages ---

    private void overview(Rect body) {
        Overview.Totals n = o.totals();
        Component[] names = {t("total.incidents"), t("total.dinosaurs"), t("total.units"), t("total.domes"), t("total.cameras"), t("total.patients")};
        String[] values = {Long.toString(alarms()), Integer.toString(n.dinosaurs()), n.ready() + "/" + n.units(), Integer.toString(n.domes()),
                n.online() + "/" + n.cameras(), Integer.toString(n.patients())};
        int columns = body.width() >= 330 ? 6 : 3;
        int wide = (body.width() - (columns - 1) * 3) / columns;
        int rows = 6 / columns;
        if (body.height() < rows * 25) {
            rows = 1;
        }
        for (int i = 0; i < columns * rows; i++) {
            Rect tile = new Rect(body.x() + i % columns * (wide + 3), body.y() + i / columns * 25, wide, 22);
            boolean bad = i == 0 && alarms() > 0;
            p.fill(tile, CenterStyle.PANEL);
            p.graphics.fill(tile.x(), tile.bottom() - 1, tile.right(), tile.bottom(), bad ? CenterStyle.RED : CenterStyle.LINE);
            p.text(Component.literal(values[i]), tile.x() + 4, tile.y() + 3, wide - 6, bad ? CenterStyle.RED : CenterStyle.BRIGHT);
            p.text(names[i], tile.x() + 4, tile.y() + 12, wide - 6, CenterStyle.MUTED);
        }
        int top = body.y() + rows * 25 + 1;
        Rect rest = new Rect(body.x(), top, body.width(), body.bottom() - top);
        if (rest.height() < 24) {
            return;
        }
        Rect lines = rest;
        if (rest.width() >= 220 && rest.height() >= 60) {
            Rect[] parts = CenterLayout.split(rest, 0.56, 220);
            map.draw(p, parts[0], o, state, units, List.of());
            lines = parts[1];
        }
        Rect[] halves = lines.height() > 90 ? CenterLayout.stack(lines, lines.height() / 2) : new Rect[]{lines};
        list("incidents", p.panel(halves[0], t("incidents")), 22, o.incidents(), t("none_open"), this::incidentRow);
        if (halves.length > 1) {
            list("notes", p.panel(halves[1], t("notes")), 12, o.notes(), t("none_notes"), this::noteRow);
        }
    }

    private void noteRow(Overview.Note note, Rect at) {
        long minutes = (note.time() % 24000) * 60 / 1000 + 6 * 60;
        p.text(Component.literal("%02d:%02d".formatted(minutes / 60 % 24, minutes % 60)), at.x() + 2, at.y() + 1, 30, CenterStyle.MUTED);
        p.text(note.text(), at.x() + 34, at.y() + 1, at.width() - 36, CenterStyle.color(note.tone()));
    }

    private void incidentRow(Overview.Case c, Rect at) {
        row(at, CenterStyle.color(c.tone()), c.dinosaur().equals(incident), add -> {
            incident = c.dinosaur();
            if (state.page() == Page.OVERVIEW) {
                open(Page.EMERGENCY);
            }
        });
        String place = c.area().flatMap(id -> o.areas().stream().filter(a -> a.id().equals(id)).findFirst()).map(a -> a.boundary().name()).orElse("-");
        words(at, t("incident." + c.kind(), c.name()), t("state." + c.state()), CenterStyle.color(c.tone()),
                t("incident.detail", c.crew().size(), c.needed(), place, Math.max(0, o.time() - c.openedAt()) / 20));
    }

    private void map(Rect body) {
        boolean security = can(AccessLevel.SECURITY);
        boolean some = !units.isEmpty();
        List<Command> commands = new ArrayList<>();
        commands.add(new Command(t("move"), security && some, tool == Tool.MOVE, false, () -> pick(Tool.MOVE)));
        commands.add(new Command(tool == Tool.PATROL && route.size() > 1 ? t("patrol_start", route.size()) : t("patrol"), security && some, tool == Tool.PATROL, false, this::patrol));
        commands.add(new Command(tool == Tool.BARRIER && route.size() > 1 ? t("barrier_start", route.size()) : t("barrier"), security && (!some || hasDrones()), tool == Tool.BARRIER, false, this::barrier));
        commands.add(new Command(t("barriers_off"), security, () -> send(CenterOrder.units(Kind.BARRIER_OFF, chosen()))));
        commands.add(new Command(t("dispatch"), security && some && !o.incidents().isEmpty(), tool == Tool.DISPATCH, false, () -> pick(Tool.DISPATCH)));
        commands.add(new Command(t("recall"), security && busy(), () -> send(CenterOrder.units(Kind.RECALL, chosen()))));
        commands.add(new Command(t("stay"), security && some, () -> send(CenterOrder.units(Kind.STAY, chosen()))));
        commands.add(new Command(t("charge"), security && some, () -> send(CenterOrder.units(Kind.CHARGE, chosen()))));
        commands.add(new Command(t("standby"), security && some, () -> send(CenterOrder.units(Kind.STANDBY, chosen()))));
        commands.add(new Command(t("rounds"), security && some, () -> send(CenterOrder.units(Kind.ROUNDS, chosen()))));
        commands.add(new Command(t("all_units"), !o.units().isEmpty(), this::chooseAll));
        commands.add(new Command(t("bring"), security && dinosaur != null, tool == Tool.BRING, false, () -> pick(Tool.BRING)));
        commands.add(new Command(t("closer"), true, () -> state = map.zoomed(state, 1)));
        commands.add(new Command(t("farther"), true, () -> state = map.zoomed(state, -1)));
        commands.add(new Command(t("here"), true, () -> {
            if (Minecraft.getInstance().player != null) {
                lookAt(Minecraft.getInstance().player.getX(), Minecraft.getInstance().player.getZ(), state.scale());
            }
        }));
        for (CenterMap.Layer layer : CenterMap.Layer.values()) {
            commands.add(new Command(t("layer." + layer.name().toLowerCase(Locale.ROOT)), true, map.layers.contains(layer), false, () -> {
                if (!map.layers.remove(layer)) {
                    map.layers.add(layer);
                }
            }));
        }
        Rect room = commands(body, commands);
        if (p.interactive) {
            Rect info = new Rect(room.x(), room.bottom() - 11, room.width(), 11);
            room = new Rect(room.x(), room.y(), room.width(), room.height() - 13);
            Component text = mapInfo();
            p.text(text, info.x() + 2, info.y() + 2, info.width() - 4, tool == Tool.NONE ? CenterStyle.TEXT : CenterStyle.AMBER);
        }
        List<UUID> marked = new ArrayList<>(units);
        for (UUID id : new UUID[]{dinosaur, area, state.camera().orElse(null)}) {
            if (id != null) {
                marked.add(id);
            }
        }
        map.draw(p, room, o, state, marked, route);
    }

    private Component mapInfo() {
        switch (tool) {
            case MOVE -> {
                return t("hint.move", units.size());
            }
            case PATROL -> {
                return t("hint.patrol", route.size());
            }
            case BARRIER -> {
                long drones = o.units().stream().filter(unit -> unit.type() == UnitType.DRONE && units.contains(unit.id())).count();
                return drones == 0 ? t("hint.barrier_free", route.size()) : t("hint.barrier", route.size(), Math.min(drones, BarrierLine.MOST_DRONES));
            }
            case DISPATCH -> {
                return t("hint.dispatch", units.size());
            }
            case BRING -> {
                return t("hint.bring");
            }
            default -> { }
        }
        if (map.contains(p.mouseX, p.mouseY) || units.isEmpty() && dinosaur == null && area == null) {
            BlockPos at = map.worldAt(p.mouseX, p.mouseY);
            if (units.isEmpty() && dinosaur == null && area == null) {
                return t("hint.map", at.getX(), at.getZ());
            }
        }
        if (units.size() > 1) {
            return t("chosen_units", units.size());
        }
        Overview.Unit unit = o.units().stream().filter(u -> units.contains(u.id())).findFirst().orElse(null);
        if (unit != null) {
            return t("chosen_unit", unit.name(), unit.battery(), status(unit.status()), place(unit.pos()), mission(unit));
        }
        Overview.Dinosaur d = o.dinosaurs().stream().filter(x -> x.id().equals(dinosaur)).findFirst().orElse(null);
        if (d != null) {
            return t("chosen_dinosaur", d.name(), d.species(), status(d.status()), d.health(), place(d.pos()));
        }
        return o.areas().stream().filter(a -> a.id().equals(area)).findFirst().map(a -> t("chosen_area", a.boundary().name(), a.residents(),
                a.loose() > 0 ? t("area.breach", a.loose()) : t(a.sealed() ? "area.sealed" : "area.secure"), a.climate())).orElse(Component.empty());
    }

    private static String place(BlockPos pos) {
        return pos.getX() + ", " + pos.getY() + ", " + pos.getZ();
    }

    private Component mission(Overview.Unit unit) {
        return unit.mission().flatMap(id -> o.dinosaurs().stream().filter(d -> d.id().equals(id)).findFirst())
                .map(d -> t("mission", d.name())).orElse(t(unit.route().isEmpty() ? "no_mission" : unit.status().equals("barrier") ? "in_barrier" : "on_patrol"));
    }

    private void pick(Tool wanted) {
        tool = tool == wanted ? Tool.NONE : wanted;
        route.clear();
    }

    private boolean hasDrones() {
        return o.units().stream().anyMatch(unit -> unit.type() == UnitType.DRONE && units.contains(unit.id()));
    }

    private void barrier() {
        if (tool == Tool.BARRIER && route.size() > 1) {
            send(CenterOrder.places(Kind.BARRIER, chosen(), List.copyOf(route)));
        }
        pick(Tool.BARRIER);
    }

    private void patrol() {
        if (tool == Tool.PATROL && route.size() > 1) {
            send(CenterOrder.places(Kind.PATROL, chosen(), List.copyOf(route)));
            pick(Tool.PATROL);
        } else {
            pick(Tool.PATROL);
        }
    }

    private List<UUID> chosen() {
        return units.stream().limit(CenterOrder.MOST_UNITS).toList();
    }

    private boolean busy() {
        return o.units().stream().anyMatch(u -> units.contains(u.id()) && u.mission().isPresent());
    }

    private void chooseAll() {
        List<UUID> all = shownUnits().stream().map(Overview.Unit::id).toList();
        if (units.containsAll(all)) {
            units.clear();
        } else {
            units.addAll(all);
        }
    }

    private List<Overview.Unit> shownUnits() {
        return o.units().stream().filter(u -> (kind == null || u.type() == kind) && matches(u.name() + " " + status(u.status()).getString())).toList();
    }

    private boolean matches(String text) {
        return search.isBlank() || text.toLowerCase(Locale.ROOT).contains(search.toLowerCase(Locale.ROOT).strip());
    }

    private void toggle(UUID unit, boolean add) {
        boolean had = units.contains(unit);
        if (!add) {
            units.clear();
        }
        if (!had || !add) {
            units.add(unit);
        } else {
            units.remove(unit);
        }
    }

    private void fleet(Rect body) {
        boolean security = can(AccessLevel.SECURITY);
        boolean some = !units.isEmpty();
        UUID one = units.size() == 1 ? units.iterator().next() : null;
        Rect room = commands(body, List.of(
                new Command(t("all_units"), !o.units().isEmpty(), this::chooseAll),
                new Command(t("move"), security && some, () -> toMap(Tool.MOVE)),
                new Command(t("patrol"), security && some, () -> toMap(Tool.PATROL)),
                new Command(t("barrier"), security && (!some || hasDrones()), () -> toMap(Tool.BARRIER)),
                new Command(t("barriers_off"), security, () -> send(CenterOrder.units(Kind.BARRIER_OFF, chosen()))),
                new Command(t("dispatch"), security && some && !o.incidents().isEmpty(), () -> toMap(Tool.DISPATCH)),
                new Command(t("recall"), security && busy(), () -> send(CenterOrder.units(Kind.RECALL, chosen()))),
                new Command(t("stay"), security && some, () -> send(CenterOrder.units(Kind.STAY, chosen()))),
                new Command(t("charge"), security && some, () -> send(CenterOrder.units(Kind.CHARGE, chosen()))),
                new Command(t("standby"), security && some, () -> send(CenterOrder.units(Kind.STANDBY, chosen()))),
                new Command(t("rounds"), security && some, () -> send(CenterOrder.units(Kind.ROUNDS, chosen()))),
                new Command(t("follow"), some, () -> chosen().forEach(unit -> perform(TabletAction.ORDER_FOLLOW, unit))),
                new Command(t("on_map"), one != null, () -> o.units().stream().filter(u -> u.id().equals(one)).findFirst().ifPresent(u -> find(u.pos()))),
                new Command(t("rename"), one != null, typing == Field.UNIT, false, () -> write(Field.UNIT, o.units().stream().filter(u -> u.id().equals(one)).map(Overview.Unit::name).findFirst().orElse("")))));
        if (p.interactive) {
            room = searchBar(room);
            int tabs = UnitType.values().length + 1;
            int wide = (room.width() - 2 * (tabs - 1)) / tabs;
            for (int i = 0; i < tabs; i++) {
                UnitType type = i == 0 ? null : UnitType.values()[i - 1];
                long count = o.units().stream().filter(u -> type == null || u.type() == type).count();
                p.button(new Rect(room.x() + i * (wide + 2), room.y(), wide, 12), t("type." + (type == null ? "all" : type.name().toLowerCase(Locale.ROOT)), count), true, kind == type, add -> kind = type);
            }
            room = new Rect(room.x(), room.y() + 15, room.width(), room.height() - 15);
        }
        list("fleet", room, 22, shownUnits(), t("no_units"), (u, at) -> {
            int color = u.live() ? CenterStyle.color(u.tone()) : CenterStyle.MUTED;
            row(at, color, units.contains(u.id()), add -> toggle(u.id(), add));
            CenterMap.glyph(p, u.type(), at.x() + 8, at.y() + 9, color);
            Rect rest = new Rect(at.x() + 9, at.y(), at.width() - 9, at.height());
            words(rest, Component.literal(u.name()), status(u.status()), color, t("unit.detail", mission(u), u.missions(), u.charges(), place(u.pos())));
            int bar = Math.min(60, at.width() / 5);
            Rect battery = new Rect(at.right() - 4 - bar, at.bottom() - 5, bar, 3);
            p.graphics.fill(battery.x() - 26, battery.y() - 4, battery.right() + 4, battery.bottom() + 2, units.contains(u.id()) ? 0xFF2C2517 : CenterStyle.PANEL);
            p.textRight(Component.literal(u.battery() + "%"), battery.x() - 3, battery.y() - 4, 26, CenterStyle.MUTED);
            p.meter(battery, u.battery() / 100.0, u.battery() < 20 ? CenterStyle.RED : u.battery() < 40 ? CenterStyle.AMBER : CenterStyle.GREEN);
        });
    }

    private void toMap(Tool wanted) {
        Overview.Unit first = o.units().stream().filter(u -> units.contains(u.id())).findFirst().orElse(null);
        open(Page.MAP);
        if (first != null) {
            lookAt(first.pos().getX(), first.pos().getZ(), state.scale());
        }
        tool = wanted;
    }

    private Rect searchBar(Rect room) {
        Rect field = new Rect(room.x(), room.y(), room.width(), 12);
        field(field, Field.SEARCH, search, t("search"));
        return new Rect(room.x(), room.y() + 15, room.width(), room.height() - 15);
    }

    private void field(Rect at, Field field, String text, Component hint) {
        boolean here = typing == field;
        p.fill(at, CenterStyle.PANEL);
        p.graphics.fill(at.x(), at.bottom() - 1, at.right(), at.bottom(), here ? CenterStyle.AMBER : CenterStyle.LINE);
        String shown = here ? typed + (age / 10 % 2 == 0 ? "_" : "") : text;
        p.text(shown.isEmpty() ? hint : Component.literal(shown), at.x() + 4, at.y() + 2, at.width() - 8, shown.isEmpty() ? CenterStyle.MUTED : CenterStyle.BRIGHT);
        p.zone(at, add -> write(field, text));
    }

    private void cameras(Rect body) {
        Overview.Camera shown = o.cameras().stream().filter(c -> state.camera().filter(c.record().id()::equals).isPresent()).findFirst()
                .orElse(o.cameras().isEmpty() ? null : o.cameras().getFirst());
        if (shown == null) {
            p.text(t("no_cameras"), body.x() + 4, body.y() + 4, body.width() - 8, CenterStyle.MUTED);
            return;
        }
        CameraRecord c = shown.record();
        if (p.interactive && state.camera().filter(c.id()::equals).isEmpty()) {
            watch(c.id());
        }
        Rect picture = body;
        if (!compact) {
            Rect[] parts = CenterLayout.split(body, 0.3, 220);
            list("cameras", p.panel(parts[0], t("cameras", o.totals().online(), o.totals().cameras())), 22, o.cameras(), Component.empty(), (camera, at) -> {
                boolean alarm = camera.contacts().stream().anyMatch(Contact::alarming);
                int color = !camera.online() ? CenterStyle.MUTED : alarm ? CenterStyle.RED : camera.contacts().isEmpty() ? CenterStyle.CYAN : CenterStyle.GREEN;
                row(at, color, camera.record().id().equals(c.id()), add -> watch(camera.record().id()));
                words(at, Component.literal(camera.record().name()), Component.literal(camera.contacts().isEmpty() ? "" : Integer.toString(camera.contacts().size())), color,
                        t(!camera.online() ? "camera.offline" : alarm ? "camera.alarm" : "camera.online"));
            });
            picture = parts[1];
        }
        boolean security = can(AccessLevel.SECURITY);
        if (p.interactive) {
            picture = commands(picture, List.of(
                    turn("left", security, c, -15, 0), turn("right", security, c, 15, 0), turn("up", security, c, 0, -10), turn("down", security, c, 0, 10),
                    new Command(t("range_less"), security, () -> send(CenterOrder.about(Kind.CAMERA_RANGE, List.of(), c.id(), -8, 0))),
                    new Command(t("range_more"), security, () -> send(CenterOrder.about(Kind.CAMERA_RANGE, List.of(), c.id(), 8, 0))),
                    new Command(t("alert." + c.alert().name().toLowerCase(Locale.ROOT)), security, () -> send(CenterOrder.about(Kind.CAMERA_ALERT, List.of(), c.id(), 0, 0))),
                    new Command(t("on_map"), true, () -> find(c.pos())),
                    new Command(t("rename"), security, typing == Field.CAMERA, false, () -> write(Field.CAMERA, c.name()))));
            Rect name = new Rect(picture.x(), picture.y(), picture.width(), 12);
            if (typing == Field.CAMERA) {
                field(name, Field.CAMERA, c.name(), Component.empty());
            } else {
                p.text(t("camera.title", c.name(), c.yaw(), c.pitch(), c.range()), name.x() + 2, name.y() + 2, name.width() - 4, CenterStyle.TEXT);
            }
            picture = new Rect(picture.x(), picture.y() + 14, picture.width(), picture.height() - 14);
        }
        // Beside or below the picture, the watched zone from above, if there is room.
        Rect zone = null;
        if (picture.height() > picture.width() * 9 / 16 + 70) {
            Rect[] parts = CenterLayout.stack(picture, picture.width() * 9 / 16);
            picture = parts[0];
            zone = parts[1];
        } else if (picture.width() > picture.height() * 16 / 9 + 80) {
            Rect[] parts = CenterLayout.split(picture, 1 - 80.0 / picture.width(), 0);
            picture = parts[0];
            zone = parts[1];
        }
        feed(CenterLayout.fit(picture, FeedPicture.WIDTH, FeedPicture.HEIGHT), shown);
        if (zone != null) {
            zone(zone, shown);
        }
    }

    private Command turn(String key, boolean security, CameraRecord c, int yaw, int pitch) {
        return new Command(t("turn." + key), security, () -> send(CenterOrder.about(Kind.CAMERA_TURN, List.of(), c.id(), yaw, pitch)));
    }

    private void feed(Rect at, Overview.Camera camera) {
        CameraRecord c = camera.record();
        if (at.width() < 16) {
            return;
        }
        boolean real = camera.online() && LiveFeeds.watch(c);
        if (!camera.online() || !real && !CameraFeedClient.isLive(c.id())) {
            p.fill(at, 0xFF050708);
            p.frame(at, CenterStyle.LINE);
            p.textMiddle(t(camera.online() ? "camera.connecting" : "camera.no_signal"), at, camera.online() ? CenterStyle.MUTED : CenterStyle.RED);
            return;
        }
        if (real) {
            // What the game drew is stored from the bottom to the top.
            p.graphics.blit(LiveFeeds.picture(c.id()), at.x(), at.y(), at.width(), at.height(), 0, LiveFeeds.HEIGHT, LiveFeeds.WIDTH, -LiveFeeds.HEIGHT, LiveFeeds.WIDTH, LiveFeeds.HEIGHT);
        } else {
            p.graphics.blit(CameraFeedClient.picture(c.id()), at.x(), at.y(), at.width(), at.height(), 0, 0, FeedPicture.WIDTH, FeedPicture.HEIGHT, FeedPicture.WIDTH, FeedPicture.HEIGHT);
        }
        p.begin(at);
        double wide = Math.tan(Math.toRadians(CameraRecord.WIDE / 2));
        double tall = Math.tan(Math.toRadians(CameraRecord.HIGH / 2));
        Vec3 up = c.right().cross(c.forward());
        // What matters most gets its name first, and the others make room for it.
        List<Rect> names = new ArrayList<>();
        for (Contact contact : camera.contacts().stream().sorted(Comparator.comparing((Contact who) -> !who.alarming()).thenComparing(Contact::kind)).toList()) {
            Vec3 to = new Vec3(contact.x(), contact.y() + 1, contact.z()).subtract(c.eye());
            double depth = to.dot(c.forward());
            if (depth < 0.5) {
                continue;
            }
            int x = at.x() + (int) ((to.dot(c.right()) / depth / wide + 1) / 2 * at.width());
            int y = at.y() + (int) ((1 - to.dot(up) / depth / tall) / 2 * at.height());
            int color = contact.alarming() ? CenterStyle.RED : switch (contact.kind()) {
                case DINOSAUR -> CenterStyle.AMBER;
                case UNIT -> CenterStyle.CYAN;
                case PERSON -> CenterStyle.GREEN;
            };
            int half = Math.clamp((int) (at.width() / depth / 1.6), 5, 40);
            corners(new Rect(x - half, y - half, 2 * half, 2 * half), color);
            Component name = Component.literal(contact.name());
            int room = Math.min(90, p.font.width(name));
            int left = Math.clamp(x - room / 2, at.x() + 2, Math.max(at.x() + 2, at.right() - room - 2));
            int top = Math.clamp(y - half - 10, at.y() + 11, Math.max(at.y() + 11, at.bottom() - 10));
            Rect label = new Rect(left - 2, top - 1, room + 4, 10);
            while (names.stream().anyMatch(label::overlaps) && label.y() >= at.y() + 21) {
                label = new Rect(label.x(), label.y() - 11, label.width(), label.height());
            }
            if (names.stream().anyMatch(label::overlaps)) {
                continue; // No room. The zone from above still shows it.
            }
            names.add(label);
            p.fill(label, 0xC00B0E11);
            p.text(name, label.x() + 2, label.y() + 1, room, color);
        }
        p.graphics.fill(at.x(), at.y(), at.right(), at.y() + 10, 0x900B0E11);
        p.text(Component.literal(c.name()), at.x() + 3, at.y() + 1, at.width() - 40, CenterStyle.BRIGHT);
        p.textRight(t("camera.live"), at.right() - 3, at.y() + 1, 36, CenterStyle.RED);
        p.end();
        p.frame(at, camera.contacts().stream().anyMatch(Contact::alarming) ? CenterStyle.RED : CenterStyle.LINE);
    }

    private void corners(Rect r, int color) {
        int arm = Math.max(2, r.width() / 5);
        for (int x : new int[]{r.x(), r.right() - arm}) {
            p.graphics.fill(x, r.y(), x + arm, r.y() + 1, color);
            p.graphics.fill(x, r.bottom() - 1, x + arm, r.bottom(), color);
        }
        for (int y : new int[]{r.y(), r.bottom() - arm}) {
            p.graphics.fill(r.x(), y, r.x() + 1, y + arm, color);
            p.graphics.fill(r.right() - 1, y, r.right(), y + arm, color);
        }
    }

    /** What the camera watches, from above, with the camera at the bottom looking up. */
    private void zone(Rect room, Overview.Camera camera) {
        Rect at = p.panel(room, t("camera.zone", camera.record().range()));
        if (at.height() < 30) {
            return;
        }
        CameraRecord c = camera.record();
        double reach = Math.min(at.height() - 6, at.width() / 2.0 / Math.sin(Math.toRadians(CameraRecord.WIDE / 2)));
        int x = at.x() + at.width() / 2;
        int y = at.bottom() - 3;
        for (double ring : new double[]{0.33, 0.66, 1}) {
            for (int i = -45; i <= 45; i += 3) {
                double angle = Math.toRadians(i);
                p.dots(x + Math.sin(angle) * reach * ring, y - Math.cos(angle) * reach * ring, x + Math.sin(angle) * reach * ring, y - Math.cos(angle) * reach * ring, 1,
                        ring == 1 ? CenterStyle.CYAN : CenterStyle.LINE, at);
            }
        }
        for (int side = -1; side <= 1; side += 2) {
            double angle = Math.toRadians(side * CameraRecord.WIDE / 2);
            p.dots(x, y, x + Math.sin(angle) * reach, y - Math.cos(angle) * reach, 2, CenterStyle.CYAN, at);
        }
        Vec3 ahead = Vec3.directionFromRotation(0, c.yaw());
        for (Contact contact : camera.contacts()) {
            Vec3 to = new Vec3(contact.x(), 0, contact.z()).subtract(c.eye().x, 0, c.eye().z);
            int px = x + (int) (to.dot(c.right()) / c.range() * reach);
            int py = y - (int) (to.dot(ahead) / c.range() * reach);
            int color = contact.alarming() ? CenterStyle.RED : contact.kind() == Contact.Kind.DINOSAUR ? CenterStyle.AMBER : contact.kind() == Contact.Kind.UNIT ? CenterStyle.CYAN : CenterStyle.GREEN;
            if (at.contains(px, py)) {
                p.graphics.fill(px - 2, py - 2, px + 3, py + 3, color);
            }
        }
    }

    private void emergency(Rect body) {
        boolean security = can(AccessLevel.SECURITY);
        Overview.Case c = o.incidents().stream().filter(i -> i.dinosaur().equals(incident)).findFirst().orElse(o.incidents().isEmpty() ? null : o.incidents().getFirst());
        if (p.interactive && c != null) {
            incident = c.dinosaur();
        }
        boolean open = security && c != null;
        Rect room = commands(body, List.of(
                new Command(t("send_chosen", units.size()), open && !units.isEmpty(), () -> send(CenterOrder.about(Kind.DISPATCH, chosen(), c.dinosaur(), 0, 0))),
                new Command(t("approve"), open && !c.state().equals("responding") && !c.state().equals("transport"), () -> perform(TabletAction.AUTHORIZE_RESPONSE, c.dinosaur())),
                new Command(t("stand_down"), open && !c.state().equals("stood_down"), () -> perform(TabletAction.STAND_DOWN, c.dinosaur())),
                reinforce("more_brad", open, c, UnitType.BRAD), reinforce("more_brad_x", open, c, UnitType.BRAD_X), reinforce("more_drone", open, c, UnitType.DRONE),
                reinforce("truck", open, c, UnitType.TRANSPORTER),
                new Command(t("on_map"), c != null, () -> find(c.pos())),
                new Command(t("clear_reports"), security && o.reports().stream().anyMatch(r -> !r.cleared()), () -> send(CenterOrder.units(Kind.CLEAR_REPORTS, List.of()))),
                new Command(t(o.automatic() ? "automatic" : "manual"), can(AccessLevel.ADMIN), o.automatic(), false, () -> perform(TabletAction.TOGGLE_AUTOMATIC_RESPONSE, Util.NIL_UUID)),
                new Command(t(o.lockdown() ? "lockdown_end" : "lockdown_start"), can(o.lockdown() ? AccessLevel.SECURITY : AccessLevel.STAFF), false, true,
                        () -> perform(TabletAction.LOCKDOWN, Util.NIL_UUID))));
        Rect[] sides = CenterLayout.split(room, 0.55, 330);
        list("incidents", p.panel(sides[0], t("incidents")), 22, o.incidents(), t("none_open"), this::incidentRow);
        List<Overview.Area> affected = o.areas().stream().filter(a -> a.loose() > 0 || a.sealed()).toList();
        Set<UUID> crew = new HashSet<>();
        o.incidents().forEach(i -> crew.addAll(i.crew()));
        List<Overview.Unit> free = o.units().stream().filter(u -> u.live() && u.mission().isEmpty() && !u.status().equals("no_power") && !u.status().equals("low_battery")).toList();
        Rect[] parts = sides[1].height() > 130 ? CenterLayout.stack(sides[1], sides[1].height() / 2) : new Rect[]{sides[1]};
        if (parts.length > 1) {
            Rect[] top = parts[0].width() >= 200 ? CenterLayout.split(parts[0], 0.5, 0) : new Rect[]{parts[0]};
            list("affected", p.panel(top[0], t("affected")), 12, affected, t("none_affected"), (a, at) -> {
                int left = p.textRight(a.loose() > 0 ? t("area.breach", a.loose()) : t("area.sealed"), at.right() - 2, at.y() + 1, at.width() / 2, CenterStyle.color(a.boundary().tone()));
                p.text(Component.literal(a.boundary().name()), at.x() + 2, at.y() + 1, left - at.x() - 6, CenterStyle.TEXT);
            });
            if (top.length > 1) {
                list("free", p.panel(top[1], t("free_units", free.size())), 12, free, t("no_units"), (u, at) -> {
                    boolean picked = units.contains(u.id());
                    p.zone(at, add -> toggle(u.id(), true));
                    int left = p.textRight(Component.literal(u.battery() + "%"), at.right() - 2, at.y() + 1, 30, CenterStyle.MUTED);
                    p.text(Component.literal(u.name()), at.x() + 2, at.y() + 1, left - at.x() - 6, picked ? CenterStyle.AMBER : CenterStyle.TEXT);
                });
            }
        }
        list("reports", p.panel(parts[parts.length - 1], t("reports")), 22, o.reports(), t("none_reports"), this::reportRow);
    }

    private void reportRow(IncidentReport r, Rect at) {
        int color = r.cleared() ? CenterStyle.MUTED : r.outcome().equals("secured") ? CenterStyle.GREEN : CenterStyle.AMBER;
        p.fill(at, CenterStyle.PANEL);
        p.graphics.fill(at.x(), at.y(), at.x() + 2, at.bottom(), color);
        words(at, t("incident." + r.kind(), r.name()), t("outcome." + r.outcome()), color, t("report.detail", r.closedAt() / 24000 + 1, r.seconds(), r.units()));
    }

    private Command reinforce(String key, boolean open, @Nullable Overview.Case c, UnitType type) {
        return new Command(t(key), open && c != null, () -> send(CenterOrder.about(Kind.REINFORCE, List.of(), c.dinosaur(), type.ordinal(), 0)));
    }

    private void domes(Rect body) {
        Overview.Area a = o.areas().stream().filter(x -> x.id().equals(area)).findFirst().orElse(null);
        Rect room = commands(body, List.of(
                new Command(t("details"), a != null, () -> visit.accept(() -> TrackingClient.openArea(a.id()))),
                new Command(t("climate"), a != null && a.dome().isPresent(), () -> visit.accept(() -> DomeScreens.climate(a.dome().orElseThrow()))),
                new Command(t(a != null && a.sealed() ? "unseal" : "seal"), a != null && can(a.sealed() ? AccessLevel.SECURITY : AccessLevel.STAFF), false, true,
                        () -> perform(TabletAction.AREA_SEAL, a.id())),
                // The units chosen on the map or in the fleet, or else the closest one that is free.
                new Command(units.isEmpty() ? t("patrol_more") : t("patrol_chosen", units.size()), a != null && can(units.isEmpty() ? AccessLevel.STAFF : AccessLevel.SECURITY), () -> {
                    if (units.isEmpty()) {
                        perform(TabletAction.AREA_PATROL_MORE, a.id());
                    } else {
                        send(CenterOrder.about(Kind.INSPECT, chosen(), a.id(), 0, 0));
                    }
                }),
                new Command(t("patrol_less"), a != null && can(AccessLevel.STAFF), () -> perform(TabletAction.AREA_PATROL_LESS, a.id())),
                new Command(t("on_map"), a != null, () -> find(new BlockPos((a.boundary().minX() + a.boundary().maxX()) / 2, 0, (a.boundary().minZ() + a.boundary().maxZ()) / 2)))));
        if (p.interactive) {
            room = searchBar(room);
        }
        list("domes", room, 22, o.areas().stream().filter(x -> matches(x.boundary().name())).toList(), t("no_areas"), (x, at) -> {
            int color = CenterStyle.color(x.boundary().tone());
            row(at, color, x.id().equals(area), add -> area = x.id());
            Component state = x.loose() > 0 ? t("area.breach", x.loose()) : t(x.sealed() ? "area.sealed" : "area.secure");
            words(at, Component.literal(x.boundary().name()), state, color,
                    x.dome().isPresent() ? t("dome.detail", x.residents(), x.climate(), x.state()) : t("area.detail", x.residents()));
        });
    }

    private void dinosaurs(Rect body) {
        boolean security = can(AccessLevel.SECURITY);
        Overview.Dinosaur d = o.dinosaurs().stream().filter(x -> x.id().equals(dinosaur)).findFirst().orElse(null);
        Rect room = commands(body, List.of(
                new Command(t("profile"), d != null, () -> visit.accept(() -> TrackingClient.openDinosaur(d.id()))),
                new Command(t("on_map"), d != null && CenterMap.isShown(o, d), () -> {
                    UUID chosen = dinosaur;
                    find(d.pos());
                    dinosaur = chosen;
                }),
                new Command(t("bring"), security && d != null, () -> {
                    find(d.pos());
                    tool = Tool.BRING;
                }),
                new Command(t("sedate"), security && d != null, () -> perform(TabletAction.DINOSAUR_SEDATE, d.id())),
                new Command(t("medical"), security && d != null, () -> perform(TabletAction.MEDICAL_DISPATCH, d.id())),
                new Command(t("remove"), security && d != null && (d.status().equals("deceased") || d.status().equals("out_of_range")), false, true, () -> perform(TabletAction.DINOSAUR_REMOVE, d.id())),
                new Command(t("remove_all"), security && o.dinosaurs().stream().anyMatch(x -> x.status().equals("deceased")), false, true,
                        () -> perform(TabletAction.DINOSAUR_REMOVE_ALL, Util.NIL_UUID))));
        if (p.interactive) {
            room = searchBar(room);
        }
        list("dinosaurs", room, 22, o.dinosaurs().stream().filter(x -> matches(x.name() + " " + x.tag() + " " + x.species() + " " + status(x.status()).getString())).toList(),
                t("no_dinosaurs"), (x, at) -> {
            int color = CenterStyle.color(x.tone());
            row(at, color, x.id().equals(dinosaur), add -> dinosaur = x.id());
            String home = x.area().flatMap(id -> o.areas().stream().filter(y -> y.id().equals(id)).findFirst()).map(y -> y.boundary().name()).orElse("-");
            words(at, Component.literal(x.name() + "  " + x.tag()), status(x.status()), color, t("dinosaur.detail", x.species(), x.health(), home,
                    x.tracked() ? Component.literal(place(x.pos())) : t("no_transmitter")));
        });
    }

    // --- Input ---

    void press(double x, double y, int button, boolean add) {
        if (p == null || o == null) {
            return;
        }
        if (typing == Field.SEARCH) {
            search = typed;
        }
        typing = null;
        // On the map the right button sends units. Everywhere else both do the same.
        if (button == 0 || !map.contains(x, y)) {
            p.press(x, y, add);
        }
    }

    void drag(double fromX, double fromY, double x, double y, double moveX, double moveY, int button) {
        if (o == null || !map.contains(fromX, fromY)) {
            return;
        }
        if (button == 1) {
            box = new double[]{fromX, fromY, x, y};
        } else {
            state = map.dragged(state, moveX, moveY);
        }
    }

    void release(double fromX, double fromY, double x, double y, int button, boolean dragged, boolean add) {
        double[] chosen = box;
        box = null;
        if (o == null || !map.contains(fromX, fromY)) {
            return;
        }
        if (chosen != null) {
            if (!add) {
                units.clear();
            }
            map.unitsIn(o, chosen[0], chosen[1], chosen[2], chosen[3]).forEach(u -> units.add(u.id()));
        } else if (!dragged && button == 1 && tool == Tool.NONE && !units.isEmpty()) {
            // The quick way: whoever is chosen goes there.
            if (can(AccessLevel.SECURITY) && !dispatchTo(x, y)) {
                send(CenterOrder.places(Kind.MOVE, chosen(), List.of(map.worldAt(x, y))));
            }
        } else if (!dragged) {
            click(x, y, add);
        }
    }

    private void click(double x, double y, boolean add) {
        BlockPos at = map.worldAt(x, y);
        switch (tool) {
            case MOVE -> {
                send(CenterOrder.places(Kind.MOVE, chosen(), List.of(at)));
                tool = Tool.NONE;
            }
            case PATROL, BARRIER -> {
                if (route.size() < CenterOrder.MOST_POINTS) {
                    route.add(at);
                }
            }
            case DISPATCH -> {
                if (dispatchTo(x, y)) {
                    tool = Tool.NONE;
                }
            }
            case BRING -> {
                if (dinosaur != null) {
                    PacketDistributor.sendToServer(new Bring(dinosaur, at.getX(), Optional.empty(), at.getZ()));
                }
                tool = Tool.NONE;
            }
            case NONE -> {
                Overview.Unit unit = map.unitAt(o, x, y).orElse(null);
                if (unit != null) {
                    toggle(unit.id(), add);
                    return;
                }
                if (add) {
                    return;
                }
                units.clear();
                dinosaur = map.dinosaurAt(o, x, y).map(Overview.Dinosaur::id).orElse(null);
                if (dinosaur != null) {
                    incident = o.incidents().stream().map(Overview.Case::dinosaur).filter(dinosaur::equals).findFirst().orElse(incident);
                    return;
                }
                Overview.Camera camera = map.cameraAt(o, x, y).orElse(null);
                if (camera != null) {
                    if (state.camera().filter(camera.record().id()::equals).isPresent()) {
                        watch(camera.record().id()); // The second click opens its picture.
                    } else {
                        state = new ScreenState(state.page(), state.x(), state.z(), state.scale(), Optional.of(camera.record().id()));
                    }
                    return;
                }
                area = map.areaAt(o, x, y).map(Overview.Area::id).orElse(null);
            }
        }
    }

    private boolean dispatchTo(double x, double y) {
        UUID target = map.dinosaurAt(o, x, y).map(Overview.Dinosaur::id).filter(id -> o.incidents().stream().anyMatch(c -> c.dinosaur().equals(id))).orElse(null);
        if (target != null) {
            send(CenterOrder.about(Kind.DISPATCH, chosen(), target, 0, 0));
        }
        return target != null;
    }

    void scroll(double x, double y, double steps) {
        if (o == null || steps == 0) {
            return;
        }
        if (map.contains(x, y)) {
            state = map.zoomed(state, (int) Math.signum(steps), x, y);
            return;
        }
        lists.forEach((key, room) -> {
            if (room.contains(x, y)) {
                scrolls.merge(key, -steps * 22, Double::sum);
            }
        });
    }

    private void write(Field field, String text) {
        typing = field;
        typed = text;
    }

    /** Nobody works here any more. */
    void quiet() {
        typing = null;
        box = null;
    }

    boolean isTyping() {
        return typing != null;
    }

    /** Returns false for keys that mean something else. */
    boolean type(int key) {
        if (key == GLFW.GLFW_KEY_BACKSPACE && !typed.isEmpty()) {
            typed = typed.substring(0, typed.offsetByCodePoints(typed.length(), -1));
        } else if (key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER) {
            if (typing == Field.CAMERA) {
                state.camera().ifPresent(id -> send(CenterOrder.name(Kind.CAMERA_NAME, id, typed)));
            } else if (typing == Field.UNIT) {
                units.stream().findFirst().ifPresent(id -> send(CenterOrder.name(Kind.UNIT_NAME, id, typed)));
            }
            typing = null;
        } else if (key == GLFW.GLFW_KEY_ESCAPE) {
            typing = null;
        }
        if (typing == Field.SEARCH) {
            search = typed;
        }
        return true;
    }

    boolean type(char letter) {
        if (typing == null || !StringUtil.isAllowedChatCharacter(letter) || typed.length() >= 32) {
            return false;
        }
        typed += letter;
        if (typing == Field.SEARCH) {
            search = typed;
        }
        return true;
    }
}
