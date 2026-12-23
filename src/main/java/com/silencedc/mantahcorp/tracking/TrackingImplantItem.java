package com.silencedc.mantahcorp.tracking;

import com.silencedc.mantahcorp.access.AccessLevel;
import com.silencedc.mantahcorp.control.ControlTool;
import com.silencedc.mantahcorp.facility.Facility;
import com.silencedc.mantahcorp.facility.FacilityEvents;
import com.silencedc.mantahcorp.facility.Tracking.Result;
import com.silencedc.mantahcorp.registry.ModSounds;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

import java.util.List;
import java.util.Locale;

/** A transmitter for a sleeping dinosaur. Sneaking takes it out again. */
public class TrackingImplantItem extends Item implements ControlTool {
    public TrackingImplantItem(Properties properties) {
        super(properties);
    }

    @Override
    public void useOnEntity(ServerPlayer player, ItemStack stack, Entity entity) {
        Facility facility = FacilityEvents.facility();
        if (!facility.accessOf(player).allows(AccessLevel.STAFF)) {
            ControlTool.tell(player, "denied");
            return;
        }
        boolean takeOut = player.isSecondaryUseActive();
        Result result = takeOut ? facility.tracking().remove(entity, player.isCreative()) : facility.tracking().implant(entity, player.isCreative());
        if (result == Result.IMPLANTED) {
            stack.consume(1, player);
        } else if (result == Result.REMOVED && !player.isCreative()) {
            player.getInventory().placeItemBackInInventory(new ItemStack(this));
        }
        if (result == Result.IMPLANTED || result == Result.REMOVED) {
            player.serverLevel().playSound(null, entity.blockPosition(), ModSounds.IMPLANT.get(), player.getSoundSource(), 1, takeOut ? 0.8F : 1.1F);
        }
        player.displayClientMessage(Component.translatable("message.mantahcorp.tracker." + result.name().toLowerCase(Locale.ROOT), entity.getDisplayName()), true);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
        lines.add(Component.translatable("item.mantahcorp.tracking_implant.help1").withStyle(ChatFormatting.GRAY));
        lines.add(Component.translatable("item.mantahcorp.tracking_implant.help2").withStyle(ChatFormatting.GRAY));
    }
}
