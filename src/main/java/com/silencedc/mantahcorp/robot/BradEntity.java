package com.silencedc.mantahcorp.robot;

import com.silencedc.mantahcorp.security.UnitType;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.animation.AnimationController;
import software.bernie.geckolib.animation.PlayState;
import software.bernie.geckolib.animation.RawAnimation;
import software.bernie.geckolib.util.GeckoLibUtil;


/** The normal B.R.A.D.: a quadruped that patrols, tracks and reports. */
public class BradEntity extends SecurityRobot implements GeoEntity {
    /**
     * Ground speeds in blocks per tick at which the feet do not slide, printed by tools/models/brad.py.
     * An in-game test measures that the robot really moves this fast.
     */
    public static final double WALK_PACE = 0.0792;
    public static final double RUN_PACE = 0.2431;
    /** Attribute value and run factor that produce those paces on ordinary ground. */
    static final double WALK_SPEED = attributeFor(WALK_PACE);
    public static final double RUN_FACTOR = attributeFor(RUN_PACE) / WALK_SPEED;

    private static final double RUN_ANIMATION_FROM = (WALK_PACE + RUN_PACE) / 2;

    private static final RawAnimation IDLE = RawAnimation.begin().thenLoop("idle");
    private static final RawAnimation WALK = RawAnimation.begin().thenLoop("walk");
    private static final RawAnimation RUN = RawAnimation.begin().thenLoop("run");
    private static final RawAnimation TURN = RawAnimation.begin().thenLoop("turn");
    private static final RawAnimation SIT = RawAnimation.begin().thenLoop("sit");
    private static final RawAnimation CHARGE = RawAnimation.begin().thenLoop("charge");
    private static final RawAnimation JAW_OPEN = RawAnimation.begin().thenLoop("alert");

    private final AnimatableInstanceCache animations = GeckoLibUtil.createInstanceCache(this);
    /** Client only: smoothed, because positions arrive unevenly over the network. */
    private double shownPace;
    private float shownTurn;

    public BradEntity(EntityType<? extends BradEntity> type, Level level) {
        super(type, level);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH, 40)
                .add(Attributes.ARMOR, 10)
                .add(Attributes.KNOCKBACK_RESISTANCE, 0.5)
                .add(Attributes.STEP_HEIGHT, 1)
                .add(Attributes.FOLLOW_RANGE, 48)
                .add(Attributes.MOVEMENT_SPEED, WALK_SPEED);
    }

    /**
     * Minecraft applies a mob's speed twice (as input and as strength), then ground friction leaves
     * 0.6 x 0.91 of it each tick. Solving for the steady state gives the attribute for a pace.
     */
    private static double attributeFor(double pace) {
        return Math.sqrt(pace * (1 - 0.6 * 0.91) / 0.98);
    }

    @Override
    public double runFactor() {
        return RUN_FACTOR;
    }

    @Override
    public UnitType unitType() {
        return UnitType.BRAD;
    }

    @Override
    public void tick() {
        super.tick();
        if (level().isClientSide) {
            shownPace = Mth.lerp(0.4, shownPace, Math.hypot(getX() - xo, getZ() - zo));
            shownTurn = Mth.lerp(0.4F, shownTurn, Math.abs(Mth.wrapDegrees(yBodyRot - yBodyRotO)));
        }
    }

    // Stand-ins from the base game until the original sounds are made.

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return SoundEvents.IRON_GOLEM_HURT;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return SoundEvents.IRON_GOLEM_DEATH;
    }

    @Override
    protected void playStepSound(BlockPos pos, BlockState state) {
        playSound(SoundEvents.IRON_GOLEM_STEP, 0.15F, 1.6F);
    }

    /** The head and tail reach past the hitbox and must not vanish at the edge of the view. */
    @Override
    public AABB getBoundingBoxForCulling() {
        return getBoundingBox().inflate(1);
    }

    // --- Animation ---

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        controllers.add(new AnimationController<>(this, "body", 5, state -> state.setAndContinue(bodyAnimation())));
        controllers.add(new AnimationController<>(this, "jaw", 4,
                state -> isAlert() ? state.setAndContinue(JAW_OPEN) : PlayState.STOP));
    }

    private RawAnimation bodyAnimation() {
        if (stance() == RobotStance.CHARGING || stance() == RobotStance.OFF) {
            return CHARGE;
        }
        if (shownPace > RUN_ANIMATION_FROM) {
            return RUN;
        }
        if (shownPace > WALK_PACE * 0.25) {
            return WALK;
        }
        return switch (stance()) {
            case SITTING -> SIT;
            case CHARGING, OFF -> CHARGE;
            case STANDING -> shownTurn > 1.5F ? TURN : IDLE;
        };
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return animations;
    }
}
