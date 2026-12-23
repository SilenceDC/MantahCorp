package com.silencedc.mantahcorp.robot;

import com.silencedc.mantahcorp.facility.FacilityEvents;
import com.silencedc.mantahcorp.registry.ModEffects;
import com.silencedc.mantahcorp.registry.ModEntities;
import com.silencedc.mantahcorp.registry.ModSounds;
import com.silencedc.mantahcorp.security.UnitType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec2;
import net.minecraft.world.phys.Vec3;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.animation.AnimationController;
import software.bernie.geckolib.animation.PlayState;
import software.bernie.geckolib.animation.RawAnimation;

/** The B.R.A.D.-X: a tall guard that protects people and drives escaped dinosaurs home. Runs on all fours. */
public class BradXEntity extends SecurityRobot {
    /** Printed by tools/models/brad_x.py; see {@link SecurityRobot#walkPace}. */
    public static final double WALK_PACE = 0.0740;
    public static final double RUN_PACE = 0.2431;

    /** Matches the moment the head snaps forward in the "blast" animation. */
    static final int CHARGE_TICKS = 16;

    private static final EntityDataAccessor<Boolean> CHARGING_PULSE = SynchedEntityData.defineId(BradXEntity.class, EntityDataSerializers.BOOLEAN);
    private static final String BLAST = "blast";
    private static final String BLAST_LOW = "blast_low";
    /** Where the pulse leaves the mouth, printed by brad_x.py: height above the ground and distance ahead. */
    private static final Vec2 MOUTH_UPRIGHT = new Vec2(2.09F, 0.69F);
    private static final Vec2 MOUTH_LOW = new Vec2(1.1F, 1.29F);
    private static final int SEDATION = 1200;
    private static final int ELECTRIFIED_TICKS = 80;

    /** Server only: whether it fires on all fours instead of upright. */
    private boolean low;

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
        playSound(ModSounds.BRAD_X_STEP.get(), 0.45F, stepPitch());
    }

    // --- EMP ---

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(CHARGING_PULSE, false);
    }

    /** True while the pulse builds up. The throat glows. */
    @Override
    public boolean isMouthLit() {
        return entityData.get(CHARGING_PULSE);
    }

    /** It stays down if it had to run, and fires upright otherwise. */
    public void setLow(boolean low) {
        this.low = low;
    }

    /** Opens the mouth and builds up a charge. Call {@link #firePulse} {@link #CHARGE_TICKS} later. */
    public void chargePulse() {
        entityData.set(CHARGING_PULSE, true);
        triggerAnim(BLAST, low ? BLAST_LOW : BLAST);
        playSound(ModSounds.EMP_CHARGE.get(), 1, 1);
    }

    void cancelPulse() {
        entityData.set(CHARGING_PULSE, false);
    }

    public void firePulse(LivingEntity target) {
        cancelPulse();
        EmpPulseEntity pulse = ModEntities.EMP_PULSE.get().create(level());
        if (pulse == null) {
            return;
        }
        Vec3 mouth = mouth(target);
        Vec3 aim = middle(target).subtract(mouth);
        pulse.setOwner(this);
        pulse.setPos(mouth.subtract(0, pulse.getBbHeight() / 2, 0));
        pulse.shoot(aim.x, aim.y, aim.z, EmpPulseEntity.SPEED, 0);
        level().addFreshEntity(pulse);
        playSound(ModSounds.EMP_FIRE.get(), 1.5F, 1);
    }

    private Vec3 mouth(LivingEntity target) {
        Vec3 ahead = target.position().subtract(position()).multiply(1, 0, 1).normalize();
        Vec2 place = low ? MOUTH_LOW : MOUTH_UPRIGHT;
        return position().add(ahead.scale(place.y)).add(0, place.x, 0);
    }

    private static Vec3 middle(LivingEntity target) {
        return target.position().add(0, target.getBbHeight() * 0.6, 0);
    }

    /** True if no block is in the way of a pulse. */
    boolean hasClearShot(LivingEntity target) {
        return level().clip(new ClipContext(mouth(target), middle(target), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this))
                .getType() == HitResult.Type.MISS;
    }

    /** A pulse has struck. Everything is electrified; dinosaurs pass out, anything else is hurt. */
    void shock(EmpPulseEntity pulse, LivingEntity target) {
        target.addEffect(new MobEffectInstance(ModEffects.ELECTRIFIED, ELECTRIFIED_TICKS, 0, false, false), this);
        if (FacilityEvents.GATEWAY.isDinosaur(target)) {
            FacilityEvents.GATEWAY.tranquilize(target, sedation(SEDATION));
            facility().ifPresent(facility -> facility.warnAbout(this, "sedated", target.getDisplayName().getString()));
        } else {
            var type = level().registryAccess().registryOrThrow(Registries.DAMAGE_TYPE).getHolderOrThrow(ModEffects.EMP_DAMAGE);
            target.hurt(new DamageSource(type, pulse, this), (float) getAttributeValue(Attributes.ATTACK_DAMAGE));
        }
    }

    /** People, other robots and pets. The pulse goes straight through them. */
    static boolean isFriendly(LivingEntity entity) {
        return entity instanceof Player || entity instanceof SecurityRobot
                || entity instanceof OwnableEntity pet && pet.getOwnerUUID() != null;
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
        controllers.add(new AnimationController<>(this, BLAST, 3, state -> PlayState.STOP)
                .triggerableAnim(BLAST, RawAnimation.begin().thenPlay(BLAST))
                .triggerableAnim(BLAST_LOW, RawAnimation.begin().thenPlay(BLAST_LOW)));
    }
}
