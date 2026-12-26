package org.moddedmite.fishloader.builtin.highway.game.mixin.runtime;

import net.minecraft.*;
import org.moddedmite.fishloader.builtin.highway.game.AttachmentStorage;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.*;

@Mixin(value = {AnvilChunkLoader.class}, priority = 1100)
public abstract class ChunkAttachmentMixin {
    @Inject(method = "readChunkFromNBT", at = @At("RETURN"))
    private void highway$readAttachments(World world, NBTTagCompound tag, CallbackInfoReturnable<Chunk> ci) {
        if (ci.getReturnValue() != null) AttachmentStorage.load(ci.getReturnValue(), tag);
    }

    @Inject(method = "writeChunkToNBT", at = @At("RETURN"))
    private void highway$writeAttachments(Chunk chunk, World world, NBTTagCompound tag, CallbackInfo ci) {
        AttachmentStorage.save(chunk, tag);
    }
}
