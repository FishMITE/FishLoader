package org.moddedmite.fishloader.builtin.raytracing.game.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.EntityLivingBase;
import net.minecraft.ItemRenderer;
import net.minecraft.ItemStack;
import org.lwjglx.opengl.Display;
import org.moddedmite.fishloader.builtin.raytracing.game.DynamicLightTracker;
import org.moddedmite.fishloader.builtin.raytracing.game.RayTracingSession;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(ItemRenderer.class)
public abstract class ItemRendererMixin {
    // Use the actually rendered stack during equip transitions. Keep skin separate from tool material.
    @WrapOperation(method = "renderItemInFirstPerson(F)V", expect = 3, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/ItemRenderer;renderItem(Lnet/minecraft/EntityLivingBase;Lnet/minecraft/ItemStack;I)V"))
    private void fish$held(ItemRenderer renderer, EntityLivingBase owner, ItemStack stack, int pass,
                           Operation<Void> original) {
        if (!RayTracingSession.RTX || !Display.isVulkan()) {
            original.call(renderer,owner,stack,pass);
            return;
        }
        Display.rtxModel(1L + pass,2,DynamicLightTracker.material(stack));
        try { original.call(renderer,owner,stack,pass); }
        finally { Display.rtxModel(0,0,0); }
    }
}
