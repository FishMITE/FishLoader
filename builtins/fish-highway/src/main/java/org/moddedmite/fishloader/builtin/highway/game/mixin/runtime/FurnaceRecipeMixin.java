package org.moddedmite.fishloader.builtin.highway.game.mixin.runtime;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.ItemStack;
import net.minecraft.NBTTagCompound;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.moddedmite.fishloader.builtin.highway.game.registry.datamaps.MiteDataMaps;
import net.minecraft.TileEntityFurnace;
import org.moddedmite.fishloader.builtin.highway.game.crafting.CraftingPacks;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(TileEntityFurnace.class)
public abstract class FurnaceRecipeMixin {
    @ModifyReturnValue(method = "getItemBurnTime", at = @At("RETURN"))
    private int highway$burnTime(int original, ItemStack stack) {
        var fuel = MiteDataMaps.fuel(stack);
        return fuel == null ? original : fuel.burnTime();
    }

    @ModifyReturnValue(method = "getItemHeatLevel", at = @At("RETURN"))
    private int highway$heat(int original, ItemStack stack) {
        var fuel = MiteDataMaps.fuel(stack);
        return fuel == null ? original : fuel.heatLevel();
    }

    @Shadow public int furnaceBurnTime;
    @Shadow public int currentItemBurnTime;

    @Inject(method = "getBurnTimeRemainingScaled", at = @At("HEAD"), cancellable = true)
    private void highway$scale(int pixels, org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable<Integer> ci) {
        if (currentItemBurnTime > Short.MAX_VALUE)
            ci.setReturnValue((int)((long)furnaceBurnTime * pixels / currentItemBurnTime));
    }

    @Inject(method = "writeToNBT", at = @At("TAIL"))
    private void highway$save(NBTTagCompound tag, CallbackInfo ci) {
        if (currentItemBurnTime > Short.MAX_VALUE || furnaceBurnTime > Short.MAX_VALUE) {
            tag.setInteger("fish:burn", furnaceBurnTime);
            tag.setInteger("fish:duration", currentItemBurnTime);
        } else {
            tag.removeTag("fish:burn");
            tag.removeTag("fish:duration");
        }
    }

    @Inject(method = "readFromNBT", at = @At("TAIL"))
    private void highway$load(NBTTagCompound tag, CallbackInfo ci) {
        if (tag.hasKey("fish:duration") && tag.hasKey("fish:burn")) {
            furnaceBurnTime = tag.getInteger("fish:burn");
            currentItemBurnTime = tag.getInteger("fish:duration");
        }
    }

    @Shadow public abstract ItemStack getInputItemStack();
    @Shadow public abstract ItemStack getOutputItemStack();
    @Shadow public abstract int getInventoryStackLimit();

    @ModifyReturnValue(method = "getHeatLevelRequired", at = @At("RETURN"))
    private static int highway$minimumHeat(int original, int slot) {
        return CraftingPacks.requiredHeat(slot, original);
    }

    @Shadow private ItemStack[] furnaceItemStacks;
    @Shadow private boolean canSmelt(int heat) { throw new AssertionError(); }

    // Native sand and clay batching must not alter a data recipe's one-input contract.
    @Inject(method = "smeltItem", at = @At("HEAD"), cancellable = true)
    private void highway$smelt(int heat, CallbackInfo ci) {
        var input = getInputItemStack();
        var match = CraftingPacks.smelt(input);
        if (match == null) return;
        ci.cancel();
        if (!canSmelt(heat)) return;
        var output = getOutputItemStack();
        if (output == null) furnaceItemStacks[2] = match.result();
        else output.stackSize += match.definition().count();
        if (--input.stackSize == 0) furnaceItemStacks[0] = null;
    }

    // R196 only checks that at least one item fits, even when the recipe produces more.
    @ModifyReturnValue(method = "canSmelt", at = @At("RETURN"))
    private boolean highway$checkOutputSpace(boolean allowed, int heat) {
        if (!allowed || heat <= 0) return false;
        var furnace = ((TileEntityFurnace)(Object)this).getFurnaceBlock();
        if (furnace != null && heat > furnace.getMaxHeatLevel()) return false;
        return CraftingPacks.fits(getInputItemStack(), getOutputItemStack(), getInventoryStackLimit());
    }
}
