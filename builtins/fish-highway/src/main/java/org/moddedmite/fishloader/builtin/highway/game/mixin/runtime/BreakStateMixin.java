package org.moddedmite.fishloader.builtin.highway.game.mixin.runtime;

import org.moddedmite.fishloader.builtin.highway.game.block.state.BlockOverrides;
import net.minecraft.Block;
import org.moddedmite.fishloader.builtin.highway.game.loot.LootPacks;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.BlockBreakInfo;
import net.minecraft.ItemStack;
import net.minecraft.World;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.WorldBlockStateAccess;
import net.minecraft.world.level.block.state.BlockState;
import org.moddedmite.fishloader.builtin.highway.game.item.BlockItemState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(BlockBreakInfo.class)
public abstract class BreakStateMixin implements LootPacks.BreakAccess {
    @Shadow public Block block;
    @Unique private BlockState highway$broken;

    @Unique private boolean highway$claimed;
    public BlockState highway$lootState() { return highway$broken; }
    public boolean highway$claimLoot() {
        if (highway$claimed) return false;
        highway$claimed = true;
        return true;
    }

    @Inject(method = "<init>(Lnet/minecraft/World;III)V", at = @At("RETURN"))
    private void highway$capture(World world, int x, int y, int z, CallbackInfo ci) {
        if (block != null && (LootPacks.needsBlockState(block) || !BlockItemState.properties(block).isEmpty() || BlockOverrides.of(block).experience())) {
            var state = ((WorldBlockStateAccess) world).getBlockState(new BlockPos(x, y, z));
            if (state.getBlock() == block) highway$broken = state;
        }
    }

    @ModifyVariable(method = "createEntityItem", at = @At("HEAD"), argsOnly = true, ordinal = 0)
    private ItemStack highway$drop(ItemStack stack) {
        return org.moddedmite.fishloader.builtin.highway.game.item.WorldComponents.drop(
                (BlockBreakInfo)(Object)this, BlockItemState.capture(stack, highway$broken));
    }

    @WrapOperation(method = {"dropBlockAsItself", "dropBlockAsEntityItem"}, at = {
            @At(value = "INVOKE", target = "Lnet/minecraft/Block;dropBlockAsItself(Lnet/minecraft/BlockBreakInfo;)I"),
            @At(value = "INVOKE", target = "Lnet/minecraft/Block;dropBlockAsEntityItem(Lnet/minecraft/BlockBreakInfo;)I")})
    private int highway$dispatchLoot(Block block, BlockBreakInfo info, Operation<Integer> original) {
        Integer count = LootPacks.dropBlock(block,info);
        return count == null ? LootPacks.nativeBlock(block, info, () -> original.call(block,info)) : count;
    }
}
