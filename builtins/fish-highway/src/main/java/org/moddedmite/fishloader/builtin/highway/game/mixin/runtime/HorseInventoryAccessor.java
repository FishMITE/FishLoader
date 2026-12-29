package org.moddedmite.fishloader.builtin.highway.game.mixin.runtime;

import net.minecraft.AnimalChest;
import net.minecraft.EntityHorse;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(EntityHorse.class)
public interface HorseInventoryAccessor {
    @Accessor("horseChest") AnimalChest highway$inventory();
}
