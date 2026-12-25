package org.moddedmite.fishloader.builtin.highway.game.mixin.runtime;

import net.minecraft.ExtendedBlockStorage;
import org.moddedmite.fishloader.builtin.highway.game.RuntimeSlots;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ExtendedBlockStorage.class)
public abstract class ExtendedBlockStorageMixin {
    @Inject(method = "setExtBlockID", at = @At("HEAD"))
    private void highway$checkSlot(int x, int y, int z, int slot, CallbackInfo ci) {
        if (slot < 0 || slot >= RuntimeSlots.BLOCK_COUNT) {
            throw new IllegalArgumentException("Invalid section block slot " + slot);
        }
    }

    // R196 reports each use of the optional high nibble as an error.
    @Redirect(method = "setExtBlockID", require = 3, allow = 3, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/Debug;setErrorMessage(Ljava/lang/String;)V"))
    private void highway$allowHighBits(String message) {}
}
