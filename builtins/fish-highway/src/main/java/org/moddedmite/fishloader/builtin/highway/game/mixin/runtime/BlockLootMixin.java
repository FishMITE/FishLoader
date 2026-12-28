package org.moddedmite.fishloader.builtin.highway.game.mixin.runtime;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.Block;
import net.minecraft.BlockBreakInfo;
import org.moddedmite.fishloader.builtin.highway.game.loot.LootPacks;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(Block.class)
public abstract class BlockLootMixin {
    @WrapMethod(method = "dropBlockAsEntityItem(Lnet/minecraft/Block;Lnet/minecraft/BlockBreakInfo;)I")
    private static int highway$dispatch(Block block, BlockBreakInfo info, Operation<Integer> original) {
        Integer count = LootPacks.dropBlock(block, info);
        return count == null ? LootPacks.nativeBlock(block, info, () -> original.call(block, info)) : count;
    }

    @WrapMethod(method = "dropBlockAsEntityItem(Lnet/minecraft/BlockBreakInfo;)I")
    private int highway$direct(BlockBreakInfo info, Operation<Integer> original) {
        var block = (Block)(Object)this;
        Integer count = LootPacks.dropBlock(block, info);
        return count == null ? LootPacks.nativeBlock(block, info, () -> original.call(info)) : count;
    }
}
