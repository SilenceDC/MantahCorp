package com.silencedc.mantahcorp.lab;

import com.silencedc.mantahcorp.registry.ModItems;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

import java.util.List;

/** A tube of blood. It says what it came from. Without a label it is worth nothing. */
public class BloodSampleItem extends Item {
    public BloodSampleItem(Properties properties) {
        super(properties);
    }

    @Override
    public Component getName(ItemStack stack) {
        Sample sample = stack.get(ModItems.SAMPLE.get());
        return sample == null ? super.getName(stack) : Component.translatable("item.mantahcorp.blood_sample.of", sample.speciesName());
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
        Sample sample = stack.get(ModItems.SAMPLE.get());
        lines.add((sample == null ? Component.translatable("item.mantahcorp.blood_sample.empty") : Component.translatable("item.mantahcorp.blood_sample.from", sample.from())).withStyle(ChatFormatting.GRAY));
        lines.add(Component.translatable("item.mantahcorp.blood_sample.help").withStyle(ChatFormatting.GRAY));
    }
}
