package com.silencedc.mantahcorp.client.infrastructure;

import com.silencedc.mantahcorp.MantahCorp;
import com.silencedc.mantahcorp.infrastructure.ElevatorCarEntity;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.entity.Entity;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.LevelTickEvent;

/** Keeps everyone in an elevator level with its floor on the screen. */
@EventBusSubscriber(modid = MantahCorp.MOD_ID, value = Dist.CLIENT)
public final class ElevatorPassengers {
    @SubscribeEvent(priority = EventPriority.LOW)
    static void onTick(LevelTickEvent.Post event) {
        if (event.getLevel() instanceof ClientLevel level) {
            for (Entity entity : level.entitiesForRendering()) {
                if (entity instanceof ElevatorCarEntity car) {
                    car.settlePassengers();
                }
            }
        }
    }

    private ElevatorPassengers() {}
}
