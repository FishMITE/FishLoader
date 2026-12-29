package org.moddedmite.fishloader.builtin.highway.game.mixin;

import java.util.*;
import org.moddedmite.fishloader.builtin.highway.game.dimensions.PlayerTravel;
import net.minecraft.*;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.common.world.chunk.ForcedChunkManager;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.*;

@Mixin(value=net.minecraft.ChunkProviderServer.class, priority=1100)
public abstract class TicketProvider {
    @Shadow public WorldServer worldObj;
    @Shadow private Set<Long> chunksToUnload;
    @Inject(method="unloadChunksIfNotNearSpawn", at=@At("HEAD"), cancellable=true)
    private void fish$protect(int x, int z, CallbackInfo ci) {
        long pos = ChunkCoordIntPair.chunkXZ2Int(x,z);
        if (ForcedChunkManager.resident(worldObj,pos) || PlayerTravel.held(worldObj,pos)) ci.cancel();
    }
    @Inject(method="unloadQueuedChunks", at=@At("HEAD"))
    private void fish$filter(CallbackInfoReturnable<Boolean> ci) {
        chunksToUnload.removeIf(pos -> ForcedChunkManager.resident(worldObj,pos) || PlayerTravel.held(worldObj,pos));
    }
}
