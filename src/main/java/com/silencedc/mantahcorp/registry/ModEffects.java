package com.silencedc.mantahcorp.registry;

import com.silencedc.mantahcorp.MantahCorp;
import com.silencedc.mantahcorp.medical.MendingEffect;
import com.silencedc.mantahcorp.robot.ElectrifiedEffect;
import net.minecraft.core.particles.ParticleType;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.effect.MobEffect;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class ModEffects {
    private static final DeferredRegister<MobEffect> EFFECTS = DeferredRegister.create(Registries.MOB_EFFECT, MantahCorp.MOD_ID);

    public static final DeferredHolder<MobEffect, ElectrifiedEffect> ELECTRIFIED = EFFECTS.register("electrified", ElectrifiedEffect::new);
    /** Dinosaur medicine. */
    public static final DeferredHolder<MobEffect, MendingEffect> MENDING = EFFECTS.register("mending", MendingEffect::new);
    private static final DeferredRegister<ParticleType<?>> PARTICLES = DeferredRegister.create(Registries.PARTICLE_TYPE, MantahCorp.MOD_ID);

    /** A small flash of lightning. */
    public static final DeferredHolder<ParticleType<?>, SimpleParticleType> ARC = PARTICLES.register("arc", () -> new SimpleParticleType(false));
    /** Tranquilizer gas from a drone. */
    public static final DeferredHolder<ParticleType<?>, SimpleParticleType> GAS = PARTICLES.register("gas", () -> new SimpleParticleType(false));
    /** Defined in data/mantahcorp/damage_type/emp.json. */
    public static final ResourceKey<DamageType> EMP_DAMAGE = ResourceKey.create(Registries.DAMAGE_TYPE, MantahCorp.id("emp"));

    public static void register(IEventBus modBus) {
        EFFECTS.register(modBus);
        PARTICLES.register(modBus);
    }

    private ModEffects() {}
}
