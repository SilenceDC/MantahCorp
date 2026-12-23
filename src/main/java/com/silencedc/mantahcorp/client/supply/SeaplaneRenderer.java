package com.silencedc.mantahcorp.client.supply;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.silencedc.mantahcorp.MantahCorp;
import com.silencedc.mantahcorp.supply.SeaplaneEntity;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.util.Mth;
import software.bernie.geckolib.model.DefaultedEntityGeoModel;
import software.bernie.geckolib.renderer.GeoEntityRenderer;

/** The supply plane. GeckoLib turns only living things by itself, so this does it here. */
public final class SeaplaneRenderer extends GeoEntityRenderer<SeaplaneEntity> {
    /** Blocks above the water around which it tips. */
    private static final float MIDDLE = 1.4F;

    public SeaplaneRenderer(EntityRendererProvider.Context context) {
        super(context, new DefaultedEntityGeoModel<>(MantahCorp.id("seaplane")));
        shadowRadius = 2.5F;
    }

    @Override
    public void render(SeaplaneEntity plane, float yaw, float partialTick, PoseStack pose, MultiBufferSource buffers, int light) {
        pose.pushPose();
        pose.mulPose(Axis.YP.rotationDegrees(-Mth.rotLerp(partialTick, plane.yRotO, plane.getYRot())));
        pose.translate(0, MIDDLE, 0);
        pose.mulPose(Axis.XP.rotationDegrees(Mth.lerp(partialTick, plane.xRotO, plane.getXRot())));
        pose.translate(0, -MIDDLE, 0);
        super.render(plane, yaw, partialTick, pose, buffers, light);
        pose.popPose();
    }
}
