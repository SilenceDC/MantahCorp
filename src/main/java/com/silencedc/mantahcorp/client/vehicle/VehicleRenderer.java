package com.silencedc.mantahcorp.client.vehicle;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.silencedc.mantahcorp.MantahCorp;
import com.silencedc.mantahcorp.vehicle.VehicleEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import software.bernie.geckolib.animation.AnimationState;
import software.bernie.geckolib.cache.object.BakedGeoModel;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.cache.object.GeoQuad;
import software.bernie.geckolib.model.GeoModel;
import software.bernie.geckolib.renderer.GeoEntityRenderer;
import software.bernie.geckolib.renderer.layer.GeoRenderLayer;

/**
 * Draws all vehicles. The bone named paint takes the color of the car, lights shine, and wheels, tracks and the
 * steering wheel turn as far as the car really does. Windows come last, so one can look through them.
 */
public final class VehicleRenderer extends GeoEntityRenderer<VehicleEntity> {
    private static final int WHITE = 0xFFFFFFFF;
    private static final int LAMP_OFF = 0xFFB4B8BC;
    private static final int TAIL_OFF = 0xFF8C8484;
    private static final int DISPLAY_OFF = 0xFF3C444A;
    private static final int WHEELS = 7;
    /** Of the cleats, in model units. The snowmobile's are closer together. */
    private static final float STEP = 4;
    private static final float SHORT_STEP = 3.5F;

    private boolean drawingGlass;
    private boolean drawingGlow;

    public VehicleRenderer(EntityRendererProvider.Context context) {
        super(context, new Model());
        shadowRadius = 1.6F;
        addRenderLayer(new Windows(this));
    }

    @Override
    public void render(VehicleEntity vehicle, float yaw, float partialTick, PoseStack pose, MultiBufferSource buffers, int light) {
        pose.pushPose();
        pose.mulPose(Axis.YP.rotationDegrees(-Mth.rotLerp(partialTick, vehicle.yRotO, vehicle.getYRot())));
        pose.mulPose(Axis.XP.rotationDegrees(-vehicle.tilt(partialTick)));
        super.render(vehicle, yaw, partialTick, pose, buffers, light);
        pose.popPose();
    }

    @Override
    public void renderRecursively(PoseStack pose, VehicleEntity vehicle, GeoBone bone, RenderType type, MultiBufferSource buffers,
                                  VertexConsumer buffer, boolean isReRender, float partialTick, int light, int overlay, int color) {
        String name = bone.getName();
        if (!name.equals("root") && name.equals("glass") != drawingGlass) {
            return;
        }
        int shine = switch (name) {
            case "head" -> vehicle.isLit() ? WHITE : 0;
            case "tail" -> vehicle.isRunning() && (vehicle.isBraking() || vehicle.isLit()) ? WHITE : 0;
            case "glow" -> vehicle.isRunning() ? WHITE : 0;
            default -> 0;
        };
        int own = switch (name) {
            case "paint" -> 0xFF000000 | vehicle.color();
            case "head" -> LAMP_OFF;
            case "tail" -> TAIL_OFF;
            case "glow" -> DISPLAY_OFF;
            default -> color;
        };
        drawingGlow = shine != 0;
        super.renderRecursively(pose, vehicle, bone, type, buffers, buffer, isReRender, partialTick,
                shine != 0 ? LightTexture.FULL_BRIGHT : light, overlay, shine != 0 ? shine : own);
        drawingGlow = false;
    }

    /** Surfaces facing up get full light in Minecraft, so glowing parts claim to face up. */
    @Override
    public void createVerticesOfQuad(GeoQuad quad, Matrix4f pose, Vector3f normal, VertexConsumer buffer, int light, int overlay, int color) {
        if (drawingGlow) {
            normal.set(0, 1, 0);
        }
        super.createVerticesOfQuad(quad, pose, normal, buffer, light, overlay, color);
    }

    /** They hide nothing behind them, or the people inside would vanish. */
    private static final class Windows extends GeoRenderLayer<VehicleEntity> {
        private final VehicleRenderer cars;

        Windows(VehicleRenderer cars) {
            super(cars);
            this.cars = cars;
        }

        @Override
        public void render(PoseStack pose, VehicleEntity vehicle, BakedGeoModel model, @Nullable RenderType type, MultiBufferSource buffers,
                           @Nullable VertexConsumer buffer, float partialTick, int light, int overlay) {
            // Nobody notices the windscreen while looking through it.
            Minecraft minecraft = Minecraft.getInstance();
            if (minecraft.options.getCameraType().isFirstPerson() && minecraft.getCameraEntity() != null && minecraft.getCameraEntity().getVehicle() == vehicle) {
                return;
            }
            RenderType glass = RenderType.entityTranslucentEmissive(getTextureResource(vehicle));
            cars.drawingGlass = true;
            getRenderer().reRender(model, pose, buffers, vehicle, glass, buffers.getBuffer(glass), partialTick, light, overlay, WHITE);
            cars.drawingGlass = false;
        }
    }

    private static final class Model extends GeoModel<VehicleEntity> {
        private static ResourceLocation path(VehicleEntity vehicle, String folder, String ending) {
            return MantahCorp.id(folder + "/entity/" + vehicle.model().id() + ending);
        }

        @Override
        public ResourceLocation getModelResource(VehicleEntity vehicle) {
            return path(vehicle, "geo", ".geo.json");
        }

        @Override
        public ResourceLocation getTextureResource(VehicleEntity vehicle) {
            return path(vehicle, "textures", ".png");
        }

        @Override
        public ResourceLocation getAnimationResource(VehicleEntity vehicle) {
            return path(vehicle, "animations", ".animation.json");
        }

        @Override
        public void setCustomAnimations(VehicleEntity vehicle, long instanceId, AnimationState<VehicleEntity> state) {
            float rolled = vehicle.rolled(state.getPartialTick());
            float wheel = vehicle.wheel(state.getPartialTick()) * Mth.DEG_TO_RAD;
            for (String side : new String[]{"l", "r"}) {
                for (int i = 0; i < WHEELS; i++) {
                    GeoBone bone = getAnimationProcessor().getBone("wheel_" + side + i);
                    if (bone != null) {
                        // Its middle is as high as it is large.
                        bone.setRotX(-rolled * 16 / Math.max(1, bone.getPivotY()));
                    }
                }
                turn("turn_" + side + "0", -wheel);
                roll("tread_low_" + side, rolled, 1, vehicle);
                roll("tread_high_" + side, rolled, -1, vehicle);
            }
            for (String side : new String[]{"l", "r", "c"}) {
                GeoBone propeller = getAnimationProcessor().getBone("prop_" + side);
                if (propeller != null) {
                    propeller.setRotZ(rolled * (side.equals("r") ? -5 : 5));
                }
            }
            GeoBone steering = getAnimationProcessor().getBone("steer");
            if (steering != null) {
                boolean bars = vehicle.model().isForSnow() && vehicle.model().seats().size() == 2;
                steering.setRotY(bars ? -wheel : 0);
                steering.setRotZ(bars ? 0 : wheel * 3);
            }
        }

        private void turn(String name, float angle) {
            GeoBone bone = getAnimationProcessor().getBone(name);
            if (bone != null) {
                bone.setRotY(angle);
            }
        }

        /** The cleats on the ground stay where they are while the car moves on, and jump back by one step. */
        private void roll(String name, float rolled, int way, VehicleEntity vehicle) {
            GeoBone bone = getAnimationProcessor().getBone(name);
            if (bone != null) {
                float step = vehicle.model().seats().size() == 2 ? SHORT_STEP : STEP;
                bone.setPosZ(way * Mth.positiveModulo(rolled * 16, step) - (way > 0 ? 0 : -step));
            }
        }
    }
}
