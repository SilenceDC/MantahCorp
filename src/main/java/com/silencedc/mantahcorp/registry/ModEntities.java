package com.silencedc.mantahcorp.registry;

import com.silencedc.mantahcorp.MantahCorp;
import com.silencedc.mantahcorp.robot.BradEntity;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class ModEntities {
    private static final DeferredRegister<EntityType<?>> TYPES = DeferredRegister.create(Registries.ENTITY_TYPE, MantahCorp.MOD_ID);

    public static final DeferredHolder<EntityType<?>, EntityType<BradEntity>> BRAD = TYPES.register("brad",
            () -> EntityType.Builder.of(BradEntity::new, MobCategory.MISC)
                    .sized(1.0F, 1.35F).eyeHeight(1.2F).clientTrackingRange(8).build("brad"));

    public static void register(IEventBus modBus) {
        TYPES.register(modBus);
        modBus.addListener(ModEntities::createAttributes);
    }

    private static void createAttributes(EntityAttributeCreationEvent event) {
        event.put(BRAD.get(), BradEntity.createAttributes().build());
    }

    private ModEntities() {}
}
