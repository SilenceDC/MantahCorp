package com.silencedc.mantahcorp.robot;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.context.UseOnContext;

import java.util.function.Supplier;

/** A packed robot. Using it on a block puts the robot there, facing the player. */
public class RobotItem extends Item {
    private final Supplier<? extends EntityType<? extends Mob>> type;

    public RobotItem(Supplier<? extends EntityType<? extends Mob>> type, Properties properties) {
        super(properties);
        this.type = type;
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        if (context.getLevel() instanceof ServerLevel level) {
            BlockPos pos = context.getClickedPos().relative(context.getClickedFace());
            Mob robot = type.get().create(level);
            if (robot == null) {
                return InteractionResult.FAIL;
            }
            float yaw = context.getRotation() + 180;
            robot.moveTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, yaw, 0);
            robot.yBodyRot = yaw;
            robot.yHeadRot = yaw;
            if (!level.noCollision(robot)) {
                return InteractionResult.FAIL;
            }
            robot.finalizeSpawn(level, level.getCurrentDifficultyAt(pos), MobSpawnType.SPAWN_EGG, null);
            level.addFreshEntity(robot);
            context.getItemInHand().consume(1, context.getPlayer());
        }
        return InteractionResult.sidedSuccess(context.getLevel().isClientSide());
    }
}
