package com.silencedc.mantahcorp.tablet;

import com.silencedc.mantahcorp.access.AccessLevel;
import com.silencedc.mantahcorp.control.ControlTool;
import com.silencedc.mantahcorp.facility.FacilityEvents;
import com.silencedc.mantahcorp.network.TabletPayloads;
import com.silencedc.mantahcorp.network.TrackingPayloads;
import com.silencedc.mantahcorp.vehicle.VehicleEntity;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.network.PacketDistributor;

/** Opens the tablet. Used on a dinosaur, it opens the profile of that one. */
public class CommandTabletItem extends Item implements ControlTool {
    public CommandTabletItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        if (player instanceof ServerPlayer serverPlayer) {
            if (FacilityEvents.facility().accessOf(serverPlayer).allows(AccessLevel.STAFF)) {
                PacketDistributor.sendToPlayer(serverPlayer, new TabletPayloads.OpenTablet(player.getVehicle() instanceof VehicleEntity ? TabletSection.VEHICLES : TabletSection.DASHBOARD));
            } else {
                serverPlayer.displayClientMessage(
                        Component.translatable("tablet.mantahcorp.access_denied").withStyle(ChatFormatting.RED), true);
            }
        }
        return InteractionResultHolder.sidedSuccess(player.getItemInHand(hand), level.isClientSide());
    }

    @Override
    public boolean worksOn(Entity entity) {
        return FacilityEvents.GATEWAY.isDinosaur(entity);
    }

    @Override
    public void useOnEntity(ServerPlayer player, ItemStack stack, Entity entity) {
        var facility = FacilityEvents.facility();
        if (!facility.accessOf(player).allows(AccessLevel.STAFF)) {
            ControlTool.tell(player, "denied");
        } else if (!facility.gateway().read(entity).carcass()) {
            facility.register(entity, "");
            PacketDistributor.sendToPlayer(player, new TrackingPayloads.OpenDinosaur(entity.getUUID()));
        }
    }
}
