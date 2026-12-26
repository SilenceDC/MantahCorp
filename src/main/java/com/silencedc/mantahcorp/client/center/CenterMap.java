package com.silencedc.mantahcorp.client.center;

import com.mojang.math.Axis;
import com.silencedc.mantahcorp.center.CameraRecord;
import com.silencedc.mantahcorp.center.Contact;
import com.silencedc.mantahcorp.center.Overview;
import com.silencedc.mantahcorp.center.ScreenState;
import com.silencedc.mantahcorp.client.tablet.TabletLayout.Rect;
import com.silencedc.mantahcorp.client.tracking.MapProjection;
import com.silencedc.mantahcorp.client.tracking.MapView;
import com.silencedc.mantahcorp.security.UnitType;
import com.silencedc.mantahcorp.tracking.Boundary;
import com.silencedc.mantahcorp.tracking.MapData;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collection;
import java.util.EnumSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/** The live map of the command center, with everything at its real place in the world. */
final class CenterMap {
    enum Layer { UNITS, DINOSAURS, CAMERAS, EQUIPMENT }

    private static final int REACH = 7;

    private final MapView ground = new MapView(new Rect(0, 0, 1, 1), 0xFF151C21);
    final Set<Layer> layers = EnumSet.allOf(Layer.class);
    /** Labels that are already on the map. */
    private final List<Rect> names = new ArrayList<>();
    private Rect area = new Rect(0, 0, 0, 0);
    @Nullable
    private Overview shown;
    private MapData borders = new MapData("", List.of(), List.of());

    /** @param chosen the units, dinosaur, camera or area that somebody picked */
    void draw(Painter p, Rect where, Overview overview, ScreenState state, Collection<UUID> chosen, List<BlockPos> route) {
        area = where;
        if (where.width() < 8 || where.height() < 8) {
            return;
        }
        if (overview != shown) {
            shown = overview;
            borders = new MapData(overview.dimension(), List.of(), overview.areas().stream().map(Overview.Area::boundary).toList());
        }
        ground.show(borders);
        ground.look(where, state.x(), state.z(), state.scale());
        ground.renderGround(p.graphics);
        p.begin(where);
        MapProjection map = ground.projection();
        for (Overview.Area a : overview.areas()) {
            name(p, map, a, chosen.contains(a.id()));
        }
        if (layers.contains(Layer.EQUIPMENT)) {
            for (Overview.Equipment e : overview.equipment()) {
                int x = x(e.pos());
                int y = y(e.pos());
                p.graphics.fill(x - 2, y - 2, x + 3, y + 3, 0xFF0B0E11);
                p.graphics.fill(x - 1, y - 1, x + 2, y + 2, e.busy() ? CenterStyle.AMBER : e.kind().equals("bay") ? 0xFFF08FB0 : 0xFF9AA7B0);
            }
            for (Overview.Gate g : overview.gates()) {
                int x = x(g.pos());
                int y = y(g.pos());
                int half = g.large() ? 4 : 2;
                p.graphics.fill(x - half - 1, y - 2, x + half + 2, y + 3, 0xFF0B0E11);
                p.graphics.fill(x - half, y - 1, x + half + 1, y + 2, g.locked() ? CenterStyle.RED : g.open() ? CenterStyle.AMBER : CenterStyle.GREEN);
            }
        }
        if (layers.contains(Layer.CAMERAS)) {
            overview.cameras().forEach(camera -> camera(p, map, camera, chosen.contains(camera.record().id())));
        }
        // Who works on what.
        for (Overview.Unit u : overview.units()) {
            Overview.Case mission = u.mission().flatMap(id -> overview.incidents().stream().filter(c -> c.dinosaur().equals(id)).findFirst()).orElse(null);
            if (mission != null && layers.contains(Layer.UNITS)) {
                p.dots(x(u.pos()), y(u.pos()), x(mission.pos()), y(mission.pos()), 3, CenterStyle.AMBER, where);
            }
            if (chosen.contains(u.id())) {
                route(p, u.route(), true, 0xFF6FA8B8);
            }
        }
        route(p, route, false, CenterStyle.AMBER);
        for (Overview.Case c : overview.incidents()) {
            int color = CenterStyle.color(c.tone());
            for (int ring = 6; ring <= (c.alarming() ? 9 : 6); ring += 3) {
                ring(p, x(c.pos()), y(c.pos()), ring, color);
            }
        }
        if (layers.contains(Layer.DINOSAURS)) {
            for (Overview.Dinosaur d : overview.dinosaurs()) {
                if (isShown(overview, d)) {
                    disc(p, x(place(overview, d)), y(place(overview, d)), d.live() ? CenterStyle.color(d.tone()) : CenterStyle.MUTED, d.live(), chosen.contains(d.id()));
                }
            }
            // Cameras also see dinosaurs nobody registered.
            for (Contact c : strangers(overview)) {
                disc(p, (int) map.screenX(c.x()), (int) map.screenY(c.z()), CenterStyle.RED, true, false);
            }
        }
        if (layers.contains(Layer.UNITS)) {
            for (Overview.Unit u : overview.units()) {
                unit(p, u, chosen.contains(u.id()));
            }
        }
        LocalPlayer player = Minecraft.getInstance().player;
        if (p.interactive && player != null) {
            arrow(p, map.screenX(player.getX()), map.screenY(player.getZ()), player.getYRot());
        }
        labels(p, overview, chosen);
        // How long that is.
        int blocks = (int) Math.round(32 * state.scale());
        Component scale = Component.literal(blocks + " m");
        p.graphics.fill(where.x() + 4, where.bottom() - 5, where.x() + 36, where.bottom() - 4, CenterStyle.TEXT);
        p.graphics.fill(where.x() + 4, where.bottom() - 7, where.x() + 5, where.bottom() - 4, CenterStyle.TEXT);
        p.graphics.fill(where.x() + 35, where.bottom() - 7, where.x() + 36, where.bottom() - 4, CenterStyle.TEXT);
        p.text(scale, where.x() + 40, where.bottom() - 11, 60, CenterStyle.TEXT);
        p.end();
        p.frame(where, CenterStyle.LINE);
    }

    private void labels(Painter p, Overview overview, Collection<UUID> chosen) {
        boolean pointing = p.hovers(area);
        UUID hovered = pointing ? unitAt(overview, p.mouseX, p.mouseY).map(Overview.Unit::id).or(() -> dinosaurAt(overview, p.mouseX, p.mouseY).map(Overview.Dinosaur::id))
                .or(() -> cameraAt(overview, p.mouseX, p.mouseY).map(c -> c.record().id())).orElse(null) : null;
        // On a wall there is no pointer, so what matters most has its name on it.
        boolean all = !p.interactive;
        names.clear(); // Dinosaurs come first, and the others make room.
        for (Overview.Dinosaur d : overview.dinosaurs()) {
            boolean loose = overview.incidents().stream().anyMatch(c -> c.dinosaur().equals(d.id()));
            if ((layers.contains(Layer.DINOSAURS) || loose) && isShown(overview, d) && (d.id().equals(hovered) || chosen.contains(d.id()) || loose)) {
                label(p, x(place(overview, d)), y(place(overview, d)), d.name(), CenterStyle.color(d.tone()));
            }
        }
        for (Overview.Camera c : overview.cameras()) {
            if (c.record().id().equals(hovered)) {
                label(p, x(c.record().pos()), y(c.record().pos()), c.record().name(), CenterStyle.TEXT);
            }
        }
        if (layers.contains(Layer.UNITS)) {
            for (Overview.Unit u : overview.units()) {
                if (u.id().equals(hovered) || chosen.contains(u.id()) && chosen.size() < 6 || all && u.mission().isPresent()) {
                    label(p, x(u.pos()), y(u.pos()), u.name(), CenterStyle.color(u.tone()));
                }
            }
        }
    }

    /** With a transmitter, or because everybody is looking for it. */
    static boolean isShown(Overview overview, Overview.Dinosaur d) {
        return d.tracked() || overview.incidents().stream().anyMatch(c -> c.dinosaur().equals(d.id()))
                || overview.cameras().stream().anyMatch(camera -> camera.contacts().stream().anyMatch(contact -> contact.id().equals(d.id())));
    }

    private static BlockPos place(Overview overview, Overview.Dinosaur d) {
        return overview.incidents().stream().filter(c -> c.dinosaur().equals(d.id())).map(Overview.Case::pos).findFirst().orElse(d.pos());
    }

    private static List<Contact> strangers(Overview overview) {
        return overview.cameras().stream().flatMap(camera -> camera.contacts().stream()).filter(contact -> contact.kind() == Contact.Kind.DINOSAUR
                && overview.dinosaurs().stream().noneMatch(d -> d.id().equals(contact.id()))).distinct().toList();
    }

    private int x(BlockPos pos) {
        return (int) Math.floor(ground.projection().screenX(pos.getX() + 0.5));
    }

    private int y(BlockPos pos) {
        return (int) Math.floor(ground.projection().screenY(pos.getZ() + 0.5));
    }

    private void name(Painter p, MapProjection map, Overview.Area a, boolean chosen) {
        Boundary b = a.boundary();
        int left = (int) map.screenX(b.minX());
        int right = (int) map.screenX(b.maxX() + 1);
        if (chosen) {
            p.frame(new Rect(left - 1, (int) map.screenY(b.minZ()) - 1, right - left + 2, (int) ((b.maxZ() - b.minZ() + 1) / map.blocksPerPixel()) + 2), CenterStyle.AMBER);
        }
        int room = right - left - 4;
        if (room > 24) {
            Component name = Component.literal(b.name());
            int wide = Math.min(room, p.font.width(name));
            p.text(name, (left + right - wide) / 2, (int) map.screenY(b.minZ()) + 3, room, CenterStyle.color(b.tone()));
        }
    }

    /** A lens, and the corners of what it sees. */
    private void camera(Painter p, MapProjection map, Overview.Camera camera, boolean chosen) {
        CameraRecord c = camera.record();
        int x = x(c.pos());
        int y = y(c.pos());
        boolean alarm = camera.contacts().stream().anyMatch(Contact::alarming);
        int color = !camera.online() ? CenterStyle.MUTED : alarm ? CenterStyle.RED : chosen ? CenterStyle.AMBER : 0xFFB9A5F0;
        if (chosen || alarm) {
            double reach = c.range() * Math.max(0.2, Math.cos(Math.toRadians(c.pitch()))) / map.blocksPerPixel();
            double lastX = 0;
            double lastY = 0;
            for (int i = -4; i <= 4; i++) {
                double angle = Math.toRadians(c.yaw() + i * CameraRecord.WIDE / 8);
                double toX = x - Math.sin(angle) * reach;
                double toY = y + Math.cos(angle) * reach;
                if (i > -4) {
                    p.dots(lastX, lastY, toX, toY, 2, color, area);
                }
                if (Math.abs(i) == 4) {
                    p.dots(x, y, toX, toY, 2, color, area);
                }
                lastX = toX;
                lastY = toY;
            }
        } else {
            double angle = Math.toRadians(c.yaw());
            p.dots(x, y, x - Math.sin(angle) * 7, y + Math.cos(angle) * 7, 1, color, area);
        }
        p.graphics.fill(x - 3, y - 3, x + 4, y + 4, 0xFF0B0E11);
        p.graphics.fill(x - 2, y - 2, x + 3, y + 3, color);
        p.graphics.fill(x, y, x + 1, y + 1, 0xFF0B0E11);
    }

    /** A letter in a shield, so the four kinds can be told apart. */
    private void unit(Painter p, Overview.Unit u, boolean chosen) {
        int x = x(u.pos());
        int y = y(u.pos());
        if (!new Rect(area.x() - 8, area.y() - 8, area.width() + 16, area.height() + 16).contains(x, y)) {
            return;
        }
        int color = u.live() ? CenterStyle.color(u.tone()) : CenterStyle.MUTED;
        p.graphics.fill(x - 5, y - 5, x + 6, y + 6, chosen ? CenterStyle.BRIGHT : 0xFF0B0E11);
        p.graphics.fill(x - 4, y - 4, x + 5, y + 5, color);
        p.graphics.fill(x - 3, y - 3, x + 4, y + 4, 0xFF10171B);
        glyph(p, u.type(), x, y, color);
    }

    /** Three by five dots: B, X, D or T. */
    static void glyph(Painter p, UnitType type, int x, int y, int color) {
        String dots = switch (type) {
            case BRAD -> "110101110101110";
            case BRAD_X -> "101101010101101";
            case DRONE -> "110101101101110";
            case TRANSPORTER -> "111010010010010";
            case WATER_DRONE -> "010101111101101";
        };
        for (int i = 0; i < 15; i++) {
            if (dots.charAt(i) == '1') {
                p.graphics.fill(x - 1 + i % 3, y - 2 + i / 3, x + i % 3, y - 1 + i / 3, color);
            }
        }
    }

    private static void disc(Painter p, int x, int y, int color, boolean live, boolean chosen) {
        int edge = chosen ? CenterStyle.BRIGHT : 0xFF0B0E11;
        p.graphics.fill(x - 2, y - 4, x + 3, y + 5, edge);
        p.graphics.fill(x - 4, y - 2, x + 5, y + 3, edge);
        p.graphics.fill(x - 3, y - 3, x + 4, y + 4, edge);
        p.graphics.fill(x - 2, y - 3, x + 3, y + 4, color);
        p.graphics.fill(x - 3, y - 2, x + 4, y + 3, color);
        if (!live) {
            p.graphics.fill(x - 1, y - 1, x + 2, y + 2, 0xFF0B0E11);
        }
    }

    private static void ring(Painter p, int x, int y, int radius, int color) {
        for (int i = 0; i < radius * 6; i++) {
            double angle = i * Math.PI * 2 / (radius * 6);
            int px = x + (int) Math.round(Math.cos(angle) * radius);
            int py = y + (int) Math.round(Math.sin(angle) * radius);
            p.graphics.fill(px, py, px + 1, py + 1, color);
        }
    }

    private void route(Painter p, List<BlockPos> points, boolean closed, int color) {
        for (int i = 0; i < points.size(); i++) {
            int x = x(points.get(i));
            int y = y(points.get(i));
            if (i > 0 || closed && points.size() > 2) {
                BlockPos before = points.get(i == 0 ? points.size() - 1 : i - 1);
                p.dots(x(before), y(before), x, y, 2, color, area);
            }
            p.graphics.fill(x - 2, y - 2, x + 3, y + 3, color);
            p.graphics.fill(x - 1, y - 1, x + 2, y + 2, 0xFF0B0E11);
        }
    }

    private static void arrow(Painter p, double x, double y, float yaw) {
        p.graphics.pose().pushPose();
        p.graphics.pose().translate(x, y, 0);
        p.graphics.pose().mulPose(Axis.ZP.rotationDegrees(yaw + 180));
        for (int i = 0; i < 5; i++) {
            p.graphics.fill(-i / 2, i - 3, i / 2 + 1, i - 2, CenterStyle.BRIGHT);
        }
        p.graphics.pose().popPose();
    }

    private void label(Painter p, int x, int y, String text, int color) {
        Component name = Component.literal(text);
        int wide = Math.min(p.font.width(name), 100) + 6;
        int left = Math.clamp(x - wide / 2, area.x() + 1, Math.max(area.x() + 1, area.right() - wide - 1));
        int top = y - 18 < area.y() + 1 ? y + 8 : y - 18;
        for (int step : new int[]{0, -12, 26, -24, 38, -36}) {
            Rect place = new Rect(left, top + step, wide, 11);
            if (area.encloses(place) && names.stream().noneMatch(place::overlaps)) {
                names.add(place);
                p.fill(place, 0xE00B0E11);
                p.graphics.fill(left, place.bottom() - 1, left + wide, place.bottom(), color);
                p.text(name, left + 3, place.y() + 1, wide - 5, CenterStyle.BRIGHT);
                return;
            }
        }
    }

    // --- Pointing ---

    boolean contains(double x, double y) {
        return area.contains(x, y);
    }

    /** Nothing can be clicked on a page without a map. */
    void hide() {
        area = new Rect(0, 0, 0, 0);
    }

    BlockPos worldAt(double x, double y) {
        return BlockPos.containing(ground.worldX(x), 0, ground.worldZ(y));
    }

    private double off(BlockPos pos, double x, double y) {
        return Math.max(Math.abs(x(pos) - x), Math.abs(y(pos) - y));
    }

    Optional<Overview.Unit> unitAt(Overview overview, double x, double y) {
        return !layers.contains(Layer.UNITS) ? Optional.empty() : overview.units().stream().filter(u -> off(u.pos(), x, y) < REACH)
                .min((a, b) -> Double.compare(off(a.pos(), x, y), off(b.pos(), x, y)));
    }

    Optional<Overview.Dinosaur> dinosaurAt(Overview overview, double x, double y) {
        return overview.dinosaurs().stream().filter(d -> isShown(overview, d) && off(place(overview, d), x, y) < REACH)
                .min((a, b) -> Double.compare(off(place(overview, a), x, y), off(place(overview, b), x, y)));
    }

    Optional<Overview.Camera> cameraAt(Overview overview, double x, double y) {
        return !layers.contains(Layer.CAMERAS) ? Optional.empty() : overview.cameras().stream().filter(c -> off(c.record().pos(), x, y) < REACH).findFirst();
    }

    /** The smallest one, if they lie in each other. */
    Optional<Overview.Area> areaAt(Overview overview, double x, double y) {
        BlockPos at = worldAt(x, y);
        return overview.areas().stream().filter(a -> at.getX() >= a.boundary().minX() && at.getX() <= a.boundary().maxX()
                        && at.getZ() >= a.boundary().minZ() && at.getZ() <= a.boundary().maxZ())
                .min((a, b) -> Long.compare(size(a.boundary()), size(b.boundary())));
    }

    private static long size(Boundary b) {
        return (long) (b.maxX() - b.minX()) * (b.maxZ() - b.minZ());
    }

    List<Overview.Unit> unitsIn(Overview overview, double x1, double y1, double x2, double y2) {
        return overview.units().stream().filter(u -> x(u.pos()) >= Math.min(x1, x2) && x(u.pos()) <= Math.max(x1, x2)
                && y(u.pos()) >= Math.min(y1, y2) && y(u.pos()) <= Math.max(y1, y2)).toList();
    }

    ScreenState dragged(ScreenState state, double x, double y) {
        ground.drag(x, y);
        return moved(state);
    }

    ScreenState zoomed(ScreenState state, int steps, double x, double y) {
        ground.zoom(steps, x, y);
        return moved(state);
    }

    ScreenState zoomed(ScreenState state, int steps) {
        ground.zoom(steps);
        return moved(state);
    }

    private ScreenState moved(ScreenState state) {
        MapProjection p = ground.projection();
        return new ScreenState(state.page(), p.centerX(), p.centerZ(), p.blocksPerPixel(), state.camera());
    }

    void close() {
        ground.close();
    }
}
