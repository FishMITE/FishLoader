package org.moddedmite.fishloader.builtin.highway.game.mixin;

import net.minecraft.*;
import org.moddedmite.fishloader.builtin.highway.game.client.model.ClientModels;
import org.moddedmite.fishloader.builtin.highway.game.resources.ModelBindings;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.*;

@Mixin(ItemBow.class)
abstract class BowIcons extends Item {
    @Inject(method="registerIcons", at=@At("HEAD"), cancellable=true)
    private void highway$standby(IconRegister atlas, CallbackInfo ci) {
        if (!ModelBindings.layeredBow(this)) return;
        // Skip R196's per-material combinations. ClientModels stitches the three empty frames.
        itemIcon = atlas.registerIcon(getIconString());
        ci.cancel();
    }

    @Inject(method="getItemIconForUseDuration", at=@At("HEAD"), cancellable=true)
    private void highway$pull(int stage, EntityPlayer player, CallbackInfoReturnable<Icon> result) {
        if (!ModelBindings.layeredBow(this)) return;
        Icon frame = ClientModels.bowFrame(this, stage);
        result.setReturnValue(frame == null ? itemIcon : frame);
    }
}
