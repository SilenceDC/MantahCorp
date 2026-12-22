package com.silencedc.mantahcorp.registry;

import com.silencedc.mantahcorp.MantahCorp;
import com.silencedc.mantahcorp.robot.ChargingStationBlock;
import com.silencedc.mantahcorp.security.UnitType;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class ModBlocks {
    private static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(MantahCorp.MOD_ID);

    public static final DeferredBlock<ChargingStationBlock> BRAD_STATION = BLOCKS.registerBlock("brad_station",
            properties -> new ChargingStationBlock(UnitType.BRAD, properties),
            BlockBehaviour.Properties.of().mapColor(MapColor.METAL).strength(3, 6).sound(SoundType.NETHERITE_BLOCK).noOcclusion()
                    .requiresCorrectToolForDrops().lightLevel(state -> state.getValue(ChargingStationBlock.CHARGING) ? 9 : 3));

    public static void register(IEventBus modBus) {
        BLOCKS.register(modBus);
    }

    private ModBlocks() {}
}
