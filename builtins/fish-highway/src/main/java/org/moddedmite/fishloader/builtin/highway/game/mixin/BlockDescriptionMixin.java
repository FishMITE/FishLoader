package org.moddedmite.fishloader.builtin.highway.game.mixin;

import net.minecraft.Block;
import org.moddedmite.fishloader.builtin.highway.game.client.ClientDescription;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Block.class)
public abstract class BlockDescriptionMixin implements ClientDescription {
    @Shadow(remap = false) private String highway$description;

    @Override
    public boolean highway$hasDescription() {
        return highway$description != null;
    }

    @Inject(method = "getLocalizedName", at = @At("HEAD"), cancellable = true)
    private void highway$displayName(CallbackInfoReturnable<String> result) {
        String translation = highway$translation();
        if (translation != null) result.setReturnValue(translation);
    }
}
