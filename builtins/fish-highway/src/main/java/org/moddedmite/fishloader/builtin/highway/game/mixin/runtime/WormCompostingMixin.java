package org.moddedmite.fishloader.builtin.highway.game.mixin.runtime;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.Item;
import net.minecraft.ItemStack;
import net.minecraft.TileEntityChest;
import net.neoforged.neoforge.transfer.ResourceHandlerUtil;
import net.neoforged.neoforge.transfer.item.ItemResource;
import net.neoforged.neoforge.transfer.item.VanillaContainerWrapper;
import net.neoforged.neoforge.transfer.transaction.Transaction;
import org.moddedmite.fishloader.builtin.highway.game.registry.datamaps.MiteDataMaps;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(TileEntityChest.class)
abstract class WormCompostingMixin {
    @Shadow private float compost;

    @ModifyExpressionValue(method = "checkForWormComposting", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/Item;getCompostingValue()F"))
    private float highway$value(float original, @Local ItemStack source) {
        return MiteDataMaps.compostingValue(source.getItem(), original);
    }

    // Keep R196's selection, odds and loop. A mapped item owns the entire successful
    // roll, including the separate pumpkin-lantern torch, even if no output fits.
    @ModifyExpressionValue(method = "checkForWormComposting", at = @At(value = "INVOKE",
            target = "Ljava/util/Random;nextInt(I)I"))
    private int highway$byproducts(int roll, @Local(index = 3) int slot, @Local ItemStack source) {
        if (roll != 0) return roll;
        var rule = MiteDataMaps.item(source.itemID, MiteDataMaps.COMPOSTABLE);
        if (rule == null) return roll;

        var inventory = VanillaContainerWrapper.of((TileEntityChest)(Object)this);
        float total = compost + rule.compostingValue();
        int manure = (int)total;
        try (var tx = Transaction.openRoot()) {
            if (inventory.extract(slot, ItemResource.of(source), 1, tx) != 1) return 1;
            for (var item : rule.byproductsFor(source)) {
                if (ResourceHandlerUtil.insertStacking(inventory, ItemResource.of(item), 1, tx) != 1) return 1;
            }
            if (manure > 0 && ResourceHandlerUtil.insertStacking(inventory, ItemResource.of(Item.manure), manure, tx) != manure)
                return 1;
            tx.commit();
        }
        compost = total - manure;
        return 1;
    }
}
