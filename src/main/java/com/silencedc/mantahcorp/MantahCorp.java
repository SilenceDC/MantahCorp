package com.silencedc.mantahcorp;

import com.mojang.logging.LogUtils;
import com.silencedc.mantahcorp.registry.ModBlocks;
import com.silencedc.mantahcorp.registry.ModEffects;
import com.silencedc.mantahcorp.registry.ModEntities;
import com.silencedc.mantahcorp.registry.ModItems;
import com.silencedc.mantahcorp.registry.ModSounds;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import org.slf4j.Logger;

@Mod(MantahCorp.MOD_ID)
public final class MantahCorp {
    public static final String MOD_ID = "mantahcorp";
    public static final Logger LOGGER = LogUtils.getLogger();

    public MantahCorp(IEventBus modBus) {
        ModBlocks.register(modBus);
        ModEffects.register(modBus);
        ModEntities.register(modBus);
        ModItems.register(modBus);
        ModSounds.register(modBus);
    }

    public static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(MOD_ID, path);
    }
}
