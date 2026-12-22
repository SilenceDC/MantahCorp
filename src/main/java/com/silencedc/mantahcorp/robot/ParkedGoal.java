package com.silencedc.mantahcorp.robot;

import net.minecraft.world.entity.ai.goal.Goal;

import java.util.EnumSet;

/** The truck does nothing by itself while a person is at the wheel. */
final class ParkedGoal extends Goal {
    private final TransporterEntity transporter;

    ParkedGoal(TransporterEntity transporter) {
        this.transporter = transporter;
        setFlags(EnumSet.of(Flag.MOVE, Flag.JUMP, Flag.LOOK));
    }

    @Override
    public boolean canUse() {
        return transporter.getControllingPassenger() != null;
    }

    @Override
    public void start() {
        transporter.getNavigation().stop();
    }
}
