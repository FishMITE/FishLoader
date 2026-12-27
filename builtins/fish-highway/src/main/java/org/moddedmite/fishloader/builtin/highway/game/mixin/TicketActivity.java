package org.moddedmite.fishloader.builtin.highway.game.mixin;

import java.util.*;
import net.minecraft.*;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.common.world.chunk.ForcedChunkManager;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.*;

@Mixin(value=net.minecraft.World.class, priority=1100)
public abstract class TicketActivity {
    @Shadow protected Set<ChunkCoordIntPair> activeChunkSet;
    @Inject(method="setActivePlayerChunks", at=@At("RETURN"))
    private void fish$include(CallbackInfo ci) {
        if ((Object)this instanceof WorldServer level)
            for (long pos : ForcedChunkManager.targets(level, false))
                activeChunkSet.add(new ChunkCoordIntPair((int)pos, (int)(pos >> 32)));
    }
}
