package com.silencedc.mantahcorp.access;

import com.silencedc.mantahcorp.facility.FacilityEvents;
import com.silencedc.mantahcorp.registry.ModItems;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

import java.util.List;
import java.util.Locale;

/**
 * Opens doors and elevators for whoever carries it, and nothing else: it gives no access to the tablet
 * or to robots. A crafted card is blank. Only an administrator can program one, by using it.
 */
public class KeycardItem extends Item {
    public KeycardItem(Properties properties) {
        super(properties);
    }

    public static AccessLevel level(ItemStack stack) {
        return stack.getOrDefault(ModItems.CARD_LEVEL.get(), AccessLevel.NONE);
    }

    /** The best card a player carries. */
    public static AccessLevel carried(Player player) {
        AccessLevel best = AccessLevel.NONE;
        Inventory inventory = player.getInventory();
        for (int i = 0; i < inventory.getContainerSize(); i++) {
            ItemStack stack = inventory.getItem(i);
            if (stack.getItem() instanceof KeycardItem && level(stack).allows(best)) {
                best = level(stack);
            }
        }
        return best;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player user, InteractionHand hand) {
        ItemStack stack = user.getItemInHand(hand);
        if (user instanceof ServerPlayer player) {
            if (FacilityEvents.facility().accessOf(player) != AccessLevel.ADMIN) {
                player.displayClientMessage(Component.translatable("message.mantahcorp.keycard.denied"), true);
            } else {
                AccessLevel[] levels = AccessLevel.values();
                stack.set(ModItems.CARD_LEVEL.get(), levels[(level(stack).ordinal() + 1) % levels.length]);
                player.displayClientMessage(Component.translatable("message.mantahcorp.keycard.programmed", describe(stack)), true);
            }
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
    }

    private static Component describe(ItemStack stack) {
        return Component.translatable("item.mantahcorp.keycard.level." + level(stack).name().toLowerCase(Locale.ROOT));
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
        lines.add(describe(stack).copy().withStyle(ChatFormatting.AQUA));
        lines.add(Component.translatable("item.mantahcorp.keycard.help").withStyle(ChatFormatting.GRAY));
    }
}
