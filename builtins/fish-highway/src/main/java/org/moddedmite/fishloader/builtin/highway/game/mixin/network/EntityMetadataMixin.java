package org.moddedmite.fishloader.builtin.highway.game.mixin.network;

import java.util.List;
import net.minecraft.DataWatcher;
import net.minecraft.ItemStack;
import net.minecraft.Packet40EntityMetadata;
import net.minecraft.WatchableObject;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Packet40EntityMetadata.class)
abstract class EntityMetadataMixin {
    @Shadow private List<WatchableObject> metadata;

    @Inject(method = "<init>(ILnet/minecraft/DataWatcher;Z)V", at = @At("RETURN"))
    private void highway$snapshotStacks(int entityId, DataWatcher watcher, boolean full, CallbackInfo ci) {
        // Both watcher queries return a new list containing live server entries. MemoryConnection
        // skips serialization, so pickup would empty the client's stack before it can render.
        if (metadata == null) return;
        for (int i = 0; i < metadata.size(); i++) {
            var entry = metadata.get(i);
            if (entry.getObjectType() != 5) continue; // R196 nullable ItemStack
            metadata.set(i, new WatchableObject(entry.getObjectType(), entry.getDataValueId(),
                    ItemStack.copyItemStack((ItemStack) entry.getObject())));
        }
    }
}
