package com.silencedc.mantahcorp.client.tracking;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ChunkPos;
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
    private static final int PER_TICK = 24;
    private static final int REFRESH = 200;
    private static final int MOST = 8192;

    private record Tile(int[] colors, long readAt) {}

    private static final Map<Long, Tile> TILES = new LinkedHashMap<>();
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

    static void tick() {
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
        // Ring by ring, so the surroundings appear first.
        for (int ring = 0; ring <= reach && read < PER_TICK; ring++) {
            for (int x = -ring; x <= ring && read < PER_TICK; x++) {
                for (int z = -ring; z <= ring && read < PER_TICK; z += Math.abs(x) == ring || ring == 0 ? 1 : 2 * ring) {
                    long key = ChunkPos.asLong(middle.x + x, middle.z + z);
                    Tile old = TILES.get(key);
                    if (old != null && now - old.readAt < REFRESH && now >= old.readAt) {
                        continue;
                    }
                    LevelChunk chunk = level.getChunkSource().getChunkNow(middle.x + x, middle.z + z);
                    if (chunk != null && !chunk.isEmpty()) {
                        TILES.remove(key); // So the ones not seen for longest are at the front.
                        TILES.put(key, new Tile(read(level, chunk), now));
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
    static int[] tile(int chunkX, int chunkZ) {
        Tile tile = TILES.get(ChunkPos.asLong(chunkX, chunkZ));
        return tile == null ? null : tile.colors;
    }

    private TerrainMap() {}
}
