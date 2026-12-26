package com.silencedc.mantahcorp.client.tracking;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.math.Axis;
import com.silencedc.mantahcorp.MantahCorp;
import com.silencedc.mantahcorp.client.tablet.TabletLayout.Rect;
import com.silencedc.mantahcorp.client.tablet.TabletStyle;
import com.silencedc.mantahcorp.core.FacilityPos;
import com.silencedc.mantahcorp.tracking.Boundary;
import com.silencedc.mantahcorp.tracking.MapData;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.level.levelgen.Heightmap;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.UUID;

/**
 * A map on a tablet page. The ground, borders and trails are painted into a picture that is renewed only when
 * something changed, so a map at rest is one textured rectangle and a few markers.
 */
public final class MapView {
    private static int pictures;
    private static final int UNKNOWN = 0xFF0B2048;
    private static final int UNKNOWN_LINE = 0xFF10306A;
    private static final int TRAIL = 0xFFFFE08A;

    private record Painted(MapProjection projection, int level, int terrain, @Nullable List<Boundary> areas, List<FacilityPos> trail) {}

    private final ResourceLocation id = MantahCorp.id("dynamic/map_" + pictures++);
    private int tint = TabletStyle.SCREEN;
    @Nullable
    private DynamicTexture picture;
    @Nullable
    private Painted painted;
    private MapProjection projection;
    private int level = TerrainMap.SURFACE;
    @Nullable
    private MapData data;
    private List<FacilityPos> trail = List.of();

    /** For other screens than the tablet. */
    public MapView(Rect area, int tint) {
        this(area);
        this.tint = tint;
    }

    public MapView(Rect area) {
        LocalPlayer player = Minecraft.getInstance().player;
        projection = new MapProjection(area, player == null ? 0 : player.getX(), player == null ? 0 : player.getZ(), 0.5);
    }

    public MapProjection projection() {
        return projection;
    }

    public Rect area() {
        return projection.area();
    }

    /** The window has a new size. */
    public void place(Rect area) {
        projection = new MapProjection(area, projection.centerX(), projection.centerZ(), projection.blocksPerPixel());
    }

    public void look(Rect area, double x, double z, double blocksPerPixel) {
        projection = new MapProjection(area, x, z, blocksPerPixel);
    }

    /** Only the ground and the borders. */
    public void renderGround(GuiGraphics graphics) {
        Rect a = projection.area();
        if (a.width() > 0 && a.height() > 0) {
            paint();
            graphics.blit(id, a.x(), a.y(), 0, 0, a.width(), a.height(), a.width(), a.height());
        }
    }

    public void show(@Nullable MapData data) {
        this.data = data;
    }

    public Optional<MapData> data() {
        return Optional.ofNullable(data);
    }

    void showTrail(List<FacilityPos> trail) {
        this.trail = trail;
    }

    public double worldX(double screenX) {
        return projection.worldX(screenX);
    }

    public double worldZ(double screenY) {
        return projection.worldZ(screenY);
    }

    public void center(double x, double z) {
        projection = new MapProjection(projection.area(), x, z, projection.blocksPerPixel());
    }

    void fit(double minX, double minZ, double maxX, double maxZ) {
        projection = new MapProjection(projection.area(), (minX + maxX) / 2, (minZ + maxZ) / 2,
                Math.max(0.5, MapProjection.scaleFor(maxX - minX + 24, maxZ - minZ + 24, projection.area())));
    }

    // --- Levels ---

    public int level() {
        return level;
    }

    public boolean isUnderground() {
        return level != TerrainMap.SURFACE;
    }

    /** Down to the next floor of the facility, or a few blocks if there is none. */
    public void down() {
        level = MapLevels.down(level, floors(), Minecraft.getInstance().level == null ? 0 : Minecraft.getInstance().level.getMinBuildHeight(), top());
    }

    /** Up to the next floor, and from the highest one to the surface. */
    public void up() {
        level = MapLevels.up(level, floors(), top());
    }

    /** Only a few blocks, for corridors without anything the facility knows. */
    public void step(int up) {
        int from = isUnderground() ? level : top();
        int to = from + Integer.signum(up) * MapLevels.STEP / 2;
        level = to >= top() ? TerrainMap.SURFACE : Minecraft.getInstance().level == null ? to : Math.max(Minecraft.getInstance().level.getMinBuildHeight(), to);
    }

    /** The level of a place, or the surface if there is nothing above it but the sky, leaves, or the roof of a house. */
    public void showLevelOf(double x, double y, double z) {
        var world = Minecraft.getInstance().level;
        if (world != null && isHere()) {
            BlockPos pos = BlockPos.containing(x, y + 0.1, z);
            int ground = world.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, pos.getX(), pos.getZ());
            level = world.hasChunkAt(pos) && ground - pos.getY() > MapLevels.ROOF ? pos.getY() : TerrainMap.SURFACE;
        }
    }

    /** Where a click on this level means, as a height, or empty for rock. Close beside a floor counts as on it. */
    public OptionalInt floorAt(int x, int z) {
        for (int ring = 0; ring <= 2; ring++) {
            for (int dx = -ring; dx <= ring; dx++) {
                for (int dz = -ring; dz <= ring; dz++) {
                    int y = TerrainMap.floor(x + dx, z + dz, level);
                    if (y != TerrainMap.NONE) {
                        return OptionalInt.of(y);
                    }
                }
            }
        }
        return OptionalInt.empty();
    }

    private List<Integer> floors() {
        return data == null ? List.of() : data.floors();
    }

    /** The height of the ground around the middle of the map, where the surface begins. */
    private int top() {
        var world = Minecraft.getInstance().level;
        BlockPos middle = BlockPos.containing(projection.centerX(), 0, projection.centerZ());
        return world == null ? 64 : world.hasChunkAt(middle) ? world.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, middle.getX(), middle.getZ()) : world.getSeaLevel();
    }

    private boolean isOnLevel(double y) {
        return !isUnderground() || y > level - 5 && y < level + 7;
    }

    public void drag(double x, double y) {
        projection = projection.movedBy(x, y);
    }

    public void zoom(int steps, double x, double y) {
        double[] scales = MapProjection.SCALES;
        int now = 0;
        while (now < scales.length - 1 && scales[now] < projection.blocksPerPixel()) {
            now++;
        }
        projection = projection.zoomed(scales[Mth.clamp(now - steps, 0, scales.length - 1)], x, y);
    }

    public void zoom(int steps) {
        Rect a = projection.area();
        zoom(steps, a.x() + a.width() / 2.0, a.y() + a.height() / 2.0);
    }

    /** Whether the map shows the dimension the player is in, whose ground it can draw. */
    private boolean isHere() {
        return data == null || Minecraft.getInstance().level != null
                && data.dimension().equals(Minecraft.getInstance().level.dimension().location().toString());
    }

    /** Dinosaurs lie above units, so they are found first. */
    public Optional<MapData.Marker> markerAt(double x, double y) {
        if (data == null || !projection.area().contains(x, y)) {
            return Optional.empty();
        }
        MapData.Marker best = null;
        double nearest = 7 * 7;
        for (MapData.Marker marker : data.markers()) {
            double dx = projection.screenX(marker.x() + 0.5) - x;
            double dy = projection.screenY(marker.z() + 0.5) - y;
            double distance = dx * dx + dy * dy;
            if (distance <= nearest) {
                nearest = distance;
                best = marker;
            }
        }
        return Optional.ofNullable(best);
    }

    public void render(GuiGraphics graphics, Font font, double mouseX, double mouseY, @Nullable UUID selected) {
        Rect a = projection.area();
        paint();
        graphics.fill(a.x() - 1, a.y() - 1, a.right() + 1, a.bottom() + 1, TabletStyle.EDGE_DIM);
        graphics.blit(id, a.x(), a.y(), 0, 0, a.width(), a.height(), a.width(), a.height());
        graphics.enableScissor(a.x(), a.y(), a.right(), a.bottom());
        if (data != null) {
            for (Boundary area : data.areas()) {
                int x = (int) projection.screenX((area.minX() + area.maxX() + 1) / 2.0);
                int y = (int) projection.screenY(area.minZ()) + 3;
                int room = (int) ((area.maxX() - area.minX()) / projection.blocksPerPixel()) - 4;
                if (room > 24) {
                    Component name = Component.literal(area.name());
                    int wide = Math.min(room, font.width(name));
                    TabletStyle.text(graphics, font, name, x - wide / 2, y, room, TabletStyle.color(area.tone()));
                }
            }
            for (MapData.Marker marker : data.markers()) {
                if (!isOnLevel(marker.y()) && !marker.id().equals(selected)) {
                    // On another floor. Only a dot, so nobody looks for it here.
                    int x = (int) Math.floor(projection.screenX(marker.x() + 0.5));
                    int y = (int) Math.floor(projection.screenY(marker.z() + 0.5));
                    graphics.fill(x - 1, y - 1, x + 2, y + 2, 0xFF0A1630);
                    graphics.fill(x, y, x + 1, y + 1, TabletStyle.TEXT_MUTED);
                    continue;
                }
                mark(graphics, marker, marker.id().equals(selected));
            }
        }
        LocalPlayer player = Minecraft.getInstance().player;
        if (player != null && isHere()) {
            you(graphics, projection.screenX(player.getX()), projection.screenY(player.getZ()), player.getYRot());
        }
        MapData.Marker hovered = markerAt(mouseX, mouseY).orElse(null);
        if (hovered != null && !hovered.id().equals(selected)) {
            label(graphics, font, hovered);
        }
        if (data != null) {
            data.markers().stream().filter(marker -> marker.id().equals(selected)).findFirst().ifPresent(marker -> label(graphics, font, marker));
        }
        graphics.disableScissor();
    }

    private void mark(GuiGraphics graphics, MapData.Marker marker, boolean selected) {
        int x = (int) Math.floor(projection.screenX(marker.x() + 0.5));
        int y = (int) Math.floor(projection.screenY(marker.z() + 0.5));
        Rect a = projection.area();
        if (x < a.x() - 6 || x > a.right() + 6 || y < a.y() - 6 || y > a.bottom() + 6) {
            return;
        }
        int color = marker.live() ? TabletStyle.color(marker.tone()) : TabletStyle.TEXT_MUTED;
        int edge = selected ? 0xFFFFFFFF : 0xFF0A1630;
        if (marker.kind() == MapData.Kind.DINOSAUR) {
            // A disc, or only its rim if this is where it was last seen.
            graphics.fill(x - 2, y - 4, x + 3, y + 5, edge);
            graphics.fill(x - 4, y - 2, x + 5, y + 3, edge);
            graphics.fill(x - 3, y - 3, x + 4, y + 4, edge);
            graphics.fill(x - 2, y - 3, x + 3, y + 4, color);
            graphics.fill(x - 3, y - 2, x + 4, y + 3, color);
            if (!marker.live()) {
                graphics.fill(x - 1, y - 1, x + 2, y + 2, 0xFF0A1630);
            }
        } else if (marker.kind() == MapData.Kind.VEHICLE) {
            // A small car seen from above.
            graphics.fill(x - 3, y - 4, x + 4, y + 5, edge);
            graphics.fill(x - 2, y - 3, x + 3, y + 4, color);
            graphics.fill(x - 1, y - 1, x + 2, y, edge);
        } else {
            // A small diamond.
            for (int i = -3; i <= 3; i++) {
                int half = 3 - Math.abs(i);
                graphics.fill(x - half, y + i, x + half + 1, y + i + 1, edge);
            }
            for (int i = -2; i <= 2; i++) {
                int half = 2 - Math.abs(i);
                graphics.fill(x - half, y + i, x + half + 1, y + i + 1, color);
            }
        }
    }

    /** An arrow in the direction the player looks. */
    private static void you(GuiGraphics graphics, double x, double y, float yaw) {
        graphics.pose().pushPose();
        graphics.pose().translate(x, y, 0);
        graphics.pose().mulPose(Axis.ZP.rotationDegrees(yaw + 180));
        for (int i = 0; i < 6; i++) {
            graphics.fill(-i / 2 - 1, i - 4, i / 2 + 2, i - 3, 0xFF0A1630);
        }
        for (int i = 0; i < 5; i++) {
            graphics.fill(-i / 2, i - 3, i / 2 + 1, i - 2, 0xFFFFFFFF);
        }
        graphics.pose().popPose();
    }

    private void label(GuiGraphics graphics, Font font, MapData.Marker marker) {
        Component name = Component.literal(marker.name());
        Rect a = projection.area();
        int wide = Math.min(font.width(name), 110) + 6;
        int x = Mth.clamp((int) projection.screenX(marker.x() + 0.5) - wide / 2, a.x() + 1, Math.max(a.x() + 1, a.right() - wide - 1));
        int y = (int) projection.screenY(marker.z() + 0.5) - 18;
        if (y < a.y() + 1) {
            y += 25;
        }
        graphics.fill(x, y, x + wide, y + 11, 0xE00A1630);
        graphics.fill(x, y + 11, x + wide, y + 12, TabletStyle.color(marker.tone()));
        TabletStyle.text(graphics, font, name, x + 3, y + 2, wide - 5, TabletStyle.TEXT_BRIGHT);
    }

    // --- The picture ---

    private void paint() {
        List<Boundary> areas = data == null ? null : data.areas();
        Painted wanted = new Painted(projection, level, TerrainMap.version(), areas, trail);
        if (Objects.equals(wanted, painted)) {
            return;
        }
        painted = wanted;
        int width = projection.area().width();
        int height = projection.area().height();
        if (picture == null || picture.getPixels() == null || picture.getPixels().getWidth() != width || picture.getPixels().getHeight() != height) {
            // Registering a new one also closes the old one.
            picture = new DynamicTexture(width, height, false);
            Minecraft.getInstance().getTextureManager().register(id, picture);
        }
        NativeImage image = picture.getPixels();
        ground(image, width, height);
        if (areas != null) {
            areas.forEach(area -> border(image, area));
        }
        for (int i = 1; i < trail.size(); i++) {
            FacilityPos a = trail.get(i - 1);
            FacilityPos b = trail.get(i);
            // A step to another dimension or a far jump is no path.
            if (a.distanceSquared(b) < 64 * 64) {
                line(image, a.x(), a.z(), b.x(), b.z(), TRAIL, 0.35F + 0.65F * i / trail.size());
            }
        }
        picture.upload();
    }

    private void ground(NativeImage image, int width, int height) {
        boolean here = isHere();
        int tileX = Integer.MIN_VALUE;
        int tileZ = 0;
        int[] tile = null;
        double left = projection.worldX(projection.area().x() + 0.5);
        double top = projection.worldZ(projection.area().y() + 0.5);
        for (int py = 0; py < height; py++) {
            int z = Mth.floor(top + py * projection.blocksPerPixel());
            for (int px = 0; px < width; px++) {
                int x = Mth.floor(left + px * projection.blocksPerPixel());
                if (x >> 4 != tileX || z >> 4 != tileZ) {
                    tileX = x >> 4;
                    tileZ = z >> 4;
                    tile = here ? TerrainMap.tile(tileX, tileZ, level) : null;
                }
                int color = tile == null ? 0 : tile[(z & 15) * 16 + (x & 15)];
                if (color == 0) {
                    boolean line = (px + py) % 12 == 0;
                    image.setPixelRGBA(px, py, swap(tint == TabletStyle.SCREEN ? line ? UNKNOWN_LINE : UNKNOWN : line ? tint + 0x0A0C0E : tint));
                } else {
                    // A little of the tablet's blue over everything, so markers and words stand out.
                    image.setPixelRGBA(px, py, mix(color, swap(tint), 0.42F));
                }
            }
        }
    }

    private void border(NativeImage image, Boundary area) {
        int color = swap(TabletStyle.color(area.tone()));
        double left = projection.screenX(area.minX()) - projection.area().x();
        double right = projection.screenX(area.maxX() + 1) - projection.area().x();
        double top = projection.screenY(area.minZ()) - projection.area().y();
        double bottom = projection.screenY(area.maxZ() + 1) - projection.area().y();
        double rx = (right - left) / 2;
        double ry = (bottom - top) / 2;
        for (int y = Math.max(0, (int) top); y < Math.min(image.getHeight(), bottom); y++) {
            for (int x = Math.max(0, (int) left); x < Math.min(image.getWidth(), right); x++) {
                double inside; // In pixels from the border.
                if (area.round()) {
                    double dx = (x + 0.5 - left - rx) / rx;
                    double dy = (y + 0.5 - top - ry) / ry;
                    inside = (1 - Math.sqrt(dx * dx + dy * dy)) * Math.min(rx, ry);
                } else {
                    inside = Math.min(Math.min(x + 1 - left, right - x), Math.min(y + 1 - top, bottom - y));
                }
                if (inside >= 0) {
                    image.setPixelRGBA(x, y, mix(image.getPixelRGBA(x, y), color, inside < 1.6 ? 0.9F : 0.13F));
                }
            }
        }
    }

    private void line(NativeImage image, double x1, double z1, double x2, double z2, int color, float strength) {
        double ax = projection.screenX(x1) - projection.area().x();
        double ay = projection.screenY(z1) - projection.area().y();
        double bx = projection.screenX(x2) - projection.area().x();
        double by = projection.screenY(z2) - projection.area().y();
        int steps = Math.max(1, (int) Math.ceil(Math.max(Math.abs(bx - ax), Math.abs(by - ay))));
        for (int i = 0; i <= steps; i++) {
            int x = (int) Math.floor(Mth.lerp((double) i / steps, ax, bx));
            int y = (int) Math.floor(Mth.lerp((double) i / steps, ay, by));
            if (x >= 0 && y >= 0 && x < image.getWidth() && y < image.getHeight()) {
                image.setPixelRGBA(x, y, mix(image.getPixelRGBA(x, y), swap(color), strength));
            }
        }
    }

    /** Between red in front, as the screen has it, and blue in front, as pictures have it. */
    private static int swap(int color) {
        return color & 0xFF00FF00 | (color & 0xFF) << 16 | color >> 16 & 0xFF;
    }

    private static int mix(int a, int b, float t) {
        int part = (int) (t * 256);
        int even = ((a & 0xFF00FF) * (256 - part) + (b & 0xFF00FF) * part) >>> 8 & 0xFF00FF;
        int odd = ((a & 0xFF00) * (256 - part) + (b & 0xFF00) * part) >>> 8 & 0xFF00;
        return 0xFF000000 | even | odd;
    }

    /** Frees the picture. It is made again if the map is drawn once more. */
    public void close() {
        if (picture != null) {
            Minecraft.getInstance().getTextureManager().release(id);
            picture = null;
            painted = null;
        }
    }
}
