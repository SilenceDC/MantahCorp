package com.silencedc.mantahcorp.client;

import com.silencedc.mantahcorp.MantahCorp;
import com.silencedc.mantahcorp.access.KeycardItem;
import com.silencedc.mantahcorp.client.center.CameraRenderer;
import com.silencedc.mantahcorp.client.center.ScreenRenderer;
import com.silencedc.mantahcorp.client.dome.DomeSky;
import com.silencedc.mantahcorp.client.infrastructure.DoorRenderer;
import com.silencedc.mantahcorp.client.infrastructure.ElevatorCarRenderer;
import com.silencedc.mantahcorp.client.robot.ArcParticle;
import com.silencedc.mantahcorp.client.medical.BradRenderer;
import com.silencedc.mantahcorp.client.medical.MonitorRenderer;
import com.silencedc.mantahcorp.client.medical.TreatmentArmRenderer;
import com.silencedc.mantahcorp.client.robot.DroneRenderer;
import com.silencedc.mantahcorp.client.robot.EmpPulseRenderer;
import com.silencedc.mantahcorp.client.robot.GasParticle;
import com.silencedc.mantahcorp.client.robot.RobotRenderer;
import com.silencedc.mantahcorp.client.robot.TransporterRenderer;
import com.silencedc.mantahcorp.client.robot.WaterDroneRenderer;
import com.silencedc.mantahcorp.client.sea.BuoyRenderer;
import com.silencedc.mantahcorp.client.supply.SeaplaneRenderer;
import com.silencedc.mantahcorp.client.vehicle.VehicleRenderer;
import com.silencedc.mantahcorp.registry.ModBlocks;
import com.silencedc.mantahcorp.registry.ModEffects;
import com.silencedc.mantahcorp.registry.ModEntities;
import com.silencedc.mantahcorp.registry.ModItems;
import net.minecraft.client.renderer.item.ItemProperties;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.event.RegisterParticleProvidersEvent;
import net.neoforged.neoforge.client.event.RegisterShadersEvent;

import java.io.IOException;

@EventBusSubscriber(modid = MantahCorp.MOD_ID, value = Dist.CLIENT)
public final class ClientSetup {
    @SubscribeEvent
    static void registerRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(ModEntities.BRAD.get(), BradRenderer::new);
        event.registerEntityRenderer(ModEntities.BRAD_X.get(), context -> new RobotRenderer<>(context, "brad_x", 0.6F));
        event.registerEntityRenderer(ModEntities.TRANSPORTER.get(), TransporterRenderer::new);
        event.registerEntityRenderer(ModEntities.DRONE.get(), DroneRenderer::new);
        event.registerEntityRenderer(ModEntities.ELEVATOR_CAR.get(), ElevatorCarRenderer::new);
        event.registerEntityRenderer(ModEntities.SEAPLANE.get(), SeaplaneRenderer::new);
        event.registerEntityRenderer(ModEntities.RANGER.get(), VehicleRenderer::new);
        event.registerEntityRenderer(ModEntities.TRAIL_RUNNER.get(), VehicleRenderer::new);
        event.registerEntityRenderer(ModEntities.SAFARI_TOURER.get(), VehicleRenderer::new);
        event.registerEntityRenderer(ModEntities.MONARCH.get(), VehicleRenderer::new);
        event.registerEntityRenderer(ModEntities.MONARCH_ELECTRIC.get(), VehicleRenderer::new);
        event.registerEntityRenderer(ModEntities.SOVEREIGN.get(), VehicleRenderer::new);
        event.registerEntityRenderer(ModEntities.POLAR_CRAWLER.get(), VehicleRenderer::new);
        event.registerEntityRenderer(ModEntities.SNOWMOBILE.get(), VehicleRenderer::new);
        event.registerEntityRenderer(ModEntities.PATROL_BOAT.get(), VehicleRenderer::new);
        event.registerEntityRenderer(ModEntities.SUBMARINE.get(), VehicleRenderer::new);
        event.registerEntityRenderer(ModEntities.WATER_DRONE.get(), WaterDroneRenderer::new);
        event.registerBlockEntityRenderer(ModBlocks.BUOY_ENTITY.get(), context -> new BuoyRenderer());
        event.registerBlockEntityRenderer(ModBlocks.DOOR_ENTITY.get(), DoorRenderer::new);
        event.registerBlockEntityRenderer(ModBlocks.ARM_ENTITY.get(), context -> new TreatmentArmRenderer());
        event.registerBlockEntityRenderer(ModBlocks.MONITOR_ENTITY.get(), MonitorRenderer::new);
        event.registerBlockEntityRenderer(ModBlocks.SCREEN_ENTITY.get(), context -> new ScreenRenderer());
        event.registerBlockEntityRenderer(ModBlocks.CAMERA_ENTITY.get(), CameraRenderer::new);
        event.registerEntityRenderer(ModEntities.EMP_PULSE.get(), EmpPulseRenderer::new);
    }

    /** The heads of cameras belong to no block state. */
    @SubscribeEvent
    static void registerModels(ModelEvent.RegisterAdditional event) {
        event.register(CameraRenderer.HEAD);
    }

    /** Keycards of every level have their own picture. */
    @SubscribeEvent
    static void registerItemProperties(FMLClientSetupEvent event) {
        event.enqueueWork(() -> {
            ItemProperties.register(ModItems.KEYCARD.get(), MantahCorp.id("level"),
                    (stack, level, holder, seed) -> KeycardItem.level(stack).ordinal() / 10F);
            // Its screen is lit while it scans.
            ItemProperties.register(ModItems.VETERINARY_SCANNER.get(), MantahCorp.id("scanning"),
                    (stack, level, holder, seed) -> holder != null && holder.isUsingItem() && holder.getUseItem() == stack ? 1 : 0);
        });
    }

    @SubscribeEvent
    static void registerParticles(RegisterParticleProvidersEvent event) {
        event.registerSpriteSet(ModEffects.ARC.get(), ArcParticle.Provider::new);
        event.registerSpriteSet(ModEffects.GAS.get(), GasParticle.Provider::new);
    }

    @SubscribeEvent
    static void registerShaders(RegisterShadersEvent event) throws IOException {
        DomeSky.registerShaders(event);
    }

    private ClientSetup() {}
}
