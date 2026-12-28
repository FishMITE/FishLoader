package org.moddedmite.fishloader.builtin.highway.game.mixin.runtime;

import net.minecraft.Block;
import net.minecraft.BlockPistonBase;
import net.minecraft.World;
import org.moddedmite.fishloader.builtin.highway.game.block.state.RuntimeStates;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** R196 movement only retains metadata. Leave extended blocks in place. */
@Mixin(BlockPistonBase.class)
public abstract class BlockPistonBaseStateMixin {
    @Inject(method = "canPushBlock", at = @At("HEAD"), cancellable = true)
    private static void highway$guard(int id, World world, int x, int y, int z, boolean destroy,
            CallbackInfoReturnable<Boolean> result) {
        if (RuntimeStates.extended(Block.blocksList[id])) result.setReturnValue(false);
    }
}
