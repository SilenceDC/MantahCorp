package com.silencedc.mantahcorp.mixin;

import com.silencedc.mantahcorp.client.dome.ClientDomes;
import net.minecraft.client.renderer.LevelRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Natural rain falls on top of a dome. Whoever is inside must not see or hear it through the artificial sky. */
@Mixin(LevelRenderer.class)
abstract class LevelRendererMixin {
    @Inject(method = {"renderSnowAndRain", "tickRain"}, at = @At("HEAD"), cancellable = true)
    private void mantahcorp$hideNaturalWeather(CallbackInfo info) {
        if (ClientDomes.hidesWeather()) {
            info.cancel();
        }
    }
}
