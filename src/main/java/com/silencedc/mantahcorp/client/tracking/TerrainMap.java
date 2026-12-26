package com.silencedc.mantahcorp.client.tracking;

import com.silencedc.mantahcorp.MantahCorp;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.material.MapColor;
import org.jetbrains.annotations.Nullable;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * The ground from above, as far as this client has seen it while a map was open. Chunks are read a few at a
 * time, and only then, so a closed tablet costs nothing. Nothing is asked from the server.
 */
final class TerrainMap {
    /** The world from above. Any other level is the height of a floor. */
    static final int SURFACE = Integer.MAX_VALUE;
    /** No floor there. */
    static final int NONE = Integer.MIN_VALUE;
    private static final int ROCK = 0xFF2A211B;
    private static final int WALL = 0xFF9A8672;
    private static final int SHAFT = 0xFF120D0A;
    /** So far above and below a level its floors look like those on it. Farther away they are darker. */
    private static final int ABOVE = 3;
    private static final int BELOW = 2;
    private static final int FAR = 5;
    private static final int PER_TICK = 24;
    private static final int REFRESH = 200;
    private static final int MOST = 8192;

    private record Key(long chunk, int level) {}

    /** @param floors where one can stand in each column, or null for the surface */
    private record Tile(int[] colors, @Nullable int[] floors, long readAt) {}

    private static final Map<Key, Tile> TILES = new LinkedHashMap<>();
    @Nullable
    private static ClientLevel known;
    private static int version;

    /** Rises whenever there is something new to see. */
    static int version() {
        return version;
    }

    static void clear() {
        TILES.clear();
        known = null;
        version++;
    }

    /** @param at which level a map shows right now */
    static void tick(int at) {
        Minecraft minecraft = Minecraft.getInstance();
        ClientLevel level = minecraft.level;
        if (level == null || minecraft.player == null) {
            return;
        }
        if (level != known) {
            clear();
            known = level;
        }
        ChunkPos middle = minecraft.player.chunkPosition();
        int reach = minecraft.options.getEffectiveRenderDistance();
        long now = level.getGameTime();
        int read = 0;
        int most = at == SURFACE ? PER_TICK : PER_TICK / 4; // A level is more work.
        // Ring by ring, so the surroundings appear first.
        for (int ring = 0; ring <= reach && read < most; ring++) {
            for (int x = -ring; x <= ring && read < most; x++) {
                for (int z = -ring; z <= ring && read < most; z += Math.abs(x) == ring || ring == 0 ? 1 : 2 * ring) {
                    Key key = new Key(ChunkPos.asLong(middle.x + x, middle.z + z), at);
                    Tile old = TILES.get(key);
                    if (old != null && now - old.readAt < REFRESH && now >= old.readAt) {
                        continue;
                    }
                    LevelChunk chunk = level.getChunkSource().getChunkNow(middle.x + x, middle.z + z);
                    if (chunk != null && !chunk.isEmpty()) {
                        TILES.remove(key); // So the ones not seen for longest are at the front.
                        TILES.put(key, at == SURFACE ? new Tile(read(level, chunk), null, now) : readLevel(level, chunk, at, now));
                        read++;
                    }
                }
            }
        }
        if (read > 0) {
            version++;
            var oldest = TILES.keySet().iterator();
            while (TILES.size() > MOST) {
                oldest.next();
                oldest.remove();
            }
        }
    }

    private static int[] read(ClientLevel level, LevelChunk chunk) {
        int[] colors = new int[256];
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int x = 0; x < 16; x++) {
            int before = Integer.MIN_VALUE;
            for (int z = 0; z < 16; z++) {
                int wx = chunk.getPos().getMinBlockX() + x;
                int wz = chunk.getPos().getMinBlockZ() + z;
                int y = chunk.getHeight(Heightmap.Types.WORLD_SURFACE, x, z);
                MapColor color = MapColor.NONE;
                // Looks through the glass of domes.
                while (y >= level.getMinBuildHeight()) {
                    pos.set(wx, y, wz);
                    color = chunk.getBlockState(pos).getMapColor(level, pos);
                    if (color != MapColor.NONE) {
                        break;
                    }
                    y--;
                }
                MapColor.Brightness light = before == Integer.MIN_VALUE || before == y ? MapColor.Brightness.NORMAL
                        : y > before ? MapColor.Brightness.HIGH : MapColor.Brightness.LOW;
                colors[z * 16 + x] = color == MapColor.NONE ? 0 : color.calculateRGBColor(light);
                before = y;
            }
        }
        return colors;
    }

    /** The colors of one chunk, blue in front as pictures want it, or null if nobody has been there. */
    @Nullable
    static int[] tile(int chunkX, int chunkZ, int at) {
        Tile tile = TILES.get(new Key(ChunkPos.asLong(chunkX, chunkZ), at));
        return tile == null ? null : tile.colors;
    }

    /** The height of the floor a map shows there, or NONE for rock, shafts, the surface, and places nobody has seen. */
    static int floor(int x, int z, int at) {
        Tile tile = TILES.get(new Key(ChunkPos.asLong(x >> 4, z >> 4), at));
        return tile == null || tile.floors == null ? NONE : tile.floors[(z & 15) * 16 + (x & 15)];
    }

    /** A floor plan: what one can walk on at this height is bright, the walls around it are lined, and rock is dark. */
    private static Tile readLevel(ClientLevel level, LevelChunk chunk, int at, long now) {
        // One column more on every side, or walls would end between chunks.
        int[] around = new int[18 * 18];
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        int minX = chunk.getPos().getMinBlockX() - 1;
        int minZ = chunk.getPos().getMinBlockZ() - 1;
        for (int z = 0; z < 18; z++) {
            for (int x = 0; x < 18; x++) {
                around[z * 18 + x] = floor(level, pos, minX + x, minZ + z, at);
            }
        }
        int[] colors = new int[256];
        int[] floors = new int[256];
        for (int z = 0; z < 16; z++) {
            for (int x = 0; x < 16; x++) {
                int here = (z + 1) * 18 + x + 1;
                int i = z * 16 + x;
                int y = around[here];
                floors[i] = y == SOLID || y == OPEN ? NONE : y;
                if (y == SOLID) {
                    // Doors and machines of the facility stand out, everything else is only a wall.
                    BlockState block = level.getBlockState(pos.set(minX + 1 + x, at + 1, minZ + 1 + z));
                    MapColor color = block.getMapColor(level, pos);
                    boolean ours = BuiltInRegistries.BLOCK.getKey(block.getBlock()).getNamespace().equals(MantahCorp.MOD_ID) && color != MapColor.NONE;
                    boolean wall = around[here - 1] != SOLID || around[here + 1] != SOLID || around[here - 18] != SOLID || around[here + 18] != SOLID;
                    colors[i] = ours ? color.calculateRGBColor(MapColor.Brightness.HIGH) : wall ? WALL : ROCK;
                } else if (y == OPEN) {
                    colors[i] = SHAFT;
                } else {
                    pos.set(minX + 1 + x, y, minZ + 1 + z);
                    MapColor color = level.getBlockState(pos).getMapColor(level, pos); // A carpet, or water.
                    if (color == MapColor.NONE) {
                        pos.move(0, -1, 0);
                        color = level.getBlockState(pos).getMapColor(level, pos);
                    }
                    boolean on = y >= at - BELOW && y <= at + ABOVE;
                    colors[i] = (color == MapColor.NONE ? MapColor.METAL : color).calculateRGBColor(on ? MapColor.Brightness.HIGH : MapColor.Brightness.LOWEST);
                }
            }
        }
        return new Tile(colors, floors, now);
    }

    private static final int SOLID = NONE;
    private static final int OPEN = NONE + 1;

    /** The floor closest to a height with room for a person above, or SOLID, or OPEN if there is only air. */
    private static int floor(ClientLevel level, BlockPos.MutableBlockPos pos, int x, int z, int at) {
        int best = SOLID;
        boolean air = false;
        boolean head = isFree(level, pos.set(x, at + ABOVE + FAR + 1, z));
        boolean feet = isFree(level, pos.set(x, at + ABOVE + FAR, z));
        for (int y = at + ABOVE + FAR; y >= at - BELOW - FAR; y--) {
            boolean below = isFree(level, pos.set(x, y - 1, z));
            // The top of a hill is no floor for somebody who looks for corridors below it.
            boolean outside = y > at + ABOVE && level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z) <= y;
            if (feet && head && !below && !outside && (best == SOLID || far(y, at) < far(best, at))) {
                best = y;
            }
            air |= feet && y >= at && y <= at + 1;
            head = feet;
            feet = below;
        }
        return best == SOLID && air ? OPEN : best;
    }

    /** Floors on the level come before any others. */
    private static int far(int y, int at) {
        return y > at + ABOVE ? y - at - ABOVE + 10 : y < at - BELOW ? at - BELOW - y + 10 : Math.abs(y - at);
    }

    private static boolean isFree(ClientLevel level, BlockPos pos) {
        return level.getBlockState(pos).getCollisionShape(level, pos).isEmpty();
    }

    private TerrainMap() {}
}
