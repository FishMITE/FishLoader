package org.moddedmite.fishloader.builtin.raytracing.game.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.*;
import org.lwjglx.opengl.Display;
import org.moddedmite.fishloader.builtin.raytracing.game.DynamicLightTracker;
import org.moddedmite.fishloader.builtin.raytracing.game.RayTracingSession;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Scope only world draws. GUI previews also use RenderManager. */
@Mixin(RenderGlobal.class)
public abstract class RenderGlobalMixin {
    @WrapOperation(method = "renderEntities(Lnet/minecraft/Vec3;Lnet/minecraft/ICamera;F)V", expect = 2,
            at = @At(value = "INVOKE", target = "Lnet/minecraft/RenderManager;renderEntity(Lnet/minecraft/Entity;F)V"))
    private void fish$model(RenderManager renderer, Entity entity, float tick, Operation<Void> original) {
        if (!RayTracingSession.RTX || !Display.isVulkan() || entity.isInvisible()
                || !(entity instanceof EntityLivingBase || entity instanceof EntityItem)) {
            original.call(renderer,entity,tick);
            return;
        }
        int material = entity instanceof EntityItem item ? DynamicLightTracker.material(item.getEntityItem()) : 0;
        Display.rtxModel(Integer.toUnsignedLong(entity.entityId),1,material);
        try { original.call(renderer,entity,tick); }
        finally { Display.rtxModel(0,0,0); }
    }

    @WrapOperation(method = "renderEntities(Lnet/minecraft/Vec3;Lnet/minecraft/ICamera;F)V", expect = 1,
            at = @At(value = "INVOKE", target = "Lnet/minecraft/TileEntityRenderer;renderTileEntity(Lnet/minecraft/TileEntity;F)V"))
    private void fish$tile(TileEntityRenderer renderer, TileEntity tile, float tick, Operation<Void> original) {
        if (!RayTracingSession.RTX || !Display.isVulkan()) {
            original.call(renderer,tile,tick);
            return;
        }
        long key = Long.MIN_VALUE | Integer.toUnsignedLong(System.identityHashCode(tile));
        Display.rtxModel(key,1,0);
        try { original.call(renderer,tile,tick); }
        finally { Display.rtxModel(0,0,0); }
    }
}
