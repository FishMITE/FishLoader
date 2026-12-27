package org.moddedmite.fishloader.builtin.highway.game.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.*;
import net.neoforged.neoforge.common.extensions.IEntityExtension;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(Raycast.class)
abstract class RiderSelection {
    @WrapOperation(method = "performVsEntities", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/Entity;cannotRaycastCollideWith(Lnet/minecraft/Entity;)Z"), require = 2)
    private boolean highway$exclude(Entity source, Entity candidate, Operation<Boolean> original) {
        return original.call(source, candidate) || source.ridingEntity == candidate
                && ((Raycast) (Object) this).isForPlayerSelection() && !((IEntityExtension) candidate).canRiderInteract();
    }
}
