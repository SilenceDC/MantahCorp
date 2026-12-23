package com.silencedc.mantahcorp.medical;

import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.entity.LivingEntity;

/** Dinosaur medicine at work. It heals a part of the whole, so it helps large and small ones alike. */
public class MendingEffect extends MobEffect {
    private static final int INTERVAL = 20;
    private static final float PART = 0.01F;
    private static final float LEAST = 0.5F;

    public MendingEffect() {
        super(MobEffectCategory.BENEFICIAL, 0x6FE3C1);
    }

    @Override
    public boolean shouldApplyEffectTickThisTick(int duration, int amplifier) {
        return duration % INTERVAL == 0;
    }

    @Override
    public boolean applyEffectTick(LivingEntity entity, int amplifier) {
        if (entity.getHealth() < entity.getMaxHealth()) {
            entity.heal(Math.max(LEAST, entity.getMaxHealth() * PART) * (amplifier + 1));
        }
        return true;
    }
}
