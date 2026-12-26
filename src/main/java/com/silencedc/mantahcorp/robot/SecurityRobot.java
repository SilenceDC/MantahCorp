package com.silencedc.mantahcorp.robot;

import com.silencedc.mantahcorp.MantahCorp;
import com.silencedc.mantahcorp.access.AccessLevel;
import com.silencedc.mantahcorp.core.FacilityPos;
import com.silencedc.mantahcorp.facility.Facility;
import com.silencedc.mantahcorp.facility.FacilityEvents;
import com.silencedc.mantahcorp.facility.Rounds;
import com.silencedc.mantahcorp.lab.MachineRecord;
import com.silencedc.mantahcorp.lab.Project;
import com.silencedc.mantahcorp.lab.Upgrade;
import com.silencedc.mantahcorp.registry.ModItems;
import com.silencedc.mantahcorp.registry.ModSounds;
import com.silencedc.mantahcorp.security.Incident;
import com.silencedc.mantahcorp.security.ReleaseReason;
import com.silencedc.mantahcorp.security.SecurityUnit;
import com.silencedc.mantahcorp.security.UnitOrder;
import com.silencedc.mantahcorp.security.UnitRecord;
import net.minecraft.Util;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.LongArrayTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WrappedGoal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.pathfinder.PathType;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.animation.AnimationController;
import software.bernie.geckolib.animation.PlayState;
import software.bernie.geckolib.animation.RawAnimation;
import software.bernie.geckolib.util.GeckoLibUtil;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;

/**
 * What every robot shares, on the ground or in the air: a standing order, a battery, a place in the facility, and the
 * behaviors that follow from them. Goals are ranked: power first, then incidents, charging, and the
 * standing order last, so a robot always returns to its order by itself.
 */
public abstract class SecurityRobot extends PathfinderMob implements SecurityUnit, GeoEntity {
    /** Below this it goes to charge by itself, unless it is on an incident. */
    public static final float LOW_BATTERY = 0.25F;
    static final float CHARGED = 0.95F;
    /** One Minecraft day of walking on a full battery. */
    private static final float WALKING_DRAIN = 1F / 24000;
    private static final float RUNNING_DRAIN = WALKING_DRAIN * 2.5F;
    private static final float WAITING_DRAIN = WALKING_DRAIN * 0.4F;
    private static final float STANDBY_DRAIN = WALKING_DRAIN * 0.1F;
    /** Two minutes from empty to full. */
    static final float CHARGE_RATE = 1F / 2400;
    private static final float REDSTONE_CHARGE = 0.1F;
    /** Health from one set of repair parts. */
    private static final float REPAIRED = 12;

    private static final RawAnimation IDLE = RawAnimation.begin().thenLoop("idle");
    private static final RawAnimation IDLE_CHECK = RawAnimation.begin().thenLoop("idle_check");
    /** The clip lasts five seconds. */
    private static final int CHECK_TICKS = 100;
    private static final int CHECK_EVERY = 900;
    private static final RawAnimation WALK = RawAnimation.begin().thenLoop("walk");
    private static final RawAnimation RUN = RawAnimation.begin().thenLoop("run");
    private static final RawAnimation TURN = RawAnimation.begin().thenLoop("turn");
    private static final RawAnimation SIT = RawAnimation.begin().thenLoop("sit");
    private static final RawAnimation CHARGE = RawAnimation.begin().thenLoop("charge");
    private static final RawAnimation JAW_OPEN = RawAnimation.begin().thenLoop("alert");

    private static final double SIGHT = 24;
    private static final double OUT_OF_WATER = 0.35;
    private static final double SIGHT_WITH_SENSORS = 40;
    private static final float SERVOS = 1.2F;
    private static final float TIRED = 0.8F;
    private static final float SMOOTHED = 0.25F;
    private static final ResourceLocation UPGRADED = MantahCorp.id("upgrade");
    private static final int UPDATE_INTERVAL = 20;

    private static final EntityDataAccessor<Byte> STANCE = SynchedEntityData.defineId(SecurityRobot.class, EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Boolean> ALERT = SynchedEntityData.defineId(SecurityRobot.class, EntityDataSerializers.BOOLEAN);

    private float battery = 1;
    /** From 0 to 1, if this world wants robots to wear out. */
    private float wear;
    private float wearPerCharge;
    private MachineRecord machine = MachineRecord.fresh(Util.NIL_UUID);
    private boolean inWorkshop;
    private UnitOrder order = UnitOrder.STAY;
    /** What it goes back to once it is charged. */
    private UnitOrder afterCharging = UnitOrder.STAY;
    /** Somebody gave it an order while it was charging. */
    private boolean wanted;
    @Nullable
    private UUID leader;
    /** The spot to guard. Null until the robot first stands somewhere. */
    @Nullable
    private BlockPos post;
    private List<BlockPos> route = List.of();
    private int routeIndex;
    /** The area it walks around in when that is its order. */
    @Nullable
    private UUID beat;
    @Nullable
    private Incident mission;
    private boolean connected;
    private String shownActivity = "";
    /** Supplies on their way from a depot. */
    private ItemStack cargo = ItemStack.EMPTY;
    private final AnimatableInstanceCache animations = GeckoLibUtil.createInstanceCache(this);
    /** Client only: smoothed, because positions arrive unevenly over the network. */
    private static final int GROWL_PAUSE = 400;
    private static final int SETTLED = 40;
    private int growlAt;
    private static final double SPRINT = 2.2;
    private double shownPace;
    private float shownTurn;
    private static final float MOST_LEAN = 9;
    private float lean;
    private float oldLean;

    protected SecurityRobot(EntityType<? extends SecurityRobot> type, Level level) {
        super(type, level);
        // What closed facility doors claim to be. They open when a robot comes.
        setPathfindingMalus(PathType.UNPASSABLE_RAIL, 0);
        setPathfindingMalus(PathType.WATER, 16);
    }

    /**
     * Ground speeds in blocks per tick at which the feet do not slide. The model scripts print them, and
     * in-game tests measure that the robot really moves this fast.
     */
    protected abstract double walkPace();

    protected abstract double runPace();

    /** Speed factor for running, relative to walking. */
    public double runFactor() {
        return attributeFor(runPace()) / attributeFor(walkPace());
    }

    /** What a move control needs for this many blocks a tick. */
    double factorFor(double pace) {
        return attributeFor(pace) / attributeFor(walkPace());
    }

    /** Beside a car it goes all out. Too much for its battery, and for the furniture, at any other time. */
    public double sprintPace() {
        return runPace() * SPRINT;
    }

    /** Called while the robot is still being constructed. */
    final Travel newTravel() {
        return new RouteTravel(this);
    }

    Travel wayOfMoving() {
        return new GroundTravel(this);
    }

    /** True while it is on its way somewhere. Doors open for it then, but not while it stands beside them. */
    public boolean isTravelling() {
        return !getNavigation().isDone() || getDeltaMovement().horizontalDistanceSqr() > 0.0025;
    }

    /** The room it needs, which can be more than its hitbox shows. */
    public double roomAcross() {
        return getBbWidth();
    }

    public double roomAlong() {
        return getBbWidth();
    }

    /** Where it goes to be at a place that is given as a spot on the ground. */
    Vec3 workingPlace(Vec3 ground) {
        return ground;
    }

    /** The spot to guard when it is told to stay here. */
    BlockPos postHere() {
        return blockPosition();
    }

    /** How far it may drift from its post before it goes back. */
    double postSlack() {
        return 2.5;
    }

    /** How high above a station it arrives before it settles on it. */
    double dockingHeight() {
        return 0;
    }

    /** What the robot does while the security network has assigned it an incident. */
    protected Goal missionGoal() {
        return new TrackDinosaurGoal(this);
    }

    protected static AttributeSupplier.Builder createRobotAttributes(double walkPace) {
        return Mob.createMobAttributes()
                .add(Attributes.KNOCKBACK_RESISTANCE, 0.5)
                .add(Attributes.STEP_HEIGHT, 1)
                .add(Attributes.WATER_MOVEMENT_EFFICIENCY, 1)
                .add(Attributes.FOLLOW_RANGE, 48)
                .add(Attributes.MOVEMENT_SPEED, attributeFor(walkPace));
    }

    /**
     * Minecraft applies a mob's speed twice (as input and as strength), then ground friction leaves
     * 0.6 x 0.91 of it each tick. Solving for the steady state gives the attribute for a pace.
     */
    private static double attributeFor(double pace) {
        return Math.sqrt(pace * (1 - 0.6 * 0.91) / 0.98);
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(0, new PowerOffGoal(this));
        goalSelector.addGoal(1, new FloatGoal(this));
        goalSelector.addGoal(1, new ClearShaftGoal(this));
        goalSelector.addGoal(2, missionGoal());
        goalSelector.addGoal(2, new ConvoyGoal(this));
        goalSelector.addGoal(3, new LeaveWaterGoal(this));
        goalSelector.addGoal(3, new ChargeGoal(this));
        goalSelector.addGoal(3, new WorkshopGoal(this));
        goalSelector.addGoal(4, new StandbyGoal(this));
        goalSelector.addGoal(4, new FollowLeaderGoal(this));
        goalSelector.addGoal(4, new PatrolGoal(this));
        goalSelector.addGoal(4, new RoundsGoal(this));
        goalSelector.addGoal(4, new InspectGoal(this));
        goalSelector.addGoal(4, new KeepPostGoal(this));
        goalSelector.addGoal(6, new LookAtPlayerGoal(this, Player.class, 8));
        goalSelector.addGoal(7, new RandomLookAroundGoal(this));
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(STANCE, (byte) 0);
        builder.define(ALERT, false);
    }

    // --- Orders ---

    public UnitOrder order() {
        return order;
    }

    @Override
    public boolean order(UnitOrder order, @Nullable UUID issuedBy) {
        if (order == UnitOrder.PATROL && route.size() < 2 || order == UnitOrder.FOLLOW && issuedBy == null || order == UnitOrder.INSPECT && beat == null) {
            return false;
        }
        boolean inspected = this.order == UnitOrder.INSPECT;
        if (order == UnitOrder.CHARGE && this.order != UnitOrder.CHARGE) {
            boolean goesOn = this.order == UnitOrder.PATROL || this.order == UnitOrder.ROUNDS || this.order == UnitOrder.INSPECT;
            afterCharging = goesOn ? this.order : UnitOrder.STAY;
            if (post == null || !goesOn && this.order != UnitOrder.STAY) {
                post = postHere();
            }
        }
        wanted = order != UnitOrder.CHARGE;
        this.order = order;
        leader = order == UnitOrder.FOLLOW ? issuedBy : null;
        // From an area it goes back to where it stood before.
        if (order == UnitOrder.STAY && (!inspected || post == null) || order == UnitOrder.ROUNDS) {
            post = besideStation().orElseGet(this::postHere); // Rounds go around it.
        }
        return true;
    }

    @Override
    public boolean inspect(UUID area) {
        UUID before = beat;
        beat = area;
        if (order(UnitOrder.INSPECT, null)) {
            return true;
        }
        beat = before;
        return false;
    }

    @Override
    public Optional<UUID> inspects() {
        return order == UnitOrder.INSPECT ? Optional.ofNullable(beat) : Optional.empty();
    }

    /** Sets the waypoints and starts walking them. Refuses fewer than two. */
    @Override
    public boolean patrol(List<BlockPos> waypoints) {
        if (waypoints.size() < 2) {
            return false;
        }
        route = List.copyOf(waypoints);
        routeIndex = 0;
        return order(UnitOrder.PATROL, null);
    }

    @Override
    public boolean guard(BlockPos ground) {
        if (!order(UnitOrder.STAY, null)) {
            return false;
        }
        post = postAt(ground);
        return true;
    }

    /** The spot to guard above a place on the ground. */
    BlockPos postAt(BlockPos ground) {
        return ground;
    }

    @Override
    public List<BlockPos> patrolRoute() {
        return order == UnitOrder.PATROL ? route : List.of();
    }

    List<BlockPos> route() {
        return route;
    }

    int routeIndex() {
        return routeIndex;
    }

    void advanceRoute() {
        routeIndex = (routeIndex + 1) % route.size();
    }

    @Nullable
    BlockPos post() {
        return post;
    }

    @Nullable
    Player leader() {
        return leader == null ? null : level().getPlayerByUUID(leader);
    }

    @Nullable
    Incident mission() {
        return mission;
    }

    // --- Body ---

    public RobotStance stance() {
        return RobotStance.VALUES[entityData.get(STANCE)];
    }

    public void setStance(RobotStance stance) {
        RobotStance before = stance();
        // Not for what it was doing before the world was saved.
        if (stance != before && !level().isClientSide && tickCount > SETTLED) {
            if (stance == RobotStance.OFF) {
                playSound(ModSounds.ROBOT_POWER_DOWN.get(), 1, 1);
            } else if (stance == RobotStance.CHARGING) {
                playSound(ModSounds.ROBOT_DOCK.get(), 0.8F, 1);
            } else if (before == RobotStance.OFF || before == RobotStance.CHARGING) {
                playSound(ModSounds.ROBOT_POWER_UP.get(), 0.8F, 1);
            }
        }
        entityData.set(STANCE, (byte) stance.ordinal());
    }

    /** True while it deals with an escaped dinosaur. */
    public boolean isAlert() {
        return entityData.get(ALERT);
    }

    public void setAlert(boolean alert) {
        if (alert && !isAlert() && growls() && !level().isClientSide && tickCount >= growlAt) {
            growlAt = tickCount + GROWL_PAUSE;
            playSound(ModSounds.ROBOT_ALERT.get(), 1, stepPitch());
        }
        entityData.set(ALERT, alert);
    }

    /** Client only: degrees, to the side it turns to. */
    public float lean(float partialTick) {
        return Mth.lerp(partialTick, oldLean, lean);
    }

    /** Client only: blocks per tick, smoothed. */
    public double shownPace() {
        return shownPace;
    }

    /** True while something glows inside its mouth. */
    public boolean isMouthLit() {
        return false;
    }

    // --- Supplies ---

    public ItemStack carried() {
        return cargo;
    }

    void setCarried(ItemStack cargo) {
        this.cargo = cargo;
    }

    // --- Battery ---

    @Override
    public float batteryLevel() {
        return battery;
    }

    public void setBattery(float level) {
        battery = Mth.clamp(level, 0, 1);
    }

    public boolean hasPower() {
        return battery > 0;
    }

    private void drainBattery() {
        double pace = Math.hypot(getX() - xo, getZ() - zo);
        float drain = switch (stance()) {
            case CHARGING -> 0;
            case SITTING, OFF -> STANDBY_DRAIN;
            case STANDING -> pace < 0.01 ? WAITING_DRAIN : pace > (walkPace() + runPace()) / 2 ? RUNNING_DRAIN : WALKING_DRAIN;
        };
        setBattery(battery - (machine.has(Upgrade.BATTERY) ? drain / 2 : drain));
        wear = Math.min(1, wear + drain * wearPerCharge);
    }

    /** Whoever charges stands on a pad that others need as well. */
    private Optional<BlockPos> besideStation() {
        return stance() == RobotStance.CHARGING && level() instanceof ServerLevel level ? Rounds.beside(level, blockPosition()).map(this::postAt) : Optional.empty();
    }

    /** What it does once it is charged, or right now if it does not charge. */
    final UnitOrder dutyOrder() {
        return order == UnitOrder.CHARGE ? afterCharging : order;
    }

    /** Goes on with an earlier order at an earlier place. */
    final void resume(UnitOrder order, @Nullable BlockPos post) {
        this.order = order;
        this.post = post;
    }

    void beginCharging() {
        wanted = false;
    }

    /** Whether somebody waits for it, so that it leaves with less than a full battery. */
    boolean isWanted() {
        return wanted;
    }

    /** Full. It is ready for the next task, and until then goes on with what it did before. */
    void endCharging() {
        if (order == UnitOrder.CHARGE) {
            order = afterCharging;
        }
    }

    // --- Workshop ---

    public float wear() {
        return wear;
    }

    public void setWear(float wear) {
        this.wear = Mth.clamp(wear, 0, 1);
    }

    /** How fast it is, compared with a new one. */
    public float vigor() {
        return (machine.has(Upgrade.SERVOS) ? SERVOS : 1) * (wear > MachineRecord.TIRED ? TIRED : 1);
    }

    void setInWorkshop(boolean inWorkshop) {
        this.inWorkshop = inWorkshop;
    }

    /** As good as new. */
    public void repair() {
        wear = 0;
        setHealth(getMaxHealth());
        playSound(ModSounds.TOOL_DONE.get(), 1, 1);
    }

    /** Applies what is built in. It is as healthy afterwards as before, in proportion. */
    public void refit(MachineRecord machine) {
        this.machine = machine;
        float health = getHealth() / getMaxHealth();
        float before = getMaxHealth();
        boost(Attributes.MAX_HEALTH, machine.has(Upgrade.ARMOR) ? 0.5 : 0, AttributeModifier.Operation.ADD_MULTIPLIED_BASE);
        boost(Attributes.ARMOR, machine.has(Upgrade.ARMOR) ? 4 : 0, AttributeModifier.Operation.ADD_VALUE);
        // See attributeFor: twice the attribute is four times the pace.
        boost(Attributes.MOVEMENT_SPEED, Math.sqrt(vigor()) - 1, AttributeModifier.Operation.ADD_MULTIPLIED_BASE);
        if (before != getMaxHealth()) {
            setHealth(health * getMaxHealth());
        }
    }

    private void boost(Holder<Attribute> attribute, double by, AttributeModifier.Operation operation) {
        AttributeInstance instance = getAttribute(attribute);
        if (instance == null) {
            return;
        }
        AttributeModifier now = instance.getModifier(UPGRADED);
        if (Math.abs(by) < 1e-6) {
            instance.removeModifier(UPGRADED);
        } else if (now == null || Math.abs(now.amount() - by) > 1e-6) {
            instance.addOrReplacePermanentModifier(new AttributeModifier(UPGRADED, by, operation));
        }
    }

    /** Gas and pulses work longer if the laboratory found out how. */
    int sedation(int ticks) {
        return facility().filter(facility -> facility.laboratory().knows(Project.SEDATION)).isPresent() ? 2 * ticks : ticks;
    }

    // --- Life in the world ---

    @Override
    public void tick() {
        super.tick();
        if (level().isClientSide) {
            shownPace = Mth.lerp(0.4, shownPace, Math.hypot(getX() - xo, getZ() - zo));
            float turned = Mth.wrapDegrees(yBodyRot - yBodyRotO);
            shownTurn = Mth.lerp(0.4F, shownTurn, Math.abs(turned));
            oldLean = lean;
            lean = Mth.lerp(0.15F, lean, Mth.clamp(turned * (float) (shownPace / runPace()) * 1.1F, -MOST_LEAN, MOST_LEAN));
            return;
        }
        if (isRemoved()) {
            return;
        }
        connect();
        if (!isNoAi()) {
            drainBattery();
        }
    }

    @Override
    protected void customServerAiStep() {
        super.customServerAiStep();
        // Steps are only climbed from the ground, so at a shore it needs a push out of the water.
        if (isInWater() && horizontalCollision && !isNoGravity()) {
            setDeltaMovement(getDeltaMovement().x, OUT_OF_WATER, getDeltaMovement().z);
        }
        if (post == null && (onGround() || isNoGravity())) {
            post = postHere();
        }
        if ((tickCount + getId()) % UPDATE_INTERVAL == 0) {
            FacilityEvents.running().ifPresent(this::updateFromFacility);
        }
    }

    private void updateFromFacility(Facility facility) {
        // Name tags rename the unit everywhere, including on the tablet.
        UnitRecord record = facility.data().unit(getUUID());
        if (record != null && getCustomName() != null && !record.name().equals(getCustomName().getString())) {
            facility.renameUnit(getUUID(), getCustomName().getString());
        }
        if (!activity().equals(shownActivity)) {
            shownActivity = activity();
            facility.unitChanged();
        }
        wearPerCharge = facility.data().settings().lab().wear().perCharge;
        if (wearPerCharge == 0) {
            wear = 0;
        }
        refit(facility.workshop().machine(getUUID()));
        facility.workshop().observe(this);
        double sight = machine.has(Upgrade.SENSORS) ? SIGHT_WITH_SENSORS : SIGHT;
        if (stance() == RobotStance.STANDING) {
            for (Entity dinosaur : facility.liveDinosaurs().all()) {
                if (dinosaur.level() == level() && distanceToSqr(dinosaur) < sight * sight) {
                    facility.reportStray(this, dinosaur, () -> hasLineOfSight(dinosaur));
                }
            }
        }
    }

    /** Robots can load before the facility has started, so this is retried until it works. */
    public void connect() {
        if (!connected) {
            FacilityEvents.running().ifPresent(facility -> {
                connected = true;
                setCustomName(Component.literal(facility.connect(this).name()));
            });
        }
    }

    /** Before it is put into storage. */
    public void pack() {
        goalSelector.getAvailableGoals().forEach(WrappedGoal::stop);
        getNavigation().stop();
        setDeltaMovement(Vec3.ZERO);
        setStance(RobotStance.STANDING);
        setAlert(false);
    }

    /** Lets running goals clean up, for example switching off the station it was charging on. */
    @Override
    public void die(DamageSource source) {
        super.die(source);
        if (!level().isClientSide && !cargo.isEmpty()) {
            spawnAtLocation(cargo);
            cargo = ItemStack.EMPTY;
        }
        goalSelector.getAvailableGoals().forEach(WrappedGoal::stop);
    }

    @Override
    public void onRemovedFromLevel() {
        super.onRemovedFromLevel();
        if (connected) {
            connected = false;
            boolean destroyed = getRemovalReason() != null && getRemovalReason().shouldDestroy();
            FacilityEvents.running().ifPresent(facility -> facility.disconnect(this, destroyed));
        }
    }

    /** Use: follow me, or stay here. Sneak and use: stand by, or get up. Redstone gives some charge. */
    @Override
    protected InteractionResult mobInteract(Player player, InteractionHand hand) {
        ItemStack held = player.getItemInHand(hand);
        if (held.is(Items.NAME_TAG) || held.is(ModItems.PATROL_PLANNER.get())) {
            return InteractionResult.PASS;
        }
        if (player instanceof ServerPlayer serverPlayer && hand == InteractionHand.MAIN_HAND) {
            if (!obeys(serverPlayer)) {
                return InteractionResult.CONSUME;
            }
            if (held.is(Items.REDSTONE) && battery < 1) {
                setBattery(battery + REDSTONE_CHARGE);
                held.consume(1, player);
                tell(player, "charged", Math.round(battery * 100));
                return InteractionResult.CONSUME;
            }
            if (held.is(ModItems.REPAIR_PARTS.get()) && (getHealth() < getMaxHealth() || wear > 0.01F)) {
                heal(REPAIRED);
                setWear(wear - SMOOTHED);
                held.consume(1, player);
                playSound(ModSounds.CARGO.get(), 0.7F, 1.3F);
                tell(player, "repaired", Math.round(100 * getHealth() / getMaxHealth()));
                return InteractionResult.CONSUME;
            }
            if (!hasPower()) {
                tell(player, "no_power");
                return InteractionResult.CONSUME;
            }
            if (player.isSecondaryUseActive()) {
                order(order == UnitOrder.STANDBY ? UnitOrder.STAY : UnitOrder.STANDBY, null);
            } else {
                order(player.getUUID().equals(leader) ? UnitOrder.STAY : UnitOrder.FOLLOW, player.getUUID());
            }
            tell(player, order.name().toLowerCase(Locale.ROOT));
        }
        return InteractionResult.sidedSuccess(level().isClientSide);
    }

    /** Checks access, and tells the player if it is missing. */
    boolean obeys(ServerPlayer player) {
        boolean allowed = FacilityEvents.facility().accessOf(player).allows(AccessLevel.STAFF);
        if (!allowed) {
            tell(player, "denied");
        }
        return allowed;
    }

    void tell(Player player, String message, Object... args) {
        Object[] all = new Object[args.length + 1];
        all[0] = getDisplayName();
        System.arraycopy(args, 0, all, 1, args.length);
        player.displayClientMessage(Component.translatable("message.mantahcorp.unit." + message, all), true);
    }

    @Override
    public boolean removeWhenFarAway(double distance) {
        return false;
    }

    @Override
    public boolean canBeLeashed() {
        return false;
    }

    // --- Sound ---

    /** No two steps sound the same. */
    protected final float stepPitch() {
        return 0.92F + random.nextFloat() * 0.16F;
    }

    /** Whether it can be heard when it goes after a dinosaur. */
    protected boolean growls() {
        return true;
    }

    /** Small motors, now and then. */
    @Nullable
    @Override
    protected SoundEvent getAmbientSound() {
        return stance() == RobotStance.STANDING ? ModSounds.ROBOT_SERVO.get() : null;
    }

    @Override
    public int getAmbientSoundInterval() {
        return 300;
    }

    @Override
    protected float getSoundVolume() {
        return 0.6F;
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return ModSounds.ROBOT_HURT.get();
    }

    @Override
    protected SoundEvent getDeathSound() {
        return ModSounds.ROBOT_DESTROYED.get();
    }

    /** Heads and tails reach past the hitbox and must not vanish at the edge of the view. */
    @Override
    public AABB getBoundingBoxForCulling() {
        return getBoundingBox().inflate(1);
    }

    // --- Animation ---

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        controllers.add(new AnimationController<>(this, "body", 5, state -> state.setAndContinue(bodyAnimation())).setAnimationSpeedHandler(robot -> gaitSpeed()));
        controllers.add(new AnimationController<>(this, "jaw", 4,
                state -> isAlert() ? state.setAndContinue(JAW_OPEN) : PlayState.STOP));
    }

    /** Legs keep pace with the ground, so feet do not slide when it goes slower or faster than usual. */
    private double gaitSpeed() {
        if (stance() != RobotStance.STANDING || shownPace <= walkPace() * 0.25) {
            return 1;
        }
        double pace = shownPace > (walkPace() + runPace()) / 2 ? runPace() : walkPace();
        return Mth.clamp(shownPace / pace, 0.5, SPRINT);
    }

    /** Every robot has its own rhythm of looking around and of checking itself. */
    private boolean isChecking() {
        return checkingFor() < CHECK_TICKS;
    }

    /** Ticks since its last check of itself began. */
    public int checkingFor() {
        return isAlert() ? CHECK_EVERY : (tickCount + getId() * 173) % CHECK_EVERY;
    }

    private RawAnimation bodyAnimation() {
        RobotStance stance = stance();
        if (stance == RobotStance.CHARGING || stance == RobotStance.OFF) {
            return CHARGE;
        }
        if (shownPace > (walkPace() + runPace()) / 2) {
            return RUN;
        }
        if (shownPace > walkPace() * 0.25) {
            return WALK;
        }
        return stance == RobotStance.SITTING ? SIT : shownTurn > 1.5F ? TURN : isChecking() ? IDLE_CHECK : IDLE;
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return animations;
    }

    // --- Saving ---

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putFloat("Battery", battery);
        tag.putFloat("Wear", wear);
        if (!cargo.isEmpty()) {
            tag.put("Cargo", cargo.save(registryAccess()));
        }
        tag.putString("Order", order.name());
        tag.putString("AfterCharging", afterCharging.name());
        if (leader != null) {
            tag.putUUID("Leader", leader);
        }
        if (beat != null) {
            tag.putUUID("Beat", beat);
        }
        if (post != null) {
            tag.putLong("Post", post.asLong());
        }
        tag.put("Route", new LongArrayTag(route.stream().mapToLong(BlockPos::asLong).toArray()));
        tag.putInt("RouteIndex", routeIndex);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        if (tag.contains("Battery")) {
            setBattery(tag.getFloat("Battery"));
        }
        setWear(tag.getFloat("Wear"));
        cargo = ItemStack.parseOptional(registryAccess(), tag.getCompound("Cargo"));
        leader = tag.hasUUID("Leader") ? tag.getUUID("Leader") : null;
        beat = tag.hasUUID("Beat") ? tag.getUUID("Beat") : null;
        post = tag.contains("Post") ? BlockPos.of(tag.getLong("Post")) : null;
        List<BlockPos> points = new ArrayList<>();
        for (long point : tag.getLongArray("Route")) {
            points.add(BlockPos.of(point));
        }
        route = List.copyOf(points);
        routeIndex = route.isEmpty() ? 0 : Math.floorMod(tag.getInt("RouteIndex"), route.size());
        // Version 0.2 saved no order, only a leader.
        order = leader != null ? UnitOrder.FOLLOW : UnitOrder.STAY;
        for (UnitOrder saved : UnitOrder.values()) {
            if (saved.name().equals(tag.getString("Order"))) {
                order = saved;
            }
            if (saved.name().equals(tag.getString("AfterCharging"))) {
                afterCharging = saved;
            }
        }
    }

    // --- Security network ---

    @Override
    public UUID unitId() {
        return getUUID();
    }

    @Override
    public FacilityPos unitPosition() {
        return new FacilityPos(level().dimension().location().toString(), getX(), getY(), getZ());
    }

    /** Escorting a person, standing by and charging are orders that incidents do not override. */
    @Override
    public boolean isOperational() {
        return isAlive() && !isNoAi() && hasPower() && !isPassenger() && order != UnitOrder.FOLLOW && order != UnitOrder.STANDBY && order != UnitOrder.BARRIER && order != UnitOrder.CHARGE
                && facility().filter(facility -> facility.convoys().isMember(getUUID())).isEmpty();
    }

    @Override
    public String activity() {
        if (!hasPower()) {
            return "no_power";
        }
        if (mission != null) {
            return "responding";
        }
        if (stance() == RobotStance.CHARGING) {
            return "charging";
        }
        if (inWorkshop) {
            return "in_workshop";
        }
        if (battery < LOW_BATTERY) {
            return "low_battery";
        }
        if (!cargo.isEmpty()) {
            return "supplying";
        }
        if (facility().filter(facility -> facility.convoys().isMember(getUUID())).isPresent()) {
            return "convoy";
        }
        return switch (order) {
            case STAY -> "guarding";
            case FOLLOW -> "following";
            case PATROL -> "patrolling";
            case ROUNDS -> "rounds";
            case INSPECT -> "inspecting";
            case BARRIER -> "barrier";
            case CHARGE -> "returning";
            case STANDBY -> "standby";
        };
    }

    @Override
    public void onAssigned(Incident incident) {
        mission = incident;
    }

    @Override
    public void onReleased(Incident incident, ReleaseReason reason) {
        mission = null;
    }

    Optional<Facility> facility() {
        return FacilityEvents.running();
    }
}
