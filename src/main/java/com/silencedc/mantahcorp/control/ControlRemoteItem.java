package com.silencedc.mantahcorp.control;

import com.silencedc.mantahcorp.access.AccessLevel;
import com.silencedc.mantahcorp.core.FacilityPos;
import com.silencedc.mantahcorp.facility.Facility;
import com.silencedc.mantahcorp.facility.FacilityEvents;
import com.silencedc.mantahcorp.registry.ModItems;
import com.silencedc.mantahcorp.robot.SecurityRobot;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

/**
 * Points chipped dinosaurs at things. Use it on a chipped dinosaur to select it, then on the ground to
 * send it there or on another creature to make it attack. Works at a distance.
 */
public class ControlRemoteItem extends Item implements ControlTool {
    private static final double RANGE = 64;
    private static final DustParticleOptions RING = new DustParticleOptions(new Vector3f(0.31F, 0.89F, 1), 1.6F);

    public ControlRemoteItem(Properties properties) {
        super(properties);
    }

    private static List<UUID> selection(ItemStack stack) {
        return stack.getOrDefault(ModItems.CONTROL_SELECTION.get(), List.of());
    }

    private static boolean allowed(ServerPlayer player) {
        boolean allowed = FacilityEvents.facility().accessOf(player).allows(AccessLevel.SECURITY);
        if (!allowed) {
            ControlTool.tell(player, "denied");
        }
        return allowed;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player user, InteractionHand hand) {
        ItemStack stack = user.getItemInHand(hand);
        if (user instanceof ServerPlayer player && allowed(player)) {
            Vec3 eye = player.getEyePosition();
            Vec3 end = eye.add(player.getViewVector(1).scale(RANGE));
            BlockHitResult block = level.clip(new ClipContext(eye, end, ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, player));
            Vec3 reach = block.getType() == HitResult.Type.MISS ? end : block.getLocation();
            EntityHitResult entity = ProjectileUtil.getEntityHitResult(level, player, eye, reach,
                    player.getBoundingBox().expandTowards(end.subtract(eye)).inflate(1),
                    candidate -> candidate instanceof LivingEntity && candidate.isPickable() && !candidate.isSpectator(), 0.3F);
            if (entity != null) {
                command(player, stack, entity.getEntity(), false);
            } else if (player.isSecondaryUseActive()) {
                stack.remove(ModItems.CONTROL_SELECTION.get());
                ControlTool.tell(player, "cleared");
            } else if (block.getType() != HitResult.Type.MISS) {
                send(player, stack, block);
            }
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
    }

    @Override
    public void useOnEntity(ServerPlayer player, ItemStack stack, Entity entity) {
        if (allowed(player)) {
            command(player, stack, entity, true);
        }
    }

    private void command(ServerPlayer player, ItemStack stack, Entity entity, boolean inReach) {
        Facility facility = FacilityEvents.facility();
        ChipRecord chip = facility.mindControl().chip(entity.getUUID()).orElse(null);
        if (chip != null) {
            if (player.isSecondaryUseActive() && inReach) {
                extract(player, entity);
            } else {
                select(player, stack, entity, chip);
            }
            return;
        }
        List<UUID> selected = selection(stack);
        if (selected.isEmpty()) {
            ControlTool.tell(player, "no_chip", entity.getDisplayName());
        } else if (!(entity instanceof LivingEntity target) || target instanceof Player || target instanceof SecurityRobot
                || target instanceof OwnableEntity pet && pet.getOwnerUUID() != null) {
            ControlTool.tell(player, "no_target", entity.getDisplayName());
        } else {
            long sent = selected.stream()
                    .filter(id -> facility.mindControl().attack(id, target, player.getGameProfile().getName())).count();
            ControlTool.tell(player, "attack", sent, target.getDisplayName());
        }
    }

    private static void select(ServerPlayer player, ItemStack stack, Entity dinosaur, ChipRecord chip) {
        List<UUID> selected = new ArrayList<>(selection(stack));
        if (selected.remove(dinosaur.getUUID())) {
            ControlTool.tell(player, "deselected", dinosaur.getDisplayName(), selected.size());
        } else if (!chip.active()) {
            ControlTool.tell(player, "chip_off", dinosaur.getDisplayName());
        } else {
            selected.add(dinosaur.getUUID());
            ControlTool.tell(player, "selected", dinosaur.getDisplayName(), selected.size());
        }
        stack.set(ModItems.CONTROL_SELECTION.get(), List.copyOf(selected));
    }

    private static void extract(ServerPlayer player, Entity dinosaur) {
        Facility facility = FacilityEvents.facility();
        if (!player.isCreative() && !facility.gateway().read(dinosaur).asleep()) {
            ControlTool.tell(player, "awake", dinosaur.getDisplayName());
        } else if (facility.mindControl().remove(dinosaur.getUUID())) {
            player.getInventory().placeItemBackInInventory(ModItems.CONTROL_CHIP.toStack());
            ControlTool.tell(player, "removed", dinosaur.getDisplayName());
        }
    }

    /** A group spreads out around the point, so its members do not fight for one spot. */
    private static void send(ServerPlayer player, ItemStack stack, BlockHitResult hit) {
        List<UUID> selected = selection(stack);
        if (selected.isEmpty()) {
            ControlTool.tell(player, "nothing_selected");
            return;
        }
        Facility facility = FacilityEvents.facility();
        Vec3 center = Vec3.atBottomCenterOf(hit.getBlockPos().relative(hit.getDirection()));
        double radius = selected.size() == 1 ? 0 : 1.5 + selected.size();
        List<Vec3> from = new ArrayList<>();
        List<Vec3> places = new ArrayList<>();
        for (int i = 0; i < selected.size(); i++) {
            double angle = Math.PI * 2 * i / selected.size();
            places.add(center.add(radius * Math.cos(angle), 0, radius * Math.sin(angle)));
            from.add(facility.liveDinosaurs().find(selected.get(i)).map(Entity::position).orElse(center));
        }
        uncross(from, places);
        int sent = 0;
        for (int i = 0; i < selected.size(); i++) {
            Vec3 to = places.get(i);
            FacilityPos place = new FacilityPos(player.level().dimension().location().toString(), to.x, to.y, to.z);
            if (facility.mindControl().move(selected.get(i), place)) {
                sent++;
            }
        }
        player.serverLevel().sendParticles(player, ParticleTypes.END_ROD, true, center.x, center.y + 0.3, center.z, 12, 0.3, 0.5, 0.3, 0.02);
        ControlTool.tell(player, "sent", sent);
    }

    /** Swaps places until nobody's way crosses another's. Dinosaurs that meet head-on can block each other. */
    static void uncross(List<Vec3> from, List<Vec3> places) {
        boolean swapped = true;
        while (swapped) {
            swapped = false;
            for (int i = 0; i < from.size(); i++) {
                for (int j = i + 1; j < from.size(); j++) {
                    double now = from.get(i).distanceTo(places.get(i)) + from.get(j).distanceTo(places.get(j));
                    double then = from.get(i).distanceTo(places.get(j)) + from.get(j).distanceTo(places.get(i));
                    if (then < now - 0.01) { // Always shorter in total, so this ends.
                        Collections.swap(places, i, j);
                        swapped = true;
                    }
                }
            }
        }
    }

    /** Rings around selected dinosaurs, visible only to the holder. */
    @Override
    public void inventoryTick(ItemStack stack, Level level, Entity holder, int slot, boolean held) {
        List<UUID> selected = selection(stack);
        if (!level.isClientSide || !held || selected.isEmpty() || holder.tickCount % 3 != 0) {
            return;
        }
        for (Entity dinosaur : level.getEntities(holder, holder.getBoundingBox().inflate(RANGE), entity -> selected.contains(entity.getUUID()))) {
            double radius = 0.4 + dinosaur.getBbWidth() * 0.75;
            int dots = (int) (12 + radius * 12);
            for (int i = 0; i < dots; i++) {
                double angle = Math.PI * 2 * i / dots;
                level.addParticle(RING, dinosaur.getX() + radius * Math.cos(angle), dinosaur.getY() + 0.15,
                        dinosaur.getZ() + radius * Math.sin(angle), 0, 0, 0);
            }
        }
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
        lines.add(Component.translatable("item.mantahcorp.control_remote.count", selection(stack).size()).withStyle(ChatFormatting.AQUA));
        lines.add(Component.translatable("item.mantahcorp.control_remote.help").withStyle(ChatFormatting.GRAY));
        lines.add(Component.translatable("item.mantahcorp.control_remote.help2").withStyle(ChatFormatting.GRAY));
    }
}
