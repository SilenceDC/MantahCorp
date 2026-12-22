package com.silencedc.mantahcorp.mixin;

import com.silencedc.mantahcorp.client.dome.ClientDomes;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.DimensionSpecialEffects;
import net.minecraft.client.renderer.LightTexture;
import org.joml.Vector3f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** Lets a dome choose the light its visitors see. NeoForge offers this only to whoever owns the whole dimension. */
@Mixin(LightTexture.class)
abstract class LightTextureMixin {
    @Redirect(method = "updateLightTexture", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/DimensionSpecialEffects;adjustLightmapColors(Lnet/minecraft/client/multiplayer/ClientLevel;FFFFIILorg/joml/Vector3f;)V"))
    private void mantahcorp$domeLight(DimensionSpecialEffects effects, ClientLevel level, float partialTick, float skyDarken, float flicker,
                                      float skyLight, int block, int sky, Vector3f colors) {
        effects.adjustLightmapColors(level, partialTick, skyDarken, flicker, skyLight, block, sky, colors);
        ClientDomes.adjustLight(block, sky, colors);
    }
}
