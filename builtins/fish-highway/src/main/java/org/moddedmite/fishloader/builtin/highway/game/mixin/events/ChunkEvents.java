package org.moddedmite.fishloader.builtin.highway.game.mixin.events;

import net.minecraft.*;
import net.neoforged.neoforge.event.level.ChunkEvent;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.*;
import static net.neoforged.neoforge.common.NeoForge.EVENT_BUS;

@Mixin(Chunk.class)
public abstract class ChunkEvents {
    @Inject(method="onChunkLoad", at=@At("RETURN"))
    private void fish$load(CallbackInfo ci) {
        EVENT_BUS.post(new ChunkEvent.Load((Chunk)(Object)this));
    }

    @Inject(method="onChunkUnload", at=@At("HEAD"))
    private void fish$unload(CallbackInfo ci) {
        EVENT_BUS.post(new ChunkEvent.Unload((Chunk)(Object)this));
    }
}
