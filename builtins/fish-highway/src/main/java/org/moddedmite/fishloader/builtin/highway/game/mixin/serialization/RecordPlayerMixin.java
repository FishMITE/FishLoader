package org.moddedmite.fishloader.builtin.highway.game.mixin.serialization;

import net.minecraft.NBTTagCompound;
import net.minecraft.TileEntityRecordPlayer;
import org.moddedmite.fishloader.builtin.highway.game.serialization.MissingRegistryEntryException;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(TileEntityRecordPlayer.class)
public abstract class RecordPlayerMixin {
    @Inject(method = "writeToNBT", at = @At("RETURN"))
    private void highway$keepRecordStack(NBTTagCompound tag, CallbackInfo ci) {
        // RecordItem already contains the complete stack.
        tag.removeTag("Record");
    }

    @Inject(method = "readFromNBT", at = @At("HEAD"))
    private void highway$rejectNumericRecord(NBTTagCompound tag, CallbackInfo ci) {
        if (!tag.hasKey("RecordItem") && tag.hasKey("Record")) {
            throw new MissingRegistryEntryException("Numeric jukebox Record without RecordItem");
        }
    }
}
