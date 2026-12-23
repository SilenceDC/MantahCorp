package com.silencedc.mantahcorp.robot;

import com.silencedc.mantahcorp.facility.FacilityEvents;
import com.silencedc.mantahcorp.facility.Fences;
import com.silencedc.mantahcorp.registry.ModItems;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

import java.util.List;
import java.util.Locale;

/** Marks waypoints on the ground and hands the finished route to a robot. The route stays on the item. */
public class PatrolPlannerItem extends Item {
    private static final DustParticleOptions LINE = new DustParticleOptions(new Vector3f(0.31F, 0.89F, 1), 0.7F);
    private static final double SHOW_WITHIN = 48;

    public PatrolPlannerItem(Properties properties) {
        super(properties);
    }

    private static PatrolRoute route(ItemStack stack) {
        return stack.getOrDefault(ModItems.PATROL_ROUTE.get(), PatrolRoute.EMPTY);
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        Player player = context.getPlayer();
        if (!context.getLevel().isClientSide && player != null) {
            ItemStack stack = context.getItemInHand();
            PatrolRoute route = route(stack);
            if (player.isSecondaryUseActive()) {
                route = route.withoutLast();
                tell(player, "removed", route.waypoints().size());
            } else if (route.waypoints().size() >= PatrolRoute.MAX_WAYPOINTS) {
                tell(player, "full", PatrolRoute.MAX_WAYPOINTS);
            } else {
                BlockPos clicked = context.getClickedPos();
                boolean solid = !context.getLevel().getBlockState(clicked).getCollisionShape(context.getLevel(), clicked).isEmpty();
                route = route.with(dimension(context.getLevel()), solid ? clicked.relative(context.getClickedFace()) : clicked);
                tell(player, "added", route.waypoints().size());
            }
            stack.set(ModItems.PATROL_ROUTE.get(), route);
        }
        return InteractionResult.sidedSuccess(context.getLevel().isClientSide);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (!player.isSecondaryUseActive()) {
            return InteractionResultHolder.pass(stack);
        }
        if (!level.isClientSide) {
            stack.remove(ModItems.PATROL_ROUTE.get());
            tell(player, "cleared");
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
    }

    @Override
    public InteractionResult interactLivingEntity(ItemStack stack, Player player, LivingEntity target, InteractionHand hand) {
        if (!(target instanceof SecurityRobot robot)) {
            return InteractionResult.PASS;
        }
        if (player instanceof ServerPlayer serverPlayer && robot.obeys(serverPlayer)) {
            // Creative mode hands over a copy, so read the route from what the player really holds.
            PatrolRoute route = route(player.getItemInHand(hand));
            if (player.isSecondaryUseActive() && robot instanceof DroneEntity && robot.level() instanceof ServerLevel level
                    && route.waypoints().size() > 1 && route.dimension().equals(dimension(level))) {
                List<Vec3> line = route.waypoints().stream().map(Vec3::atBottomCenterOf).toList();
                Fences.Answer answer = FacilityEvents.facility().fences().raise(level, line, List.of(), robot.position());
                player.displayClientMessage(Component.translatable("message.mantahcorp.barrier." + answer.result().name().toLowerCase(Locale.ROOT), answer.drones()), true);
            } else if (route.waypoints().size() < 2) {
                tell(player, "too_short");
            } else if (!route.dimension().equals(dimension(robot.level()))) {
                robot.tell(player, "route_dimension");
            } else {
                robot.patrol(route.waypoints());
                robot.tell(player, "patrol");
            }
        }
        return InteractionResult.sidedSuccess(player.level().isClientSide);
    }

    /** Draws the route in the world while the planner is held. Only its holder sees it. */
    @Override
    public void inventoryTick(ItemStack stack, Level level, Entity holder, int slot, boolean selected) {
        if (!level.isClientSide || !selected || holder.tickCount % 8 != 0) {
            return;
        }
        PatrolRoute route = route(stack);
        if (!route.dimension().equals(dimension(level))) {
            return;
        }
        List<BlockPos> points = route.waypoints();
        for (int i = 0; i < points.size(); i++) {
            Vec3 from = Vec3.atBottomCenterOf(points.get(i)).add(0, 0.3, 0);
            if (from.distanceTo(holder.position()) < SHOW_WITHIN) {
                level.addParticle(ParticleTypes.END_ROD, from.x, from.y + 0.4, from.z, 0, 0.02, 0);
            }
            Vec3 to = Vec3.atBottomCenterOf(points.get((i + 1) % points.size())).add(0, 0.3, 0);
            int steps = (int) (from.distanceTo(to) / 0.6);
            for (int s = 1; s < steps; s++) {
                Vec3 dot = from.lerp(to, (double) s / steps);
                if (dot.distanceTo(holder.position()) < SHOW_WITHIN) {
                    level.addParticle(LINE, dot.x, dot.y, dot.z, 0, 0, 0);
                }
            }
        }
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
        lines.add(Component.translatable("item.mantahcorp.patrol_planner.count", route(stack).waypoints().size()).withStyle(ChatFormatting.AQUA));
        lines.add(Component.translatable("item.mantahcorp.patrol_planner.help").withStyle(ChatFormatting.GRAY));
        lines.add(Component.translatable("item.mantahcorp.patrol_planner.help2").withStyle(ChatFormatting.GRAY));
    }

    private static void tell(Player player, String key, Object... args) {
        player.displayClientMessage(Component.translatable("message.mantahcorp.planner." + key, args), true);
    }

    private static String dimension(Level level) {
        return level.dimension().location().toString();
    }
}
