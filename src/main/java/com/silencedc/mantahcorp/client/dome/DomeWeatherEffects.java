package com.silencedc.mantahcorp.client.dome;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.silencedc.mantahcorp.MantahCorp;
import com.silencedc.mantahcorp.dome.DomeRecord;
import com.silencedc.mantahcorp.registry.ModBlocks;
import com.silencedc.mantahcorp.registry.ModSounds;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3f;

import java.util.Arrays;

/** Rain, snow, blown sand, and their sounds, around somebody inside a dome. */
final class DomeWeatherEffects {
    private static final ResourceLocation RAIN = ResourceLocation.withDefaultNamespace("textures/environment/rain.png");
    private static final ResourceLocation SNOW = ResourceLocation.withDefaultNamespace("textures/environment/snow.png");
    private static final ResourceLocation DUST = MantahCorp.id("textures/environment/dust.png");
    private static final int REACH = 10;
    private static final int GUSTS = 1500;
    private static final double GUST_ROOM = 22;
    /** The wind blows the same way in every dome. */
    private static final double WIND_X = 0.86;
    private static final double WIND_Z = 0.51;

    // Heights of the ground, remembered for the columns around the camera.
    private static final int MEMORY = 32;
    private static final int UNKNOWN = Integer.MIN_VALUE;
    private static final int[] GROUND = new int[MEMORY * MEMORY];
    private static final long[] COLUMN = new long[MEMORY * MEMORY];
    private static int refreshed;
    @Nullable
    private static DomeRecord remembered;
    @Nullable
    private static Wind wind;

    // --- Ground ---

    /** The first free height above the ground, a roof or water. */
    private static int ground(ClientLevel level, DomeRecord dome, int x, int z) {
        int slot = (x & MEMORY - 1) * MEMORY + (z & MEMORY - 1);
        long column = (long) x << 32 | z & 0xFFFFFFFFL;
        if (COLUMN[slot] != column || GROUND[slot] == UNKNOWN) {
            COLUMN[slot] = column;
            GROUND[slot] = findGround(level, dome, x, z);
        }
        return GROUND[slot];
    }

    private static int findGround(ClientLevel level, DomeRecord dome, int x, int z) {
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        int lowest = dome.center().getY() - 24;
        for (int y = ceiling(dome, x, z); y > lowest; y--) {
            BlockState state = level.getBlockState(pos.set(x, y, z));
            if (!state.isAir() && (state.blocksMotion() || !state.getFluidState().isEmpty())
                    && !state.is(ModBlocks.DOME_GLASS.get()) && !state.is(ModBlocks.DOME_FRAME.get())) {
                return y + 1;
            }
        }
        return lowest;
    }

    private static int ceiling(DomeRecord dome, int x, int z) {
        double out = Math.sqrt(Mth.square(x - dome.center().getX()) + Mth.square(z - dome.center().getZ()));
        return dome.center().getY() + (int) dome.shape().ceiling(out) - 1;
    }

    private static boolean isInside(DomeRecord dome, double x, double z) {
        double dx = x - dome.center().getX() - 0.5;
        double dz = z - dome.center().getZ() - 0.5;
        double r = dome.shape().radius() - 0.6;
        return dx * dx + dz * dz < r * r;
    }

    // --- Drawing ---

    static void render(Minecraft minecraft, DomeView view, Vec3 camera, float partialTick) {
        ClientLevel level = minecraft.level;
        Look look = view.look(partialTick);
        float power = view.power(partialTick);
        if (level == null || look.rain() + look.snow() + look.sand() < 0.02F) {
            return;
        }
        LightTexture light = minecraft.gameRenderer.lightTexture();
        light.turnOnLightLayer();
        RenderSystem.disableCull();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.setShader(GameRenderer::getParticleShader);
        RenderSystem.setShaderColor(1, 1, 1, 1);
        float time = level.getGameTime() % 72000 + partialTick;
        if (look.rain() > 0.02F) {
            columns(level, view.dome(), camera, time, true, look.rain() * power, look.wind());
        }
        if (look.snow() > 0.02F) {
            columns(level, view.dome(), camera, time, false, look.snow() * power, look.wind());
        }
        float blown = Math.max(look.sand(), look.snow() * Mth.clamp((look.wind() - 0.4F) / 0.6F, 0, 1)) * power;
        if (blown > 0.02F) {
            Vector3f color = new Vector3f(0.95F, 0.97F, 1).lerp(new Vector3f(1, 0.84F, 0.60F), look.sand() / Math.max(0.01F, look.sand() + look.snow()));
            gusts(level, view.dome(), camera, time, blown, color);
        }
        RenderSystem.depthMask(true);
        RenderSystem.enableCull();
        RenderSystem.disableBlend();
        light.turnOffLightLayer();
    }

    /** Falls the way natural rain and snow do, a strip for each column of blocks, but slants in the wind. */
    private static void columns(ClientLevel level, DomeRecord dome, Vec3 camera, float time, boolean rain, float strength, float wind) {
        RenderSystem.setShaderTexture(0, rain ? RAIN : SNOW);
        BufferBuilder builder = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.PARTICLE);
        int cx = Mth.floor(camera.x);
        int cy = Mth.floor(camera.y);
        int cz = Mth.floor(camera.z);
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        double slant = rain ? wind * 0.28 : wind * wind * 1.3;
        for (int z = cz - REACH; z <= cz + REACH; z++) {
            for (int x = cx - REACH; x <= cx + REACH; x++) {
                double dx = x + 0.5 - camera.x;
                double dz = z + 0.5 - camera.z;
                double away = Math.sqrt(dx * dx + dz * dz);
                if (away > REACH || away < 0.01 || !isInside(dome, x + 0.5, z + 0.5)) {
                    continue;
                }
                int bottom = Math.max(ground(level, dome, x, z), cy - REACH);
                int top = Math.min(ceiling(dome, x, z), cy + REACH);
                if (bottom >= top) {
                    continue;
                }
                RandomSource random = RandomSource.create((long) x * x * 3121 + x * 45238971L ^ (long) z * z * 418711 + z * 13761L);
                double sideX = -dz / away * 0.5;
                double sideZ = dx / away * 0.5;
                float slide = random.nextFloat();
                float fall = rain ? -(time * (0.11F + 0.04F * random.nextFloat()) + slide * 32) % 32 : -(time * (0.006F + 0.03F * wind) + slide * 32) % 32;
                float across = rain ? 0 : slide + time * 0.0015F * (random.nextFloat() - 0.5F);
                float near = (float) (1 - away * away / (REACH * REACH));
                float alpha = (near * (rain ? 0.5F : 0.3F) + 0.5F) * strength;
                int packed = LevelRenderer.getLightColor(level, pos.set(x, Math.clamp(cy, bottom, top), z));
                double lean = slant * (top - bottom);
                double topX = dx - WIND_X * lean;
                double topZ = dz - WIND_Z * lean;
                strip(builder, topX - sideX, top - camera.y, topZ - sideZ, across, bottom * 0.25F + fall, alpha, packed);
                strip(builder, topX + sideX, top - camera.y, topZ + sideZ, across + 1, bottom * 0.25F + fall, alpha, packed);
                strip(builder, dx + sideX, bottom - camera.y, dz + sideZ, across + 1, top * 0.25F + fall, alpha, packed);
                strip(builder, dx - sideX, bottom - camera.y, dz - sideZ, across, top * 0.25F + fall, alpha, packed);
            }
        }
        draw(builder);
    }

    private static void strip(BufferBuilder builder, double x, double y, double z, float u, float v, float alpha, int light) {
        builder.addVertex((float) x, (float) y, (float) z).setUv(u, v).setColor(1, 1, 1, alpha).setLight(light);
    }

    /** Streaks of sand or snow that race past in the wind. They fill a box that moves with the camera. */
    private static void gusts(ClientLevel level, DomeRecord dome, Vec3 camera, float time, float strength, Vector3f color) {
        RenderSystem.setShaderTexture(0, DUST);
        BufferBuilder builder = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.PARTICLE);
        RandomSource random = RandomSource.create(7);
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int i = 0; i < GUSTS * strength; i++) {
            double speed = 0.45 + random.nextDouble() * 0.5;
            double x = around(random.nextDouble() * GUST_ROOM + WIND_X * speed * time - camera.x);
            double z = around(random.nextDouble() * GUST_ROOM + WIND_Z * speed * time - camera.z);
            double y = around(random.nextDouble() * GUST_ROOM - time * 0.04 + Math.sin(time * 0.07 + i) * 0.5 - camera.y) * 0.55;
            float length = 0.5F + random.nextFloat() * 1.3F;
            float thick = 0.025F + random.nextFloat() * 0.07F;
            float shade = 0.72F + random.nextFloat() * 0.38F;
            int bx = Mth.floor(x + camera.x);
            int by = Mth.floor(y + camera.y);
            int bz = Mth.floor(z + camera.z);
            if (!isInside(dome, x + camera.x, z + camera.z) || by >= ceiling(dome, bx, bz) || by < ground(level, dome, bx, bz)) {
                continue;
            }
            double away = Math.sqrt(x * x + y * y + z * z);
            float alpha = strength * 0.75F * (float) Mth.clamp((GUST_ROOM / 2 - away) / 5, 0, 1) * (float) Mth.clamp((away - 0.6) / 1.5, 0, 1);
            if (alpha <= 0.01F) {
                continue;
            }
            int packed = LevelRenderer.getLightColor(level, pos.set(bx, by, bz));
            double ex = WIND_X * length / 2;
            double ez = WIND_Z * length / 2;
            dust(builder, x - ex, y - thick, z - ez, 0, 1, color, shade, alpha, packed);
            dust(builder, x + ex, y - thick, z + ez, 1, 1, color, shade, alpha, packed);
            dust(builder, x + ex, y + thick, z + ez, 1, 0, color, shade, alpha, packed);
            dust(builder, x - ex, y + thick, z - ez, 0, 0, color, shade, alpha, packed);
        }
        draw(builder);
    }

    private static void dust(BufferBuilder builder, double x, double y, double z, float u, float v, Vector3f color, float shade, float alpha, int light) {
        builder.addVertex((float) x, (float) y, (float) z).setUv(u, v).setColor(Math.min(1, color.x * shade), Math.min(1, color.y * shade), Math.min(1, color.z * shade), alpha).setLight(light);
    }

    /** Leaves the box on one side and comes back on the other. */
    private static double around(double value) {
        return value - Math.floor(value / GUST_ROOM + 0.5) * GUST_ROOM;
    }

    private static void draw(BufferBuilder builder) {
        MeshData mesh = builder.build();
        if (mesh != null) {
            BufferUploader.drawWithShader(mesh);
        }
    }

    // --- Every tick ---

    static void tick(Minecraft minecraft, ClientLevel level, @Nullable DomeView view, boolean strike) {
        if (view == null) {
            return;
        }
        DomeRecord dome = view.dome();
        if (remembered == null || !remembered.id().equals(dome.id())) {
            remembered = dome;
            Arrays.fill(GROUND, UNKNOWN);
        }
        for (int i = 0; i < MEMORY; i++) {
            GROUND[refreshed++ % GROUND.length] = UNKNOWN; // So new roofs are noticed within two seconds.
        }
        Look look = view.look(1);
        Vec3 camera = minecraft.gameRenderer.getMainCamera().getPosition();
        if (look.wind() > 0.4F && (wind == null || wind.isStopped())) {
            wind = new Wind();
            minecraft.getSoundManager().play(wind);
        }
        if (strike) {
            level.playLocalSound(camera.x, camera.y + 12, camera.z, SoundEvents.LIGHTNING_BOLT_THUNDER, SoundSource.WEATHER, 2, 0.8F + level.random.nextFloat() * 0.2F, false);
        }
        if (look.rain() > 0.1F) {
            splash(level, dome, camera, look.rain());
        }
    }

    private static void splash(ClientLevel level, DomeRecord dome, Vec3 camera, float strength) {
        RandomSource random = level.random;
        BlockPos heard = null;
        for (int i = 0; i < 40 * strength; i++) {
            int x = Mth.floor(camera.x) + random.nextInt(REACH * 2 + 1) - REACH;
            int z = Mth.floor(camera.z) + random.nextInt(REACH * 2 + 1) - REACH;
            int y = ground(level, dome, x, z);
            if (!isInside(dome, x + 0.5, z + 0.5) || Math.abs(y - camera.y) > REACH) {
                continue;
            }
            heard = new BlockPos(x, y, z);
            level.addParticle(ParticleTypes.RAIN, x + random.nextDouble(), y + 0.02, z + random.nextDouble(), 0, 0, 0);
        }
        if (heard != null && random.nextInt(3) == 0) {
            boolean roof = heard.getY() > camera.y + 1;
            level.playLocalSound(heard.getX(), heard.getY(), heard.getZ(), roof ? SoundEvents.WEATHER_RAIN_ABOVE : SoundEvents.WEATHER_RAIN,
                    SoundSource.WEATHER, (roof ? 0.1F : 0.2F) * strength, roof ? 0.5F : 1, false);
        }
    }

    /** One long sound that follows the storm. */
    private static final class Wind extends AbstractTickableSoundInstance {
        private Wind() {
            super(ModSounds.DOME_WIND.get(), SoundSource.WEATHER, SoundInstance.createUnseededRandom());
            looping = true;
            delay = 0;
            volume = 0.01F;
            pitch = 0.9F;
            relative = true;
            attenuation = Attenuation.NONE;
        }

        @Override
        public void tick() {
            DomeView view = ClientDomes.inside();
            float goal = view == null ? 0 : Mth.clamp((view.look(1).wind() - 0.3F) / 0.7F, 0, 1) * 0.45F;
            volume += (goal - volume) * 0.05F;
            pitch = 0.9F + volume * 0.35F;
            if (volume < 0.01F && goal == 0) {
                stop();
            }
        }

        @Override
        public boolean canStartSilent() {
            return true;
        }
    }

    private DomeWeatherEffects() {}
}
