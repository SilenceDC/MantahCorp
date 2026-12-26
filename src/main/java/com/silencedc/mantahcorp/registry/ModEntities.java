package com.silencedc.mantahcorp.registry;

import com.silencedc.mantahcorp.MantahCorp;
import com.silencedc.mantahcorp.infrastructure.ElevatorCarEntity;
import com.silencedc.mantahcorp.robot.BradEntity;
import com.silencedc.mantahcorp.robot.BradXEntity;
import com.silencedc.mantahcorp.robot.DroneEntity;
import com.silencedc.mantahcorp.robot.EmpPulseEntity;
import com.silencedc.mantahcorp.robot.TransporterEntity;
import com.silencedc.mantahcorp.robot.WaterDroneEntity;
import com.silencedc.mantahcorp.supply.SeaplaneEntity;
import com.silencedc.mantahcorp.vehicle.VehicleEntity;
import com.silencedc.mantahcorp.vehicle.VehicleModel;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class ModEntities {
    private static final DeferredRegister<EntityType<?>> TYPES = DeferredRegister.create(Registries.ENTITY_TYPE, MantahCorp.MOD_ID);

    public static final DeferredHolder<EntityType<?>, EntityType<BradEntity>> BRAD = TYPES.register("brad",
            // Under one block wide, so it fits through single doorways and stops where it is told to.
            () -> EntityType.Builder.of(BradEntity::new, MobCategory.MISC)
                    .sized(0.95F, 1.35F).eyeHeight(1.2F).clientTrackingRange(8).build("brad"));

    /** Taller than two blocks: it needs passages three high. */
    public static final DeferredHolder<EntityType<?>, EntityType<BradXEntity>> BRAD_X = TYPES.register("brad_x",
            () -> EntityType.Builder.of(BradXEntity::new, MobCategory.MISC)
                    .sized(0.95F, 2.4F).eyeHeight(2.3F).clientTrackingRange(8).build("brad_x"));

    /** Its rotors reach further than this. It needs openings two blocks wide. */
    public static final DeferredHolder<EntityType<?>, EntityType<DroneEntity>> DRONE = TYPES.register("drone",
            () -> EntityType.Builder.of(DroneEntity::new, MobCategory.MISC)
                    .sized(1.2F, 0.55F).eyeHeight(0.2F).clientTrackingRange(8).updateInterval(2).build("drone"));

    public static final DeferredHolder<EntityType<?>, EntityType<EmpPulseEntity>> EMP_PULSE = TYPES.register("emp_pulse",
            () -> EntityType.Builder.<EmpPulseEntity>of(EmpPulseEntity::new, MobCategory.MISC)
                    .sized(0.5F, 0.5F).clientTrackingRange(6).updateInterval(2).noSave().build("emp_pulse"));

    /** Only the middle of it collides with the world. Passages have to be four blocks wide. */
    public static final DeferredHolder<EntityType<?>, EntityType<TransporterEntity>> TRANSPORTER = TYPES.register("transporter",
            () -> EntityType.Builder.of(TransporterEntity::new, MobCategory.MISC)
                    .sized(2.9F, 1.3F).eyeHeight(1.2F).clientTrackingRange(10).updateInterval(2).build("transporter"));

    /** Wider than this; it has nothing to collide with on its way. */
    public static final DeferredHolder<EntityType<?>, EntityType<SeaplaneEntity>> SEAPLANE = TYPES.register("seaplane",
            () -> EntityType.Builder.<SeaplaneEntity>of(SeaplaneEntity::new, MobCategory.MISC)
                    .sized(3, 3).clientTrackingRange(12).updateInterval(20).fireImmune().noSave().noSummon().build("seaplane"));

    /** The shape comes from the blocks it carries. */
    public static final DeferredHolder<EntityType<?>, EntityType<ElevatorCarEntity>> ELEVATOR_CAR = TYPES.register("elevator_car",
            () -> EntityType.Builder.<ElevatorCarEntity>of(ElevatorCarEntity::new, MobCategory.MISC)
                    .sized(1, 1).clientTrackingRange(10).updateInterval(20).fireImmune().noSummon().build("elevator_car"));

    // Only the middle of a car collides with the world. It needs passages three blocks wide and three high.
    public static final DeferredHolder<EntityType<?>, EntityType<VehicleEntity>> RANGER = TYPES.register("ranger", () -> vehicle(VehicleModel.RANGER, 2.2F, 2.2F));
    public static final DeferredHolder<EntityType<?>, EntityType<VehicleEntity>> TRAIL_RUNNER = TYPES.register("trail_runner", () -> vehicle(VehicleModel.TRAIL_RUNNER, 2.2F, 2.2F));
    public static final DeferredHolder<EntityType<?>, EntityType<VehicleEntity>> SAFARI_TOURER = TYPES.register("safari_tourer", () -> vehicle(VehicleModel.SAFARI_TOURER, 2.2F, 2.2F));
    public static final DeferredHolder<EntityType<?>, EntityType<VehicleEntity>> MONARCH = TYPES.register("monarch", () -> vehicle(VehicleModel.MONARCH, 2.2F, 2.2F));
    public static final DeferredHolder<EntityType<?>, EntityType<VehicleEntity>> MONARCH_ELECTRIC = TYPES.register("monarch_electric", () -> vehicle(VehicleModel.MONARCH_ELECTRIC, 2.2F, 2.2F));
    public static final DeferredHolder<EntityType<?>, EntityType<VehicleEntity>> SOVEREIGN = TYPES.register("sovereign", () -> vehicle(VehicleModel.SOVEREIGN, 2.1F, 2.1F));
    public static final DeferredHolder<EntityType<?>, EntityType<VehicleEntity>> POLAR_CRAWLER = TYPES.register("polar_crawler", () -> vehicle(VehicleModel.POLAR_CRAWLER, 2.6F, 2.6F));
    public static final DeferredHolder<EntityType<?>, EntityType<VehicleEntity>> SNOWMOBILE = TYPES.register("snowmobile", () -> vehicle(VehicleModel.SNOWMOBILE, 1.2F, 1.5F));

    public static final DeferredHolder<EntityType<?>, EntityType<VehicleEntity>> PATROL_BOAT = TYPES.register("patrol_boat", () -> vehicle(VehicleModel.PATROL_BOAT, 2.4F, 2.2F));
    public static final DeferredHolder<EntityType<?>, EntityType<VehicleEntity>> SUBMARINE = TYPES.register("submarine", () -> vehicle(VehicleModel.SUBMARINE, 2.4F, 2.6F));

    /** Swims. */
    public static final DeferredHolder<EntityType<?>, EntityType<WaterDroneEntity>> WATER_DRONE = TYPES.register("water_drone",
            () -> EntityType.Builder.of(WaterDroneEntity::new, MobCategory.MISC)
                    .sized(1.1F, 0.7F).eyeHeight(0.35F).clientTrackingRange(8).updateInterval(2).build("water_drone"));

    private static EntityType<VehicleEntity> vehicle(VehicleModel model, float width, float height) {
        return EntityType.Builder.<VehicleEntity>of((type, level) -> new VehicleEntity(type, level, model), MobCategory.MISC)
                .sized(width, height).clientTrackingRange(10).updateInterval(1).fireImmune().build(model.id());
    }

    public static void register(IEventBus modBus) {
        TYPES.register(modBus);
        modBus.addListener(ModEntities::createAttributes);
    }

    private static void createAttributes(EntityAttributeCreationEvent event) {
        event.put(BRAD.get(), BradEntity.createAttributes().build());
        event.put(TRANSPORTER.get(), TransporterEntity.createAttributes().build());
        event.put(DRONE.get(), DroneEntity.createAttributes().build());
        event.put(BRAD_X.get(), BradXEntity.createAttributes().build());
        event.put(WATER_DRONE.get(), WaterDroneEntity.createAttributes().build());
    }

    private ModEntities() {}
}
