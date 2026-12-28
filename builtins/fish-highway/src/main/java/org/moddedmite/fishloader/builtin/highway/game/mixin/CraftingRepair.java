package org.moddedmite.fishloader.builtin.highway.game.mixin;

import net.minecraft.CraftingManager;
import net.minecraft.ItemStack;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(CraftingManager.class)
abstract class CraftingRepair {
    // The two-input repair recipe creates a fresh stack without copying components.
    @Redirect(method = "findMatchingRecipe", require = 2, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/ItemStack;isItemEnchanted()Z"))
    private boolean highway$protected(ItemStack stack) {
        return stack.isItemEnchanted() || !EnchantmentHelper.getDataEnchantments(stack, false).levels().isEmpty();
    }
}
