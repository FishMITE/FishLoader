package org.moddedmite.fishloader.builtin.highway.game.mixin.runtime;

import net.minecraft.Block;
import net.minecraft.BlockBreakInfo;
import org.moddedmite.fishloader.builtin.highway.game.LootPacks;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Block.class)
public abstract class BlockLootMixin {
    @Inject(method = "dropBlockAsEntityItem(Lnet/minecraft/Block;Lnet/minecraft/BlockBreakInfo;)I",
            at = @At("HEAD"), cancellable = true)
    private static void highway$dispatch(Block block, BlockBreakInfo info, CallbackInfoReturnable<Integer> cir) {
        Integer count = LootPacks.dropBlock(block,info);
        if (count != null) cir.setReturnValue(count);
    }

    @Inject(method = "dropBlockAsEntityItem(Lnet/minecraft/BlockBreakInfo;)I", at = @At("HEAD"), cancellable = true)
    private void highway$direct(BlockBreakInfo info, CallbackInfoReturnable<Integer> cir) {
        highway$dispatch((Block)(Object)this,info,cir);
    }
}
