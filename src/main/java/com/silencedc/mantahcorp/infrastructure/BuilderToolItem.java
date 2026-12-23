package com.silencedc.mantahcorp.infrastructure;

import com.silencedc.mantahcorp.access.AccessLevel;
import com.silencedc.mantahcorp.center.ConsoleBlock;
import com.silencedc.mantahcorp.center.ScreenBlock;
import com.silencedc.mantahcorp.facility.Facility;
import com.silencedc.mantahcorp.facility.FacilityEvents;
import com.silencedc.mantahcorp.medical.BayRecord;
import com.silencedc.mantahcorp.medical.MonitorBlock;
import com.silencedc.mantahcorp.registry.ModBlocks;
import com.silencedc.mantahcorp.registry.ModItems;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import org.joml.Vector3f;

import java.util.List;
import java.util.UUID;

/**
 * Connects what people build. Mark two corners of door blocks and they become a door; mark two corners
 * of an elevator car and it becomes an elevator, or of a medical floor for a treatment bay. Mark two finished doors for an airlock, or a control
 * panel and what it should control. Sneaking takes connections apart.
 */
public class BuilderToolItem extends Item {
    private static final DustParticleOptions OUTLINE = new DustParticleOptions(new Vector3f(1, 0.65F, 0.15F), 0.8F);

    public BuilderToolItem(Properties properties) {
        super(properties);
    }

    /** Before the block, which would otherwise answer the click itself. */
    @Override
    public InteractionResult onItemUseFirst(ItemStack stack, UseOnContext context) {
        if (context.getPlayer() instanceof ServerPlayer player && context.getLevel() instanceof ServerLevel level) {
            Facility facility = FacilityEvents.facility();
            if (!facility.accessOf(player).allows(AccessLevel.STAFF)) {
                tell(player, "denied");
            } else if (player.isSecondaryUseActive()) {
                takeApart(player, facility, level, context.getClickedPos());
            } else {
                mark(player, facility, level, stack, context.getClickedPos());
            }
        }
        return InteractionResult.sidedSuccess(context.getLevel().isClientSide);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (player instanceof ServerPlayer serverPlayer && player.isSecondaryUseActive() && stack.has(ModItems.MARKED.get())) {
            stack.remove(ModItems.MARKED.get());
            tell(serverPlayer, "cleared");
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
    }

    private static void mark(ServerPlayer player, Facility facility, ServerLevel level, ItemStack stack, BlockPos pos) {
        BlockState clicked = level.getBlockState(pos);
        if (clicked.getBlock() instanceof MonitorBlock) {
            MonitorBlock.resize(player, level, pos, clicked);
            return;
        }
        GlobalPos marked = stack.get(ModItems.MARKED.get());
        if (marked == null || !marked.dimension().equals(level.dimension())) {
            stack.set(ModItems.MARKED.get(), GlobalPos.of(level.dimension(), pos.immutable()));
            level.playSound(null, pos, SoundEvents.NOTE_BLOCK_HAT.value(), SoundSource.PLAYERS, 0.7F, 1.4F);
            tell(player, "marked");
            return;
        }
        stack.remove(ModItems.MARKED.get());
        String result = connect(facility, level, marked.pos(), pos);
        boolean worked = result.startsWith("connected");
        level.playSound(null, pos, worked ? SoundEvents.BEACON_ACTIVATE : SoundEvents.NOTE_BLOCK_BASS.value(), SoundSource.PLAYERS, 0.7F, worked ? 1.6F : 0.7F);
        tell(player, result);
    }

    /** Returns the last part of the message for the player. */
    public static String connect(Facility facility, ServerLevel level, BlockPos first, BlockPos second) {
        BlockState a = level.getBlockState(first);
        BlockState b = level.getBlockState(second);
        if (a.getBlock() instanceof ControlPanelBlock || b.getBlock() instanceof ControlPanelBlock) {
            BlockPos panel = a.getBlock() instanceof ControlPanelBlock ? first : second;
            UUID target = thing(facility, level, panel == first ? second : first);
            if (target == null) {
                return "nothing_there";
            }
            facility.devices().control(level, panel, target);
            return "connected_panel";
        }
        DoorRecord firstDoor = facility.doors().at(level, first).orElse(null);
        DoorRecord secondDoor = facility.doors().at(level, second).orElse(null);
        if (firstDoor != null && secondDoor != null) {
            if (!facility.doors().pair(firstDoor.id(), secondDoor.id())) {
                return "same_door";
            }
            return facility.doors().door(firstDoor.id()).orElseThrow().airlock().isPresent() ? "connected_airlock" : "connected_no_airlock";
        }
        if (a.getBlock() instanceof DoorBlock && b.getBlock() instanceof DoorBlock) {
            Connection result = facility.doors().connect(level, first, second);
            return result == Connection.CONNECTED ? "connected_door" : result.key();
        }
        if (a.getBlock() instanceof ConsoleBlock && b.getBlock() instanceof ScreenBlock || a.getBlock() instanceof ScreenBlock && b.getBlock() instanceof ConsoleBlock) {
            boolean consoleFirst = a.getBlock() instanceof ConsoleBlock;
            facility.center().connect(level, consoleFirst ? first : second, consoleFirst ? second : first);
            return "connected_console";
        }
        if (a.is(ModBlocks.MEDICAL_FLOOR.get()) && b.is(ModBlocks.MEDICAL_FLOOR.get())) {
            BayRecord bay = facility.bays().at(level, first).orElse(null);
            if (bay != null && bay.floor().contains(second)) {
                facility.bays().turn(bay.id());
                return "connected_bay_turned";
            }
            Connection result = facility.bays().connect(level, first, second);
            return result == Connection.CONNECTED ? "connected_bay" : result.key();
        }
        BlockPos low = BlockPos.min(first, second);
        if (level.getBlockState(low).is(ModBlocks.ELEVATOR_PLATFORM.get())) {
            Connection result = facility.elevators().connect(level, first, second);
            return result == Connection.CONNECTED ? "connected_elevator" : result.key();
        }
        return "nothing_there";
    }

    private static UUID thing(Facility facility, Level level, BlockPos pos) {
        return facility.doors().at(level, pos).map(DoorRecord::id)
                .or(() -> facility.elevators().at(level, pos).map(ElevatorRecord::id)).orElse(null);
    }

    private static void takeApart(ServerPlayer player, Facility facility, ServerLevel level, BlockPos pos) {
        DoorRecord door = facility.doors().at(level, pos).orElse(null);
        ElevatorRecord elevator = facility.elevators().at(level, pos).orElse(null);
        BayRecord bay = facility.bays().at(level, pos).orElse(null);
        if (bay != null) {
            facility.bays().disconnect(bay.id());
            tell(player, "apart_bay");
        } else if (door != null) {
            facility.doors().disconnect(door.id());
            tell(player, "apart_door");
        } else if (elevator != null) {
            facility.elevators().disconnect(elevator.id());
            tell(player, "apart_elevator");
        } else {
            tell(player, "nothing_there");
        }
    }

    private static void tell(ServerPlayer player, String key) {
        player.displayClientMessage(Component.translatable("message.mantahcorp.builder." + key), true);
    }

    /** Outlines the box between the marked block and the one being looked at. Only the holder sees it. */
    @Override
    public void inventoryTick(ItemStack stack, Level level, Entity holder, int slot, boolean held) {
        GlobalPos marked = stack.get(ModItems.MARKED.get());
        if (!level.isClientSide || !held || marked == null || holder.tickCount % 5 != 0 || !marked.dimension().equals(level.dimension())) {
            return;
        }
        AABB box = new AABB(marked.pos());
        if (holder.pick(6, 1, false) instanceof BlockHitResult hit && !level.getBlockState(hit.getBlockPos()).isAir()
                && hit.getBlockPos().closerThan(marked.pos(), 32)) {
            box = box.minmax(new AABB(hit.getBlockPos()));
        }
        box = box.inflate(0.05);
        for (int corner = 0; corner < 4; corner++) {
            boolean first = (corner & 1) == 0;
            boolean second = (corner & 2) == 0;
            line(level, box.minX, first ? box.minY : box.maxY, second ? box.minZ : box.maxZ, box.getXsize(), 0, 0);
            line(level, first ? box.minX : box.maxX, box.minY, second ? box.minZ : box.maxZ, 0, box.getYsize(), 0);
            line(level, first ? box.minX : box.maxX, second ? box.minY : box.maxY, box.minZ, 0, 0, box.getZsize());
        }
    }

    private static void line(Level level, double x, double y, double z, double dx, double dy, double dz) {
        int dots = (int) Math.ceil((dx + dy + dz) * 2.5);
        for (int i = 0; i <= dots; i++) {
            double t = (double) i / dots;
            level.addParticle(OUTLINE, x + dx * t, y + dy * t, z + dz * t, 0, 0, 0);
        }
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
        for (int i = 1; i <= 7; i++) {
            lines.add(Component.translatable("item.mantahcorp.builder_tool.help" + i).withStyle(ChatFormatting.GRAY));
        }
    }
}
