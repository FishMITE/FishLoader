package org.moddedmite.fishloader.builtin.highway.game.mixin.events;

import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Set;
import net.minecraft.*;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.level.ChunkEvent;
import org.moddedmite.fishloader.builtin.highway.game.events.ChunkEntityJoins;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.*;
import static net.neoforged.neoforge.common.NeoForge.EVENT_BUS;

@Mixin(Chunk.class)
public abstract class ChunkEvents implements ChunkEntityJoins {
    @Unique private Set<Entity> fish$restored;

    @Override public void highway$markRestored(Entity entity) {
        if (fish$restored == null) fish$restored = Collections.newSetFromMap(new IdentityHashMap<>());
        fish$restored.add(entity);
    }

    // R196 has finished iterating the chunk sections. Its separate batch has not yet
    // been added to loadedEntityList or published to trackers.
    @ModifyArg(method="onChunkLoad", at=@At(value="INVOKE",
            target="Lnet/minecraft/World;addLoadedEntities(Ljava/util/List;)V"), index=0)
    private List<Entity> fish$join(List<Entity> batch) {
        var chunk = (Chunk)(Object)this;
        var world = chunk.worldObj;
        var restored = fish$restored;
        fish$restored = null;
        batch.removeIf(entity -> {
            boolean fromDisk = !world.isRemote && restored != null && restored.contains(entity);
            var event = EVENT_BUS.post(new EntityJoinLevelEvent(entity, world, fromDisk));
            if (!event.isCanceled()) return false;
            if (entity.getChunkAddedTo() == chunk) chunk.removeEntity(entity);
            // A retained rider or mount must not bring the rejected entity back on save.
            if (entity.ridingEntity != null && entity.ridingEntity.riddenByEntity == entity)
                entity.ridingEntity.riddenByEntity = null;
            if (entity.riddenByEntity != null && entity.riddenByEntity.ridingEntity == entity)
                entity.riddenByEntity.ridingEntity = null;
            entity.ridingEntity = entity.riddenByEntity = null;
            return true;
        });
        return batch;
    }

    @Unique private void highway$tiles(boolean load) {
        var chunk = (Chunk)(Object)this;
        for (Object entry : chunk.chunkTileEntityMap.values().toArray()) {
            var tile = (TileEntity)entry;
            if (tile.isInvalid()) continue;
            var extension = (net.neoforged.neoforge.common.extensions.IBlockEntityExtension)tile;
            if (load) extension.onLoad();
            else extension.onChunkUnloaded();
        }
    }

    @Inject(method="onChunkLoad", at=@At("RETURN"))
    private void fish$load(CallbackInfo ci) {
        highway$tiles(true);
        EVENT_BUS.post(new ChunkEvent.Load((Chunk)(Object)this));
    }

    @Inject(method="onChunkUnload", at=@At("HEAD"))
    private void fish$unload(CallbackInfo ci) {
        highway$tiles(false);
        EVENT_BUS.post(new ChunkEvent.Unload((Chunk)(Object)this));
    }
}
