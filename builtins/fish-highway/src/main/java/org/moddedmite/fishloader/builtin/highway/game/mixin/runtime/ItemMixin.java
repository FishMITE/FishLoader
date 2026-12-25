package org.moddedmite.fishloader.builtin.highway.game.mixin.runtime;

import net.minecraft.Item;
import org.moddedmite.fishloader.builtin.highway.game.LegacyObjectSlots;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(Item.class)
public abstract class ItemMixin {
    @ModifyVariable(method = {
            "<init>(ILjava/lang/String;)V",
            "<init>(ILjava/lang/String;I)V",
            "<init>(ILnet/minecraft/Material;Ljava/lang/String;)V",
            "<init>(I[Lnet/minecraft/Material;Ljava/lang/String;)V"},
            at = @At("HEAD"), argsOnly = true, ordinal = 0)
    private static int highway$allocateLegacyItemSlot(int requested) {
        return LegacyObjectSlots.item(requested);
    }
}
