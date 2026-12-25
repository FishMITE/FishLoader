package org.moddedmite.fishloader.builtin.highway.game.mixin.runtime;

import net.minecraft.ItemMap;
import org.moddedmite.fishloader.builtin.highway.game.RuntimeSlots;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;

@Mixin(ItemMap.class)
public abstract class ItemMapMixin {
    // The frequency array and the loop selecting its most common block must cover the same slots.
    @ModifyConstant(method = "updateMapData", constant = @Constant(intValue = 256), require = 2, allow = 2)
    private int highway$blockCount(int original) {
        return RuntimeSlots.BLOCK_COUNT;
    }
}
