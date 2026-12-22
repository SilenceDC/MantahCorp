package com.silencedc.mantahcorp.robot;

import com.silencedc.mantahcorp.MantahCorp;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;

/** Sparks crawl over the whole body, and it can barely move. */
public class ElectrifiedEffect extends MobEffect {
    private static final int SPARK_INTERVAL = 3;

    public ElectrifiedEffect() {
        super(MobEffectCategory.HARMFUL, 0x4FB8FF);
        addAttributeModifier(Attributes.MOVEMENT_SPEED, MantahCorp.id("electrified"), -0.9, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
    }

    @Override
    public boolean shouldApplyEffectTickThisTick(int duration, int amplifier) {
        return duration % SPARK_INTERVAL == 0;
    }

    @Override
    public boolean applyEffectTick(LivingEntity entity, int amplifier) {
        if (entity.level() instanceof ServerLevel level) {
            double width = entity.getBbWidth() * 0.4;
            double height = entity.getBbHeight() * 0.3;
            int count = Math.min(40, 6 + (int) (entity.getBbWidth() * entity.getBbHeight() * 4));
            level.sendParticles(ParticleTypes.ELECTRIC_SPARK, entity.getX(), entity.getY(0.5), entity.getZ(), count, width, height, width, 0.25);
        }
        return true;
    }
}
