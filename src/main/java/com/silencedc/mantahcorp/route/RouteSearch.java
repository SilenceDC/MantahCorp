package com.silencedc.mantahcorp.route;

import com.silencedc.mantahcorp.route.Route.Ride;
import com.silencedc.mantahcorp.route.Route.Step;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Finds the way through a whole facility, block by block: corridors, stairs, doors and any number of elevators. Minecraft's
 * own search gives up after a few dozen blocks, and does not know elevators.
 *
 * <p>It searches from both ends at once, and always goes on at the end where it has seen less. Inside a building that is
 * very little, so it does not have to look at the whole island around it. When one end has seen everything there is, there is
 * no way. The work is spread over many ticks: call {@link #work} until {@link #state} is no longer SEARCHING.
 *
 * <p>A place is the corner of the body with the lowest x and z, like in Minecraft's own search.
 */
public final class RouteSearch {
    public enum State {
        SEARCHING, FOUND,
        /** Every way from one of the ends ends somewhere else. */
        NO_WAY,
        /** It ran into land that is not loaded, or it is too far. */
        UNKNOWN
    }

    private static final int STRAIGHT = 10;
    private static final int DIAGONAL = 14;
    private static final int STEP = 4;
    private static final int OUTDOORS = 5;
    /** Wading and swimming are slow. A bridge some way off is better, and so is a walk around a pond. */
    private static final int WET = 40;
    private static final int SWIMMING = 60;
    private static final int LAST_RESORT = 1000;
    /** Calling an elevator, getting on and off. A long walk is better than a ride too many. */
    private static final int BOARD = 100;
    private static final int[][] SIDES = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
    /** No single step costs more, so this many lists are enough for all costs that are open at a time. */
    private static final int BUCKETS = 4096;
    private static final long NOWHERE = Long.MIN_VALUE;
    /** Keys of elevators are negative: the floor in the low byte. */
    private static final int MOST_FLOORS = 256;

    private final Terrain terrain;
    private final List<Lift> lifts;
    private final int size;
    private final int tall;
    private final int limit;
    private final int reach;
    private final boolean swims;
    private final Vec3 from;
    private final Vec3 to;
    private final Map<Long, byte[]> sections = new HashMap<>();
    private long lastSection = NOWHERE;
    private byte[] lastKinds;
    private Side start;
    private Side goal;
    private boolean sawUnknown;
    private State state = State.SEARCHING;
    private Route route;

    /** One of the two ends, and everything that has been seen from there. */
    private static final class Side {
        final LongTable seen = new LongTable();
        final long[][] buckets = new long[BUCKETS][];
        final int[] filled = new int[BUCKETS];
        int cost;
        int open;
        int settled;
        long[] waiting = new long[16];
        int parked;

        void offer(long place, int cost, long from) {
            int known = seen.find(place);
            if (known >= 0 && seen.costs[known] <= cost) {
                return;
            }
            seen.put(place, cost, from);
            int bucket = cost % BUCKETS;
            if (buckets[bucket] == null) {
                buckets[bucket] = new long[16];
            } else if (filled[bucket] == buckets[bucket].length) {
                buckets[bucket] = Arrays.copyOf(buckets[bucket], filled[bucket] * 2);
            }
            buckets[bucket][filled[bucket]++] = place;
            open++;
        }

        /** Its surroundings are being loaded. */
        void park(long place) {
            if (parked == waiting.length) {
                waiting = Arrays.copyOf(waiting, parked * 2);
            }
            waiting[parked++] = place;
        }

        void unpark() {
            for (int i = 0; i < parked; i++) {
                int known = seen.find(waiting[i]);
                // The search may have gone on meanwhile. Coming back late costs a little detour at worst.
                seen.costs[known] = Math.max(seen.costs[known], cost);
                int bucket = seen.costs[known] % BUCKETS;
                if (buckets[bucket] == null) {
                    buckets[bucket] = new long[16];
                } else if (filled[bucket] == buckets[bucket].length) {
                    buckets[bucket] = Arrays.copyOf(buckets[bucket], filled[bucket] * 2);
                }
                buckets[bucket][filled[bucket]++] = waiting[i];
                open++;
            }
            parked = 0;
        }
    }

    /**
     * @param size  how many blocks wide the body is
     * @param tall  how many blocks high
     * @param limit how many places to look at before it gives up
     * @param reach how far beside the goal is close enough. More than 0 also allows lower ground there
     */
    public RouteSearch(Terrain terrain, List<Lift> lifts, Vec3 from, Vec3 to, int size, int tall, int limit, int reach) {
        this(terrain, lifts, from, to, size, tall, limit, reach, true);
    }

    /** @param swims whether it may cross deep water. If not, it only gets out of it */
    public RouteSearch(Terrain terrain, List<Lift> lifts, Vec3 from, Vec3 to, int size, int tall, int limit, int reach, boolean swims) {
        this.swims = swims;
        this.terrain = terrain;
        this.lifts = lifts;
        this.size = size;
        this.tall = tall;
        this.limit = limit;
        this.reach = reach;
        this.from = from;
        this.to = to;
    }

    public State state() {
        return state;
    }

    /** Only once it is FOUND. */
    public Route route() {
        return route;
    }

    public int looked() {
        return (start == null ? 0 : start.settled) + (goal == null ? 0 : goal.settled);
    }

    // --- Both ends ---

    /** Places right at one of the ends. Bodies are never exactly in the middle of a block. */
    private Side open(Vec3 at, int reach) {
        Side side = new Side();
        int x = (int) Math.floor(at.x - (size - 1) / 2.0);
        int y = (int) Math.floor(at.y + 0.1);
        int z = (int) Math.floor(at.z - (size - 1) / 2.0);
        for (Lift lift : lifts) {
            if (lift.touches((int) Math.floor(at.x), (int) Math.floor(at.z), 1)) {
                for (int f = 0; f < lift.floors().length; f++) {
                    if (Math.abs(lift.floors()[f] - y) <= 1) {
                        side.offer(key(lift, f), 0, NOWHERE);
                    }
                }
            }
        }
        if (reach > 0) {
            for (int dx = -reach; dx <= reach; dx++) {
                for (int dz = -reach; dz <= reach; dz++) {
                    for (int up = 2; up >= -9 && dx * dx + dz * dz <= reach * reach; up--) {
                        if (isPlace(x + dx, y + up, z + dz)) {
                            side.offer(key(x + dx, y + up, z + dz), (int) (Math.sqrt(dx * dx + dz * dz) * 2 * STRAIGHT), NOWHERE);
                            break;
                        }
                    }
                }
            }
        }
        for (int out = 0; out <= 2 && side.open == 0; out++) {
            // Whoever is under water starts at the surface.
            for (int up : kind(x, y + 1, z) == Terrain.WATER ? new int[]{1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 0, -1} : new int[]{0, 1, -1, 2, -2, -3}) {
                for (int dx = -out; dx <= out; dx++) {
                    for (int dz = -out; dz <= out; dz++) {
                        if (Math.max(Math.abs(dx), Math.abs(dz)) == out && isPlace(x + dx, y + up, z + dz)) {
                            side.offer(key(x + dx, y + up, z + dz), (Math.abs(dx) + Math.abs(dz)) * STRAIGHT, NOWHERE);
                        }
                    }
                }
                if (side.open > 0) {
                    break;
                }
            }
        }
        return side;
    }

    private boolean isReady(Vec3 at) {
        int x = (int) Math.floor(at.x);
        int z = (int) Math.floor(at.z);
        int around = size + 2 + reach;
        return terrain.isReady(x - around, z - around) & terrain.isReady(x + around, z - around) & terrain.isReady(x - around, z + around)
                & terrain.isReady(x + around, z + around) & terrain.isReady(x, z);
    }

    /** Looks at this many places. */
    public void work(int places) {
        if (start == null || goal == null) {
            if (!isReady(from) || !isReady(to)) {
                return;
            }
            start = open(from, 0);
            goal = open(to, reach);
        }
        start.unpark();
        goal.unpark();
        for (int i = 0; i < places && state == State.SEARCHING; i++) {
            if (start.open == 0 && start.parked > 0 || goal.open == 0 && goal.parked > 0) {
                if (start.open == 0 && goal.open == 0) {
                    return;
                }
                expand(start.open > 0 ? start : goal, start.open > 0 ? goal : start);
            } else if (start.open == 0 || goal.open == 0) {
                state = sawUnknown ? State.UNKNOWN : State.NO_WAY;
            } else if (looked() >= limit) {
                state = State.UNKNOWN;
            } else {
                Side side = start.settled <= goal.settled ? start : goal;
                expand(side, side == start ? goal : start);
            }
        }
    }

    private void expand(Side side, Side other) {
        while (side.filled[side.cost % BUCKETS] == 0) {
            side.cost++;
        }
        int bucket = side.cost % BUCKETS;
        long place = side.buckets[bucket][--side.filled[bucket]];
        side.open--;
        int known = side.seen.find(place);
        if (side.seen.costs[known] != side.cost || side.seen.done[known]) {
            return; // A shorter way was found in the meantime.
        }
        if (place >= 0 && !(terrain.isReady(x(place) - 1, z(place) - 1) & terrain.isReady(x(place) + size, z(place) + size)
                & terrain.isReady(x(place) - 1, z(place) + size) & terrain.isReady(x(place) + size, z(place) - 1))) {
            side.park(place);
            return;
        }
        side.seen.done[known] = true;
        side.settled++;
        int there = other.seen.find(place);
        if (there >= 0 && other.seen.done[there]) {
            state = State.FOUND;
            route = route(place);
            return;
        }
        if (place < 0) {
            leave(side, place);
        } else {
            walk(side, place);
        }
    }

    // --- Walking ---

    private void walk(Side side, long place) {
        int x = x(place);
        int y = y(place);
        int z = z(place);
        int extra = (terrain.isOutdoors(x + size / 2, y, z + size / 2) ? OUTDOORS : 0) + (kind(x, y, z) == Terrain.WATER ? WET : isAfloat(x, y, z) ? swims ? SWIMMING : LAST_RESORT : 0);
        boolean[] level = new boolean[4];
        for (int i = 0; i < 4; i++) {
            int nx = x + SIDES[i][0];
            int nz = z + SIDES[i][1];
            if (isPlace(nx, y, nz)) {
                level[i] = true;
                side.offer(key(nx, y, nz), side.cost + STRAIGHT + extra, place);
            } else if (isPlace(nx, y + 1, nz) && isFree(x, y + tall, z)) {
                side.offer(key(nx, y + 1, nz), side.cost + STRAIGHT + STEP + extra, place);
            } else if (isPlace(nx, y - 1, nz) && isFree(nx, y - 1 + tall, nz)) {
                side.offer(key(nx, y - 1, nz), side.cost + STRAIGHT + STEP + extra, place);
            }
        }
        for (int i = 0; i < 2; i++) {
            for (int j = 2; j < 4; j++) {
                int nx = x + SIDES[i][0];
                int nz = z + SIDES[j][1];
                if (level[i] && level[j] && isPlace(nx, y, nz)) {
                    side.offer(key(nx, y, nz), side.cost + DIAGONAL + extra, place);
                }
            }
        }
        for (Lift lift : lifts) {
            if (lift.touches(x - 1, z - 1, size + 2)) {
                for (int f = 0; f < lift.floors().length; f++) {
                    if (lift.floors()[f] == y && isBeside(lift, x, z)) {
                        side.offer(key(lift, f), side.cost + BOARD, place);
                    }
                }
            }
        }
    }

    /** Whether there is water instead of ground below. */
    private boolean isAfloat(int x, int y, int z) {
        for (int dx = 0; dx < size; dx++) {
            for (int dz = 0; dz < size; dz++) {
                if (kind(x + dx, y - 1, z + dz) == Terrain.WATER) {
                    return true;
                }
            }
        }
        return false;
    }

    /** Whether a body can stand here: free, on the ground, and not in a shaft. */
    private boolean isPlace(int x, int y, int z) {
        int ground = 0;
        int step = 0;
        for (int dx = 0; dx < size; dx++) {
            for (int dz = 0; dz < size; dz++) {
                for (int dy = 0; dy < tall; dy++) {
                    byte kind = kind(x + dx, y + dy, z + dz);
                    if (kind != Terrain.OPEN && kind != Terrain.WATER) {
                        return false;
                    }
                }
                if (kind(x + dx, y, z + dz) == Terrain.WATER && kind(x + dx, y + 1, z + dz) == Terrain.WATER) {
                    return false; // Nobody walks along the bottom of a lake.
                }
                byte below = kind(x + dx, y - 1, z + dz);
                if (below == Terrain.FLOOR || below == Terrain.WATER && kind(x + dx, y, z + dz) == Terrain.OPEN) {
                    ground++;
                } else if (kind(x + dx, y - 2, z + dz) == Terrain.FLOOR) {
                    step++;
                }
            }
        }
        // On a hillside somebody wide stands on the edge of a step, with the next one right below.
        if (ground * 2 < size * size && (ground < size || ground + step < size * size || !hasEdge(x, y, z))) {
            return false;
        }
        for (Lift lift : lifts) {
            if (lift.touches(x, z, size)) {
                return false;
            }
        }
        return true;
    }

    /** Whether one whole side of the body stands on the ground, and not only something narrow in the middle. */
    private boolean hasEdge(int x, int y, int z) {
        boolean west = true;
        boolean east = true;
        boolean north = true;
        boolean south = true;
        for (int i = 0; i < size; i++) {
            west &= kind(x, y - 1, z + i) == Terrain.FLOOR;
            east &= kind(x + size - 1, y - 1, z + i) == Terrain.FLOOR;
            north &= kind(x + i, y - 1, z) == Terrain.FLOOR;
            south &= kind(x + i, y - 1, z + size - 1) == Terrain.FLOOR;
        }
        return west || east || north || south;
    }

    /** One layer of the body. */
    private boolean isFree(int x, int y, int z) {
        for (int dx = 0; dx < size; dx++) {
            for (int dz = 0; dz < size; dz++) {
                byte kind = kind(x + dx, y, z + dz);
                if (kind != Terrain.OPEN && kind != Terrain.WATER) {
                    return false;
                }
            }
        }
        return true;
    }

    // --- Elevators ---

    /** Right at the edge of a shaft, with all of the body in front of it, and no wall of the car in between. */
    private boolean isBeside(Lift lift, int x, int z) {
        boolean alongX = x >= lift.minX() && x + size - 1 <= lift.maxX();
        boolean alongZ = z >= lift.minZ() && z + size - 1 <= lift.maxZ();
        int inX = x + size == lift.minX() ? lift.minX() : x == lift.maxX() + 1 ? lift.maxX() : Integer.MIN_VALUE;
        int inZ = z + size == lift.minZ() ? lift.minZ() : z == lift.maxZ() + 1 ? lift.maxZ() : Integer.MIN_VALUE;
        if (alongZ && inX != Integer.MIN_VALUE) {
            for (int i = 0; i < size; i++) {
                if (lift.walls().at(inX, z + i)) {
                    return false;
                }
            }
            return true;
        }
        if (alongX && inZ != Integer.MIN_VALUE) {
            for (int i = 0; i < size; i++) {
                if (lift.walls().at(x + i, inZ)) {
                    return false;
                }
            }
            return true;
        }
        return false;
    }

    private void leave(Side side, long place) {
        Lift lift = lift(place);
        int floor = floor(place);
        int y = lift.floors()[floor];
        for (int f = 0; f < lift.floors().length; f++) {
            if (f != floor) {
                side.offer(key(lift, f), side.cost + Math.min(1000, Math.abs(lift.floors()[f] - y) * STRAIGHT), place);
            }
        }
        for (int z = lift.minZ(); z + size - 1 <= lift.maxZ(); z++) {
            step(side, place, lift, lift.minX() - size, y, z);
            step(side, place, lift, lift.maxX() + 1, y, z);
        }
        for (int x = lift.minX(); x + size - 1 <= lift.maxX(); x++) {
            step(side, place, lift, x, y, lift.minZ() - size);
            step(side, place, lift, x, y, lift.maxZ() + 1);
        }
    }

    private void step(Side side, long place, Lift lift, int x, int y, int z) {
        if (isPlace(x, y, z) && isBeside(lift, x, z)) {
            // In the middle of the opening rather than along its edge.
            int off = Math.min(Math.abs(2 * x + size - 1 - lift.minX() - lift.maxX()), Math.abs(2 * z + size - 1 - lift.minZ() - lift.maxZ()));
            side.offer(key(x, y, z), side.cost + BOARD + off * STEP, place);
        }
    }

    // --- The result ---

    private Route route(long meeting) {
        List<Long> places = new ArrayList<>();
        for (long at = meeting; at != NOWHERE; at = start.seen.from[start.seen.find(at)]) {
            places.add(at);
        }
        Collections.reverse(places);
        for (long at = goal.seen.from[goal.seen.find(meeting)]; at != NOWHERE; at = goal.seen.from[goal.seen.find(at)]) {
            places.add(at);
        }
        List<Step> steps = new ArrayList<>();
        for (int i = 0; i < places.size(); i++) {
            long place = places.get(i);
            if (place >= 0) {
                steps.add(new Step(new Vec3(x(place) + size / 2.0, y(place), z(place) + size / 2.0), null));
                continue;
            }
            int last = i;
            while (last + 1 < places.size() && places.get(last + 1) < 0) {
                last++;
            }
            Lift lift = lift(place);
            Vec3 middle = new Vec3((lift.minX() + lift.maxX() + 1) / 2.0, lift.floors()[floor(place)], (lift.minZ() + lift.maxZ() + 1) / 2.0);
            Ride ride = last == i ? null : new Ride(lift.id(), lift.floors()[floor(place)], lift.floors()[floor(places.get(last))]);
            steps.add(new Step(middle, ride));
            if (ride != null && last == places.size() - 1) {
                steps.add(new Step(new Vec3(middle.x, ride.to(), middle.z), null)); // The goal is in the car.
            }
            i = last;
        }
        return new Route(List.copyOf(steps));
    }

    // --- Blocks ---

    private byte kind(int x, int y, int z) {
        long section = key(x >> 4, (y + 2048) >> 4, z >> 4);
        if (section != lastSection) {
            lastSection = section;
            lastKinds = sections.computeIfAbsent(section, k -> new byte[4096]);
        }
        int index = (y & 15) << 8 | (z & 15) << 4 | x & 15;
        byte kind = lastKinds[index];
        if (kind == Terrain.NEW) {
            kind = terrain.kind(x, y, z);
            lastKinds[index] = kind;
        }
        sawUnknown |= kind == Terrain.UNKNOWN;
        return kind;
    }

    // --- Keys ---

    private static long key(int x, int y, int z) {
        return (long) (x + (1 << 25)) << 37 & 0x7FFFFFE000000000L | (long) (z + (1 << 25) & 0x3FFFFFF) << 11 & 0x1FFFFFF800L | y + 512 & 0x7FF;
    }

    private static int x(long key) {
        return (int) (key >>> 37) - (1 << 25);
    }

    private static int z(long key) {
        return (int) (key >>> 11 & 0x3FFFFFF) - (1 << 25);
    }

    private static int y(long key) {
        return (int) (key & 0x7FF) - 512;
    }

    private long key(Lift lift, int floor) {
        return -1L - ((long) lifts.indexOf(lift) * MOST_FLOORS + floor);
    }

    private Lift lift(long key) {
        return lifts.get((int) ((-1L - key) / MOST_FLOORS));
    }

    private static int floor(long key) {
        return (int) ((-1L - key) % MOST_FLOORS);
    }

    /** A hash table without objects, because there can be a few hundred thousand places. */
    private static final class LongTable {
        long[] keys = new long[1024];
        int[] costs = new int[1024];
        long[] from = new long[1024];
        boolean[] done = new boolean[1024];
        private int count;

        LongTable() {
            Arrays.fill(keys, NOWHERE);
        }

        int find(long key) {
            int i = slot(key);
            return keys[i] == key ? i : -1;
        }

        private int slot(long key) {
            long h = key * 0x9E3779B97F4A7C15L;
            int mask = keys.length - 1;
            int i = (int) (h >>> 32) & mask;
            while (keys[i] != NOWHERE && keys[i] != key) {
                i = i + 1 & mask;
            }
            return i;
        }

        void put(long key, int cost, long origin) {
            if (count * 2 > keys.length) {
                grow();
            }
            int i = slot(key);
            if (keys[i] == NOWHERE) {
                keys[i] = key;
                count++;
            }
            costs[i] = cost;
            from[i] = origin;
        }

        private void grow() {
            long[] oldKeys = keys;
            int[] oldCosts = costs;
            long[] oldFrom = from;
            boolean[] oldDone = done;
            keys = new long[oldKeys.length * 2];
            costs = new int[keys.length];
            from = new long[keys.length];
            done = new boolean[keys.length];
            Arrays.fill(keys, NOWHERE);
            for (int i = 0; i < oldKeys.length; i++) {
                if (oldKeys[i] != NOWHERE) {
                    int j = slot(oldKeys[i]);
                    keys[j] = oldKeys[i];
                    costs[j] = oldCosts[i];
                    from[j] = oldFrom[i];
                    done[j] = oldDone[i];
                }
            }
        }
    }
}
