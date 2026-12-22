package com.silencedc.mantahcorp.tablet;

import com.silencedc.mantahcorp.access.AccessLevel;
import com.silencedc.mantahcorp.facility.FacilityEvents;
import com.silencedc.mantahcorp.network.TabletPayloads;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.network.PacketDistributor;

public class CommandTabletItem extends Item {
    public CommandTabletItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        if (player instanceof ServerPlayer serverPlayer) {
            if (FacilityEvents.facility().accessOf(serverPlayer).allows(AccessLevel.STAFF)) {
                PacketDistributor.sendToPlayer(serverPlayer, TabletPayloads.OpenTablet.INSTANCE);
            } else {
                serverPlayer.displayClientMessage(
                        Component.translatable("tablet.mantahcorp.access_denied").withStyle(ChatFormatting.RED), true);
            }
        }
        return InteractionResultHolder.sidedSuccess(player.getItemInHand(hand), level.isClientSide());
    }
}
