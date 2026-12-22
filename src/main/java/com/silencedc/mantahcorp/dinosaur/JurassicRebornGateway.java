package com.silencedc.mantahcorp.dinosaur;

import com.silencedc.mantahcorp.core.FacilityPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.vit.jurassicreborn.common.entities.DinosaurEntity;
import net.vit.jurassicreborn.common.entities.FlyingDinosaurEntity;

import java.util.Locale;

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
        if (dinosaur.isMovementBlocked() || dinosaur.isMarineCreature() || dinosaur instanceof FlyingDinosaurEntity) {
            return false;
        }
        DrivenGoal.drive(dinosaur, destination);
        return true;
    }

    @Override
    public void tranquilize(Entity entity, int ticks) {
        ((DinosaurEntity) entity).tranquilize(ticks);
    }
}
