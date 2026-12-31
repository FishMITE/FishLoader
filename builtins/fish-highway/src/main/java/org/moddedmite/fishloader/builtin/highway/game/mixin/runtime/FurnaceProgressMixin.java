package org.moddedmite.fishloader.builtin.highway.game.mixin.runtime;

import org.moddedmite.fishloader.builtin.highway.game.crafting.FurnaceSpeed;
import net.minecraft.Container;
import net.minecraft.ContainerFurnace;
import net.minecraft.ICrafting;
import net.minecraft.TileEntityFurnace;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ContainerFurnace.class)
public abstract class FurnaceProgressMixin extends Container {
    protected FurnaceProgressMixin(net.minecraft.EntityPlayer player) { super(player); }
    @Shadow private TileEntityFurnace furnace;

    // Packet105 carries signed shorts. The low word replaces the previous value,
    // so crossing back below 32768 also clears the high word.
    @Redirect(method = {"addCraftingToCrafters", "detectAndSendChanges"}, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/ICrafting;sendProgressBarUpdate(Lnet/minecraft/Container;II)V"))
    private void highway$send(ICrafting listener, Container menu, int field, int value) {
        if ((field == 1 || field == 2) && value > Short.MAX_VALUE) {
            listener.sendProgressBarUpdate(menu, field, value & 65535);
            listener.sendProgressBarUpdate(menu, 16000 + field, value >>> 16);
        } else listener.sendProgressBarUpdate(menu, field, value);
    }

    @Inject(method = "updateProgressBar", at = @At("HEAD"), cancellable = true)
    private void highway$receive(int field, int high, CallbackInfo ci) {
        if (field == 16001) furnace.furnaceBurnTime = (high << 16) | (furnace.furnaceBurnTime & 65535);
        else if (field == 16002) furnace.currentItemBurnTime = (high << 16) | (furnace.currentItemBurnTime & 65535);
        else if (field == 16003) furnace.heat_level=high;
        else if (field == 16004) highway$speedBits = high & 65535;
        else if (field == 16005) ((FurnaceSpeed)furnace).highway$setSpeed(Float.intBitsToFloat((high << 16) | highway$speedBits));
        else return;
        ci.cancel();
    }

    @org.spongepowered.asm.mixin.Unique private int highway$lastHeat=-1;
    @org.spongepowered.asm.mixin.Unique private int highway$speedBits;

    @org.spongepowered.asm.mixin.Unique
    private void highway$sendSpeed(ICrafting listener, int bits) {
        listener.sendProgressBarUpdate((Container)(Object)this, 16004, bits & 65535);
        listener.sendProgressBarUpdate((Container)(Object)this, 16005, bits >>> 16);
    }
    @Inject(method="addCraftingToCrafters",at=@At("RETURN"))
    private void highway$initialHeat(ICrafting listener,CallbackInfo ci) {
        listener.sendProgressBarUpdate((Container)(Object)this,16003,furnace.heat_level);
        highway$sendSpeed(listener, Float.floatToIntBits(((FurnaceSpeed)furnace).highway$speed()));
    }
    @Inject(method="detectAndSendChanges",at=@At("RETURN"))
    private void highway$heat(CallbackInfo ci) {
        int bits = Float.floatToIntBits(((FurnaceSpeed)furnace).highway$speed());
        if (bits != highway$speedBits) {
            highway$speedBits = bits;
            for (Object listener : crafters) highway$sendSpeed((ICrafting)listener, bits);
        }
        if (highway$lastHeat==furnace.heat_level) return;
        highway$lastHeat=furnace.heat_level;
        var menu=(Container)(Object)this;
        for (Object listener:crafters)
            ((ICrafting)listener).sendProgressBarUpdate(menu,16003,highway$lastHeat);
    }
    @Redirect(method="transferStackInSlot",at=@At(value="INVOKE",
            target="Lnet/minecraft/FurnaceRecipes;getSmeltingResult(Lnet/minecraft/ItemStack;I)Lnet/minecraft/ItemStack;"))
    private net.minecraft.ItemStack highway$shift(net.minecraft.FurnaceRecipes recipes,net.minecraft.ItemStack input,int heat) {
        return net.minecraft.world.item.crafting.MiteRules.acceptsInput(input,furnace.hasWorldObj()?furnace.getFurnaceBlock():null)
                ? recipes.getSmeltingResult(input,heat) : null;
    }

    @Redirect(method="transferStackInSlot", at=@At(value="INVOKE",
            target="Lnet/minecraft/ContainerFurnace;canPlayerAddItemToSmelt(Lnet/minecraft/Item;)Z"))
    private boolean highway$skill(ContainerFurnace menu, net.minecraft.Item item,
            @com.llamalad7.mixinextras.sugar.Local(index=5) net.minecraft.ItemStack input) {
        return net.minecraft.world.item.crafting.MiteRules.canAddToFurnace(menu.player, input);
    }

    @Redirect(method="transferStackInSlot", at=@At(value="INVOKE",
            target="Lnet/minecraft/TileEntityFurnace;isItemFuel(Lnet/minecraft/ItemStack;)Z"))
    private boolean highway$fuel(TileEntityFurnace tile, net.minecraft.ItemStack stack) {
        return getSlot(1).isItemValid(stack);
    }
}
