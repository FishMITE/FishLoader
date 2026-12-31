package org.moddedmite.fishloader.builtin.highway.game.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.Entity;
import net.minecraft.EntitySkeleton;
import net.minecraft.World;
import org.moddedmite.fishloader.builtin.highway.game.item.EnchantmentHooks;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(EntitySkeleton.class)
abstract class SkeletonArrow {
    @WrapOperation(method="attackEntityWithRangedAttack", at=@At(value="INVOKE",
            target="Lnet/minecraft/World;spawnEntityInWorld(Lnet/minecraft/Entity;)Z"))
    private boolean highway$spawn(World world, Entity arrow, Operation<Boolean> original) {
        var shooter = (EntitySkeleton)(Object)this;
        EnchantmentHooks.projectileSpawned(shooter, shooter.getHeldItemStack(), arrow);
        return original.call(world, arrow);
    }
}
