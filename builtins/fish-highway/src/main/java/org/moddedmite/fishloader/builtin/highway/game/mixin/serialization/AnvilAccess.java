package org.moddedmite.fishloader.builtin.highway.game.mixin.serialization;

import net.minecraft.*;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(AnvilChunkLoader.class)
public interface AnvilAccess {
    @Invoker("writeChunkToNBT") void highway$write(Chunk chunk, World world, NBTTagCompound level);
    @Invoker("readChunkFromNBT") Chunk highway$read(World world, NBTTagCompound level);
}
