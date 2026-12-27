package org.moddedmite.fishloader.builtin.highway.game.mixin;

import net.minecraft.*;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.*;
@Mixin(RendererLivingEntity.class)
public abstract class LivingLayers {
    @Inject(method = "doRenderLiving", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/RendererLivingEntity;renderEquippedItems(Lnet/minecraft/EntityLivingBase;F)V"))
    private void fish$living(EntityLivingBase entity, double x, double y, double z, float yaw, float partial, CallbackInfo ci) {
        net.neoforged.neoforge.client.event.EntityRenderersEvent.draw((RendererLivingEntity)(Object)this, entity, partial);
    }
}
