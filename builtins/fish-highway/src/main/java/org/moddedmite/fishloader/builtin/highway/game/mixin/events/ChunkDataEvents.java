package org.moddedmite.fishloader.builtin.highway.game.mixin.events;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.*;
import org.moddedmite.fishloader.builtin.highway.game.events.ChunkEntityJoins;
import org.moddedmite.fishloader.builtin.highway.game.serialization.PoiSectionStorage;
import net.neoforged.neoforge.event.level.ChunkDataEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.*;
import static net.neoforged.neoforge.common.NeoForge.EVENT_BUS;

@Mixin(AnvilChunkLoader.class)
public abstract class ChunkDataEvents {
    // Both the root entity and any mounts are decoded here. World generation also uses
    // Chunk.addEntity, so marking the entire batch at onChunkLoad would mislabel new mobs.
    @WrapOperation(method="readChunkFromNBT", at=@At(value="INVOKE",
            target="Lnet/minecraft/Chunk;addEntity(Lnet/minecraft/Entity;)V"), require=2)
    private void fish$restored(Chunk chunk, Entity entity, Operation<Void> add) {
        add.call(chunk, entity);
        if (entity.getChunkAddedTo() == chunk) ((ChunkEntityJoins)chunk).highway$markRestored(entity);
    }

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
