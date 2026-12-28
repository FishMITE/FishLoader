package org.moddedmite.fishloader.builtin.highway.game.mixin.runtime;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.DamageSource;
import net.minecraft.EntityLivingBase;
import org.moddedmite.fishloader.builtin.highway.game.loot.LootPacks;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(EntityLivingBase.class)
public abstract class EntityLootMixin {
    @WrapOperation(method = "onDeath", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/EntityLivingBase;dropFewItems(ZLnet/minecraft/DamageSource;)V"))
    private void highway$loot(EntityLivingBase victim, boolean playerKill, DamageSource damage, Operation<Void> original) {
        if (!LootPacks.dropEntity(victim,playerKill,damage))
            LootPacks.nativeEntity(victim, playerKill, damage, () -> original.call(victim,playerKill,damage));
    }
}
