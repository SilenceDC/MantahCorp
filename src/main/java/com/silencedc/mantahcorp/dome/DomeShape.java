package com.silencedc.mantahcorp.dome;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;

import java.util.List;

/**
 * The geometry of a dome: half an ellipsoid of blocks. Coordinates count from the block in the middle of
 * its floor. Plain arithmetic, so tests can prove that every size is closed.
 */
public record DomeShape(int radius, int height) {
    public static final int MIN_RADIUS = 8;
    public static final int MAX_RADIUS = 128;
    public static final int MIN_HEIGHT = 6;
    public static final int MAX_HEIGHT = 128;
    /** Digging removes thousands of cubic meters, so underground domes are smaller. */
    public static final int MAX_DUG_RADIUS = 48;
    /** Room for the sky behind the glass of an underground dome. */
    public static final int GAP = 3;
    private static final int MIN_RADIUS_LARGE_ENTRANCE = 16;
    private static final int MIN_HEIGHT_LARGE_ENTRANCE = 12;
    private static final double RIB_SPACING = 13;
    private static final double MIN_RIB_SPACING = 4;

    /**
     * A tunnel with a door at each end. All of it lies outside the wall, so nothing of it stands in the
     * dome. The wall leans inward, so between it and the inner door there is a niche.
     *
     * @param half   blocks beside the middle one, so the opening is {@code 2 * half + 1} wide
     * @param mouth  where the niche begins, in blocks from the middle of the dome
     * @param from   where the inner door stands
     * @param to     where the outer door stands
     */
    public record Entrance(Direction direction, boolean gate, int half, int height, int mouth, int from, int to) {
        /** A place in the tunnel, counted from the middle of the dome. */
        public BlockPos at(int along, int across, int up) {
            Direction side = direction.getClockWise();
            return new BlockPos(direction.getStepX() * along + side.getStepX() * across, up, direction.getStepZ() * along + side.getStepZ() * across);
        }
    }

    public boolean fits(DomeEntrances entrances) {
        return entrances == DomeEntrances.PEOPLE || radius >= MIN_RADIUS_LARGE_ENTRANCE && height >= MIN_HEIGHT_LARGE_ENTRANCE;
    }

    public List<Entrance> entrances(DomeEntrances kind, Direction facing) {
        return switch (kind) {
            case PEOPLE -> List.of(entrance(facing, false));
            case LARGE -> List.of(entrance(facing, true));
            case BOTH -> List.of(entrance(facing, true), entrance(facing.getOpposite(), false));
        };
    }

    private Entrance entrance(Direction direction, boolean large) {
        int half = large ? 3 : 1;
        int tall = large ? 7 : 3;
        int chamber = large ? 13 : 6;
        double across = (half + 1.5) / radius;
        double up = (tall + 1.5) / height;
        int mouth = (int) (radius * Math.sqrt(Math.max(0, 1 - across * across - up * up))) - 1;
        return new Entrance(direction, large, half, tall, mouth, radius + 1, radius + 1 + chamber);
    }

    // --- Blocks ---

    /** Inside the dome or its glass, or in a dome that is this much larger. */
    public boolean contains(double x, double y, double z, double larger) {
        double r = radius + 0.5 + larger;
        double h = height + 0.5 + larger;
        return y >= 0 && (x * x + z * z) / (r * r) + y * y / (h * h) <= 1;
    }

    public boolean contains(int x, int y, int z) {
        return contains(x, y, z, 0);
    }

    /** The outermost blocks. The floor is not one of them. */
    public boolean isShell(int x, int y, int z) {
        return contains(x, y, z) && !(contains(x + 1, y, z) && contains(x - 1, y, z) && contains(x, y, z + 1) && contains(x, y, z - 1) && contains(x, y + 1, z));
    }

    /** Whether a block of the shell is a metal rib instead of glass. */
    public boolean isRib(int x, int y, int z) {
        double out = Math.sqrt(x * x + z * z);
        if (y == 0 || out <= 1.5) {
            return true;
        }
        if (isRing(y) && out > edge(y) - 1.1) {
            return true;
        }
        int ribs = 4;
        while (Math.PI * 2 * radius / (ribs * 2) >= RIB_SPACING * 0.7) {
            ribs *= 2;
        }
        // Ribs end on the way up, before they would run into each other.
        while (ribs > 4 && Math.PI * 2 * out / ribs < MIN_RIB_SPACING) {
            ribs /= 2;
        }
        double step = Math.PI * 2 / ribs;
        double angle = Math.atan2(z, x);
        double beside = Math.abs(angle - Math.round(angle / step) * step) * out;
        // A slanting line needs a little more width, or it falls apart into single blocks.
        return beside <= 0.5 * (Math.abs(Math.cos(angle)) + Math.abs(Math.sin(angle))) + 0.04;
    }

    private boolean isRing(int y) {
        int rings = Math.max(2, (int) Math.round((radius + height) * 0.78 / RIB_SPACING));
        for (int i = 1; i < rings; i++) {
            if (y == Math.round(height * Math.sin(Math.PI / 2 * i / rings))) {
                return true;
            }
        }
        return false;
    }

    /** How far the dome reaches at this height. */
    public double edge(double y) {
        double h = height + 0.5;
        return y >= h ? 0 : (radius + 0.5) * Math.sqrt(1 - Math.max(0, y) * Math.max(0, y) / (h * h));
    }

    /** The height of the ceiling at this distance from the middle. */
    public double ceiling(double out) {
        double r = radius + 0.5;
        return out >= r ? 0 : (height + 0.5) * Math.sqrt(1 - out * out / (r * r));
    }
}
