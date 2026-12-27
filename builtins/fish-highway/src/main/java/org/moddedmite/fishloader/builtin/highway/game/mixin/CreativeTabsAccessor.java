package org.moddedmite.fishloader.builtin.highway.game.mixin;

import net.minecraft.CreativeTabs;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(CreativeTabs.class)
public interface CreativeTabsAccessor {
    @Mutable @Accessor("creativeTabArray")
    static void highway$setTabs(CreativeTabs[] tabs) { throw new AssertionError(); }
}
