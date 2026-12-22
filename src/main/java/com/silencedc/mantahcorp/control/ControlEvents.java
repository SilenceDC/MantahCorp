package com.silencedc.mantahcorp.control;

import com.silencedc.mantahcorp.MantahCorp;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

@EventBusSubscriber(modid = MantahCorp.MOD_ID)
public final class ControlEvents {
    @SubscribeEvent
    static void onUseOnEntity(PlayerInteractEvent.EntityInteract event) {
        if (event.getItemStack().getItem() instanceof ControlTool tool && tool.worksOn(event.getTarget())) {
            event.setCanceled(true);
            event.setCancellationResult(InteractionResult.sidedSuccess(event.getLevel().isClientSide()));
            if (event.getEntity() instanceof ServerPlayer player) {
                tool.useOnEntity(player, event.getItemStack(), event.getTarget());
            }
        }
    }

    private ControlEvents() {}
}
