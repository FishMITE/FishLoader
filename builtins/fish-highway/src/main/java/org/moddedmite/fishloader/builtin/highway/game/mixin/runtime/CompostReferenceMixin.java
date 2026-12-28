package org.moddedmite.fishloader.builtin.highway.game.mixin.runtime;

import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.ItemStack;
import net.minecraft.ReferenceFileWriter;
import org.moddedmite.fishloader.builtin.highway.game.registry.datamaps.MiteDataMaps;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ReferenceFileWriter.class)
abstract class CompostReferenceMixin {
    @Shadow private static String newline;

    @Inject(method = "getItemCompostingLine", cancellable = true, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/Item;getCompostingValue()F"))
    private static void highway$compostLine(ItemStack source, CallbackInfoReturnable<String> ci, @Local String prefix) {
        var rule = MiteDataMaps.item(source.itemID, MiteDataMaps.COMPOSTABLE);
        if (rule == null) return;
        var line = new StringBuilder(prefix).append(rule.compostingValue());
        for (var item : rule.byproductsFor(source)) line.append(" + ").append(item.getNameForReferenceFile());
        ci.setReturnValue(line.append(newline).toString());
    }
}
