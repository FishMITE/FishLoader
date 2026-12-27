package org.moddedmite.fishloader.builtin.highway.game.mixin.dimensions;

import java.io.File;
import net.minecraft.SaveHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(SaveHandler.class)
public interface DirectoryAccess {
    @Invoker("getWorldDirectory") File dimensions$directory();
}
