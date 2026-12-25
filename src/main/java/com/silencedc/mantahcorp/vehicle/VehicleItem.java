package com.silencedc.mantahcorp.vehicle;

import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;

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
        if (context.getLevel() instanceof ServerLevel level) {
            BlockPos pos = context.getClickedPos().relative(context.getClickedFace());
            VehicleEntity vehicle = type.get().create(level);
            if (vehicle == null) {
                return InteractionResult.FAIL;
            }
            vehicle.moveTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, context.getRotation(), 0);
            if (!level.noCollision(vehicle)) {
                return InteractionResult.FAIL;
            }
            ItemStack stack = context.getItemInHand();
            var color = stack.get(DataComponents.DYED_COLOR);
            if (color != null) {
                vehicle.paint(color.rgb());
            }
            vehicle.setCustomName(stack.get(DataComponents.CUSTOM_NAME));
            level.addFreshEntity(vehicle);
            stack.consume(1, context.getPlayer());
        }
        return InteractionResult.sidedSuccess(context.getLevel().isClientSide());
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
        lines.add(Component.translatable("item.mantahcorp.vehicle.about").withColor(0x8FA6B4));
    }
}
