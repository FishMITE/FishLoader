package org.moddedmite.fishloader.builtin.highway.game.mixin.serialization;

import net.minecraft.AnvilSaveConverter;
import org.moddedmite.fishloader.builtin.highway.game.serialization.RegistrySerializationException;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(AnvilSaveConverter.class)
public abstract class AnvilSaveConverterMixin {
    // Dedicated startup attempts McRegion conversion before it even constructs SaveHandler.
    @Inject(method = "convertMapFormat", at = @At("HEAD"))
    private void highway$rejectNumericConversion(CallbackInfoReturnable<Boolean> ci) {
        throw new RegistrySerializationException("Automatic numeric world conversion is unsupported. Use a new world");
    }
}
