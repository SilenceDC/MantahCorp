package com.silencedc.mantahcorp.client;

import com.silencedc.mantahcorp.MantahCorp;
import com.silencedc.mantahcorp.client.robot.BradRenderer;
import com.silencedc.mantahcorp.registry.ModEntities;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;

@EventBusSubscriber(modid = MantahCorp.MOD_ID, value = Dist.CLIENT)
public final class ClientSetup {
    @SubscribeEvent
    static void registerRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(ModEntities.BRAD.get(), BradRenderer::new);
    }

    private ClientSetup() {}
}
