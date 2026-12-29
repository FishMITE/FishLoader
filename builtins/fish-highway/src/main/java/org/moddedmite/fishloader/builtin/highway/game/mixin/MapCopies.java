package org.moddedmite.fishloader.builtin.highway.game.mixin;

import net.minecraft.*;
import net.minecraft.core.component.DataComponentPatch;
import static net.minecraft.core.component.DataComponents.*;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(RecipesMapCloning.class)
abstract class MapCopies {
    @Inject(method="getCraftingResult", at=@At("RETURN"))
    private void highway$markers(InventoryCrafting grid, CallbackInfoReturnable<CraftingResult> ci) {
        var result = ci.getReturnValue();
        if (result == null || result.item_stack == null) return;
        for (int i = 0; i < grid.getSizeInventory(); i++) {
            var source = grid.getStackInSlot(i);
            if (source == null || source.getItem() != Item.map) continue;
            var patch = DataComponentPatch.builder();
            for (var type : java.util.List.of(MAP_DECORATIONS, MAP_ID, CUSTOM_NAME, LORE, ITEM_NAME)) {
                var entry = source.getComponents().getTyped(type);
                if (entry == null) patch.remove(type);
                else patch.set(entry);
            }
            result.item_stack.applyComponents(patch.build());
            return;
        }
    }
}
