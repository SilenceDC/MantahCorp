package com.silencedc.mantahcorp.control;

import com.silencedc.mantahcorp.access.AccessLevel;
import com.silencedc.mantahcorp.facility.FacilityEvents;
import com.silencedc.mantahcorp.facility.MindControl.ImplantResult;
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

/** Goes into a sleeping dinosaur, which then obeys the control remote and the tablet. */
public class ControlChipItem extends Item implements ControlTool {
    public ControlChipItem(Properties properties) {
        super(properties);
    }

    @Override
    public void useOnEntity(ServerPlayer player, ItemStack stack, Entity entity) {
        var facility = FacilityEvents.facility();
        if (!facility.accessOf(player).allows(AccessLevel.SECURITY)) {
            ControlTool.tell(player, "denied");
            return;
        }
        ImplantResult result = facility.mindControl().implant(entity, player.isCreative());
        if (result == ImplantResult.IMPLANTED) {
            stack.consume(1, player);
            player.serverLevel().playSound(null, entity.blockPosition(), ModSounds.IMPLANT.get(), player.getSoundSource(), 1, 1);
        }
        ControlTool.tell(player, result.name().toLowerCase(Locale.ROOT), entity.getDisplayName());
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
        lines.add(Component.translatable("item.mantahcorp.control_chip.help").withStyle(ChatFormatting.GRAY));
    }
}
