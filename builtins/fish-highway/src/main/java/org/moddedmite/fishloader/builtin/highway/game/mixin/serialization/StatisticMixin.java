package org.moddedmite.fishloader.builtin.highway.game.mixin.serialization;

import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.Item;
import net.minecraft.ItemBlock;
import net.minecraft.StatList;
import org.moddedmite.fishloader.builtin.highway.game.registry.RuntimeSlots;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;

@Mixin(StatList.class)
public abstract class StatisticMixin {
    @ModifyConstant(method = {"initStats", "initCraftableStats", "initUsableStats", "initBreakStats"},
            constant = @Constant(intValue = 32000), require = 5, allow = 5)
    private static int highway$itemCapacity(int original) {
        return Item.itemsList.length;
    }

    @ModifyConstant(method = {"initBreakableStats", "initStats", "initMinableStats"},
            constant = @Constant(intValue = 256), require = 6, allow = 6)
    private static int highway$blockLimit(int original) {
        return RuntimeSlots.BLOCK_COUNT;
    }

    @ModifyConstant(method = "initUsableStats", constant = @Constant(intValue = 256))
    private static int highway$itemListThreshold(int original, @Local(index = 5) int slot) {
        return Item.itemsList[slot] instanceof ItemBlock ? Item.itemsList.length : original;
    }
}
