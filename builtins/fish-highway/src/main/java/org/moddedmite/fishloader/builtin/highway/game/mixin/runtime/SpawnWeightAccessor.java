package org.moddedmite.fishloader.builtin.highway.game.mixin.runtime;

import net.minecraft.WeightedRandomItem;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(WeightedRandomItem.class)
public interface SpawnWeightAccessor {
    @Accessor("itemWeight") int highway$weight();
}
