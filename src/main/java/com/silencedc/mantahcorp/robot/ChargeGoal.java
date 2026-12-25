package com.silencedc.mantahcorp.robot;

import com.silencedc.mantahcorp.lab.Project;
import com.silencedc.mantahcorp.security.UnitOrder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import java.util.EnumSet;

/** Claims a station, goes to it, settles on the pad, and charges. Also repairs damage while docked. */
final class ChargeGoal extends Goal {
    private static final int SEARCH_INTERVAL = 60;
    private static final int RETRY_AFTER_FAILURE = 400;
    private static final int REPAIR_INTERVAL = 40;
    private static final double TOUCHDOWN = 0.05;
    private static final double DESCENT = 0.05;
    private static final int WARNING_INTERVAL = 6000;
    /** With this much it leaves if somebody has another order for it. */
    private static final float ENOUGH = 0.35F;
    private static final int AT_LEAST = 100;

    private final SecurityRobot robot;
    private final Travel travel;
    private BlockPos station;
    private boolean docked;
    private int searchAt;
    private int charging;
    private int warnAgainAt;

    ChargeGoal(SecurityRobot robot) {
        this.robot = robot;
        this.travel = robot.newTravel();
        setFlags(EnumSet.of(Flag.MOVE, Flag.JUMP, Flag.LOOK));
    }

    private boolean wantsCharge(float until) {
        return robot.order() == UnitOrder.CHARGE || robot.batteryLevel() < until;
    }

    @Override
    public boolean canUse() {
        if (!wantsCharge(SecurityRobot.LOW_BATTERY) || robot.tickCount < searchAt) {
            return false;
        }
        searchAt = robot.tickCount + SEARCH_INTERVAL;
        station = robot.facility().flatMap(f -> f.stations().claim(robot)).orElse(null);
        if (station == null && robot.tickCount >= warnAgainAt) {
            warnAgainAt = robot.tickCount + WARNING_INTERVAL;
            robot.facility().ifPresent(f -> f.warnAbout(robot, "unit_no_station"));
        }
        return station != null;
    }

    @Override
    public boolean canContinueToUse() {
        return station != null && wantsCharge(robot.isWanted() ? ENOUGH : SecurityRobot.CHARGED);
    }

    @Override
    public void start() {
        travel.reset();
        docked = false;
        robot.beginCharging();
    }

    @Override
    public void stop() {
        travel.stop();
        if (docked) {
            robot.setStance(RobotStance.STANDING);
            showCharging(false);
        }
        docked = false;
        robot.facility().ifPresent(f -> f.stations().release(robot.unitId()));
        station = null;
    }

    @Override
    public boolean requiresUpdateEveryTick() {
        return true;
    }

    @Override
    public void tick() {
        if (station == null) {
            return; // Given up. Minecraft may tick a goal once more before it stops it.
        }
        Vec3 pad = Vec3.atBottomCenterOf(station).add(0, ChargingStationBlock.PAD_HEIGHT, 0);
        if (!docked) {
            switch (travel.tick(pad.add(0, robot.dockingHeight(), 0), robot.dockingHeight() > 0 ? 0.3 : 0.9, robot.position().distanceTo(pad) > 24)) {
                case ARRIVED -> dock();
                case BLOCKED -> {
                    searchAt = robot.tickCount + RETRY_AFTER_FAILURE;
                    robot.facility().ifPresent(f -> f.warnAbout(robot, "unit_blocked"));
                    station = null;
                }
                case MOVING -> { }
            }
            return;
        }
        BlockState state = robot.level().getBlockState(station);
        if (!(state.getBlock() instanceof ChargingStationBlock)) {
            station = null;
            return;
        }
        settle(pad, state.getValue(ChargingStationBlock.FACING));
        if (robot.stance() != RobotStance.CHARGING) {
            if (robot.position().distanceTo(pad) > TOUCHDOWN) {
                return;
            }
            connect();
        }
        if (!robot.facility().map(facility -> facility.power().isOn(robot.level(), station)).orElse(true)) {
            return; // It waits on the pad until the power is back.
        }
        boolean fast = robot.facility().filter(facility -> facility.laboratory().knows(Project.CHARGING)).isPresent();
        robot.setBattery(robot.batteryLevel() + (fast ? 2 : 1) * SecurityRobot.CHARGE_RATE);
        if (++charging >= AT_LEAST && robot.batteryLevel() >= 1) {
            robot.endCharging();
        }
        if (robot.tickCount % REPAIR_INTERVAL == 0) {
            robot.heal(1);
        }
    }

    private void dock() {
        BlockState state = robot.level().getBlockState(station);
        if (!(state.getBlock() instanceof ChargingStationBlock)) {
            // Removed by something that did not tell us, such as a world editor.
            robot.facility().ifPresent(f -> f.stations().remove(robot.level(), station));
            station = null;
            return;
        }
        docked = true;
        if (robot.dockingHeight() == 0) {
            connect();
        }
    }

    private void connect() {
        charging = 0;
        robot.setStance(RobotStance.CHARGING);
        showCharging(true);
        robot.facility().ifPresent(facility -> facility.archive().charged(robot.unitId()));
    }

    /** Glides onto the middle of the pad and lines up with it. */
    private void settle(Vec3 pad, Direction facing) {
        Vec3 here = robot.position();
        if (here.distanceToSqr(pad) > 0.0004) {
            Vec3 step = pad.subtract(here).scale(0.25);
            // A drone comes down slowly.
            Vec3 next = here.add(robot.dockingHeight() > 0 && step.length() > DESCENT ? step.normalize().scale(DESCENT) : step);
            robot.setPos(next.x, next.y, next.z);
        }
        robot.setDeltaMovement(0, 0, 0);
        float yaw = Mth.rotLerp(0.25F, robot.yBodyRot, facing.toYRot());
        robot.setYRot(yaw);
        robot.setYBodyRot(yaw);
        robot.setYHeadRot(yaw);
        robot.setXRot(0);
    }

    private void showCharging(boolean charging) {
        BlockState state = station == null ? null : robot.level().getBlockState(station);
        if (state != null && state.getBlock() instanceof ChargingStationBlock) {
            robot.level().setBlockAndUpdate(station, state.setValue(ChargingStationBlock.CHARGING, charging));
        }
    }
}
