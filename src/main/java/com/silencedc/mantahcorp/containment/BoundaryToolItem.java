package com.silencedc.mantahcorp.containment;

import com.silencedc.mantahcorp.access.AccessLevel;
import com.silencedc.mantahcorp.facility.Facility;
import com.silencedc.mantahcorp.facility.FacilityEvents;
import com.silencedc.mantahcorp.network.TrackingPayloads;
import com.silencedc.mantahcorp.registry.ModItems;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.List;

/**
 * Mark two corners of a paddock and it asks for a name and a height. While it is held, the borders of all
 * areas nearby are visible. Sneaking on the ground opens the area there.
 */
public class BoundaryToolItem extends Item {
    public BoundaryToolItem(Properties properties) {
        super(properties);
    }

    /** Before the block, so doors and panels can be marked as well. */
    @Override
    public InteractionResult onItemUseFirst(ItemStack stack, UseOnContext context) {
        if (context.getPlayer() instanceof ServerPlayer player && context.getLevel() instanceof ServerLevel level) {
            Facility facility = FacilityEvents.facility();
            if (player.isSecondaryUseActive()) {
                if (facility.accessOf(player).allows(AccessLevel.STAFF)) {
                    facility.areas().at(level, context.getClickedPos().relative(context.getClickedFace()).getCenter()).ifPresentOrElse(
                            area -> PacketDistributor.sendToPlayer(player, new TrackingPayloads.OpenArea(area.id())),
                            () -> TrackingPayloads.tell(player, "none_here"));
                } else {
                    TrackingPayloads.tell(player, "denied");
                }
            } else if (facility.accessOf(player).allows(AccessLevel.ADMIN)) {
                mark(player, facility, level, stack, context.getClickedPos().immutable());
            } else {
                TrackingPayloads.tell(player, "denied");
            }
        }
        return InteractionResult.sidedSuccess(context.getLevel().isClientSide);
    }

    private static void mark(ServerPlayer player, Facility facility, ServerLevel level, ItemStack stack, BlockPos pos) {
        level.playSound(null, pos, SoundEvents.NOTE_BLOCK_HAT.value(), SoundSource.PLAYERS, 0.7F, 1.4F);
        GlobalPos marked = stack.get(ModItems.MARKED.get());
        if (marked == null || !marked.dimension().equals(level.dimension())) {
            stack.set(ModItems.MARKED.get(), GlobalPos.of(level.dimension(), pos));
            TrackingPayloads.tell(player, "marked");
        } else {
            stack.remove(ModItems.MARKED.get());
            PacketDistributor.sendToPlayer(player, new TrackingPayloads.PlanArea(marked.pos(), pos, facility.areas().freeName()));
        }
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (player instanceof ServerPlayer serverPlayer && player.isSecondaryUseActive() && stack.has(ModItems.MARKED.get())) {
            stack.remove(ModItems.MARKED.get());
            TrackingPayloads.tell(serverPlayer, "cleared");
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
        for (int i = 1; i <= 3; i++) {
            lines.add(Component.translatable("item.mantahcorp.boundary_tool.help" + i).withStyle(ChatFormatting.GRAY));
        }
    }
}
