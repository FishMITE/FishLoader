package org.moddedmite.fishloader.builtin.highway.game.mixin.runtime;

import net.minecraft.DataWatcher;
import net.minecraft.WatchableObject;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(DataWatcher.class)
public interface DataWatcherAccessor {
    @Invoker("getWatchedObject")
    WatchableObject highway$getWatchedObject(int slot);
}
