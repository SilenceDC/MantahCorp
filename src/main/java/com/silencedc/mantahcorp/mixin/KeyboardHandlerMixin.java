package com.silencedc.mantahcorp.mixin;

import com.silencedc.mantahcorp.client.center.WallPointer;
import net.minecraft.client.KeyboardHandler;
import org.lwjgl.glfw.GLFW;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Typing into a field on a wall of monitors must not walk, jump or open the inventory. */
@Mixin(KeyboardHandler.class)
abstract class KeyboardHandlerMixin {
    /** Keys that are let go still reach the game, or it would think they are held forever. */
    @Inject(method = "keyPress", at = @At("HEAD"), cancellable = true)
    private void mantahcorp$typeKey(long window, int key, int scan, int action, int modifiers, CallbackInfo info) {
        if (action != GLFW.GLFW_RELEASE && WallPointer.typed(key)) {
            info.cancel();
        }
    }

    @Inject(method = "charTyped", at = @At("HEAD"), cancellable = true)
    private void mantahcorp$typeLetter(long window, int letter, int modifiers, CallbackInfo info) {
        if (WallPointer.typedLetter(letter)) {
            info.cancel();
        }
    }
}
