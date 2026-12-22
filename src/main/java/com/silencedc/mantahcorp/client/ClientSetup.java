package com.silencedc.mantahcorp.client;

import com.silencedc.mantahcorp.MantahCorp;
import com.silencedc.mantahcorp.client.robot.ArcParticle;
import com.silencedc.mantahcorp.client.robot.DroneRenderer;
import com.silencedc.mantahcorp.client.robot.EmpPulseRenderer;
import com.silencedc.mantahcorp.client.robot.GasParticle;
import com.silencedc.mantahcorp.client.robot.RobotRenderer;
import com.silencedc.mantahcorp.registry.ModEffects;
import com.silencedc.mantahcorp.registry.ModEntities;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.RegisterParticleProvidersEvent;

@EventBusSubscriber(modid = MantahCorp.MOD_ID, value = Dist.CLIENT)
public final class ClientSetup {
    @SubscribeEvent
    static void registerRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(ModEntities.BRAD.get(), context -> new RobotRenderer<>(context, "brad", 0.7F));
        event.registerEntityRenderer(ModEntities.BRAD_X.get(), context -> new RobotRenderer<>(context, "brad_x", 0.6F));
        event.registerEntityRenderer(ModEntities.DRONE.get(), DroneRenderer::new);
        event.registerEntityRenderer(ModEntities.EMP_PULSE.get(), EmpPulseRenderer::new);
    }

    @SubscribeEvent
    static void registerParticles(RegisterParticleProvidersEvent event) {
        event.registerSpriteSet(ModEffects.ARC.get(), ArcParticle.Provider::new);
        event.registerSpriteSet(ModEffects.GAS.get(), GasParticle.Provider::new);
    }

    private ClientSetup() {}
}
