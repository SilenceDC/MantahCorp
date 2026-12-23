package com.silencedc.mantahcorp.medical;

import com.silencedc.mantahcorp.registry.ModBlocks;
import com.silencedc.mantahcorp.registry.ModSounds;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import software.bernie.geckolib.animatable.GeoBlockEntity;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.util.GeckoLibUtil;

/** Knows where the patient is. Clients work out how the arm moves there. */
public class TreatmentArmBlockEntity extends BlockEntity implements GeoBlockEntity {
    private static final double MOVED = 0.15;
    private static final float QUICKNESS = 0.12F;

    private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);
    /** Where it works, or null while it rests. */
    @Nullable
    private Vec3 work;
    // Client only.
    private ArmPose pose = ArmPose.resting(0);
    private ArmPose oldPose = pose;
    private int age;

    public TreatmentArmBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlocks.ARM_ENTITY.get(), pos, state);
    }

    @Nullable
    public Vec3 work() {
        return work;
    }

    public void work(@Nullable Vec3 at) {
        if (at == null ? work == null : work != null && at.closerThan(work, MOVED)) {
            return;
        }
        work = at;
        setChanged();
        if (level != null) {
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
        }
    }

    void animate() {
        age++;
        oldPose = pose;
        ArmPose goal = ArmPose.resting(pose.yaw());
        if (work != null) {
            // Every arm has its own rhythm, going from one wound to the next.
            double t = (age + worldPosition.hashCode() % 97) * 0.045;
            Vec3 to = work.subtract(Vec3.atBottomCenterOf(worldPosition));
            goal = ArmPose.reaching(to.x + Math.sin(t) * 0.45, to.y + 0.35 + Math.sin(t * 2.3) * 0.18, to.z + Math.cos(t * 1.4) * 0.45);
        }
        pose = pose.towards(goal, QUICKNESS);
        if (work != null && level != null && (age + worldPosition.hashCode() % 97) % 70 == 0) {
            level.playLocalSound(work.x, work.y, work.z, ModSounds.TREATMENT.get(), SoundSource.BLOCKS, 0.7F, 0.95F + level.random.nextFloat() * 0.1F, false);
        }
    }

    public ArmPose pose(float partialTick) {
        return oldPose.towards(pose, partialTick);
    }

    public int age() {
        return age;
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        if (work != null) {
            tag.putDouble("X", work.x);
            tag.putDouble("Y", work.y);
            tag.putDouble("Z", work.z);
        }
        tag.putBoolean("Working", work != null);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        work = tag.getBoolean("Working") ? new Vec3(tag.getDouble("X"), tag.getDouble("Y"), tag.getDouble("Z")) : null;
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        return saveCustomOnly(registries);
    }

    @Override
    public ClientboundBlockEntityDataPacket getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {}

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return cache;
    }
}
