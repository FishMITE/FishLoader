package org.moddedmite.fishloader.builtin.raytracing.game.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.Entity;
import net.minecraft.Render;
import org.lwjglx.opengl.Display;
import org.moddedmite.fishloader.builtin.raytracing.game.RayTracingSession;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(Render.class)
public abstract class RenderMixin {
    // Mark only the vanilla shadow decal. Preserve the separate fire overlay.
    @WrapOperation(method = "doRenderShadowAndFire(Lnet/minecraft/Entity;DDDFF)V", expect = 1,
            at = @At(value = "INVOKE", target = "Lnet/minecraft/Render;renderShadow(Lnet/minecraft/Entity;DDDFF)V"))
    private void fish$shadow(Render renderer, Entity entity, double x, double y, double z,
                             float opacity, float tick, Operation<Void> original) {
        if (!RayTracingSession.RTX || !Display.isVulkan()) {
            original.call(renderer,entity,x,y,z,opacity,tick);
            return;
        }
        Display.rtxModel(Integer.toUnsignedLong(entity.entityId),3,0);
        try { original.call(renderer,entity,x,y,z,opacity,tick); }
        finally { Display.rtxModel(0,0,0); }
    }
}
