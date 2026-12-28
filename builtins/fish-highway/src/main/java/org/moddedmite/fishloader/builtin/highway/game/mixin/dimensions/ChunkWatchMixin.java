package org.moddedmite.fishloader.builtin.highway.game.mixin.dimensions;

import net.minecraft.*;
import org.moddedmite.fishloader.builtin.highway.game.dimensions.Dimensions;
import org.moddedmite.fishloader.builtin.highway.game.network.PayloadSession;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;

@Mixin(targets="net.minecraft.PlayerInstance")
public abstract class ChunkWatchMixin {
    @Shadow @Final private ChunkCoordIntPair chunkLocation;
    @Shadow @Final PlayerManager thePlayerManager;

    @Redirect(method="removePlayer",at=@At(value="NEW",target="(Lnet/minecraft/Chunk;ZI)Lnet/minecraft/Packet51MapChunk;"))
    private Packet51MapChunk highway$unload(Chunk chunk,boolean full,int mask) {
        return chunk.worldObj.provider instanceof Dimensions.Provider
                ? new Packet51MapChunk() : new Packet51MapChunk(chunk,full,mask);
    }

    @Redirect(method="removePlayer",at=@At(value="INVOKE",
            target="Lnet/minecraft/NetServerHandler;sendPacketToPlayer(Lnet/minecraft/Packet;)V"))
    private void highway$drop(NetServerHandler handler,Packet packet) {
        var world = thePlayerManager.getWorldServer();
        if (world.provider instanceof Dimensions.Provider)
            PayloadSession.of(handler.netManager).dropChunk(world.getDimensionId(),chunkLocation.chunkXPos,chunkLocation.chunkZPos);
        else handler.sendPacketToPlayer(packet);
    }
}
