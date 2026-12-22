package com.silencedc.mantahcorp.control;

import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;

/** An item used on dinosaurs. It is asked before the dinosaur, which would otherwise react itself. */
public interface ControlTool {
    void useOnEntity(ServerPlayer player, ItemStack stack, Entity entity);

    /** False if the entity should answer the click itself. */
    default boolean worksOn(Entity entity) {
        return true;
    }

    static void tell(ServerPlayer player, String key, Object... args) {
        player.displayClientMessage(Component.translatable("message.mantahcorp.control." + key, args), true);
    }
}
