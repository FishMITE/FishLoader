package worldprobe.mixin;

import net.minecraft.EntityRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import worldprobe.ShadowScene;

/** Keep raster rain streaks and splash particles out of diagnostic images. */
@Mixin(EntityRenderer.class)
public class RainProbe {
    @Inject(method = "renderRainSnow", at = @At("HEAD"), cancellable = true)
    private void suppressStreaks(float partial, CallbackInfo ci) {
        if (ShadowScene.RAINYARD) ci.cancel();
    }

    @Inject(method = "addRainParticles", at = @At("HEAD"), cancellable = true)
    private void suppressSplashes(CallbackInfo ci) {
        if (ShadowScene.RAINYARD) ci.cancel();
    }
}
