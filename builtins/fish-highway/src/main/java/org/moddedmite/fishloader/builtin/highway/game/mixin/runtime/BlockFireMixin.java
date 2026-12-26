package org.moddedmite.fishloader.builtin.highway.game.mixin.runtime;

import net.minecraft.BlockFire;
import org.moddedmite.fishloader.builtin.highway.game.FireTables;
import org.spongepowered.asm.mixin.Shadow;
import java.util.Arrays;
import org.moddedmite.fishloader.builtin.highway.game.RuntimeSlots;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;

@Mixin(BlockFire.class)
public abstract class BlockFireMixin implements FireTables {
    @Shadow private int[] chanceToEncourageFire;
    @Shadow private int[] abilityToCatchFire;

    @Override public void highway$growFire(int size) {
        chanceToEncourageFire = Arrays.copyOf(chanceToEncourageFire, size);
        abilityToCatchFire = Arrays.copyOf(abilityToCatchFire, size);
    }

    @ModifyConstant(method = "<init>", constant = @Constant(intValue = 256), require = 2, allow = 2)
    private int highway$blockCount(int original) {
        return RuntimeSlots.BLOCK_COUNT;
    }
}
