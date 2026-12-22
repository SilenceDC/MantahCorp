package com.silencedc.mantahcorp.client.dome;

import com.silencedc.mantahcorp.dome.Climate;
import com.silencedc.mantahcorp.dome.DomeRecord;
import com.silencedc.mantahcorp.dome.DomeShape;
import com.silencedc.mantahcorp.infrastructure.DoorBlockEntity;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

import java.util.Arrays;
import java.util.List;

/** One dome as this client shows it, with everything that moves gradually. */
final class DomeView {
    /** Ticks until a new climate has reached every panel. */
    private static final float CHANGE_TIME = 160;
    private static final float POWER_TIME = 30;
    private static final float CLOCK_SPEED = 0.04F;
    /** Thunder is worked out from the time, so every client sees the same bolt without being told. */
    private static final int STORM_WINDOW = 50;
    private static final float STRIKE_CHANCE = 0.3F;
    private static final int FLASH = 9;
    /** Blocks from a hidden door at which it gives itself away. */
    private static final double DOOR_NOTICED = 6;
    private static final float NOTICE_TIME = 15;

    private DomeRecord dome;
    private Climate before;
    private float change = 1;
    private float oldChange = 1;
    private float power;
    private float oldPower;
    /** Time of day, from 0 to 1. */
    private float clock = -1;
    private float oldClock;
    /** How clearly the seams around each hidden door show. */
    private final float[] noticed = new float[2];
    private final float[] wasNoticed = new float[2];
    private long strikeWindow;
    private long strikeAt = Long.MIN_VALUE / 2;
    private int strikes;

    DomeView(DomeRecord dome) {
        this.dome = dome;
        this.before = dome.climate();
    }

    DomeRecord dome() {
        return dome;
    }

    void update(DomeRecord now) {
        if (!now.climate().equals(dome.climate())) {
            // A change on top of a change starts from whichever sky most panels show.
            if (change > 0.5F) {
                before = dome.climate();
                change = 0;
                oldChange = 0;
            }
        }
        dome = now;
    }

    boolean isOn() {
        return dome.sky() && dome.stands();
    }

    /** The sky has been there all along. */
    void enter() {
        power = isOn() ? 1 : 0;
        oldPower = power;
        clock = -1;
        change = 1;
        oldChange = 1;
        Arrays.fill(noticed, 0);
        Arrays.fill(wasNoticed, 0);
    }

    /** Returns true if a bolt strikes this very tick. */
    boolean tick(ClientLevel level, Vec3 camera) {
        noticeDoors(camera);
        oldPower = power;
        oldChange = change;
        power = Mth.clamp(power + (isOn() ? 1 : -1) / POWER_TIME, 0, 1);
        change = Math.min(1, change + 1 / CHANGE_TIME);
        Climate climate = dome.climate();
        float goal = Math.floorMod(climate.worldClock() ? level.getDayTime() : climate.time(), Climate.DAY) / (float) Climate.DAY;
        if (clock < 0) {
            clock = goal;
        }
        oldClock = clock;
        float way = goal - clock;
        way -= Math.round(way); // The shorter way around the clock.
        clock += Math.abs(way) < 0.002F ? way : way * CLOCK_SPEED;
        return thunder(level.getGameTime());
    }

    /** Seams appear around a hidden door when one comes near, but it opens only when it is touched. */
    private void noticeDoors(Vec3 camera) {
        List<DomeShape.Entrance> tunnels = dome.tunnels();
        for (int i = 0; i < tunnels.size(); i++) {
            DomeShape.Entrance tunnel = tunnels.get(i);
            BlockPos door = dome.center().offset(tunnel.at(tunnel.from(), 0, 0));
            double near = door.getBottomCenter().subtract(camera).horizontalDistance() - tunnel.half();
            wasNoticed[i] = noticed[i];
            noticed[i] = Mth.clamp(noticed[i] + (near < DOOR_NOTICED ? 1 : -1) / NOTICE_TIME, 0, 1);
        }
    }

    float noticed(int tunnel, float partialTick) {
        return Mth.lerp(partialTick, wasNoticed[tunnel], noticed[tunnel]);
    }

    /** How far the leaves of the inner door are apart. The sky in front of them moves along. */
    float opened(ClientLevel level, int tunnel, float partialTick) {
        List<DomeShape.Entrance> tunnels = dome.tunnels();
        if (tunnel >= tunnels.size() || dome.supports()) {
            return 1;
        }
        DomeShape.Entrance e = tunnels.get(tunnel);
        BlockPos corner = dome.center().offset(BlockPos.min(e.at(e.from(), -e.half(), 0), e.at(e.from(), e.half(), 0)));
        // Without a door, for example because somebody took it out, the way is open.
        return level.getBlockEntity(corner) instanceof DoorBlockEntity door ? door.apart(partialTick) : 1;
    }

    private boolean thunder(long now) {
        long window = Math.floorDiv(now, STORM_WINDOW);
        if (window != strikeWindow) {
            strikeWindow = window;
            RandomSource random = RandomSource.create(dome.id().getLeastSignificantBits() ^ window * 341873128712L);
            if (look(1).storm() > 0.6F && random.nextFloat() < STRIKE_CHANCE) {
                strikeAt = window * STORM_WINDOW + random.nextInt(STORM_WINDOW - 10);
                strikes = random.nextInt(1000);
            }
        }
        return now == strikeAt;
    }

    /** Brightness of the lightning, from 0 to 1. It flickers once. */
    float flash(long now, float partialTick) {
        float age = now - strikeAt + partialTick;
        if (age < 0 || age > FLASH) {
            return 0;
        }
        float fade = 1 - age / FLASH;
        return age > 2.5F && age < 4 ? fade * 0.3F : fade;
    }

    int strike() {
        return strikes;
    }

    float power(float partialTick) {
        return Mth.lerp(partialTick, oldPower, power);
    }

    float change(float partialTick) {
        return Mth.lerp(partialTick, oldChange, change);
    }

    private float time(float partialTick) {
        float way = clock - oldClock;
        return oldClock + (way - Math.round(way)) * partialTick;
    }

    /** Where the sun stands. It rises in the east, like the real one. */
    Vector3f sun(float partialTick) {
        double angle = time(partialTick) * Math.PI * 2; // Minecraft counts from sunrise.
        return new Vector3f((float) Math.cos(angle), (float) Math.sin(angle), 0.28F).normalize();
    }

    Climate climateBefore() {
        return change < 1 ? before : dome.climate();
    }

    Look before(float partialTick) {
        return Look.of(climateBefore(), sun(partialTick).y);
    }

    Look after(float partialTick) {
        return Look.of(dome.climate(), sun(partialTick).y);
    }

    Look look(float partialTick) {
        float t = change(partialTick);
        return before(partialTick).mixedWith(after(partialTick), t * t * (3 - 2 * t));
    }

    /** Whether somebody looks at the dome from the inside. */
    boolean holds(ClientLevel level, Vec3 camera) {
        if (!dome.isIn(level)) {
            return false;
        }
        for (DomeShape.Entrance tunnel : dome.tunnels()) {
            Vec3 in = dome.inward(camera);
            double along = in.x * tunnel.direction().getStepX() + in.z * tunnel.direction().getStepZ();
            double across = in.x * tunnel.direction().getStepZ() - in.z * tunnel.direction().getStepX();
            if (along > tunnel.mouth() && along < tunnel.from() && Math.abs(across) < tunnel.half() + 0.5 && in.y >= 0 && in.y < tunnel.height()) {
                return true; // In the niche before the door.
            }
        }
        // Rooms below the floor are not part of the dome, but a valley in it is.
        double below = dome.dig() ? 2 : 24;
        return dome.contains(camera, 2) || dome.contains(camera, below) && level.canSeeSky(BlockPos.containing(camera));
    }
}
