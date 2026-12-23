package com.silencedc.mantahcorp.medical;

import com.silencedc.mantahcorp.access.AccessLevel;
import com.silencedc.mantahcorp.control.ControlTool;
import com.silencedc.mantahcorp.facility.Facility;
import com.silencedc.mantahcorp.facility.FacilityEvents;
import com.silencedc.mantahcorp.registry.ModEffects;
import com.silencedc.mantahcorp.registry.ModItems;
import com.silencedc.mantahcorp.registry.ModSounds;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

import java.util.List;

/** Gives a dinosaur one dose of medicine from the inventory. */
public class MedicineInjectorItem extends Item implements ControlTool {
    private static final int COOLDOWN = 20;

    public MedicineInjectorItem(Properties properties) {
        super(properties);
    }

    @Override
    public void useOnEntity(ServerPlayer player, ItemStack stack, Entity entity) {
        if (!player.getCooldowns().isOnCooldown(this)) {
            tell(player, inject(player, entity), entity);
        }
    }

    /** Returns the last part of the message for the player. */
    private String inject(ServerPlayer player, Entity entity) {
        Facility facility = FacilityEvents.facility();
        if (!facility.accessOf(player).allows(AccessLevel.STAFF)) {
            return "denied";
        }
        if (!(entity instanceof LivingEntity living) || !facility.gateway().isDinosaur(entity) || facility.gateway().read(entity).carcass()) {
            return "not_a_dinosaur";
        }
        ItemStack medicine = medicine(player.getInventory());
        if (medicine.isEmpty() && !player.isCreative()) {
            return "no_medicine";
        }
        if (living.hasEffect(ModEffects.MENDING)) {
            return "working";
        }
        if (!facility.medical().dose(living)) {
            return "healthy";
        }
        medicine.consume(1, player);
        player.getCooldowns().addCooldown(this, COOLDOWN);
        player.serverLevel().playSound(null, entity.blockPosition(), ModSounds.INJECT.get(), player.getSoundSource(), 1, 1);
        player.serverLevel().sendParticles(ParticleTypes.HAPPY_VILLAGER, entity.getX(), entity.getY(0.6), entity.getZ(), 10,
                entity.getBbWidth() * 0.35, entity.getBbHeight() * 0.25, entity.getBbWidth() * 0.35, 0);
        return "injected";
    }

    private static ItemStack medicine(Inventory inventory) {
        for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
            if (inventory.getItem(slot).is(ModItems.DINOSAUR_MEDICINE.get())) {
                return inventory.getItem(slot);
            }
        }
        return ItemStack.EMPTY;
    }

    static void tell(ServerPlayer player, String key, Entity entity) {
        player.displayClientMessage(Component.translatable("message.mantahcorp.medical." + key, entity.getDisplayName()), true);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
        lines.add(Component.translatable("item.mantahcorp.medicine_injector.help1").withStyle(ChatFormatting.GRAY));
        lines.add(Component.translatable("item.mantahcorp.medicine_injector.help2").withStyle(ChatFormatting.GRAY));
    }
}
