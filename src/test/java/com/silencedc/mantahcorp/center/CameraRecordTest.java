package com.silencedc.mantahcorp.center;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CameraRecordTest {
    private static CameraRecord on(Direction mount) {
        return new CameraRecord(UUID.randomUUID(), "Test", "minecraft:overworld", new BlockPos(0, 10, 0), mount, (int) mount.toYRot(), 0, 24, CameraRecord.Alert.ALL);
    }

    @Test
    void neverTurnsIntoItsWall() {
        for (Direction wall : Direction.Plane.HORIZONTAL) {
            for (int yaw = -720; yaw <= 720; yaw += 7) {
                CameraRecord camera = on(wall).turned(yaw, 200);
                assertTrue(camera.yaw() >= -180 && camera.yaw() < 180);
                assertEquals(85, camera.pitch());
                Vec3 ahead = Vec3.directionFromRotation(0, camera.yaw());
                assertTrue(ahead.x * wall.getStepX() + ahead.z * wall.getStepZ() > 0.17, wall + " " + yaw);
            }
        }
        assertEquals(-170, on(Direction.DOWN).turned(190, 0).yaw());
    }

    @Test
    void seesWhatIsInFrontAndInRange() {
        CameraRecord camera = on(Direction.SOUTH);
        Vec3 eye = camera.eye();
        assertTrue(camera.covers(eye.add(0, 0, 10)));
        assertTrue(camera.covers(eye.add(9.5, 0, 10)));
        assertFalse(camera.covers(eye.add(10.5, 0, 10)));
        assertTrue(camera.covers(eye.add(0, -5, 10)));
        assertFalse(camera.covers(eye.add(0, -6, 10)));
        assertFalse(camera.covers(eye.add(0, 0, -10)));
        assertFalse(camera.covers(eye.add(0, 0, 25)));
        assertTrue(camera.turned(0, 60).covers(eye.add(0, -9, 5)));
        // The right of the picture is the right of somebody who looks that way, which is west here.
        assertTrue(camera.right().x < -0.99);
    }

    @Test
    void picturesFitIntoOneBytePerDot() {
        for (int color = 1; color < 62; color++) {
            for (int light = 0; light < 3; light++) {
                assertFalse(FeedPicture.isDinosaur((byte) FeedPicture.block(color, light)));
            }
        }
        for (int light = 0; light < 3; light++) {
            assertTrue(FeedPicture.isDinosaur((byte) FeedPicture.creature(FeedPicture.DINOSAUR, light)));
            assertFalse(FeedPicture.isDinosaur((byte) FeedPicture.creature(FeedPicture.UNIT, light)));
            assertFalse(FeedPicture.isDinosaur((byte) FeedPicture.creature(FeedPicture.PERSON, light)));
        }
        assertFalse(FeedPicture.isDinosaur((byte) FeedPicture.SKY));
    }
}
