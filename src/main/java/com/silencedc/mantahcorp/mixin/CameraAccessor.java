package com.silencedc.mantahcorp.mixin;

import net.minecraft.client.Camera;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** How high above the feet the game looks. Added to every camera, also to one that is no player. */
@Mixin(Camera.class)
public interface CameraAccessor {
    @Accessor("eyeHeight")
    float mantahcorp$eyeHeight();

    @Accessor("eyeHeightOld")
    float mantahcorp$eyeHeightOld();
}
