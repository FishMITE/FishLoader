package org.moddedmite.fishloader.builtin.highway.game.mixin.runtime;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.Block;
import net.minecraft.BlockBreakInfo;
import net.minecraft.Explosion;
import org.moddedmite.fishloader.builtin.highway.game.loot.LootPacks;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(Explosion.class)
public abstract class ExplosionLootMixin {
    @WrapOperation(method = {"doPreExplosionA", "doExplosionB"}, at = {
            @At(value = "INVOKE", target = "Lnet/minecraft/Block;dropBlockAsEntityItem(Lnet/minecraft/BlockBreakInfo;)I")})
    private int highway$dispatchLoot(Block block, BlockBreakInfo info, Operation<Integer> original) {
        Integer count = LootPacks.dropBlock(block,info);
        return count == null ? LootPacks.nativeBlock(block, info, () -> original.call(block,info)) : count;
    }
}
