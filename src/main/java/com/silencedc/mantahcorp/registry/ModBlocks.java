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

    public static final DeferredBlock<ChargingStationBlock> BRAD_STATION = station("brad_station", UnitType.BRAD);
    public static final DeferredBlock<ChargingStationBlock> BRAD_X_STATION = station("brad_x_station", UnitType.BRAD_X);
    public static final DeferredBlock<ChargingStationBlock> DRONE_STATION = station("drone_station", UnitType.DRONE);

    private static DeferredBlock<ChargingStationBlock> station(String name, UnitType type) {
        return BLOCKS.registerBlock(name, properties -> new ChargingStationBlock(type, properties),
                BlockBehaviour.Properties.of().mapColor(MapColor.METAL).strength(3, 6).sound(SoundType.NETHERITE_BLOCK).noOcclusion()
                        .requiresCorrectToolForDrops().lightLevel(state -> state.getValue(ChargingStationBlock.CHARGING) ? 9 : 3));
    }

    public static void register(IEventBus modBus) {
        BLOCKS.register(modBus);
    }

    private ModBlocks() {}
}
