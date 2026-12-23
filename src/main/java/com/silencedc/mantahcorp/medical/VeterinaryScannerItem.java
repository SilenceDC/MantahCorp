package com.silencedc.mantahcorp.medical;

import com.silencedc.mantahcorp.access.AccessLevel;
import com.silencedc.mantahcorp.control.ControlTool;
import com.silencedc.mantahcorp.facility.Facility;
import com.silencedc.mantahcorp.facility.FacilityEvents;
import com.silencedc.mantahcorp.network.MedicalPayloads;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3f;

import java.util.List;

/** Hold it on a dinosaur, also from a distance, until the ring of light has gone over the whole body. */
public class VeterinaryScannerItem extends Item implements ControlTool {
    public static final int DURATION = 32;
    private static final double RANGE = 16;
    private static final int RING = 28;
    private static final DustParticleOptions LIGHT = new DustParticleOptions(new Vector3f(0.35F, 0.95F, 1), 1);

    public VeterinaryScannerItem(Properties properties) {
        super(properties);
    }

    @Override
    public int getUseDuration(ItemStack stack, LivingEntity holder) {
        return DURATION;
    }

    @Override
    public UseAnim getUseAnimation(ItemStack stack) {
        return UseAnim.NONE; // The scanner itself lights up, see its item model.
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        if (player instanceof ServerPlayer serverPlayer) {
            begin(serverPlayer, hand);
        }
        return InteractionResultHolder.consume(player.getItemInHand(hand));
    }

    @Override
    public void useOnEntity(ServerPlayer player, ItemStack stack, Entity entity) {
        begin(player, player.getMainHandItem() == stack ? InteractionHand.MAIN_HAND : InteractionHand.OFF_HAND);
    }

    /** The server tells the client that it is in use. */
    private static void begin(ServerPlayer player, InteractionHand hand) {
        if (player.isUsingItem()) {
            return;
        }
        if (!FacilityEvents.facility().accessOf(player).allows(AccessLevel.STAFF)) {
            ControlTool.tell(player, "denied");
        } else if (target(player) == null) {
            player.displayClientMessage(Component.translatable("message.mantahcorp.medical.no_target"), true);
        } else {
            player.startUsingItem(hand);
            player.serverLevel().playSound(null, player.blockPosition(), SoundEvents.BEACON_POWER_SELECT, SoundSource.PLAYERS, 0.4F, 1.8F);
        }
    }

    @Nullable
    private static Entity target(Player player) {
        Facility facility = FacilityEvents.facility();
        Vec3 from = player.getEyePosition();
        Vec3 to = from.add(player.getViewVector(1).scale(RANGE));
        HitResult wall = player.pick(RANGE, 1, false);
        if (wall.getType() != HitResult.Type.MISS) {
            to = wall.getLocation();
        }
        var hit = ProjectileUtil.getEntityHitResult(player.level(), player, from, to, player.getBoundingBox().expandTowards(to.subtract(from)).inflate(1),
                entity -> facility.gateway().isDinosaur(entity) && entity.isAlive());
        return hit == null ? null : hit.getEntity();
    }

    @Override
    public void onUseTick(Level level, LivingEntity holder, ItemStack stack, int left) {
        if (!(holder instanceof ServerPlayer player) || !(level instanceof ServerLevel serverLevel) || left % 2 != 0) {
            return;
        }
        Entity dinosaur = target(player);
        if (dinosaur != null) {
            sweep(serverLevel, dinosaur, 1 - (double) left / DURATION);
            if (left % 8 == 0) {
                level.playSound(null, player.blockPosition(), SoundEvents.NOTE_BLOCK_BIT.value(), SoundSource.PLAYERS, 0.25F, 1.9F - left / 40F);
            }
        }
    }

    /** One ring around the body, at a part of its height. */
    private static void sweep(ServerLevel level, Entity dinosaur, double part) {
        double radius = dinosaur.getBbWidth() * 0.75;
        double y = dinosaur.getY() + dinosaur.getBbHeight() * part;
        for (int i = 0; i < RING; i++) {
            double angle = 2 * Math.PI * i / RING;
            level.sendParticles(LIGHT, dinosaur.getX() + Math.cos(angle) * radius, y, dinosaur.getZ() + Math.sin(angle) * radius, 1, 0, 0, 0, 0);
        }
    }

    @Override
    public ItemStack finishUsingItem(ItemStack stack, Level level, LivingEntity holder) {
        if (holder instanceof ServerPlayer player) {
            Entity dinosaur = target(player);
            if (dinosaur == null) {
                player.displayClientMessage(Component.translatable("message.mantahcorp.medical.lost"), true);
            } else {
                level.playSound(null, player.blockPosition(), SoundEvents.BEACON_ACTIVATE, SoundSource.PLAYERS, 0.4F, 2);
                scan(player, dinosaur);
            }
        }
        return stack;
    }

    /** Shows the result to the player. */
    public static ScanReport scan(ServerPlayer player, Entity dinosaur) {
        ScanReport report = FacilityEvents.facility().scan(dinosaur);
        PacketDistributor.sendToPlayer(player, new MedicalPayloads.ShowScan(report));
        return report;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
        lines.add(Component.translatable("item.mantahcorp.veterinary_scanner.help1").withStyle(ChatFormatting.GRAY));
        lines.add(Component.translatable("item.mantahcorp.veterinary_scanner.help2").withStyle(ChatFormatting.GRAY));
    }
}
