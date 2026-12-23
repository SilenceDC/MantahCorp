package com.silencedc.mantahcorp.facility;

import com.silencedc.mantahcorp.MantahCorp;
import com.silencedc.mantahcorp.access.AccessLevel;
import com.silencedc.mantahcorp.containment.AreaPurpose;
import com.silencedc.mantahcorp.containment.ContainmentArea;
import com.silencedc.mantahcorp.core.FacilityPos;
import com.silencedc.mantahcorp.dinosaur.DinosaurRecord;
import com.silencedc.mantahcorp.infrastructure.DeviceRecord;
import com.silencedc.mantahcorp.infrastructure.DeviceRecord.Type;
import com.silencedc.mantahcorp.lab.Project;
import com.silencedc.mantahcorp.log.LogEntry.Severity;
import com.silencedc.mantahcorp.medical.BayRecord;
import com.silencedc.mantahcorp.medical.HistoryEntry;
import com.silencedc.mantahcorp.medical.MedicalCase;
import com.silencedc.mantahcorp.medical.MedicalCase.Stage;
import com.silencedc.mantahcorp.medical.MonitorBlockEntity;
import com.silencedc.mantahcorp.medical.QuarantinePanelBlock;
import com.silencedc.mantahcorp.medical.TreatmentArmBlockEntity;
import com.silencedc.mantahcorp.medical.Triage;
import com.silencedc.mantahcorp.medical.Vitals;
import com.silencedc.mantahcorp.registry.ModEffects;
import com.silencedc.mantahcorp.robot.TransporterEntity;
import com.silencedc.mantahcorp.security.Incident;
import com.silencedc.mantahcorp.security.Incident.Care;
import com.silencedc.mantahcorp.security.ResponsePlan;
import com.silencedc.mantahcorp.security.SecurityUnit;
import com.silencedc.mantahcorp.security.UnitType;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Looks after dinosaurs that are hurt or ill. Each has one {@link MedicalCase} that goes from stage to stage,
 * once a second. The security network finds the units, just as it does for an escape. An escape always comes
 * first: while one is open, the case waits.
 */
public final class Medical {
    private static final int INTERVAL = 20;
    /** How long a B.R.A.D. looks at a dinosaur before it knows what is wrong. */
    private static final int EXAM_SECONDS = 4;
    private static final double EXAM_REACH = 6;
    /** Without a B.R.A.D. it goes on without an examination. */
    private static final int WAIT_FOR_BRAD = 300;
    private static final int EXAM_AT_MOST = 1800;
    private static final int FIRST_AID_AT_MOST = 3600;
    static final int RECOVERY = 1200;
    static final int QUARANTINE = 6000;
    /** Part of its health a patient gains per second from the first arm. Every further arm adds half of that. */
    private static final float HEALING = 0.006F;
    private static final float LEAST_HEALING = 0.3F;
    private static final int MOST_ARMS = 4;
    /** Without medicine the arms can only clean and close the wounds. */
    private static final float WITHOUT_MEDICINE = 1 / 3F;
    private static final float HEALTH_PER_DOSE = 25;
    private static final float DONE = 0.98F;
    /** How often the time of a stay starts again while something is wrong. */
    private static final int START_AGAIN = 100;
    private static final int LONGEST_HISTORY = 300;
    /** How far from its area a quarantine panel may hang. */
    private static final double PANEL_REACH = 8;
    private static final int TREATMENT_EFFECT = 400;

    private final Facility facility;
    private final FacilityData data;
    /** Seconds of the current examination. Starts again after a restart. */
    private final Map<UUID, Integer> examined = new HashMap<>();
    /** How much health the last dose in a bay is still good for. */
    private final Map<UUID, Float> doseLeft = new HashMap<>();
    /** Something has to be wrong twice in a row, so a short poisoning calls nobody. */
    private final Map<UUID, Integer> unwell = new HashMap<>();

    Medical(Facility facility) {
        this.facility = facility;
        this.data = facility.data();
    }

    // --- Questions ---

    public Collection<MedicalCase> cases() {
        return data.cases();
    }

    public Optional<MedicalCase> caseOf(UUID dinosaurId) {
        return Optional.ofNullable(data.medicalCase(dinosaurId));
    }

    public Optional<Vitals> vitals(UUID dinosaurId) {
        return facility.liveDinosaurs().find(dinosaurId).filter(entity -> !facility.gateway().read(entity).carcass()).map(facility.gateway()::vitals);
    }

    /** The recovery or quarantine area a dinosaur lives in for now. */
    Optional<ContainmentArea> stay(UUID dinosaurId) {
        return caseOf(dinosaurId).filter(MedicalCase::isActive).flatMap(MedicalCase::stay).map(data::area);
    }

    /** The bay a transporter has to bring this patient to, or keep it in. */
    public Optional<BayRecord> bayFor(UUID dinosaurId) {
        return caseOf(dinosaurId).filter(c -> c.stage() == Stage.TRANSPORT || c.stage() == Stage.TREATMENT)
                .flatMap(MedicalCase::bay).map(data::bay);
    }

    /** Until a dinosaur may leave recovery or quarantine, if nothing goes wrong. */
    public long secondsLeft(MedicalCase c) {
        return Math.max(0, (c.stage() == Stage.QUARANTINED ? QUARANTINE : RECOVERY) - (facility.now() - c.since())) / 20;
    }

    /** What ought to be done, as the last part of a translation key. */
    public static String advice(Vitals vitals) {
        Triage triage = vitals.triage();
        if (triage.needsBay()) {
            return "bay";
        }
        if (!vitals.ailments().isEmpty()) {
            return "medicine_illness";
        }
        if (vitals.starving() || vitals.dehydrated()) {
            return "feed";
        }
        return triage == Triage.LIGHT ? "medicine" : triage == Triage.SCRATCHED ? "rest" : "none";
    }

    // --- Noticing ---

    /** Called once a second for every registered dinosaur that is loaded. */
    void observe(DinosaurRecord dinosaur, Entity entity) {
        Vitals vitals = facility.gateway().vitals(entity);
        Triage triage = vitals.triage();
        MedicalCase known = data.medicalCase(dinosaur.id());
        if (known != null) {
            if (known.stage() == Stage.DISMISSED) {
                if (triage == Triage.HEALTHY) {
                    data.removeCase(known.dinosaurId());
                } else if (triage.compareTo(known.worst()) > 0) {
                    data.removeCase(known.dinosaurId()); // It got worse, so it is a new case.
                }
            } else if (triage.compareTo(known.worst()) > 0) {
                data.put(known.seenAs(triage));
            }
            return;
        }
        if (!triage.needsCare()) {
            unwell.remove(dinosaur.id());
            return;
        }
        if (unwell.merge(dinosaur.id(), 1, Integer::sum) >= 2) {
            unwell.remove(dinosaur.id());
            MantahCorp.LOGGER.info("{} needs medical care: {}", dinosaur.name(), vitals);
            open(dinosaur, triage, !data.automaticMedicine());
        }
    }

    private MedicalCase open(DinosaurRecord dinosaur, Triage triage, boolean ask) {
        long now = facility.now();
        MedicalCase opened = new MedicalCase(dinosaur.id(), ask ? Stage.WAITING : Stage.EXAMINING, now, now, triage,
                Optional.empty(), Optional.empty(), dinosaur.lastPosition(), false, "");
        data.put(opened);
        facility.log(triage.needsBay() ? Severity.ALERT : Severity.WARNING, "medical_alert", dinosaur.name(), Integer.toString(percent(dinosaur)));
        remember(dinosaur, "found", Integer.toString(percent(dinosaur)));
        return opened;
    }

    // --- Orders ---

    /** Sends help, also to a dinosaur nobody would have noticed, and approves a case that waits. It counts for more than orders to a chip. */
    public boolean dispatch(UUID dinosaurId, String by) {
        DinosaurRecord dinosaur = data.dinosaur(dinosaurId);
        if (dinosaur == null || !dinosaur.alive()) {
            return false;
        }
        boolean commanded = facility.mindControl().isCommanded(dinosaurId);
        if (commanded) {
            facility.mindControl().release(dinosaurId);
        }
        MedicalCase known = data.medicalCase(dinosaurId);
        if (known == null || known.stage() == Stage.DISMISSED) {
            Triage triage = vitals(dinosaurId).map(Vitals::triage).orElse(Triage.HEALTHY);
            data.removeCase(dinosaurId);
            open(dinosaur, triage, false);
        } else if (known.stage() == Stage.WAITING) {
            data.put(known.at(Stage.EXAMINING, facility.now()));
        } else if (!commanded) {
            return false;
        }
        facility.log(Severity.INFO, "medical_approved", dinosaur.name(), by);
        return true;
    }

    /** Takes the next bay that is free, or gives one to a dinosaur that would have been treated on the spot. */
    public boolean nextBay(UUID dinosaurId) {
        MedicalCase known = data.medicalCase(dinosaurId);
        if (known == null || known.stage().isStay() || known.stage() == Stage.TREATMENT || known.stage() == Stage.MOVING || isLoaded(dinosaurId)) {
            return false;
        }
        List<BayRecord> bays = data.bays().stream().filter(bay -> known.bay().filter(bay.id()::equals).isPresent() || facility.bays().isFree(bay)).toList();
        if (bays.isEmpty()) {
            return false;
        }
        int now = bays.stream().map(BayRecord::id).toList().indexOf(known.bay().orElse(null));
        BayRecord next = bays.get((now + 1) % bays.size());
        stopUnits(dinosaurId);
        data.put(known.withBay(Optional.of(next.id())).at(Stage.TRANSPORT, facility.now()));
        return true;
    }

    /** Ends a treatment or a stay, and has the dinosaur brought home. False if it is neither. */
    public boolean release(UUID dinosaurId, String by) {
        MedicalCase known = data.medicalCase(dinosaurId);
        DinosaurRecord dinosaur = data.dinosaur(dinosaurId);
        if (known == null || dinosaur == null) {
            return false;
        }
        if (known.stage() == Stage.TREATMENT) {
            leaveBay(known.withQuarantine(false), dinosaur);
            return true;
        }
        if (known.stage().isStay()) {
            facility.log(Severity.INFO, "medical_released", dinosaur.name(), by);
            goHome(known, dinosaur);
            return true;
        }
        return false;
    }

    /** Units go home. The dinosaur stays where it is, unless it lies on a transporter already. */
    public void dismiss(UUID dinosaurId, String by) {
        MedicalCase known = data.medicalCase(dinosaurId);
        DinosaurRecord dinosaur = data.dinosaur(dinosaurId);
        if (known == null || dinosaur == null || known.stage() == Stage.DISMISSED || known.stage().isStay()) {
            return;
        }
        if (isLoaded(dinosaurId)) {
            leaveBay(known.withQuarantine(false), dinosaur);
            return;
        }
        stopUnits(dinosaurId);
        data.put(known.withBay(Optional.empty()).at(Stage.DISMISSED, facility.now()));
        facility.log(Severity.WARNING, "medical_dismissed", dinosaur.name(), by);
        remember(dinosaur, "dismissed", by);
    }

    /** Puts a dinosaur into quarantine: right away if it is well, otherwise after its treatment. False without a quarantine area. */
    public boolean quarantine(UUID dinosaurId, String by) {
        DinosaurRecord dinosaur = data.dinosaur(dinosaurId);
        if (dinosaur == null || !dinosaur.alive() || room(dinosaur, AreaPurpose.QUARANTINE).isEmpty()) {
            return false;
        }
        MedicalCase known = data.medicalCase(dinosaurId);
        if (known != null && (known.stage() == Stage.QUARANTINED || known.stage() == Stage.READY)) {
            return false;
        }
        facility.log(Severity.WARNING, "quarantine_ordered", dinosaur.name(), by);
        Triage triage = vitals(dinosaurId).map(Vitals::triage).orElse(Triage.HEALTHY);
        if (known == null || known.stage() == Stage.DISMISSED) {
            data.removeCase(dinosaurId);
            known = open(dinosaur, triage, false);
        }
        known = known.withQuarantine(true);
        if (known.stage() == Stage.WAITING) {
            known = known.at(Stage.EXAMINING, facility.now());
        }
        data.put(known);
        if (known.stage() == Stage.RECOVERING || !triage.needsCare() && !isLoaded(dinosaurId) && known.stage() != Stage.MOVING) {
            stopUnits(dinosaurId);
            moveInto(known.withBay(Optional.empty()), dinosaur, room(dinosaur, AreaPurpose.QUARANTINE).orElseThrow());
        }
        return true;
    }

    public void setAutomatic(boolean automatic, String by) {
        if (data.automaticMedicine() != automatic) {
            data.setAutomaticMedicine(automatic);
            facility.log(Severity.INFO, automatic ? "medical_automatic" : "medical_manual", by);
        }
    }

    /** A dose of medicine: it heals over the next while, and ends poison and hunger at once. False if there is nothing to heal. */
    public boolean dose(LivingEntity dinosaur) {
        Vitals vitals = facility.gateway().vitals(dinosaur);
        if (dinosaur.hasEffect(ModEffects.MENDING) || vitals.triage() == Triage.HEALTHY) {
            return false;
        }
        cure(dinosaur);
        dinosaur.addEffect(new MobEffectInstance(ModEffects.MENDING, TREATMENT_EFFECT, 0, false, true));
        return true;
    }

    private void cure(LivingEntity dinosaur) {
        facility.gateway().cure(dinosaur);
        facility.gateway().nourish(dinosaur);
    }

    // --- Stages ---

    void tick(long now) {
        if (now % INTERVAL != 0) {
            return;
        }
        // The worst first, so they get the bays and the transporters.
        List<MedicalCase> ordered = data.cases().stream().sorted(Comparator.comparing(MedicalCase::worst).reversed().thenComparing(MedicalCase::openedAt)).toList();
        for (MedicalCase c : ordered) {
            DinosaurRecord dinosaur = data.dinosaur(c.dinosaurId());
            if (dinosaur == null) {
                forget(c.dinosaurId());
                continue;
            }
            Entity entity = facility.liveDinosaurs().find(c.dinosaurId()).orElse(null);
            if (entity instanceof LivingEntity living && dinosaur.alive() && data.medicalCase(c.dinosaurId()) == c) {
                step(c, dinosaur, living, now);
            }
        }
        showEquipment();
    }

    private void step(MedicalCase c, DinosaurRecord dinosaur, LivingEntity entity, long now) {
        switch (c.stage()) {
            case WAITING, DISMISSED -> { }
            case EXAMINING -> examine(c, dinosaur, entity, now);
            case FIRST_AID -> firstAid(c, dinosaur, entity, now);
            case TRANSPORT -> transport(c, dinosaur, entity, now);
            case TREATMENT -> treat(c, dinosaur, entity, now);
            case MOVING -> move(c, dinosaur, entity);
            case RECOVERING, QUARANTINED -> recover(c, dinosaur, entity, now);
            case READY -> {
                if (facility.gateway().vitals(entity).triage().needsCare()) {
                    data.put(c.at(Stage.QUARANTINED, now));
                }
            }
        }
    }

    /** True if something else is going on with this dinosaur that has to end first. */
    private boolean isBusy(MedicalCase c) {
        if (facility.mindControl().isCommanded(c.dinosaurId())) {
            hold(c, "controlled");
            return true;
        }
        Incident incident = facility.security().incident(c.dinosaurId()).orElse(null);
        if (incident != null && incident.care().isEmpty() && !(incident.sedate() && c.stage() == Stage.TRANSPORT) && !canTakeOver(c, incident)) {
            hold(c, "busy");
            return true;
        }
        // On its way out. Whether that is an escape shows in a moment, and until then nobody walks up to it.
        DinosaurRecord dinosaur = data.dinosaur(c.dinosaurId());
        ContainmentArea area = facility.areaOf(dinosaur).orElse(null);
        if (incident == null && c.stage() != Stage.TRANSPORT && area != null && !dinosaur.away() && !facility.areas().contains(area, dinosaur.lastPosition())) {
            hold(c, "busy");
            return true;
        }
        return false;
    }

    /** One that was found asleep outside waits for a transporter anyway, which may as well bring it to a bay. */
    private boolean canTakeOver(MedicalCase c, Incident incident) {
        return incident.quiet() && !isLoaded(c.dinosaurId()) && facility.bays().anyEquipped()
                && vitals(c.dinosaurId()).filter(vitals -> vitals.triage().needsBay()).isPresent();
    }

    private void examine(MedicalCase c, DinosaurRecord dinosaur, LivingEntity entity, long now) {
        if (isBusy(c)) {
            return;
        }
        Incident incident = facility.security().incident(c.dinosaurId()).orElse(null);
        if (incident != null && incident.care().isEmpty()) {
            data.put(c.at(Stage.TRANSPORT, now));
            return;
        }
        if (incident == null) {
            if (facility.security().available(UnitType.BRAD, dinosaur.lastPosition().dimension()) > 0) {
                facility.security().close(c.dinosaurId());
                facility.forgetBoundary(c.dinosaurId());
                facility.security().requestCare(c.dinosaurId(), dinosaur.lastPosition(), new ResponsePlan(1, 0, 0), now, Care.EXAMINE);
                examined.remove(c.dinosaurId());
                hold(c, "");
            } else if (now - c.since() >= WAIT_FOR_BRAD) {
                decide(c, dinosaur, entity, now, false);
            } else {
                hold(c, "no_brad");
            }
            return;
        }
        if (medic(incident, entity).isPresent() && examined.merge(c.dinosaurId(), 1, Integer::sum) >= EXAM_SECONDS) {
            examined.remove(c.dinosaurId());
            remember(dinosaur, "examined", Integer.toString(percent(dinosaur)));
            decide(c, dinosaur, entity, now, true);
        } else if (now - c.since() >= EXAM_AT_MOST) {
            facility.security().close(c.dinosaurId());
            decide(c, dinosaur, entity, now, false);
        }
    }

    /** The B.R.A.D. that is with the patient. */
    private Optional<SecurityUnit> medic(Incident incident, LivingEntity patient) {
        return facility.security().units().stream().filter(unit -> incident.crew().contains(unit.unitId())
                && unit.unitPosition().distanceSquared(position(patient)) <= square(EXAM_REACH + patient.getBbWidth() / 2)).findFirst();
    }

    private void decide(MedicalCase c, DinosaurRecord dinosaur, LivingEntity entity, long now, boolean attended) {
        Triage triage = facility.gateway().vitals(entity).triage();
        if (!triage.needsCare()) {
            finish(c, dinosaur, "well");
        } else if (triage.needsBay() && facility.bays().anyEquipped() || !attended) {
            facility.security().close(c.dinosaurId());
            data.put(c.at(Stage.TRANSPORT, now));
        } else {
            data.put(c.at(Stage.FIRST_AID, now));
        }
    }

    private void firstAid(MedicalCase c, DinosaurRecord dinosaur, LivingEntity entity, long now) {
        if (isBusy(c)) {
            return;
        }
        Incident incident = facility.security().incident(c.dinosaurId()).filter(i -> i.isCare(Care.EXAMINE)).orElse(null);
        Vitals vitals = facility.gateway().vitals(entity);
        if (vitals.triage() == Triage.HEALTHY) {
            remember(dinosaur, "first_aid", Integer.toString(percent(dinosaur)));
            facility.security().close(c.dinosaurId());
            finish(c, dinosaur, "well");
        } else if (incident == null || vitals.triage().needsBay() && facility.bays().anyEquipped()) {
            // The B.R.A.D. was lost, or medicine is not enough.
            data.put(c.at(incident == null ? Stage.EXAMINING : Stage.TRANSPORT, now));
            if (incident != null) {
                facility.security().close(c.dinosaurId());
            }
        } else if (medic(incident, entity).isPresent()) {
            dose(entity);
            hold(c, "");
        }
        if (now - c.since() >= FIRST_AID_AT_MOST && data.medicalCase(c.dinosaurId()) != null && facility.bays().anyEquipped()) {
            facility.security().close(c.dinosaurId());
            data.put(c.at(Stage.TRANSPORT, now));
        }
    }

    private void transport(MedicalCase c, DinosaurRecord dinosaur, LivingEntity entity, long now) {
        if (isBusy(c)) {
            return;
        }
        Vitals vitals = facility.gateway().vitals(entity);
        boolean loaded = isLoaded(c.dinosaurId());
        if (!loaded && vitals.triage() == Triage.HEALTHY && !c.quarantine()) {
            stopUnits(c.dinosaurId());
            finish(c, dinosaur, "well"); // It healed while it waited.
            return;
        }
        BayRecord bay = c.bay().map(data::bay).filter(facility.bays()::isEquipped).orElse(null);
        if (bay == null) {
            bay = data.bays().stream().filter(b -> b.floor().dimension().equals(dinosaur.lastPosition().dimension()) && facility.bays().isFree(b))
                    .min(Comparator.comparingDouble(b -> b.dock().distanceToSqr(entity.position()))).orElse(null);
            if (bay == null) {
                hold(c, facility.bays().anyEquipped() ? "bays_full" : "no_bay");
                if (!facility.bays().anyEquipped() && !loaded && facility.security().available(UnitType.BRAD, dinosaur.lastPosition().dimension()) > 0) {
                    // Medicine on the spot is better than nothing.
                    data.put(c.withBay(Optional.empty()).at(Stage.EXAMINING, now));
                }
                return;
            }
            c = c.withBay(Optional.of(bay.id()));
            data.put(c);
        }
        if (loaded) {
            if (entity.getVehicle() instanceof TransporterEntity truck && truck.isDockedAt(bay)) {
                data.put(c.at(Stage.TREATMENT, now));
                doseLeft.remove(bay.id());
                facility.log(Severity.INFO, "medical_treating", dinosaur.name(), bay.name());
                remember(dinosaur, "admitted", bay.name(), Integer.toString(percent(dinosaur)));
            }
            hold(data.medicalCase(c.dinosaurId()), "");
            return;
        }
        Incident incident = facility.security().incident(c.dinosaurId()).orElse(null);
        if (!vitals.asleep()) {
            putToSleep(c, dinosaur, incident, now);
        } else if (incident == null || !incident.isCare(Care.CARRY)) {
            if (facility.security().available(UnitType.TRANSPORTER, dinosaur.lastPosition().dimension()) > 0) {
                facility.security().close(c.dinosaurId());
                facility.forgetBoundary(c.dinosaurId());
                facility.security().requestCare(c.dinosaurId(), dinosaur.lastPosition(), new ResponsePlan(0, 0, 0), now, Care.CARRY);
                hold(c, "");
            } else {
                hold(c, "no_transporter");
                facility.gateway().tranquilize(entity, INTERVAL * 5); // It must not hurt itself in the meantime.
            }
        }
    }

    private void putToSleep(MedicalCase c, DinosaurRecord dinosaur, @Nullable Incident incident, long now) {
        if (incident != null && incident.sedate()) {
            return;
        }
        String dimension = dinosaur.lastPosition().dimension();
        if (facility.security().available(UnitType.TRANSPORTER, dimension) == 0 && (incident == null || !incident.isCare(Care.CARRY))) {
            hold(c, "no_transporter"); // Nobody sleeps for nothing.
            return;
        }
        facility.security().close(c.dinosaurId());
        if (facility.errands().sedate(c.dinosaurId()) == Errands.Result.ORDERED) {
            hold(c, "");
        } else {
            hold(c, "no_sedation");
        }
    }

    private void treat(MedicalCase c, DinosaurRecord dinosaur, LivingEntity entity, long now) {
        BayRecord bay = c.bay().map(data::bay).orElse(null);
        if (bay == null || !(entity.getVehicle() instanceof TransporterEntity truck) || !truck.isDockedAt(bay)) {
            data.put(c.withBay(Optional.empty()).at(Stage.TRANSPORT, now)); // Somebody drove off with it, or took the bay away.
            return;
        }
        int arms = Math.min(MOST_ARMS, facility.bays().devices(bay, Type.ARM).size());
        if (arms == 0) {
            hold(c, "no_arm");
            return;
        }
        float amount = Math.max(LEAST_HEALING, entity.getMaxHealth() * HEALING) * (1 + (arms - 1) * 0.5F) * (facility.laboratory().knows(Project.MEDICINE) ? 2 : 1);
        Vitals vitals = facility.gateway().vitals(entity);
        if (facility.bays().devices(bay, DeviceRecord.Type.ARM).stream().noneMatch(facility.power()::isOn)) {
            hold(c, "no_power");
            return; // The dinosaur keeps sleeping on the table.
        }
        float left = doseLeft.getOrDefault(bay.id(), 0F);
        if (left <= 0 && facility.bays().takeDose(bay)) {
            left += HEALTH_PER_DOSE;
            cure(entity);
        }
        if (left > 0) {
            doseLeft.put(bay.id(), left - amount);
            hold(c, "");
        } else {
            amount *= WITHOUT_MEDICINE;
            hold(c, "no_medicine");
            if (vitals.ill() && now - c.since() >= RECOVERY) {
                cure(entity); // It takes a minute without medicine.
            }
        }
        entity.heal(amount);
        if (entity.getHealth() >= entity.getMaxHealth() * DONE && !facility.gateway().vitals(entity).ill()) {
            facility.log(Severity.INFO, "medical_treated", dinosaur.name());
            remember(dinosaur, "treated", bay.name(), Long.toString((now - c.since()) / 20));
            leaveBay(c, dinosaur);
        }
    }

    /** The transporter takes it to quarantine, to recovery, or straight home. */
    private void leaveBay(MedicalCase c, DinosaurRecord dinosaur) {
        Optional<ContainmentArea> to = c.quarantine() ? room(dinosaur, AreaPurpose.QUARANTINE)
                : c.worst() == Triage.CRITICAL ? room(dinosaur, AreaPurpose.RECOVERY) : Optional.empty();
        c.bay().ifPresent(doseLeft::remove);
        data.put(c.withBay(Optional.empty()).withStay(to.map(ContainmentArea::id)).at(Stage.MOVING, facility.now()));
        boolean homeless = to.isEmpty() && facility.areaOf(dinosaur).isEmpty();
        facility.security().redirect(c.dinosaurId(), homeless ? Optional.of(c.origin()) : Optional.empty());
    }

    /** By itself to another area, without a bay. The network brings it like any other transfer. */
    private void moveInto(MedicalCase c, DinosaurRecord dinosaur, ContainmentArea area) {
        data.put(c.withStay(Optional.of(area.id())).at(Stage.QUARANTINED, facility.now()));
        facility.forgetBoundary(c.dinosaurId());
        facility.expectTransfer(c.dinosaurId());
        remember(dinosaur, "quarantined", area.name());
    }

    private void move(MedicalCase c, DinosaurRecord dinosaur, LivingEntity entity) {
        // The rest is up to the transporter. If it was lost, the ordinary rules for its area apply again.
        if (facility.security().incident(c.dinosaurId()).isEmpty() && !isLoaded(c.dinosaurId())) {
            arrived(dinosaur);
        } else if (!facility.gateway().vitals(entity).asleep() && !isLoaded(c.dinosaurId())) {
            facility.security().close(c.dinosaurId());
            facility.expectTransfer(c.dinosaurId());
            arrived(dinosaur);
        }
    }

    /** It was put down where it should be. */
    void arrived(DinosaurRecord dinosaur) {
        MedicalCase c = data.medicalCase(dinosaur.id());
        if (c == null || c.stage() != Stage.MOVING) {
            return;
        }
        ContainmentArea stay = c.stay().map(data::area).orElse(null);
        if (stay == null) {
            remember(dinosaur, "returned");
            finish(c, dinosaur, "returned");
        } else {
            boolean quarantine = stay.purpose() == AreaPurpose.QUARANTINE;
            data.put(c.at(quarantine ? Stage.QUARANTINED : Stage.RECOVERING, facility.now()));
            remember(dinosaur, quarantine ? "quarantined" : "recovering", stay.name());
            facility.log(Severity.INFO, quarantine ? "medical_quarantined" : "medical_recovering", dinosaur.name(), stay.name());
        }
    }

    private void recover(MedicalCase c, DinosaurRecord dinosaur, LivingEntity entity, long now) {
        ContainmentArea stay = c.stay().map(data::area).orElse(null);
        if (stay == null) {
            goHome(c, dinosaur); // The area was removed.
            return;
        }
        Triage triage = facility.gateway().vitals(entity).triage();
        boolean there = facility.areas().contains(stay, dinosaur.lastPosition());
        if (triage.needsBay() && there && facility.bays().anyEquipped()) {
            data.put(c.withQuarantine(c.stage() == Stage.QUARANTINED).at(Stage.TRANSPORT, now));
            return;
        }
        if (triage.needsCare() || !there) {
            if (triage.needsCare() && there) {
                dose(entity); // The area has its own supplies for small things.
            }
            if (now - c.since() >= START_AGAIN) {
                data.put(c.at(c.stage(), now).holding(there ? "relapse" : ""));
            }
            return;
        }
        boolean quarantine = c.stage() == Stage.QUARANTINED;
        if (now - c.since() < (quarantine ? QUARANTINE : RECOVERY)) {
            hold(c, "");
        } else if (quarantine) {
            data.put(c.at(Stage.READY, now));
            facility.log(Severity.WARNING, "quarantine_ready", dinosaur.name(), stay.name());
            tellStaff(Component.translatable("message.mantahcorp.medical.quarantine_ready", dinosaur.name(), stay.name()));
        } else {
            facility.log(Severity.INFO, "medical_recovered", dinosaur.name());
            goHome(c, dinosaur);
        }
    }

    private void goHome(MedicalCase c, DinosaurRecord dinosaur) {
        data.removeCase(c.dinosaurId());
        facility.forgetBoundary(c.dinosaurId());
        remember(dinosaur, "released");
        if (dinosaur.areaId().map(data::area).isPresent()) {
            facility.expectTransfer(c.dinosaurId());
        } else {
            facility.errands().bring(c.dinosaurId(), c.origin());
        }
    }

    private void finish(MedicalCase c, DinosaurRecord dinosaur, String how) {
        examined.remove(c.dinosaurId());
        Incident incident = facility.security().incident(c.dinosaurId()).orElse(null);
        if (incident != null && incident.care().isPresent()) {
            facility.security().close(c.dinosaurId());
            facility.forgetBoundary(c.dinosaurId());
        }
        data.removeCase(c.dinosaurId());
        facility.log(Severity.INFO, "medical_done_" + how, dinosaur.name());
    }

    // --- Changes from outside ---

    void died(DinosaurRecord dinosaur) {
        if (data.medicalCase(dinosaur.id()) != null) {
            remember(dinosaur, "died");
            forget(dinosaur.id());
        }
    }

    void forget(UUID dinosaurId) {
        examined.remove(dinosaurId);
        unwell.remove(dinosaurId);
        data.removeCase(dinosaurId);
    }

    void bayGone(UUID bayId) {
        doseLeft.remove(bayId);
        for (MedicalCase c : List.copyOf(data.cases())) {
            if (c.bay().filter(bayId::equals).isPresent()) {
                data.put(c.withBay(Optional.empty()));
            }
        }
    }

    // --- Equipment ---

    /** Tells arms, monitors and panels what to show. They send it on only if it changed. */
    private void showEquipment() {
        for (DeviceRecord device : List.copyOf(data.devices())) {
            if (device.type() != Type.ARM && device.type() != Type.MONITOR && device.type() != Type.QUARANTINE_PANEL) {
                continue;
            }
            ServerLevel level = facility.levelOf(device.dimension());
            if (level == null || !level.isLoaded(device.pos())) {
                continue;
            }
            if (device.type() == Type.QUARANTINE_PANEL) {
                showPanel(level, device);
                continue;
            }
            BayRecord bay = data.bays().stream().filter(b -> b.serves(device.dimension(), device.pos())).findFirst().orElse(null);
            MedicalCase c = bay == null ? null : facility.bays().patient(bay.id()).orElse(null);
            LivingEntity patient = c != null && c.stage() == Stage.TREATMENT
                    && facility.liveDinosaurs().find(c.dinosaurId()).orElse(null) instanceof LivingEntity living ? living : null;
            if (level.getBlockEntity(device.pos()) instanceof TreatmentArmBlockEntity arm) {
                arm.work(patient == null ? null : reach(patient, device.pos()));
            } else if (level.getBlockEntity(device.pos()) instanceof MonitorBlockEntity monitor) {
                monitor.show(shown(bay, c, patient));
            }
        }
    }

    /** The nearest place on the body, seen from an arm. Long dinosaurs reach from one end of the deck to the other. */
    private static Vec3 reach(LivingEntity patient, BlockPos arm) {
        double half = patient.getBbWidth() * 0.35;
        Vec3 at = patient.position();
        return new Vec3(Mth.clamp(arm.getX() + 0.5, at.x - half, at.x + half), at.y + Math.min(patient.getBbHeight() * 0.45, 2.2),
                Mth.clamp(arm.getZ() + 0.5, at.z - half, at.z + half));
    }

    private MonitorBlockEntity.Shown shown(@Nullable BayRecord bay, @Nullable MedicalCase c, @Nullable LivingEntity patient) {
        if (bay == null) {
            return MonitorBlockEntity.Shown.idle("", "no_bay");
        }
        DinosaurRecord record = c == null ? null : data.dinosaur(c.dinosaurId());
        if (record == null) {
            return MonitorBlockEntity.Shown.idle(bay.name(), facility.bays().isEquipped(bay) ? "free" : "no_arm");
        }
        return new MonitorBlockEntity.Shown(bay.name(), patient != null ? "treating" : "expected", record.name() + "  " + record.tag(), record.speciesName(),
                patient == null ? record.health() : patient.getHealth(), record.maxHealth(), facility.bays().supplies(bay));
    }

    private void showPanel(ServerLevel level, DeviceRecord device) {
        BlockState state = level.getBlockState(device.pos());
        if (state.getBlock() instanceof QuarantinePanelBlock) {
            List<MedicalCase> inside = quarantineAt(device.dimension(), device.pos()).map(area -> patientsIn(area.id())).orElse(List.of());
            boolean ready = !inside.isEmpty() && inside.stream().allMatch(c -> c.stage() == Stage.READY);
            BlockState now = state.setValue(QuarantinePanelBlock.SCREEN, ready ? QuarantinePanelBlock.Screen.READY
                    : inside.isEmpty() ? QuarantinePanelBlock.Screen.EMPTY : QuarantinePanelBlock.Screen.OCCUPIED);
            if (now != state) {
                level.setBlock(device.pos(), now, Block.UPDATE_CLIENTS);
            }
        }
    }

    /** The quarantine area a panel hangs at. */
    public Optional<ContainmentArea> quarantineAt(String dimension, BlockPos panel) {
        return data.areas().stream().filter(area -> area.purpose() == AreaPurpose.QUARANTINE && area.dimension().equals(dimension))
                .filter(area -> area.box().distanceToSqr(panel.getCenter()) <= square(PANEL_REACH))
                .min(Comparator.comparingDouble(area -> area.box().distanceToSqr(panel.getCenter())));
    }

    /** Any area beside a panel. */
    public Optional<ContainmentArea> areaAt(String dimension, BlockPos panel) {
        return data.areas().stream().filter(area -> area.dimension().equals(dimension) && area.box().distanceToSqr(panel.getCenter()) <= square(PANEL_REACH))
                .min(Comparator.comparingDouble(area -> area.box().distanceToSqr(panel.getCenter())));
    }

    // --- Helpers ---

    /** A free area for a stay. The one with the fewest inside, and never the dinosaur's own. */
    private Optional<ContainmentArea> room(DinosaurRecord dinosaur, AreaPurpose purpose) {
        return data.areas().stream().filter(area -> area.purpose() == purpose && area.dimension().equals(dinosaur.lastPosition().dimension()))
                .min(Comparator.comparingLong(area -> data.cases().stream().filter(c -> c.stay().filter(area.id()::equals).isPresent()).count()));
    }

    public List<MedicalCase> patientsIn(UUID areaId) {
        return data.cases().stream().filter(c -> c.stage().isStay() && c.stay().filter(areaId::equals).isPresent()).toList();
    }

    private boolean isLoaded(UUID dinosaurId) {
        return facility.liveDinosaurs().find(dinosaurId).filter(entity -> entity.getVehicle() instanceof TransporterEntity).isPresent();
    }

    private void stopUnits(UUID dinosaurId) {
        Incident incident = facility.security().incident(dinosaurId).orElse(null);
        if (incident != null && (incident.care().isPresent() || incident.sedate())) {
            facility.security().close(dinosaurId);
            facility.forgetBoundary(dinosaurId);
        }
    }

    private void hold(@Nullable MedicalCase c, String why) {
        if (c != null && !c.hold().equals(why)) {
            data.put(c.holding(why));
        }
    }

    private void remember(DinosaurRecord dinosaur, String event, String... args) {
        data.append(new HistoryEntry(facility.now(), dinosaur.id(), dinosaur.name(), event, List.of(args)), LONGEST_HISTORY);
    }

    private void tellStaff(Component message) {
        for (ServerPlayer player : facility.server().getPlayerList().getPlayers()) {
            if (facility.accessOf(player).allows(AccessLevel.STAFF)) {
                player.sendSystemMessage(message);
            }
        }
    }

    private static int percent(DinosaurRecord dinosaur) {
        return dinosaur.maxHealth() <= 0 ? 0 : Math.round(dinosaur.health() * 100 / dinosaur.maxHealth());
    }

    private static FacilityPos position(Entity entity) {
        return new FacilityPos(entity.level().dimension().location().toString(), entity.getX(), entity.getY(), entity.getZ());
    }

    private static double square(double x) {
        return x * x;
    }
}
