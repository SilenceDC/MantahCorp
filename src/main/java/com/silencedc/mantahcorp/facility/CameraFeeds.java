package com.silencedc.mantahcorp.facility;

import com.silencedc.mantahcorp.center.CameraRecord;
import com.silencedc.mantahcorp.center.FeedPicture;
import com.silencedc.mantahcorp.network.CenterPayloads;
import com.silencedc.mantahcorp.registry.ModBlocks;
import com.silencedc.mantahcorp.robot.SecurityRobot;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Pictures from cameras. The server looks from the lens into the world, one line of sight for every dot, and
 * notes the color of the block or creature it meets. So a picture shows what is really there, also where no
 * player is near enough to load it. Only cameras that somebody watches are drawn, and all of them together
 * get a fixed amount of work per tick.
 */
final class CameraFeeds {
    /** Lines of sight per tick, for all cameras together. */
    private static final int BUDGET = 900;
    /** Whoever watches has to say so again within this time. */
    private static final int PATIENCE = 40;

    private static final class Feed {
        final Map<UUID, Long> watchers = new HashMap<>();
        @Nullable
        byte[] whole;
        byte[] dots = new byte[FeedPicture.WIDTH * FeedPicture.HEIGHT];
        int next;
        List<Shape> shapes = List.of();
        @Nullable
        CameraRecord drawn;
    }

    /** A creature as a camera sees it: a few boxes, because its outline alone would be a crate. */
    private record Shape(AABB box, int code) {}

    private final Facility facility;
    private final Map<UUID, Feed> feeds = new HashMap<>();

    CameraFeeds(Facility facility) {
        this.facility = facility;
    }

    void watch(UUID player, UUID camera, long now) {
        feeds.computeIfAbsent(camera, id -> new Feed()).watchers.put(player, now);
    }

    Optional<byte[]> picture(UUID camera) {
        return Optional.ofNullable(feeds.get(camera)).map(feed -> feed.whole);
    }

    int active() {
        return feeds.size();
    }

    void tick(long now) {
        if (feeds.isEmpty()) {
            return;
        }
        feeds.values().forEach(feed -> feed.watchers.values().removeIf(since -> now - since > PATIENCE));
        feeds.entrySet().removeIf(entry -> entry.getValue().watchers.isEmpty() || facility.data().camera(entry.getKey()) == null);
        if (feeds.isEmpty()) {
            return;
        }
        int share = Math.max(FeedPicture.WIDTH, BUDGET / feeds.size());
        for (Map.Entry<UUID, Feed> entry : feeds.entrySet()) {
            CameraRecord camera = facility.data().camera(entry.getKey());
            ServerLevel level = facility.levelOf(camera.dimension());
            if (level != null && level.isLoaded(camera.pos())) {
                draw(level, camera, entry.getValue(), share);
            }
        }
    }

    private void draw(ServerLevel level, CameraRecord camera, Feed feed, int share) {
        if (feed.next == 0 || !camera.equals(feed.drawn)) {
            feed.next = 0;
            feed.drawn = camera;
            feed.shapes = shapes(level, camera);
        }
        int end = Math.min(feed.dots.length, feed.next + share);
        Vec3 eye = camera.eye();
        Vec3 ahead = camera.forward();
        Vec3 right = camera.right().scale(Math.tan(Math.toRadians(CameraRecord.WIDE / 2)));
        Vec3 up = camera.right().cross(ahead).scale(Math.tan(Math.toRadians(CameraRecord.HIGH / 2)));
        Look look = new Look(level);
        for (int i = feed.next; i < end; i++) {
            double x = (i % FeedPicture.WIDTH + 0.5) / FeedPicture.WIDTH * 2 - 1;
            double y = 1 - (i / FeedPicture.WIDTH + 0.5) / FeedPicture.HEIGHT * 2;
            Vec3 way = ahead.add(right.scale(x)).add(up.scale(y)).normalize();
            feed.dots[i] = (byte) look.along(eye, way, camera.range(), feed.shapes);
        }
        feed.next = end;
        if (end == feed.dots.length) {
            feed.next = 0;
            feed.whole = feed.dots.clone();
            CenterPayloads.ShowFeed picture = new CenterPayloads.ShowFeed(camera.id(), feed.whole);
            for (UUID id : feed.watchers.keySet()) {
                ServerPlayer player = facility.server().getPlayerList().getPlayer(id);
                if (player != null) {
                    PacketDistributor.sendToPlayer(player, picture);
                }
            }
        }
    }

    private List<Shape> shapes(ServerLevel level, CameraRecord camera) {
        List<Shape> shapes = new ArrayList<>();
        for (Entity entity : level.getEntities((Entity) null, new AABB(camera.eye(), camera.eye()).inflate(camera.range()), entity -> !entity.isInvisible() && !entity.isSpectator())) {
            int code = facility.gateway().isDinosaur(entity) ? FeedPicture.DINOSAUR : entity instanceof SecurityRobot ? FeedPicture.UNIT
                    : entity instanceof Player ? FeedPicture.PERSON : FeedPicture.OTHER;
            shape(shapes, entity, code);
        }
        return shapes;
    }

    /** Legs, a body, and a head or a neck in front, in the direction it faces. */
    private static void shape(List<Shape> shapes, Entity entity, int code) {
        double w = entity.getBbWidth();
        double h = entity.getBbHeight();
        Vec3 at = entity.position();
        if (code == FeedPicture.OTHER || h < 0.5) {
            shapes.add(new Shape(entity.getBoundingBox(), code));
            return;
        }
        if (code == FeedPicture.PERSON) {
            shapes.add(new Shape(box(at, 0, h * 0.78, 0.42), code));
            shapes.add(new Shape(box(at, h * 0.78, h * 1.05, 0.44), code));
            return;
        }
        Vec3 front = Vec3.directionFromRotation(0, entity.getVisualRotationYInDegrees());
        Vec3 side = new Vec3(-front.z, 0, front.x);
        for (int leg = 0; leg < 4; leg++) {
            Vec3 foot = at.add(front.scale(w * (leg < 2 ? 0.28 : -0.28))).add(side.scale(w * (leg % 2 == 0 ? 0.24 : -0.24)));
            shapes.add(new Shape(box(foot, 0, h * 0.45, w * 0.18), code));
        }
        for (int part = -2; part <= 1; part++) {
            shapes.add(new Shape(box(at.add(front.scale(w * 0.3 * part)), h * (part == -2 ? 0.5 : 0.4), h * (part == -2 ? 0.68 : 0.82), w * (part == -2 ? 0.25 : 0.5)), code));
        }
        shapes.add(new Shape(box(at.add(front.scale(w * 0.62)), h * 0.62, h, w * 0.32), code));
    }

    private static AABB box(Vec3 at, double low, double high, double wide) {
        return new AABB(at.x - wide / 2, at.y + low, at.z - wide / 2, at.x + wide / 2, at.y + high, at.z + wide / 2);
    }

    /** One line of sight after the other. It remembers the last chunk, because neighbors usually share it. */
    private static final class Look {
        private final ServerLevel level;
        private final BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        @Nullable
        private LevelChunk chunk;
        private int chunkX = Integer.MIN_VALUE;
        private int chunkZ;

        Look(ServerLevel level) {
            this.level = level;
        }

        int along(Vec3 eye, Vec3 way, double range, List<Shape> shapes) {
            double creature = range;
            int code = 0;
            int face = 1;
            for (Shape shape : shapes) {
                double hit = enter(shape.box, eye, way);
                if (hit < creature) {
                    creature = hit;
                    code = shape.code;
                    face = lit(shape.box, eye.add(way.scale(hit)));
                }
            }
            // From block to block, always over the nearest border.
            int x = (int) Math.floor(eye.x);
            int y = (int) Math.floor(eye.y);
            int z = (int) Math.floor(eye.z);
            int stepX = way.x > 0 ? 1 : -1;
            int stepY = way.y > 0 ? 1 : -1;
            int stepZ = way.z > 0 ? 1 : -1;
            double perX = Math.abs(1 / way.x);
            double perY = Math.abs(1 / way.y);
            double perZ = Math.abs(1 / way.z);
            double nextX = (stepX > 0 ? x + 1 - eye.x : eye.x - x) * perX;
            double nextY = (stepY > 0 ? y + 1 - eye.y : eye.y - y) * perY;
            double nextZ = (stepZ > 0 ? z + 1 - eye.z : eye.z - z) * perZ;
            while (true) {
                double gone;
                Direction.Axis over;
                if (nextX < nextY && nextX < nextZ) {
                    gone = nextX;
                    nextX += perX;
                    x += stepX;
                    over = Direction.Axis.X;
                } else if (nextY < nextZ) {
                    gone = nextY;
                    nextY += perY;
                    y += stepY;
                    over = Direction.Axis.Y;
                } else {
                    gone = nextZ;
                    nextZ += perZ;
                    z += stepZ;
                    over = Direction.Axis.Z;
                }
                if (gone >= creature) {
                    return code == 0 ? way.y > 0 ? FeedPicture.SKY : FeedPicture.FAR : FeedPicture.creature(code, face);
                }
                if (y < level.getMinBuildHeight() || y >= level.getMaxBuildHeight()) {
                    if (code == 0) {
                        return way.y > 0 ? FeedPicture.SKY : FeedPicture.FAR;
                    }
                    continue;
                }
                BlockState state = at(x, y, z);
                if (state == null) {
                    return code == 0 ? FeedPicture.FAR : FeedPicture.creature(code, face); // Not loaded.
                }
                if (state.isAir() || state.is(ModBlocks.DOME_GLASS.get())) {
                    continue;
                }
                MapColor color = state.getMapColor(level, pos);
                if (color == MapColor.NONE) {
                    continue; // Glass.
                }
                // Plants and the like leave gaps.
                if (!state.canOcclude() && (x + y + z & 1) == 0 && state.getCollisionShape(level, pos).isEmpty() && state.getFluidState().isEmpty()) {
                    continue;
                }
                int light = over == Direction.Axis.Y ? stepY < 0 ? 2 : 0 : over == Direction.Axis.X ? 0 : 1;
                return FeedPicture.block(color.id, light);
            }
        }

        @Nullable
        private BlockState at(int x, int y, int z) {
            if (x >> 4 != chunkX || z >> 4 != chunkZ) {
                chunkX = x >> 4;
                chunkZ = z >> 4;
                chunk = level.getChunkSource().getChunkNow(chunkX, chunkZ);
            }
            pos.set(x, y, z);
            return chunk == null ? null : chunk.getBlockState(pos);
        }

        /** How far away a box begins, or endless. */
        private static double enter(AABB box, Vec3 eye, Vec3 way) {
            double x1 = (box.minX - eye.x) / way.x;
            double x2 = (box.maxX - eye.x) / way.x;
            double y1 = (box.minY - eye.y) / way.y;
            double y2 = (box.maxY - eye.y) / way.y;
            double z1 = (box.minZ - eye.z) / way.z;
            double z2 = (box.maxZ - eye.z) / way.z;
            double in = Math.max(Math.max(Math.min(x1, x2), Math.min(y1, y2)), Math.min(z1, z2));
            double out = Math.min(Math.min(Math.max(x1, x2), Math.max(y1, y2)), Math.max(z1, z2));
            return in <= out && in > 0 ? in : Double.MAX_VALUE;
        }

        /** Which side of a box was hit, as its brightness. */
        private static int lit(AABB box, Vec3 at) {
            return at.y > box.maxY - 1e-3 ? 2 : Math.min(at.x - box.minX, box.maxX - at.x) < 1e-3 ? 0 : 1;
        }
    }
}
