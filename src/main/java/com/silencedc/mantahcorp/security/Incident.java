package com.silencedc.mantahcorp.security;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.silencedc.mantahcorp.core.FacilityPos;
import com.silencedc.mantahcorp.core.MoreCodecs;

import java.util.Collections;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * One escaped dinosaur. There is at most one incident per dinosaur, so the dinosaur's id is the
 * incident's id. Only {@link SecurityNetwork} changes an incident.
 */
public final class Incident {
    public enum State {
        /** Waiting for an operator to approve the response. */
        AWAITING_AUTHORIZATION,
        RESPONDING,
        /** An operator called the units off. The dinosaur is still loose. */
        STOOD_DOWN;

        public static final Codec<State> CODEC = MoreCodecs.enumByName(State.class);
    }

    /** What units do for a dinosaur that is hurt or ill. */
    public enum Care {
        /** A B.R.A.D. stays with it, scans it and gives it medicine. */
        EXAMINE,
        /** A transporter takes it to a treatment bay and afterwards home. */
        CARRY;

        public static final Codec<Care> CODEC = MoreCodecs.enumByName(Care.class);
    }

    /** The crew is deliberately not saved: units rejoin after a restart and are assigned afresh. */
    public static final Codec<Incident> CODEC = RecordCodecBuilder.create(i -> i.group(
            MoreCodecs.UUID_STRING.fieldOf("dinosaur").forGetter(Incident::dinosaurId),
            Codec.LONG.fieldOf("opened_at").forGetter(Incident::openedAt),
            ResponsePlan.CODEC.fieldOf("plan").forGetter(Incident::plan),
            State.CODEC.fieldOf("state").forGetter(Incident::state),
            FacilityPos.CODEC.fieldOf("position").forGetter(Incident::position),
            // Added in 0.8.0.
            Codec.BOOL.optionalFieldOf("quiet", false).forGetter(Incident::quiet),
            // Added in 0.10.0.
            Codec.BOOL.optionalFieldOf("transfer", false).forGetter(Incident::transfer),
            // Added in 0.10.1.
            Codec.BOOL.optionalFieldOf("errand", false).forGetter(Incident::errand),
            FacilityPos.CODEC.optionalFieldOf("destination").forGetter(Incident::destination),
            // Added in 0.11.0.
            Care.CODEC.optionalFieldOf("care").forGetter(Incident::care)
    ).apply(i, (dinosaur, openedAt, plan, state, position, quiet, transfer, errand, destination, care) -> {
        Incident incident = new Incident(dinosaur, openedAt, plan, state, position);
        incident.quiet = quiet;
        incident.transfer = transfer;
        incident.errand = errand;
        incident.destination = destination;
        incident.care = care;
        return incident;
    }));

    private final UUID dinosaurId;
    private final long openedAt;
    private final ResponsePlan plan;
    private final Map<UUID, UnitType> crew = new LinkedHashMap<>();
    /** Units that failed to reach the dinosaur, and the time they may be tried again. */
    final Map<UUID, Long> retryAfter = new HashMap<>();
    /** The dinosaur sleeps and has to be fetched. */
    private boolean transportWanted;
    /** It is on its way home with the truck, or about to be, and somebody goes along. */
    private boolean escorted;
    /** A unit found that it cannot walk home, or cannot be led. */
    private boolean sleepWanted;
    /** The dinosaur sleeps, or lies on a transporter, and needs nobody else. */
    private boolean quiet;
    /** Somebody ordered it to be moved to another area. */
    private boolean transfer;
    /** Somebody ordered it to be brought to the destination, or, without one, to be put to sleep. */
    private boolean errand;
    private Optional<FacilityPos> destination = Optional.empty();
    private Optional<Care> care = Optional.empty();
    private State state;
    private FacilityPos position;
    /** Units somebody sent by hand. They stay, also when others would do. */
    private final Set<UUID> chosen = new HashSet<>();
    /** More units than planned, by kind. */
    private final Map<UnitType, Integer> reinforcements = new EnumMap<>(UnitType.class);
    /** Somebody wants it carried, even if it could walk. */
    private boolean truckRequested;
    boolean backupRequested;
    boolean transporterMissing;

    public Incident(UUID dinosaurId, long openedAt, ResponsePlan plan, State state, FacilityPos position) {
        this.dinosaurId = dinosaurId;
        this.openedAt = openedAt;
        this.plan = plan;
        this.state = state;
        this.position = position;
    }

    public UUID dinosaurId() {
        return dinosaurId;
    }

    public long openedAt() {
        return openedAt;
    }

    public ResponsePlan plan() {
        return plan;
    }

    public State state() {
        return state;
    }

    /** Last reported position of the dinosaur, shared by the whole crew. */
    public FacilityPos position() {
        return position;
    }

    /** Every unit taking part, so units can find each other. */
    public Set<UUID> crew() {
        return Collections.unmodifiableSet(crew.keySet());
    }

    public int crewCount(UnitType type) {
        int count = 0;
        for (UnitType member : crew.values()) {
            if (member == type) {
                count++;
            }
        }
        return count;
    }

    public boolean transportWanted() {
        return transportWanted;
    }

    /** True while nobody but a transporter is needed, so there is no reason for an alarm. */
    public boolean quiet() {
        return quiet;
    }

    public boolean transfer() {
        return transfer;
    }

    void setTransfer() {
        transfer = true;
    }

    public boolean errand() {
        return errand;
    }

    public Optional<FacilityPos> destination() {
        return destination;
    }

    public Optional<Care> care() {
        return care;
    }

    public boolean sleepWanted() {
        return sleepWanted;
    }

    public void askForSleep(boolean wanted) {
        sleepWanted = wanted;
    }

    public boolean escorted() {
        return escorted;
    }

    public boolean isCare(Care kind) {
        return care.isPresent() && care.get() == kind;
    }

    void setCare(Care care) {
        this.care = Optional.of(care);
    }

    void setDestination(Optional<FacilityPos> destination) {
        this.destination = destination;
    }

    /** Whether the order is to put it to sleep. */
    public boolean sedate() {
        return errand && destination.isEmpty();
    }

    void setErrand(Optional<FacilityPos> destination) {
        errand = true;
        this.destination = destination;
    }

    /** Whether it did not escape but is dealt with because somebody said so. */
    public boolean ordered() {
        return transfer || errand || care.isPresent();
    }

    /** Whether there is a reason for lights and sirens. */
    public boolean alarming() {
        return !quiet && !ordered();
    }

    void setTransport(boolean wanted, boolean quiet, boolean escorted) {
        transportWanted = wanted;
        this.escorted = escorted;
        this.quiet = quiet;
    }

    public int required(UnitType type) {
        if (type == UnitType.TRANSPORTER) {
            return transportWanted ? 1 : 0;
        }
        if (quiet) {
            return !escorted ? 0 : type == UnitType.BRAD ? Math.max(1, plan.brads()) : type == UnitType.BRAD_X ? plan.bradXs() : 0;
        }
        return Math.max(plan.required(type) + reinforcements.getOrDefault(type, 0), chosenOf(type));
    }

    private int chosenOf(UnitType type) {
        return (int) chosen.stream().filter(unit -> crew.get(unit) == type).count();
    }

    boolean isChosen(UUID unit) {
        return chosen.contains(unit);
    }

    void choose(UUID unit) {
        chosen.add(unit);
    }

    void reinforce(UnitType type) {
        reinforcements.merge(type, 1, Integer::sum);
    }

    public boolean truckRequested() {
        return truckRequested;
    }

    void requestTruck() {
        truckRequested = true;
    }

    public int totalRequired() {
        int total = 0;
        for (UnitType type : UnitType.values()) {
            total += required(type);
        }
        return total;
    }

    public int vacancies(UnitType type) {
        return Math.max(0, required(type) - crewCount(type));
    }

    void setState(State state) {
        this.state = state;
    }

    void setPosition(FacilityPos position) {
        this.position = position;
    }

    void join(SecurityUnit unit) {
        crew.put(unit.unitId(), unit.unitType());
    }

    void leave(UUID unitId) {
        crew.remove(unitId);
        chosen.remove(unitId);
    }
}
