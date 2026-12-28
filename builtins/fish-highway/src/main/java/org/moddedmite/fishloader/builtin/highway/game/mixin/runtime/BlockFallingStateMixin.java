package org.moddedmite.fishloader.builtin.highway.game.mixin.runtime;

import net.minecraft.Block;
import net.minecraft.BlockFalling;
import net.minecraft.World;
import org.moddedmite.fishloader.builtin.highway.game.block.state.RuntimeStates;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** R196 movement only retains metadata. Leave extended blocks in place. */
@Mixin(BlockFalling.class)
public abstract class BlockFallingStateMixin {
    @Inject(method = "tryToFall", at = @At("HEAD"), cancellable = true)
    private void highway$guard(World world, int x, int y, int z,
            CallbackInfoReturnable<Boolean> result) {
        if (RuntimeStates.extended((Block) (Object) this)) result.setReturnValue(false);
    }
}
