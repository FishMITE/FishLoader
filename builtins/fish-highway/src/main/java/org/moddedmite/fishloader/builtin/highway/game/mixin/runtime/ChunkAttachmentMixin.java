package org.moddedmite.fishloader.builtin.highway.game.mixin.runtime;

import net.minecraft.*;
import org.moddedmite.fishloader.builtin.highway.game.worldgen.modifier.StructureRules;
import org.moddedmite.fishloader.builtin.highway.game.attachment.AttachmentStorage;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.*;

@Mixin(value = {AnvilChunkLoader.class}, priority = 1100)
public abstract class ChunkAttachmentMixin {
    @Inject(method = "readChunkFromNBT", at = @At("RETURN"))
    private void highway$readAttachments(World world, NBTTagCompound tag, CallbackInfoReturnable<Chunk> ci) {
        if (ci.getReturnValue() != null) {
            StructureRules.read(ci.getReturnValue(), tag);
            AttachmentStorage.load(ci.getReturnValue(), tag);
        }
    }

    @Inject(method = "writeChunkToNBT", at = @At("RETURN"))
    private void highway$writeAttachments(Chunk chunk, World world, NBTTagCompound tag, CallbackInfo ci) {
        StructureRules.write(chunk, tag);
        AttachmentStorage.save(chunk, tag);
    }
}
