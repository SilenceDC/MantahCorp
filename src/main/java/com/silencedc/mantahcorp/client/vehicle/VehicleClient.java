package com.silencedc.mantahcorp.client.vehicle;

import com.silencedc.mantahcorp.MantahCorp;
import com.silencedc.mantahcorp.network.VehiclePayloads;
import com.silencedc.mantahcorp.vehicle.VehicleEntity;
import com.silencedc.mantahcorp.vehicle.VehicleModel;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.tags.FluidTags;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.CalculateDetachedCameraDistanceEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/** Speed on the screen, the horn, and a camera that stays outside of the car. */
@EventBusSubscriber(modid = MantahCorp.MOD_ID, value = Dist.CLIENT)
public final class VehicleClient {
    /** Blocks per tick to kilometers per hour. */
    private static final double KMH = 20 * 3.6;
    private static final int HORN_INTERVAL = 6;

    @SubscribeEvent
    static void registerLayers(RegisterGuiLayersEvent event) {
        event.registerAboveAll(MantahCorp.id("speed"), VehicleClient::draw);
    }

    @SubscribeEvent
    static void onCamera(CalculateDetachedCameraDistanceEvent event) {
        if (event.getCamera().getEntity() != null && event.getCamera().getEntity().getVehicle() instanceof VehicleEntity vehicle) {
            event.setDistance(Math.max(event.getDistance(), (float) vehicle.model().length() * 1.35F));
        }
    }

    @SubscribeEvent
    static void onTick(ClientTickEvent.Post event) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player != null && minecraft.player.getVehicle() instanceof VehicleEntity submarine && submarine.model().medium() == VehicleModel.Medium.DIVES) {
            boolean drives = minecraft.screen == null && submarine.getFirstPassenger() == minecraft.player;
            submarine.setRise(!drives ? 0 : minecraft.options.keyJump.isDown() ? 1 : minecraft.options.keySprint.isDown() ? -1 : 0);
            return; // The key of the horn lifts it.
        }
        if (minecraft.player != null && minecraft.screen == null && minecraft.player.tickCount % HORN_INTERVAL == 0 && minecraft.options.keyJump.isDown()
                && minecraft.player.getVehicle() instanceof VehicleEntity vehicle && vehicle.getFirstPassenger() == minecraft.player) {
            PacketDistributor.sendToServer(VehiclePayloads.Horn.INSTANCE);
        }
    }

    private static void draw(GuiGraphics graphics, DeltaTracker delta) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.options.hideGui || minecraft.player == null || !(minecraft.player.getVehicle() instanceof VehicleEntity vehicle)) {
            return;
        }
        int right = graphics.guiWidth() - 8;
        int y = graphics.guiHeight() - 34;
        Component speed = Component.translatable("hud.mantahcorp.speed", Math.round(Math.abs(vehicle.shownSpeed()) * KMH));
        Component trip = null;
        if (vehicle.goal().isPresent()) {
            BlockPos goal = vehicle.goal().get();
            trip = Component.translatable("hud.mantahcorp.trip", Math.round(Math.hypot(goal.getX() + 0.5 - vehicle.getX(), goal.getZ() + 0.5 - vehicle.getZ())));
        }
        if (vehicle.model().medium() == VehicleModel.Medium.DIVES && trip == null && minecraft.level != null) {
            BlockPos.MutableBlockPos pos = vehicle.blockPosition().mutable();
            int deep = 0;
            while (deep < 200 && minecraft.level.getFluidState(pos).is(FluidTags.WATER)) {
                pos.move(0, 1, 0);
                deep++;
            }
            trip = Component.translatable("hud.mantahcorp.depth", deep);
        }
        int width = Math.max(minecraft.font.width(speed), trip == null ? 0 : minecraft.font.width(trip)) + 12;
        int top = trip == null ? y + 11 : y;
        graphics.fill(right - width, top - 4, right, y + 23, 0xB0101C2E);
        graphics.fill(right - width, top - 4, right - width + 2, y + 23, 0xFF4FE3FF);
        if (trip != null) {
            graphics.drawString(minecraft.font, trip, right - width + 7, y, 0xFF8FD8E8);
        }
        graphics.drawString(minecraft.font, speed, right - width + 7, y + 11, 0xFFFFFFFF);
    }

    private VehicleClient() {}
}
