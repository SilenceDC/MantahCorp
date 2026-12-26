package com.silencedc.mantahcorp.vehicle;

import org.jetbrains.annotations.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.List;
import java.util.function.Supplier;

/** A packed vehicle. It keeps its color and its name. */
public class VehicleItem extends Item {
    private final Supplier<? extends EntityType<VehicleEntity>> type;

    public VehicleItem(Supplier<? extends EntityType<VehicleEntity>> type, Properties properties) {
        super(properties);
        this.type = type;
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        if (floats(context.getLevel())) {
            return InteractionResult.PASS; // Below the water is always some ground. What counts is where the water is.
        }
        BlockPos pos = context.getClickedPos().relative(context.getClickedFace());
        return place(context.getLevel(), Vec3.atBottomCenterOf(pos), context.getRotation(), context.getItemInHand(), context.getPlayer());
    }

    /** Boats and submarines are put on the water one looks at. */
    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (!floats(level)) {
            return InteractionResultHolder.pass(stack);
        }
        BlockHitResult hit = getPlayerPOVHitResult(level, player, ClipContext.Fluid.ANY);
        if (hit.getType() != HitResult.Type.BLOCK || !level.getFluidState(hit.getBlockPos()).is(FluidTags.WATER)) {
            return InteractionResultHolder.pass(stack);
        }
        return new InteractionResultHolder<>(place(level, hit.getLocation().subtract(0, 0.4, 0), player.getYRot(), stack, player), stack);
    }

    private boolean floats(Level level) {
        VehicleEntity vehicle = type.get().create(level);
        return vehicle != null && vehicle.isWaterborne();
    }

    private InteractionResult place(Level where, Vec3 at, float yaw, ItemStack stack, @Nullable Player player) {
        if (where instanceof ServerLevel level) {
            VehicleEntity vehicle = type.get().create(level);
            if (vehicle == null) {
                return InteractionResult.FAIL;
            }
            vehicle.moveTo(at.x, at.y, at.z, yaw, 0);
            if (!level.noCollision(vehicle)) {
                return InteractionResult.FAIL;
            }
            var color = stack.get(DataComponents.DYED_COLOR);
            if (color != null) {
                vehicle.paint(color.rgb());
            }
            vehicle.setCustomName(stack.get(DataComponents.CUSTOM_NAME));
            level.addFreshEntity(vehicle);
            stack.consume(1, player);
        }
        return InteractionResult.sidedSuccess(where.isClientSide());
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
        lines.add(Component.translatable("item.mantahcorp.vehicle.about").withColor(0x8FA6B4));
    }
}
