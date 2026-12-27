package org.moddedmite.fishloader.builtin.highway.game.mixin.runtime;

import net.minecraft.IInventory;
import net.minecraft.InventoryLargeChest;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(InventoryLargeChest.class)
public interface LargeChestAccessor {
    @Accessor("upperChest") IInventory highway$upper();
    @Accessor("lowerChest") IInventory highway$lower();
}
