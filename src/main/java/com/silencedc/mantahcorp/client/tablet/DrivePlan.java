package com.silencedc.mantahcorp.client.tablet;

import com.mojang.math.Axis;
import com.silencedc.mantahcorp.client.tracking.MapProjection;
import com.silencedc.mantahcorp.network.VehiclePayloads.DriveTo;
import com.silencedc.mantahcorp.vehicle.Column;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Where a car or a convoy shall go, while somebody still thinks about it. */
public final class DrivePlan {
    private static final String[] NAMES = {"s", "sw", "w", "nw", "n", "ne", "e", "se"};
    private static final double CAR_LENGTH = 5.5;
    private static final double CAR_WIDTH = 2.4;

    /** Null for the convoy. */
    @Nullable
    private final UUID vehicle;
    private final int cars;
    private boolean placed;
    private int x;
    private Optional<Integer> y = Optional.empty();
    private int z;
    /** In steps of 45 degrees like Minecraft counts them, from the south to the west. Less than 0 if it does not matter. */
    int heading = -1;
    boolean abreast;

    DrivePlan(UUID vehicle) {
        this.vehicle = vehicle;
        this.cars = 1;
    }

    /** @param cars how many there are in the convoy */
    public DrivePlan(int cars) {
        this.vehicle = null;
        this.cars = Math.max(1, cars);
    }

    boolean isConvoy() {
        return vehicle == null;
    }

    boolean isPlaced() {
        return placed;
    }

    void place(int x, Optional<Integer> y, int z) {
        this.x = x;
        this.y = y;
        this.z = z;
        placed = true;
    }

    /** The next direction, clockwise, and after all of them none. */
    void turn() {
        heading = heading == 7 ? -1 : heading + 1;
    }

    void lookAt(double toX, double toZ) {
        double yaw = Mth.atan2(toZ - z - 0.5, toX - x - 0.5) * Mth.RAD_TO_DEG - 90;
        heading = Math.floorMod((int) Math.round(yaw / 45), 8);
    }

    Component headingText() {
        return heading < 0 ? Component.translatable("tablet.mantahcorp.map.heading_any")
                : Component.translatable("tablet.mantahcorp.map.heading", Component.translatable("tablet.mantahcorp.map.heading_" + NAMES[heading]));
    }

    DriveTo order() {
        return new DriveTo(Optional.ofNullable(vehicle), x, y, z, heading < 0 ? -1 : heading * 45, abreast);
    }

    /** The spots where they will stand, as far as that is clear already, and an arrow. */
    void render(GuiGraphics graphics, MapProjection map) {
        if (!placed) {
            return;
        }
        var area = map.area();
        graphics.enableScissor(area.x(), area.y(), area.right(), area.bottom());
        float yaw = Math.max(0, heading) * 45;
        Vec3 goal = new Vec3(x + 0.5, 0, z + 0.5);
        if (heading >= 0) {
            List<Vec3> spots = Column.parking(goal, yaw, Collections.nCopies(cars, new Column.Member(CAR_LENGTH, false)), 0, abreast);
            int length = Math.max(3, (int) Math.round(CAR_LENGTH / map.blocksPerPixel() / 2));
            int width = Math.max(1, (int) Math.round(CAR_WIDTH / map.blocksPerPixel() / 2));
            for (Vec3 spot : spots) {
                graphics.pose().pushPose();
                graphics.pose().translate(map.screenX(spot.x), map.screenY(spot.z), 0);
                graphics.pose().mulPose(Axis.ZP.rotationDegrees(yaw + 180));
                graphics.fill(-width - 1, -length - 1, width + 1, length + 1, 0xFF0A1630);
                graphics.fill(-width, -length, width, length, 0xFF4FE3FF);
                graphics.fill(-width, -length / 2, width, -length / 2 + 1, 0xFF0A1630);
                graphics.pose().popPose();
            }
            graphics.pose().pushPose();
            graphics.pose().translate(map.screenX(goal.x), map.screenY(goal.z), 0);
            graphics.pose().mulPose(Axis.ZP.rotationDegrees(yaw + 180));
            int tip = -length - 14;
            graphics.fill(-1, tip + 4, 1, -length - 2, 0xFFFFB820);
            for (int i = 0; i < 5; i++) {
                graphics.fill(-i, tip + i, i + 1, tip + i + 1, 0xFFFFB820);
            }
            graphics.pose().popPose();
        } else {
            // A flag.
            int sx = (int) Math.round(map.screenX(goal.x));
            int sy = (int) Math.round(map.screenY(goal.z));
            graphics.fill(sx - 1, sy - 13, sx + 2, sy + 2, 0xFF0A1630);
            graphics.fill(sx, sy - 12, sx + 1, sy + 1, 0xFFFFFFFF);
            graphics.fill(sx + 1, sy - 13, sx + 10, sy - 5, 0xFF0A1630);
            graphics.fill(sx + 1, sy - 12, sx + 9, sy - 6, 0xFF4FE3FF);
        }
        graphics.disableScissor();
    }
}
