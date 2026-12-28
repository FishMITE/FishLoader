package org.moddedmite.fishloader.builtin.highway.game.mixin;

import net.minecraft.Item;
import net.minecraft.ItemBlock;
import net.minecraft.ItemStack;
import org.moddedmite.fishloader.builtin.highway.game.client.ClientDescription;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Item.class)
public abstract class ItemDescriptionMixin implements ClientDescription {
    @Shadow(remap = false) private String highway$description;

    @Override
    public boolean highway$hasDescription() {
        if ((Object) this instanceof ItemBlock form && form.getBlock() != null) {
            return ((ClientDescription) form.getBlock()).highway$hasDescription();
        }
        return highway$description != null;
    }

    @Inject(method = "getItemDisplayName(Lnet/minecraft/ItemStack;)Ljava/lang/String;", at = @At("HEAD"), cancellable = true)
    private void highway$displayName(ItemStack stack, CallbackInfoReturnable<String> result) {
        String translation = highway$translation();
        if (translation != null) result.setReturnValue(translation);
    }
}
