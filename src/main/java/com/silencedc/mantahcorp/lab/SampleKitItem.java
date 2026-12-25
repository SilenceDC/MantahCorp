package com.silencedc.mantahcorp.lab;

import com.silencedc.mantahcorp.access.AccessLevel;
import com.silencedc.mantahcorp.control.ControlTool;
import com.silencedc.mantahcorp.facility.Facility;
import com.silencedc.mantahcorp.facility.FacilityEvents;
import com.silencedc.mantahcorp.registry.ModItems;
import com.silencedc.mantahcorp.registry.ModSounds;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

import java.util.List;

/** Takes a little blood from a dinosaur, once a day. */
public class SampleKitItem extends Item implements ControlTool {
    private static final int COOLDOWN = 20;

    public SampleKitItem(Properties properties) {
        super(properties);
    }

    @Override
    public void useOnEntity(ServerPlayer player, ItemStack stack, Entity entity) {
        if (!player.getCooldowns().isOnCooldown(this)) {
            player.displayClientMessage(Component.translatable("message.mantahcorp.sample." + take(player, stack, entity), entity.getDisplayName()), true);
        }
    }

    /** Returns the last part of the message for the player. */
    private String take(ServerPlayer player, ItemStack kit, Entity entity) {
        Facility facility = FacilityEvents.facility();
        if (!facility.accessOf(player).allows(AccessLevel.STAFF)) {
            return "denied";
        }
        if (!facility.gateway().isDinosaur(entity) || facility.gateway().read(entity).carcass()) {
            return "not_a_dinosaur";
        }
        if (!facility.laboratory().mayTake(entity.getUUID())) {
            return "too_soon";
        }
        var reading = facility.gateway().read(entity);
        ItemStack tube = new ItemStack(ModItems.BLOOD_SAMPLE.get());
        tube.set(ModItems.SAMPLE.get(), new Sample(reading.speciesId(), reading.speciesName(), entity.getDisplayName().getString()));
        facility.laboratory().took(entity.getUUID());
        kit.consume(1, player);
        if (!player.getInventory().add(tube)) {
            player.drop(tube, false);
        }
        player.getCooldowns().addCooldown(this, COOLDOWN);
        player.serverLevel().playSound(null, entity.blockPosition(), ModSounds.INJECT.get(), player.getSoundSource(), 0.8F, 1.3F);
        return "taken";
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
        lines.add(Component.translatable("item.mantahcorp.sample_kit.help1").withStyle(ChatFormatting.GRAY));
        lines.add(Component.translatable("item.mantahcorp.sample_kit.help2").withStyle(ChatFormatting.GRAY));
    }
}
