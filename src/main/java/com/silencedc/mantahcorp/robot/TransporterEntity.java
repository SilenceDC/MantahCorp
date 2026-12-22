package com.silencedc.mantahcorp.robot;

import com.silencedc.mantahcorp.facility.FacilityEvents;
import com.silencedc.mantahcorp.medical.BayRecord;
import com.silencedc.mantahcorp.registry.ModItems;
import com.silencedc.mantahcorp.security.UnitOrder;
import com.silencedc.mantahcorp.security.UnitType;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.control.BodyRotationControl;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import software.bernie.geckolib.animation.AnimatableManager;

import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Predicate;
import java.util.stream.Stream;

/**
 * The transporter: a flatbed that carries sleeping dinosaurs, keeps them asleep and treats their wounds.
 * It drives itself and takes its jobs from the same network as all other units. A B.R.A.D. can be assigned to
 * ride at the controls, and a person can take the wheel at any time.
 *
 * <p>Minecraft gives entities square outlines, so only the middle of the truck collides with the world.
 */
public class TransporterEntity extends SecurityRobot {
    public static final double WALK_PACE = 0.15;
    public static final double RUN_PACE = 0.26;
    /** Blocks. The model script has the same numbers in pixels. */
    public static final double LENGTH = 7.4;
    public static final double WIDTH = 3.8;
    private static final double DECK = 19 / 16.0;
    private static final Vec3 DRIVER_SEAT = new Vec3(0.75, DECK, 2.6);
    private static final Vec3 PERSON_SEAT = new Vec3(-0.8, DECK, 2.5);

    /** How close a dinosaur has to be, measured from its edge. */
    static final double WINCH_REACH = 4;
    /** Dinosaurs jump onto walls and fall asleep there. */
    private static final double WINCH_UP = 8;
    private static final double WINCH_DOWN = 3;
    private static final int WINCH_TICKS = 50;
    private static final int TREATMENT_INTERVAL = 20;
    private static final int KEEP_ASLEEP = 100;
    /** Long enough for the truck to be gone again. */
    private static final int SLEEP_AFTERWARDS = 600;
    private static final float TREATMENT = 1;
    private static final float STABLE = 0.5F;
    private static final float STEER = 3;

    /**
     * The dinosaur on the winch, on its way up or down. Not saved: after a restart it lies where it was,
     * and is loaded again if need be.
     */
    @Nullable
    private UUID winched;
    private Vec3 winchFrom = Vec3.ZERO;
    /** Where it is put down, or null while it is pulled aboard. */
    @Nullable
    private Vec3 winchTo;
    private int winchTicks;
    /** Client only: how far the wheels have turned, in radians. */
    private float wheelTurn;
    private float oldWheelTurn;

    public TransporterEntity(EntityType<? extends TransporterEntity> type, Level level) {
        super(type, level);
        moveControl = new TransporterMoveControl(this);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return createRobotAttributes(WALK_PACE).add(Attributes.MAX_HEALTH, 150).add(Attributes.ARMOR, 14)
                .add(Attributes.KNOCKBACK_RESISTANCE, 1).add(Attributes.FOLLOW_RANGE, 96);
    }

    @Override
    protected void registerGoals() {
        super.registerGoals();
        goalSelector.addGoal(0, new ParkedGoal(this));
    }

    @Override
    protected Goal missionGoal() {
        return new TransportGoal(this);
    }

    @Override
    public UnitType unitType() {
        return UnitType.TRANSPORTER;
    }

    @Override
    protected double walkPace() {
        return WALK_PACE;
    }

    @Override
    protected double runPace() {
        return RUN_PACE;
    }

    @Override
    public double roomAcross() {
        return WIDTH;
    }

    @Override
    public double roomAlong() {
        return LENGTH;
    }

    // --- Crew and load ---

    /** The B.R.A.D. at the controls, if there is one. */
    public Optional<BradEntity> driver() {
        for (Entity passenger : getPassengers()) {
            if (passenger instanceof BradEntity brad) {
                return Optional.of(brad);
            }
        }
        return Optional.empty();
    }

    public Optional<LivingEntity> cargo() {
        for (Entity passenger : getPassengers()) {
            if (passenger instanceof LivingEntity living && FacilityEvents.GATEWAY.isDinosaur(living)) {
                return Optional.of(living);
            }
        }
        return Optional.empty();
    }

    public boolean isWinching() {
        return winched != null;
    }

    /** False for a dinosaur that is awake, dead, too far away, or if there is no room. */
    public boolean load(Entity dinosaur) {
        if (isWinching() || cargo().isPresent() || !canLoad(dinosaur)) {
            return false;
        }
        startWinch(dinosaur, null);
        return true;
    }

    private boolean canLoad(Entity dinosaur) {
        if (!FacilityEvents.GATEWAY.isDinosaur(dinosaur) || dinosaur.isPassenger() || !isInReach(dinosaur)) {
            return false;
        }
        var reading = FacilityEvents.GATEWAY.read(dinosaur);
        return reading.asleep() && !reading.carcass();
    }

    boolean isInReach(Entity dinosaur) {
        double above = dinosaur.getY() - getY();
        return position().subtract(dinosaur.position()).horizontalDistance() <= WINCH_REACH + dinosaur.getBbWidth() / 2
                && above > -WINCH_DOWN && above < WINCH_UP;
    }

    /** Puts the load down on free ground beside the truck. False if there is none that is allowed. */
    public boolean unload(Predicate<Vec3> allowed) {
        return unload(allowed, null);
    }

    /** On the side towards the middle of its home, if there is one. Next to the gate it would keep the gate shut. */
    boolean unload(Predicate<Vec3> allowed, @Nullable Vec3 home) {
        LivingEntity cargo = cargo().orElse(null);
        if (cargo == null || isWinching()) {
            return false;
        }
        Vec3 place = freePlace(cargo, allowed, home);
        if (place == null) {
            return false;
        }
        startWinch(cargo, place);
        return true;
    }

    /** Behind the truck if possible, then beside it, then in front. With a home, the nearest to its middle comes first. */
    @Nullable
    private Vec3 freePlace(LivingEntity cargo, Predicate<Vec3> allowed, @Nullable Vec3 home) {
        double half = cargo.getBbWidth() / 2;
        for (double gap = 0.6; gap < 4; gap += 1) {
            double back = LENGTH / 2 + half + gap;
            double side = WIDTH / 2 + half + gap;
            List<Vec3> places = Stream.of(new Vec3(0, 0, -back), new Vec3(side, 0, 0), new Vec3(-side, 0, 0), new Vec3(0, 0, back))
                    .map(offset -> position().add(turned(offset))).toList();
            if (home != null) {
                places = places.stream().sorted(Comparator.comparingDouble(home::distanceToSqr)).toList();
            }
            for (Vec3 place : places) {
                for (int step = 1; step >= -2; step--) {
                    Vec3 candidate = new Vec3(place.x, Math.floor(getY() + 0.5) + step, place.z);
                    AABB box = cargo.getDimensions(cargo.getPose()).makeBoundingBox(candidate).deflate(0.01);
                    boolean floor = !level().noBlockCollision(cargo, box.move(0, -0.2, 0));
                    if (floor && level().noBlockCollision(cargo, box) && allowed.test(candidate)) {
                        return candidate;
                    }
                }
            }
        }
        return null;
    }

    private void startWinch(Entity dinosaur, @Nullable Vec3 to) {
        winched = dinosaur.getUUID();
        winchTicks = 0;
        winchTo = to;
        winchFrom = dinosaur.position();
        if (to != null) {
            dinosaur.stopRiding();
            dinosaur.setPos(winchFrom);
        }
        playSound(SoundEvents.PISTON_EXTEND, 1, 0.5F);
    }

    private void winch() {
        Entity dinosaur = FacilityEvents.running().flatMap(facility -> facility.liveDinosaurs().find(winched)).orElse(null);
        if (dinosaur == null || !FacilityEvents.GATEWAY.read(dinosaur).asleep()) {
            winched = null; // Gone, or awake after all.
            return;
        }
        FacilityEvents.GATEWAY.tranquilize(dinosaur, KEEP_ASLEEP);
        getNavigation().stop();
        double t = (double) ++winchTicks / WINCH_TICKS;
        double eased = t * t * (3 - 2 * t);
        Vec3 to = winchTo != null ? winchTo : position().add(turned(loadPlace(dinosaur)));
        // Up onto the deck first and then along it, or the other way around.
        double lift = winchTo == null ? Math.min(1, eased * 2) : Math.max(0, eased * 2 - 1);
        Vec3 flat = winchFrom.lerp(to, eased);
        dinosaur.setPos(flat.x, Mth.lerp(lift, winchFrom.y, to.y), flat.z);
        dinosaur.setDeltaMovement(Vec3.ZERO);
        dinosaur.resetFallDistance();
        if (winchTicks % 10 == 0) {
            playSound(SoundEvents.CHAIN_STEP, 0.8F, 0.6F);
        }
        if (winchTicks >= WINCH_TICKS) {
            winched = null;
            if (winchTo == null) {
                dinosaur.startRiding(this, true);
            } else {
                FacilityEvents.GATEWAY.tranquilize(dinosaur, SLEEP_AFTERWARDS);
            }
            playSound(SoundEvents.PISTON_CONTRACT, 1, 0.5F);
        }
    }

    /** Keeps the patient asleep and heals it. */
    private void treat() {
        cargo().ifPresent(cargo -> {
            FacilityEvents.GATEWAY.tranquilize(cargo, KEEP_ASLEEP);
            if (cargo.getHealth() < cargo.getMaxHealth()) {
                if (cargo.getHealth() < cargo.getMaxHealth() * healsUpTo()) {
                    cargo.heal(TREATMENT);
                }
            }
        });
    }

    /** With a treatment bay in the facility it only keeps the patient alive, and the bay does the rest. */
    float healsUpTo() {
        return facility().filter(facility -> facility.bays().anyEquipped()).isPresent() ? STABLE : 1;
    }

    // --- Treatment bays ---

    public boolean isDockedAt(BayRecord bay) {
        Vec3 off = position().subtract(bay.dock());
        return bay.floor().isIn(level()) && off.horizontalDistance() < 0.6 && Math.abs(off.y) < 1.2 && Math.abs(Mth.wrapDegrees(getYRot() - bay.yaw())) < 6;
    }

    /** Rolls straight ahead, or backwards with a negative speed. Has to be repeated every tick. */
    void creep(float speed, float yaw) {
        ((TransporterMoveControl) moveControl).creep(speed, yaw);
    }

    /** The last few centimeters, so the deck is where the bay expects it. */
    void settle(Vec3 place, float yaw) {
        Vec3 off = place.subtract(position());
        if (off.horizontalDistanceSqr() > 1e-4) {
            move(MoverType.SELF, new Vec3(off.x * 0.15, 0, off.z * 0.15));
        }
        setYRot(Mth.approachDegrees(getYRot(), yaw, 1));
    }

    // --- Seats ---

    /** An offset to the right, up and forward, in the direction the truck points. */
    private Vec3 turned(Vec3 offset) {
        float yaw = yBodyRot * Mth.DEG_TO_RAD;
        return new Vec3(-Mth.cos(yaw) * offset.x - Mth.sin(yaw) * offset.z, offset.y, -Mth.sin(yaw) * offset.x + Mth.cos(yaw) * offset.z);
    }

    /** The larger the dinosaur, the further back, because its head reaches out over the driver. */
    private static Vec3 loadPlace(Entity dinosaur) {
        return new Vec3(0, DECK, -0.5 - Mth.clamp(dinosaur.getBbWidth() - 1.5, 0, 2.5) * 0.7);
    }

    @Override
    protected boolean canAddPassenger(Entity passenger) {
        if (passenger instanceof BradEntity) {
            return driver().isEmpty();
        }
        return passenger instanceof Player ? getPassengers().stream().noneMatch(Player.class::isInstance) : cargo().isEmpty();
    }

    @Override
    protected void positionRider(Entity passenger, MoveFunction move) {
        boolean person = passenger instanceof Player;
        Vec3 at = position().add(turned(passenger instanceof BradEntity ? DRIVER_SEAT : person ? PERSON_SEAT : loadPlace(passenger)));
        move.accept(passenger, at.x, at.y, at.z);
        if (!person) {
            passenger.setYRot(yBodyRot);
            passenger.setYBodyRot(yBodyRot);
            if (!(passenger instanceof BradEntity)) {
                passenger.setYHeadRot(yBodyRot);
            }
        }
    }

    /** Only people steer. A B.R.A.D. aboard lets the truck steer itself. */
    @Nullable
    @Override
    public LivingEntity getControllingPassenger() {
        for (Entity passenger : getPassengers()) {
            if (passenger instanceof Player player) {
                return player;
            }
        }
        return null;
    }

    @Override
    public Vec3 getDismountLocationForPassenger(LivingEntity passenger) {
        Vec3 beside = position().add(turned(new Vec3(-WIDTH / 2 - 0.6, 0.1, 2.5)));
        AABB box = passenger.getDimensions(passenger.getPose()).makeBoundingBox(beside);
        return level().noBlockCollision(passenger, box) ? beside : position().add(0, DECK + 0.05, 0);
    }

    // --- Driving by hand ---

    @Override
    protected void tickRidden(Player player, Vec3 input) {
        super.tickRidden(player, input);
        float turn = player.zza < 0 ? -player.xxa : player.xxa;
        setRot(getYRot() - turn * STEER, 0);
        yBodyRot = getYRot();
        yHeadRot = getYRot();
    }

    @Override
    protected Vec3 getRiddenInput(Player player, Vec3 input) {
        return hasPower() && !isWinching() ? new Vec3(0, 0, player.zza > 0 ? 1 : player.zza < 0 ? -0.5 : 0) : Vec3.ZERO;
    }

    @Override
    protected float getRiddenSpeed(Player player) {
        return (float) (getAttributeValue(Attributes.MOVEMENT_SPEED) * runFactor());
    }

    @Override
    protected BodyRotationControl createBodyControl() {
        return new BodyRotationControl(this) {
            @Override
            public void clientTick() {
                yBodyRot = getYRot();
            }
        };
    }

    // --- Use ---

    /**
     * Use: take the wheel, or hand it to a B.R.A.D. that follows you. Sneak and use: load the nearest
     * sleeping dinosaur, or put the load down.
     */
    @Override
    protected InteractionResult mobInteract(Player player, InteractionHand hand) {
        ItemStack held = player.getItemInHand(hand);
        if (held.is(Items.NAME_TAG) || held.is(ModItems.PATROL_PLANNER.get()) || held.is(Items.REDSTONE)) {
            return super.mobInteract(player, hand);
        }
        if (player instanceof ServerPlayer serverPlayer && hand == InteractionHand.MAIN_HAND && obeys(serverPlayer)) {
            if (player.isSecondaryUseActive()) {
                tell(player, handleLoad());
                return InteractionResult.CONSUME;
            }
            BradEntity brad = follower(player);
            if (brad != null && driver().isEmpty()) {
                brad.drive(this);
                tell(player, "driver_assigned", brad.getDisplayName());
            } else {
                player.startRiding(this);
            }
        }
        return InteractionResult.sidedSuccess(level().isClientSide);
    }

    private String handleLoad() {
        if (isWinching()) {
            return "winch_busy";
        }
        if (cargo().isPresent()) {
            return unload(place -> true) ? "unloading" : "no_room";
        }
        return FacilityEvents.facility().liveDinosaurs().all().stream()
                .filter(dinosaur -> dinosaur.level() == level() && canLoad(dinosaur))
                .min(Comparator.comparingDouble(this::distanceToSqr)).filter(this::load).isPresent() ? "loading" : "nothing_to_load";
    }

    @Nullable
    private BradEntity follower(Player player) {
        return level().getEntitiesOfClass(BradEntity.class, getBoundingBox().inflate(16),
                        brad -> brad.order() == UnitOrder.FOLLOW && brad.leader() == player)
                .stream().min(Comparator.comparingDouble(this::distanceToSqr)).orElse(null);
    }

    // --- Work ---

    /** With a person at the wheel, or with a load of somebody else's, it is not available. */
    @Override
    public boolean isOperational() {
        boolean free = cargo().map(cargo -> facility().filter(f -> f.security().incident(cargo.getUUID()).isPresent()).isPresent()).orElse(true);
        return super.isOperational() && getControllingPassenger() == null && free;
    }

    @Override
    public String activity() {
        if (!hasPower()) {
            return "no_power";
        }
        if (cargo().isPresent()) {
            return "transporting";
        }
        if (getControllingPassenger() != null) {
            return "driven";
        }
        return super.activity();
    }

    /** Where a person parks it is where it belongs from now on. */
    @Override
    protected void removePassenger(Entity passenger) {
        super.removePassenger(passenger);
        if (passenger instanceof Player && !level().isClientSide && order() == UnitOrder.STAY) {
            order(UnitOrder.STAY, null);
        }
    }

    @Override
    public void tick() {
        super.tick();
        if (level().isClientSide) {
            oldWheelTurn = wheelTurn;
            float yaw = yBodyRot * Mth.DEG_TO_RAD;
            double ahead = -Mth.sin(yaw) * (getX() - xo) + Mth.cos(yaw) * (getZ() - zo);
            wheelTurn += (float) (ahead / 0.45);
            return;
        }
        if (isWinching()) {
            winch();
        } else if (tickCount % TREATMENT_INTERVAL == 0) {
            treat();
            refreshDimensions();
        }
    }

    /** Client only, in radians. */
    public float wheelTurn(float partialTick) {
        return Mth.lerp(partialTick, oldWheelTurn, wheelTurn);
    }

    /** Taller with a load, so it does not plan a way under something the dinosaur would hit. */
    @Override
    protected EntityDimensions getDefaultDimensions(Pose pose) {
        EntityDimensions empty = super.getDefaultDimensions(pose);
        float load = 0;
        for (Entity passenger : getPassengers()) {
            if (!(passenger instanceof Player)) {
                load = Math.max(load, passenger.getBbHeight() * 0.7F); // It lies down.
            }
        }
        return load == 0 ? empty : EntityDimensions.scalable(empty.width(), empty.height() + load).withEyeHeight(empty.eyeHeight());
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    public AABB getBoundingBoxForCulling() {
        return getBoundingBox().inflate(3);
    }

    // --- Sound, from the base game until the original sounds are made ---

    @Override
    protected void playStepSound(BlockPos pos, BlockState state) {
        playSound(SoundEvents.MINECART_RIDING, 0.12F, 0.6F);
    }

    @Nullable
    @Override
    protected SoundEvent getAmbientSound() {
        return null;
    }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {} // The renderer turns the wheels.
}
