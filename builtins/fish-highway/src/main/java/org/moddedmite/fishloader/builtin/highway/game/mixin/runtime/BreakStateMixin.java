package org.moddedmite.fishloader.builtin.highway.game.mixin.runtime;

import net.minecraft.Block;
import net.minecraft.BlockBreakInfo;
import net.minecraft.ItemStack;
import net.minecraft.World;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.WorldBlockStateAccess;
import net.minecraft.world.level.block.state.BlockState;
import org.moddedmite.fishloader.builtin.highway.game.BlockItemState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(BlockBreakInfo.class)
public abstract class BreakStateMixin {
    @Shadow public Block block;
    @Unique private BlockState highway$broken;

    @Inject(method = "<init>(Lnet/minecraft/World;III)V", at = @At("RETURN"))
    private void highway$capture(World world, int x, int y, int z, CallbackInfo ci) {
        if (!BlockItemState.properties(block).isEmpty()) {
            var state = ((WorldBlockStateAccess) world).getBlockState(new BlockPos(x, y, z));
            if (state.getBlock() == block) highway$broken = state;
        }
    }

    @ModifyVariable(method = "createEntityItem", at = @At("HEAD"), argsOnly = true, ordinal = 0)
    private ItemStack highway$drop(ItemStack stack) {
        return BlockItemState.capture(stack, highway$broken);
    }
}
