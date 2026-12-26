package com.silencedc.mantahcorp.sea;

import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SeaWallTest {
    @Test
    void knowsOnWhichSideSomebodyIs() {
        for (BlockPos end : new BlockPos[]{new BlockPos(10, 0, 0), new BlockPos(0, 0, -7), new BlockPos(-6, 0, 8)}) {
            SeaWall wall = new SeaWall(UUID.randomUUID(), "x", BlockPos.ZERO, end, false, false);
            Vec3 middle = Vec3.atBottomCenterOf(BlockPos.ZERO).lerp(Vec3.atBottomCenterOf(end), 0.25);
            assertEquals(0.25, wall.along(middle), 1e-9);
            assertEquals(0, wall.beside(middle), 1e-9);
            Vec3 off = middle.add(wall.normal().scale(3));
            assertEquals(3, wall.beside(off), 1e-9);
            assertEquals(-3, wall.beside(middle.subtract(wall.normal().scale(3))), 1e-9);
            assertEquals(0.25, wall.along(off), 1e-9);
            assertTrue(wall.length() > 6);
        }
    }
}
