package org.moddedmite.fishloader.builtin.highway.game.mixin;

import net.minecraft.*;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.moddedmite.fishloader.builtin.highway.game.crafting.BrewingBatch;

@Mixin(targets="net.minecraft.SlotBrewingStandIngredient")
public abstract class BrewIngredient {
    @Redirect(method="isItemValid",at=@At(value="INVOKE",target="Lnet/minecraft/Item;isPotionIngredient()Z"))
    private boolean fish$ingredient(Item item,ItemStack stack) {
        return item.isPotionIngredient() || ((Slot)(Object)this).getContainer() instanceof BrewingBatch.Menu menu
                && menu.fish$accepts(stack,true);
    }
}
