package com.silencedc.mantahcorp.dinosaur;

import com.silencedc.mantahcorp.MantahCorp;
import com.silencedc.mantahcorp.core.FacilityPos;
import com.silencedc.mantahcorp.medical.Vitals;
import com.silencedc.mantahcorp.supply.Ration;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.vit.jurassicreborn.common.entities.DinosaurEntity;
import net.vit.jurassicreborn.common.entities.EntityUtils.FoodType;
import net.vit.jurassicreborn.common.entities.FlyingDinosaurEntity;

import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Stream;

/** The only class that may import Jurassic Reborn. Enforced by tools/validate_assets.py. */
public final class JurassicRebornGateway implements DinosaurGateway {
    @Override
    public boolean isDinosaur(Entity entity) {
        return entity instanceof DinosaurEntity dinosaur && !dinosaur.isSkeleton() && !dinosaur.getIsFossile();
    }

    @Override
    public DinosaurReading read(Entity entity) {
        DinosaurEntity dinosaur = (DinosaurEntity) entity;
        return new DinosaurReading(
                BuiltInRegistries.ENTITY_TYPE.getKey(dinosaur.getType()).toString(),
                dinosaur.getType().getDescription().getString(),
                new FacilityPos(dinosaur.level().dimension().location().toString(),
                        dinosaur.getX(), dinosaur.getY(), dinosaur.getZ()),
                dinosaur.getHealth(),
                dinosaur.getMaxHealth(),
                Mth.clamp(dinosaur.getAgePercentage(), 0, 100),
                dinosaur.getGrowthStage().name().toLowerCase(Locale.ROOT),
                dinosaur.isSleeping(),
                dinosaur.isCarcass(),
                dinosaur.isMarineCreature(),
                dinosaur instanceof FlyingDinosaurEntity,
                dinosaur.getBbWidth(),
                dinosaur.getBbHeight());
    }

    @Override
    public boolean drive(Entity entity, Vec3 destination) {
        DinosaurEntity dinosaur = (DinosaurEntity) entity;
        if (ControlledGoal.controls(dinosaur) || dinosaur.isMovementBlocked() || dinosaur.isMarineCreature() || dinosaur instanceof FlyingDinosaurEntity) {
            return false;
        }
        DrivenGoal.drive(dinosaur, destination);
        return true;
    }

    @Override
    public Optional<LivingEntity> prey(Entity entity) {
        return Optional.ofNullable(((DinosaurEntity) entity).getTarget());
    }

    @Override
    public boolean isDriven(Entity entity) {
        return DrivenGoal.isDriven((DinosaurEntity) entity);
    }

    @Override
    public boolean control(Entity entity, ControlCommand command) {
        DinosaurEntity dinosaur = (DinosaurEntity) entity;
        if (dinosaur.isCarcass()) {
            return false;
        }
        if (dinosaur.getOrder() == DinosaurEntity.Order.SIT) {
            // Its owner told it to sit, which would hold it in place.
            dinosaur.setFieldOrder(DinosaurEntity.Order.WANDER);
        }
        ControlledGoal.command(dinosaur, dinosaur instanceof FlyingDinosaurEntity flyer ? new Wings(flyer) : new Legs(dinosaur), command);
        return true;
    }

    @Override
    public Vitals vitals(Entity entity) {
        DinosaurEntity dinosaur = (DinosaurEntity) entity;
        var metabolism = dinosaur.getMetabolism();
        List<String> ailments = harmful(dinosaur).map(effect -> effect.value().getDescriptionId()).sorted().toList();
        return new Vitals(dinosaur.getHealth(), dinosaur.getMaxHealth(), dinosaur.isSleeping(), dinosaur.getDaysExisted(), dinosaur.isMale(), dinosaur.isPregnant(),
                percent(metabolism.getEnergy(), metabolism.getMaxEnergy()), percent(metabolism.getWater(), metabolism.getMaxWater()),
                metabolism.isStarving(), metabolism.isDehydrated(), ailments);
    }

    private static int percent(int now, int most) {
        return most <= 0 ? 100 : Mth.clamp(Math.round(now * 100F / most), 0, 100);
    }

    /** Not what our own units do to it on purpose. */
    private static Stream<Holder<MobEffect>> harmful(DinosaurEntity dinosaur) {
        return dinosaur.getActiveEffects().stream().map(MobEffectInstance::getEffect)
                .filter(effect -> effect.value().getCategory() == MobEffectCategory.HARMFUL
                        && effect.unwrapKey().filter(key -> key.location().getNamespace().equals(MantahCorp.MOD_ID)).isEmpty());
    }

    @Override
    public void cure(Entity entity) {
        DinosaurEntity dinosaur = (DinosaurEntity) entity;
        harmful(dinosaur).toList().forEach(dinosaur::removeEffect);
        dinosaur.clearFire();
    }

    @Override
    public Set<Ration> diet(Entity entity) {
        DinosaurEntity dinosaur = (DinosaurEntity) entity;
        Set<Ration> eaten = EnumSet.noneOf(Ration.class);
        for (FoodType type : FoodType.values()) {
            if (dinosaur.getDinosaur().getDiet().canEat(dinosaur, type)) {
                eaten.add(switch (type) {
                    case PLANT -> Ration.PLANT;
                    case FISH, FILTER -> Ration.FISH;
                    default -> Ration.MEAT;
                });
            }
        }
        return eaten.isEmpty() ? EnumSet.of(Ration.MEAT) : eaten;
    }

    @Override
    public void feed(Entity entity, int percent) {
        var metabolism = ((DinosaurEntity) entity).getMetabolism();
        metabolism.setEnergy(Math.max(metabolism.getEnergy(), metabolism.getMaxEnergy() * percent / 100));
    }

    @Override
    public void water(Entity entity, int percent) {
        var metabolism = ((DinosaurEntity) entity).getMetabolism();
        metabolism.setWater(Math.max(metabolism.getWater(), metabolism.getMaxWater() * percent / 100));
    }

    @Override
    public void nourish(Entity entity) {
        var metabolism = ((DinosaurEntity) entity).getMetabolism();
        metabolism.setEnergy(Math.max(metabolism.getEnergy(), metabolism.getMaxEnergy() * 3 / 4));
        metabolism.setWater(Math.max(metabolism.getWater(), metabolism.getMaxWater() * 3 / 4));
    }

    /** Jurassic Reborn counts the dinosaur itself. Nobody here has to keep more than four together. */
    @Override
    public int company(Entity entity) {
        return Mth.clamp(((DinosaurEntity) entity).getDinosaur().getMinimumSocialGroup() - 1, 0, 3);
    }

    @Override
    public void call(Entity entity) {
        ((DinosaurEntity) entity).playAmbientSound();
    }

    @Override
    public void wake(Entity entity, boolean force) {
        DinosaurEntity dinosaur = (DinosaurEntity) entity;
        if (dinosaur.isSleeping() && !dinosaur.isCarcass() && (force || !dinosaur.tranqed)) {
            dinosaur.tranqed = false;
            dinosaur.setSleeping(false);
        }
    }

    /** Walkers and swimmers: Jurassic Reborn gives each the right path finder. */
    private record Legs(DinosaurEntity dinosaur) implements Steering {
        @Override
        public void go(Vec3 to, double speed) {
            dinosaur.getNavigation().moveTo(to.x, to.y, to.z, speed);
        }

        @Override
        public void stop() {
            dinosaur.getNavigation().stop();
        }
    }

    /** Flyers walk short distances and fly long ones, above most obstacles. */
    private record Wings(FlyingDinosaurEntity flyer) implements Steering {
        private static final double WALK = 6;
        private static final double DESCEND = 3;
        private static final double ALTITUDE = 6;

        @Override
        public boolean walks() {
            return false;
        }

        @Override
        public void go(Vec3 to, double speed) {
            double distance = flyer.position().subtract(to).horizontalDistance();
            if (!flyer.isTouchingGround()) {
                flyer.shouldLand = false;
                flyer.getMoveControl().setWantedPosition(to.x, distance > DESCEND ? to.y + ALTITUDE : to.y, to.z, speed);
            } else if (distance > WALK) {
                flyer.getNavigation().stop();
                flyer.startTakeOff();
            } else {
                flyer.getNavigation().moveTo(to.x, to.y, to.z, speed);
            }
        }

        @Override
        public void stop() {
            flyer.getNavigation().stop();
            if (!flyer.isTouchingGround()) {
                // With nowhere to go it glides down by itself.
                flyer.getMoveControl().setWantedPosition(flyer.getX(), flyer.getY(), flyer.getZ(), 0);
                flyer.shouldLand = true;
            }
        }
    }

    @Override
    public void tranquilize(Entity entity, int ticks) {
        ((DinosaurEntity) entity).tranquilize(ticks);
    }
}
