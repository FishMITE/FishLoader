package org.moddedmite.fishloader.builtin.highway.game.mixin;

import net.minecraft.*;
import net.minecraft.world.item.crafting.MiteRules;
import net.minecraft.CraftingResult;
import net.minecraft.Item;
import org.moddedmite.fishloader.builtin.highway.game.crafting.CraftingPacks;
import org.moddedmite.fishloader.builtin.highway.game.crafting.NativeRecipes;
import com.llamalad7.mixinextras.sugar.Local;
import net.neoforged.neoforge.common.extensions.IItemStackExtension;
import net.minecraft.core.component.MutableDataComponentHolder;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import net.minecraft.ItemStack;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(CraftingManager.class)
abstract class CraftingRepair {
    @Inject(method="findMatchingRecipe", at=@At("HEAD"), cancellable=true)
    private void highway$resolve(net.minecraft.InventoryCrafting grid, net.minecraft.World world,
                                 net.minecraft.EntityPlayer player, CallbackInfoReturnable<CraftingResult> ci) {
        if (!NativeRecipes.REPAIR_ONLY.isBound() &&
                org.moddedmite.fishloader.builtin.highway.game.reload.HighwayResourceReload.game() != null)
            ci.setReturnValue(CraftingPacks.craft(new net.minecraft.world.item.crafting.CraftingInput(grid, player), world));
    }

    // End the isolated repair pass before the ordinary recipe loop.
    @Inject(method="findMatchingRecipe", at=@At(value="INVOKE",
            target="Lnet/minecraft/InventoryCrafting;getEventHandler()Lnet/minecraft/Container;"), cancellable=true)
    private void highway$endRepair(CallbackInfoReturnable<CraftingResult> ci) {
        if (NativeRecipes.REPAIR_ONLY.isBound()) ci.setReturnValue(null);
    }

    // R196 checks native tags only. Protect data enchantments as well.
    @Redirect(method = "findMatchingRecipe", require = 2, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/ItemStack;isItemEnchanted()Z"))
    private boolean highway$protected(ItemStack stack) {
        return stack.isItemEnchanted() || !EnchantmentHelper.getDataEnchantments(stack, false).levels().isEmpty();
    }

    @Redirect(method="findMatchingRecipe", at=@At(value="INVOKE", target="Lnet/minecraft/Item;isRepairable()Z"))
    private boolean highway$combine(Item item, @Local(index=5) ItemStack left, @Local(index=6) ItemStack right) {
        return ((IItemStackExtension)(Object)left).isCombineRepairable()
                && ((IItemStackExtension)(Object)right).isCombineRepairable();
    }

    @Inject(method="findMatchingRecipe", at=@At(value="INVOKE", target="Lnet/minecraft/Item;getRepairCost()I"), cancellable=true)
    private void highway$checkCost(CallbackInfoReturnable<CraftingResult> ci, @Local(index=9) ItemStack armor) {
        if (!armor.hasRepairCost()) ci.setReturnValue(null);
    }

    @Redirect(method="findMatchingRecipe", at=@At(value="INVOKE", target="Lnet/minecraft/Item;getRepairCost()I"))
    private int highway$cost(Item item, @Local(index=9) ItemStack armor) {
        return armor.getRepairCost();
    }

    @com.llamalad7.mixinextras.injector.ModifyExpressionValue(method="findMatchingRecipe",
            at=@At(value="NEW", target="net/minecraft/ItemStack"))
    private ItemStack highway$preserve(ItemStack result, @Local(index=5) ItemStack base) {
        ((MutableDataComponentHolder)(Object)result).applyComponents(
                ((MutableDataComponentHolder)(Object)base).getComponentsPatch());
        return result;
    }

    // Both crafting and anvil use this method. R196 assumes identical maximum durability.
    @Inject(method="getResultingDurabilityFromCombiningItems", at=@At("HEAD"), cancellable=true)
    private static void highway$durability(ItemStack left, ItemStack right, CallbackInfoReturnable<Integer> ci) {
        int capacity = right.getMaxDamage();
        if (capacity != left.getMaxDamage())
            ci.setReturnValue(Math.max(0, left.getItemDamage() - Math.max(0, capacity - right.getItemDamage())));
    }

    @com.llamalad7.mixinextras.injector.ModifyExpressionValue(method="findMatchingRecipe",
            at=@At(value="INVOKE", ordinal=0, target="Lnet/minecraft/EntityPlayer;getMaxCraftingQuality(FLnet/minecraft/Item;[I)Lnet/minecraft/EnumQuality;"))
    private EnumQuality highway$qualityLimit0(EnumQuality limit, InventoryCrafting grid, World world,
            EntityPlayer player, @Local(index=5) ItemStack base, @Local(index=6) ItemStack ingredient) {
        return new MiteRules.Repair(base,ingredient,player,null).qualityLimit(limit);
    }

    @com.llamalad7.mixinextras.injector.ModifyExpressionValue(method="findMatchingRecipe",
            at=@At(value="INVOKE", ordinal=1, target="Lnet/minecraft/EntityPlayer;getMaxCraftingQuality(FLnet/minecraft/Item;[I)Lnet/minecraft/EnumQuality;"))
    private EnumQuality highway$qualityLimit1(EnumQuality limit, InventoryCrafting grid, World world,
            EntityPlayer player, @Local(index=9) ItemStack base, @Local(index=8) ItemStack ingredient) {
        return new MiteRules.Repair(base,ingredient,player,null).qualityLimit(limit);
    }
}
