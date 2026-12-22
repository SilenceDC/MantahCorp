package com.silencedc.mantahcorp.robot;

import com.silencedc.mantahcorp.security.UnitType;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

/** The normal B.R.A.D.: a quadruped that patrols, tracks and reports. */
public class BradEntity extends SecurityRobot {
    /** Printed by tools/models/brad.py; see {@link SecurityRobot#walkPace}. */
    public static final double WALK_PACE = 0.0792;
    public static final double RUN_PACE = 0.2431;

    public BradEntity(EntityType<? extends BradEntity> type, Level level) {
        super(type, level);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return createRobotAttributes(WALK_PACE).add(Attributes.MAX_HEALTH, 40).add(Attributes.ARMOR, 10);
    }

    @Override
    public UnitType unitType() {
        return UnitType.BRAD;
    }

    @Override
    protected double walkPace() {
        return WALK_PACE;
    }

    @Override
    protected double runPace() {
        return RUN_PACE;
    }

    @Override
    protected void playStepSound(BlockPos pos, BlockState state) {
        playSound(SoundEvents.IRON_GOLEM_STEP, 0.15F, 1.6F);
    }
}
