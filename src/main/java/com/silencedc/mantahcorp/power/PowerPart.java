package com.silencedc.mantahcorp.power;

import com.silencedc.mantahcorp.facility.FacilityEvents;
import com.silencedc.mantahcorp.supply.SupplyBlock;
import com.silencedc.mantahcorp.infrastructure.DeviceRecord;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

/** A block that a cable connects to. */
public interface PowerPart {
    static boolean connects(BlockState state) {
        return state.getBlock() instanceof PowerPart || state.getBlock() instanceof SupplyBlock box && box.type() == DeviceRecord.Type.GENERATOR;
    }

    /** Cables were laid or cut. */
    static void changed(Level level) {
        if (!level.isClientSide) {
            FacilityEvents.running().ifPresent(facility -> facility.power().rewired());
        }
    }
}
