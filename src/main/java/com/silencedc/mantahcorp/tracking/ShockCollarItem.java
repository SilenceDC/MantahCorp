package com.silencedc.mantahcorp.tracking;

import com.silencedc.mantahcorp.access.AccessLevel;
import com.silencedc.mantahcorp.control.ControlTool;
import com.silencedc.mantahcorp.facility.Facility;
import com.silencedc.mantahcorp.facility.FacilityEvents;
import com.silencedc.mantahcorp.facility.Collars.Result;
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

/** A collar for a sleeping dinosaur. Used on one that has it already, it opens its settings. Sneaking takes it off again. */
public class ShockCollarItem extends Item implements ControlTool {
    public ShockCollarItem(Properties properties) {
        super(properties);
    }

    @Override
    public void useOnEntity(ServerPlayer player, ItemStack stack, Entity entity) {
        Facility facility = FacilityEvents.facility();
        if (!facility.accessOf(player).allows(AccessLevel.STAFF)) {
            ControlTool.tell(player, "denied");
            return;
        }
        boolean takeOff = player.isSecondaryUseActive();
        Result result = takeOff ? facility.collars().takeOff(entity, player.isCreative()) : facility.collars().putOn(entity, player.isCreative());
        if (result == Result.PUT_ON || result == Result.ALREADY_ON) {
            facility.tablets().collar(player, entity.getUUID());
        }
        if (result == Result.PUT_ON) {
            stack.consume(1, player);
        } else if (result == Result.TAKEN_OFF && !player.isCreative()) {
            player.getInventory().placeItemBackInInventory(new ItemStack(this));
        }
        if (result == Result.PUT_ON || result == Result.TAKEN_OFF) {
            player.serverLevel().playSound(null, entity.blockPosition(), ModSounds.IMPLANT.get(), player.getSoundSource(), 1, takeOff ? 0.8F : 1.1F);
        }
        player.displayClientMessage(Component.translatable("message.mantahcorp.collar." + result.name().toLowerCase(Locale.ROOT), entity.getDisplayName()), true);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
        lines.add(Component.translatable("item.mantahcorp.shock_collar.help1").withStyle(ChatFormatting.GRAY));
        lines.add(Component.translatable("item.mantahcorp.shock_collar.help3").withStyle(ChatFormatting.GRAY));
        lines.add(Component.translatable("item.mantahcorp.shock_collar.help2").withStyle(ChatFormatting.GRAY));
    }
}
