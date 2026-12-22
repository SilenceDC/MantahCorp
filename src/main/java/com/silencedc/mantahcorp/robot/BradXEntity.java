package com.silencedc.mantahcorp.robot;

import com.silencedc.mantahcorp.facility.FacilityEvents;
import com.silencedc.mantahcorp.security.UnitType;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.animation.AnimationController;
import software.bernie.geckolib.animation.PlayState;
import software.bernie.geckolib.animation.RawAnimation;

/** The B.R.A.D.-X: a tall guard that protects people and drives escaped dinosaurs home. Runs on all fours. */
public class BradXEntity extends SecurityRobot {
    /** Printed by tools/models/brad_x.py; see {@link SecurityRobot#walkPace}. */
    public static final double WALK_PACE = 0.0740;
    public static final double RUN_PACE = 0.2431;

    private static final String ARMS = "arms";
    private static final String STRIKE = "strike";
    private static final int SEDATION = 1200;

    public BradXEntity(EntityType<? extends BradXEntity> type, Level level) {
        super(type, level);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return createRobotAttributes(WALK_PACE).add(Attributes.MAX_HEALTH, 80).add(Attributes.ARMOR, 14)
                .add(Attributes.ATTACK_DAMAGE, 9);
    }

    @Override
    protected void registerGoals() {
        super.registerGoals();
        goalSelector.addGoal(2, new ProtectGoal(this));
    }

    @Override
    protected Goal missionGoal() {
        return new EscortDinosaurGoal(this);
    }

    @Override
    public UnitType unitType() {
        return UnitType.BRAD_X;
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
        playSound(SoundEvents.IRON_GOLEM_STEP, 0.35F, 1.1F);
    }

    // --- Force ---

    void playStrike() {
        triggerAnim(ARMS, STRIKE);
    }

    /** Sedates a dinosaur, hits anything else. */
    void subdue(LivingEntity target) {
        if (FacilityEvents.GATEWAY.isDinosaur(target)) {
            FacilityEvents.GATEWAY.tranquilize(target, SEDATION);
            facility().ifPresent(facility -> facility.warnAbout(this, "sedated", target.getDisplayName().getString()));
        } else {
            doHurtTarget(target);
        }
    }

    /** True if the target is a dinosaur that is already harmless. */
    boolean isSubdued(LivingEntity target) {
        if (!FacilityEvents.GATEWAY.isDinosaur(target)) {
            return false;
        }
        var reading = FacilityEvents.GATEWAY.read(target);
        return reading.asleep() || reading.carcass();
    }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        super.registerControllers(controllers);
        controllers.add(new AnimationController<>(this, ARMS, 2, state -> PlayState.STOP)
                .triggerableAnim(STRIKE, RawAnimation.begin().thenPlay(STRIKE)));
    }
}
