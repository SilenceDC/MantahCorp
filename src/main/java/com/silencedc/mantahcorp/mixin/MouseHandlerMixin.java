package com.silencedc.mantahcorp.mixin;

import com.silencedc.mantahcorp.client.center.WallPointer;
import net.minecraft.client.MouseHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** At a console the mouse moves the pointer on the wall, and not the head of the player. */
@Mixin(MouseHandler.class)
abstract class MouseHandlerMixin {
    @Shadow
    private double accumulatedDX;
    @Shadow
    private double accumulatedDY;

    @Inject(method = "turnPlayer", at = @At("HEAD"), cancellable = true)
    private void mantahcorp$movePointer(CallbackInfo info) {
        if (WallPointer.moved(accumulatedDX, accumulatedDY)) {
            info.cancel();
        }
    }
}
