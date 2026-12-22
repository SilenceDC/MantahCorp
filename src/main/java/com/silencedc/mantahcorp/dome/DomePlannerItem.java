package com.silencedc.mantahcorp.dome;

import com.silencedc.mantahcorp.access.AccessLevel;
import com.silencedc.mantahcorp.facility.Facility;
import com.silencedc.mantahcorp.facility.FacilityEvents;
import com.silencedc.mantahcorp.network.DomePayloads;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.List;

/** Used on the ground it plans a dome with that place in the middle. Used in a dome it opens the climate controls. */
public class DomePlannerItem extends Item {
    public DomePlannerItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        if (context.getPlayer() instanceof ServerPlayer player) {
            BlockPos center = context.getClickedPos().relative(context.getClickedFace());
            Facility facility = FacilityEvents.facility();
            if (!DomePayloads.offerClimate(player, center.getBottomCenter(), 0)) {
                if (facility.accessOf(player).allows(AccessLevel.ADMIN)) {
                    // The entrance points to where the person came from.
                    PacketDistributor.sendToPlayer(player, new DomePayloads.OpenPlanner(center, facility.domes().freeName(), context.getHorizontalDirection().getOpposite()));
                } else {
                    DomePayloads.tell(player, "denied");
                }
            }
        }
        return InteractionResult.sidedSuccess(context.getLevel().isClientSide);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
        lines.add(Component.translatable("item.mantahcorp.dome_planner.help1").withStyle(ChatFormatting.GRAY));
        lines.add(Component.translatable("item.mantahcorp.dome_planner.help2").withStyle(ChatFormatting.GRAY));
    }
}
