package org.moddedmite.fishloader.builtin.highway.game.mixin.runtime;

import net.minecraft.BlockFire;
import org.moddedmite.fishloader.builtin.highway.game.RuntimeSlots;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;

@Mixin(BlockFire.class)
public abstract class BlockFireMixin {
    @ModifyConstant(method = "<init>", constant = @Constant(intValue = 256), require = 2, allow = 2)
    private int highway$blockCount(int original) {
        return RuntimeSlots.BLOCK_COUNT;
    }
}
