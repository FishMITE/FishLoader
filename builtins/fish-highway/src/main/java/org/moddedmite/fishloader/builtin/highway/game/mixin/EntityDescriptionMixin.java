package org.moddedmite.fishloader.builtin.highway.game.mixin;

import net.minecraft.Entity;
import net.minecraft.StatCollector;
import org.moddedmite.fishloader.builtin.highway.game.entity.EntityBindings;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Entity.class)
public abstract class EntityDescriptionMixin {
    // EntityLiving handles custom names before delegating to Entity.
    @Inject(method = "getEntityName", at = @At("HEAD"), cancellable = true)
    private void highway$entityName(CallbackInfoReturnable<String> result) {
        var type = EntityBindings.factory(getClass());
        if (type == null) return;
        String key = type.getDescriptionId();
        if (StatCollector.func_94522_b(key)) result.setReturnValue(StatCollector.translateToLocal(key));
    }
}
