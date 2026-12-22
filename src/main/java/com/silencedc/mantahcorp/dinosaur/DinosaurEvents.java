package com.silencedc.mantahcorp.dinosaur;

import com.silencedc.mantahcorp.MantahCorp;
import com.silencedc.mantahcorp.facility.FacilityEvents;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.EntityLeaveLevelEvent;

/** Keeps {@link LiveDinosaurs} current. Dinosaurs can load before the facility starts, so it is static. */
@EventBusSubscriber(modid = MantahCorp.MOD_ID)
public final class DinosaurEvents {
    public static final LiveDinosaurs LIVE = new LiveDinosaurs();

    public static void clear() {
        LIVE.clear();
    }

    /** Lowest priority: a join that another mod cancels never gets here. */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    static void onJoin(EntityJoinLevelEvent event) {
        if (!event.getLevel().isClientSide() && FacilityEvents.GATEWAY.isDinosaur(event.getEntity())) {
            LIVE.add(event.getEntity());
        }
    }

    @SubscribeEvent
    static void onLeave(EntityLeaveLevelEvent event) {
        if (!event.getLevel().isClientSide() && FacilityEvents.GATEWAY.isDinosaur(event.getEntity())) {
            LIVE.remove(event.getEntity());
        }
    }

    private DinosaurEvents() {}
}
