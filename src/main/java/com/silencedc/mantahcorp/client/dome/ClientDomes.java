package com.silencedc.mantahcorp.client.dome;

import com.silencedc.mantahcorp.MantahCorp;
import com.silencedc.mantahcorp.client.tracking.HologramPanels;
import com.silencedc.mantahcorp.dome.DomeRecord;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.FogRenderer;
import net.minecraft.util.Mth;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.material.FogType;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3f;

import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * The domes this client knows, and the one it is in. Everything artificial is drawn only for somebody
 * inside, so the real sky, weather and light are never touched for anybody else.
 */
@EventBusSubscriber(modid = MantahCorp.MOD_ID, value = Dist.CLIENT)
public final class ClientDomes {
    private static final Map<UUID, DomeView> VIEWS = new HashMap<>();
    @Nullable
    private static DomeView inside;
    /** The light goes back to normal gradually after leaving, unlike the sky. */
    private static float lit;
    private static final Vector3f LIGHT = new Vector3f(1, 1, 1);
    private static boolean buried;

    public static void show(List<DomeRecord> domes) {
        VIEWS.keySet().removeIf(id -> domes.stream().noneMatch(dome -> dome.id().equals(id)));
        domes.forEach(dome -> VIEWS.computeIfAbsent(dome.id(), id -> new DomeView(dome)).update(dome));
        if (inside != null && !VIEWS.containsValue(inside)) {
            inside = null;
        }
    }

    public static Optional<DomeRecord> dome(UUID id) {
        return Optional.ofNullable(VIEWS.get(id)).map(DomeView::dome);
    }

    public static Collection<DomeRecord> all() {
        return VIEWS.values().stream().map(DomeView::dome).toList();
    }

    /** The dome around the camera, as long as any of its panels is lit. */
    @Nullable
    static DomeView inside() {
        return inside != null && inside.power(1) > 0 ? inside : null;
    }

    /** True if natural rain and snow cannot be seen from here. */
    public static boolean hidesWeather() {
        return inside() != null;
    }

    private static void look(ClientLevel level, Camera camera) {
        if (inside != null && inside.holds(level, camera.getPosition())) {
            return;
        }
        inside = null;
        for (DomeView view : VIEWS.values()) {
            if (view.holds(level, camera.getPosition())) {
                inside = view;
                view.enter();
                return;
            }
        }
    }

    @SubscribeEvent
    static void onTick(ClientTickEvent.Post event) {
        Minecraft minecraft = Minecraft.getInstance();
        ClientLevel level = minecraft.level;
        if (level == null || minecraft.isPaused()) {
            return;
        }
        boolean strike = inside != null && inside.tick(level, minecraft.gameRenderer.getMainCamera().getPosition());
        DomeView view = inside();
        lit = Mth.clamp(lit + (view != null && view.isOn() ? 0.05F : -0.05F), 0, 1);
        if (view != null) {
            LIGHT.set(view.look(1).light());
            float flash = view.flash(level.getGameTime(), 1);
            LIGHT.lerp(new Vector3f(1, 1, 1.05F), flash * 0.8F);
            DomeRecord dome = view.dome();
            buried = level.getBrightness(LightLayer.SKY, dome.center().above(dome.shape().height() - 2)) < 8;
        }
        if (view != null) {
            HologramPanels.tick(view.dome());
        }
        DomeWeatherEffects.tick(minecraft, level, view, strike);
    }

    @SubscribeEvent
    static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        VIEWS.clear();
        inside = null;
        lit = 0;
    }

    // --- Drawing ---

    /** The first event of every frame that knows the camera. */
    @SubscribeEvent
    static void onFogColor(ViewportEvent.ComputeFogColor event) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null) {
            return;
        }
        look(level, event.getCamera());
        DomeView view = inside();
        if (view != null && event.getCamera().getFluidInCamera() == FogType.NONE) {
            float partialTick = (float) event.getPartialTick();
            Vector3f fog = new Vector3f(view.look(partialTick).horizon()).lerp(new Vector3f(0.85F, 0.9F, 1), view.flash(level.getGameTime(), partialTick) * 0.5F);
            Vector3f mixed = new Vector3f(event.getRed(), event.getGreen(), event.getBlue()).lerp(fog, view.power(partialTick));
            event.setRed(mixed.x);
            event.setGreen(mixed.y);
            event.setBlue(mixed.z);
        }
    }

    @SubscribeEvent
    static void onFog(ViewportEvent.RenderFog event) {
        DomeView view = inside();
        if (view == null || event.getType() != FogType.NONE || event.getMode() != FogRenderer.FogMode.FOG_TERRAIN) {
            return;
        }
        float power = view.power((float) event.getPartialTick());
        float sight = view.look((float) event.getPartialTick()).sight();
        float far = Mth.lerp(power, event.getFarPlaneDistance(), Math.min(sight, Math.max(event.getFarPlaneDistance(), 32)));
        event.setFarPlaneDistance(far);
        event.setNearPlaneDistance(Mth.lerp(power, event.getNearPlaneDistance(), sight < 40 ? 0 : far * 0.25F));
        event.setCanceled(true); // Only then are the new distances used.
    }

    @SubscribeEvent
    static void onRender(RenderLevelStageEvent event) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level == null) {
            return;
        }
        float partialTick = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_PARTICLES) {
            DomePreview.render(minecraft, event);
            for (DomeView view : VIEWS.values()) {
                if (view != inside && !view.dome().net() && view.dome().isIn(minecraft.level)) {
                    DomeSky.renderGlass(view.dome(), minecraft.level, event, partialTick);
                }
            }
        }
        DomeView view = inside();
        if (view == null) {
            return;
        }
        if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_SKY) {
            DomeSky.renderSky(view, minecraft.level, event, partialTick);
        } else if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_WEATHER) {
            DomeSky.renderClouds(view, minecraft.level, event, partialTick);
            DomeWeatherEffects.render(minecraft, view, event.getCamera().getPosition(), partialTick);
            HologramPanels.render(view.dome(), minecraft.level, event, partialTick, view.power(partialTick));
        }
    }

    // --- Light ---

    /**
     * Replaces the light of the sky by that of the dome, for one combination of light levels. Lamps keep
     * their warm light. Called for all 256 combinations whenever Minecraft renews its light.
     */
    public static void adjustLight(int block, int sky, Vector3f color) {
        if (lit <= 0) {
            return;
        }
        // Real sunlight never reaches a dome under the ground, so there the panels shine everywhere.
        float fromSky = curve(buried ? Math.max(sky, 13) : sky);
        float lamp = curve(block) * 1.5F;
        Vector3f dome = new Vector3f(LIGHT).mul(fromSky)
                .add(lamp, lamp * ((lamp * 0.6F + 0.4F) * 0.6F + 0.4F), lamp * (lamp * lamp * 0.6F + 0.4F))
                .lerp(new Vector3f(0.75F, 0.75F, 0.75F), 0.04F);
        dome.set(Mth.clamp(dome.x, 0, 1), Mth.clamp(dome.y, 0, 1), Mth.clamp(dome.z, 0, 1));
        color.lerp(dome, lit);
    }

    /** The way brightness falls with the light level in the overworld. */
    private static float curve(int level) {
        float f = level / 15F;
        return f / (4 - 3 * f);
    }

    private ClientDomes() {}
}
