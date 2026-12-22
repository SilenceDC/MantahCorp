package com.silencedc.mantahcorp.robot;

import com.silencedc.mantahcorp.registry.ModEffects;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** The electric pulse a B.R.A.D.-X fires from its mouth. It flies straight and passes through friends. */
public class EmpPulseEntity extends Projectile {
    static final float SPEED = 1.1F;
    private static final int LIFETIME = 40;

    public EmpPulseEntity(EntityType<? extends EmpPulseEntity> type, Level level) {
        super(type, level);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {}

    @Override
    public void tick() {
        super.tick();
        HitResult hit = ProjectileUtil.getHitResultOnMoveVector(this, this::canHitEntity);
        if (hit.getType() != HitResult.Type.MISS) {
            hitTargetOrDeflectSelf(hit);
        }
        if (isRemoved()) {
            return;
        }
        Vec3 motion = getDeltaMovement();
        setPos(position().add(motion));
        if (level().isClientSide) {
            for (int i = 0; i < 3; i++) {
                level().addParticle(ModEffects.ARC.get(), getRandomX(0.8), getRandomY(), getRandomZ(0.8), 0, 0, 0);
            }
        } else if (tickCount > LIFETIME) {
            discard();
        }
    }

    @Override
    protected boolean canHitEntity(Entity entity) {
        return super.canHitEntity(entity) && entity instanceof LivingEntity living && !BradXEntity.isFriendly(living);
    }

    @Override
    protected void onHitEntity(EntityHitResult result) {
        super.onHitEntity(result);
        if (!level().isClientSide && getOwner() instanceof BradXEntity robot && result.getEntity() instanceof LivingEntity target) {
            robot.shock(this, target);
        }
    }

    @Override
    protected void onHit(HitResult result) {
        super.onHit(result);
        if (level() instanceof ServerLevel level) {
            Vec3 at = result.getLocation();
            level.sendParticles(ModEffects.ARC.get(), at.x, at.y, at.z, 25, 0.4, 0.4, 0.4, 0);
            level.sendParticles(ParticleTypes.ELECTRIC_SPARK, at.x, at.y, at.z, 20, 0.2, 0.2, 0.2, 0.8);
            level.playSound(null, at.x, at.y, at.z, SoundEvents.LIGHTNING_BOLT_IMPACT, getSoundSource(), 0.6F, 1.7F);
            discard();
        }
    }
}
