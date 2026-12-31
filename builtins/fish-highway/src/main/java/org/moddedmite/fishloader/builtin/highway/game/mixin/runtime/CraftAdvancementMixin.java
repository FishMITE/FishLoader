package org.moddedmite.fishloader.builtin.highway.game.mixin.runtime;

import net.minecraft.*;
import net.minecraft.advancements.triggers.CriteriaTriggers;
import org.moddedmite.fishloader.builtin.highway.game.crafting.CraftingPacks;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(SlotCrafting.class)
public abstract class CraftAdvancementMixin implements CraftingPacks.ResultSlot {
    @Shadow public CraftingResult crafting_result;

    @Shadow protected abstract void setInitialItemStack(EntityPlayer player, MITEContainerCrafting menu);
    @Unique private Object highway$version;

    public void highway$refresh(MITEContainerCrafting menu) {
        if (highway$version != CraftingPacks.version()) setInitialItemStack(menu.player, menu);
    }

    @Inject(method = "setInitialItemStack", at = @At("RETURN"))
    private void highway$rememberVersion(EntityPlayer player, MITEContainerCrafting menu, CallbackInfo ci) {
        highway$version = CraftingPacks.version();
    }

    @Inject(method = "canTakeStack", at = @At("HEAD"), cancellable = true)
    private void highway$validateResult(EntityPlayer player, CallbackInfoReturnable<Boolean> result) {
        if (crafting_result == null || !player.onServer()) return;
        if (highway$version != CraftingPacks.version()) {
            result.setReturnValue(false);
            return;
        }
        var recipe = crafting_result.recipe;
        if (CraftingPacks.recipeId(recipe) != null && player.openContainer instanceof MITEContainerCrafting menu
                && !recipe.matches(menu.craft_matrix, player.worldObj)) result.setReturnValue(false);
    }

    @Unique private net.minecraft.resources.Identifier highway$recipe;
    @Unique private final java.util.List<ItemStack> highway$inputs = new java.util.ArrayList<>();

    @Inject(method = "onPickupFromSlot", at = @At("HEAD"))
    private void highway$begin(EntityPlayer player, ItemStack stack, CallbackInfo ci) {
        highway$inputs.clear();
        highway$recipe = CraftingPacks.recipeId(crafting_result);
    }

    @com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation(method = "onPickupFromSlot",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/IInventory;decrStackSize(II)Lnet/minecraft/ItemStack;"))
    private ItemStack highway$consume(IInventory grid, int index, int amount,
            com.llamalad7.mixinextras.injector.wrapoperation.Operation<ItemStack> original) {
        var consumed = original.call(grid, index, amount);
        if (consumed != null) highway$inputs.add(consumed.copy());
        return consumed;
    }

    @Inject(method = "onPickupFromSlot", at = @At("RETURN"))
    private void highway$crafted(EntityPlayer player, ItemStack stack, CallbackInfo ci) {
        if (player instanceof ServerPlayer server)
            org.moddedmite.fishloader.builtin.highway.game.advancements.MiteAdvancements.crafted(server, stack);
        if (player instanceof ServerPlayer server && highway$recipe != null)
            CriteriaTriggers.RECIPE_CRAFTED.trigger(server, net.minecraft.resources.ResourceKey.create(
                    net.minecraft.core.registries.Registries.RECIPE, highway$recipe), java.util.List.copyOf(highway$inputs));
    }
}
