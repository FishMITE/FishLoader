package org.moddedmite.fishloader.builtin.highway.game.mixin.events;

import com.llamalad7.mixinextras.injector.wrapoperation.*;
import net.minecraft.Entity;
import net.minecraft.EntityArrow;
import org.moddedmite.fishloader.builtin.highway.game.events.KnockbackHooks;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(EntityArrow.class)
public abstract class ArrowKnockback {
    @WrapOperation(method="onUpdate", at=@At(value="INVOKE", target="Lnet/minecraft/Entity;addVelocity(DDD)V"))
    private void fish$bonus(Entity target, double x, double y, double z, Operation<Void> original) {
        KnockbackHooks.bonus(target, x, y, z, original);
    }
}
