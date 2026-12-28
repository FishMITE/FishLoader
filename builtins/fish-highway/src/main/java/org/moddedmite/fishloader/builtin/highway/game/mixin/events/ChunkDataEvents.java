package org.moddedmite.fishloader.builtin.highway.game.mixin.events;

import net.minecraft.*;
import org.moddedmite.fishloader.builtin.highway.game.serialization.PoiSectionStorage;
import net.neoforged.neoforge.event.level.ChunkDataEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.*;
import static net.neoforged.neoforge.common.NeoForge.EVENT_BUS;

@Mixin(AnvilChunkLoader.class)
public abstract class ChunkDataEvents {
    @Inject(method="readChunkFromNBT", at=@At("RETURN"))
    private void fish$read(World world, NBTTagCompound data, CallbackInfoReturnable<Chunk> ci) {
        Chunk chunk = ci.getReturnValue();
        if (chunk != null) PoiSectionStorage.read(chunk, data);
        if (chunk != null) EVENT_BUS.post(new ChunkDataEvent.Load(chunk,data));
    }

    @Inject(method="writeChunkToNBT", at=@At("RETURN"))
    private void fish$write(Chunk chunk, World world, NBTTagCompound data, CallbackInfo ci) {
        PoiSectionStorage.write(chunk, data);
        EVENT_BUS.post(new ChunkDataEvent.Save(chunk,data));
    }
}
