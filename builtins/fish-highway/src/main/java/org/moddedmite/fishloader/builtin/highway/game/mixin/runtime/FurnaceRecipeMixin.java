package org.moddedmite.fishloader.builtin.highway.game.mixin.runtime;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import org.moddedmite.fishloader.builtin.highway.game.crafting.FurnaceSpeed;
import net.minecraft.ItemStack;
import net.minecraft.BlockFurnace;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.*;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;
import net.minecraft.world.item.crafting.*;
import net.minecraft.NBTTagCompound;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import net.minecraft.TileEntityFurnace;
import org.moddedmite.fishloader.builtin.highway.game.crafting.CraftingPacks;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(TileEntityFurnace.class)
public abstract class FurnaceRecipeMixin implements FurnaceSpeed {
    @Unique private float highway$fuelSpeed = 1;

    @Override public float highway$speed() { return highway$fuelSpeed; }
    @Override public void highway$setSpeed(float speed) {
        highway$fuelSpeed = Float.isFinite(speed) && speed > 0 ? speed : 1;
    }

    @ModifyReturnValue(method = "getItemBurnTime", at = @At("RETURN"))
    private int highway$burnTime(int original, ItemStack stack) {
        var fuel = MiteRules.fuel(stack);
        if (stack==null) return original;
        return Math.max(0,MiteRules.item(stack).getFuelDuration(stack,highway$block(),fuel==null?original:fuel.burnTime()));
    }

    @ModifyReturnValue(method = "getItemHeatLevel", at = @At("RETURN"))
    private int highway$heat(int original, ItemStack stack) {
        var fuel = MiteRules.fuel(stack);
        if (stack==null) return original;
        int value=MiteRules.item(stack).getFuelHeat(stack,highway$block(),fuel==null?original:fuel.heatLevel());
        if (value <= 0 || ((TileEntityFurnace)(Object)this).getItemBurnTime(stack) <= 0) return 0;
        return Math.min(value, Byte.MAX_VALUE);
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
        tag.setFloat("speed_multiplier", highway$fuelSpeed);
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
        highway$setSpeed(tag.getFloat("speed_multiplier"));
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
    @org.spongepowered.asm.mixin.Unique
    private SmeltingPlan highway$plan(int heat) {
        var input = getInputItemStack();
        if (input == null) return null;
        var match = CraftingPacks.smeltingHolder(input);
        if (match == null) return null;
        return new SmeltingContext(input,heat,((TileEntityFurnace)(Object)this).getFurnaceBlock(),
                getOutputItemStack(),getInventoryStackLimit()).evaluate(match);
    }

    @Inject(method="smeltItem",at=@At("HEAD"),cancellable=true)
    private void highway$smelt(int heat, CallbackInfo ci) {
        var plan = highway$plan(heat);
        if (plan == null) return;
        ci.cancel();
        if (!plan.ready()) return;
        var result = plan.result();
        if (getOutputItemStack() == null) furnaceItemStacks[2] = result;
        else getOutputItemStack().stackSize += result.stackSize;
        var input = getInputItemStack();
        input.stackSize -= plan.consumption();
        if (input.stackSize == 0) furnaceItemStacks[0] = null;
    }

    @Inject(method="canSmelt",at=@At("HEAD"),cancellable=true)
    private void highway$can(int heat, org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable<Boolean> ci) {
        var plan = highway$plan(heat);
        if (plan != null) ci.setReturnValue(plan.ready());
    }

    @ModifyReturnValue(method="canSmelt",at=@At("RETURN"))
    private boolean highway$checkOutputSpace(boolean allowed, int heat) {
        if (!allowed || heat <= 0 || !MiteRules.accepts(getInputItemStack(),highway$block())
                || heat<MiteRules.minimumHeat(getInputItemStack())) return false;
        var furnace = ((TileEntityFurnace)(Object)this).getFurnaceBlock();
        if (furnace != null && heat > furnace.getMaxHeatLevel()) return false;
        return CraftingPacks.fits(getInputItemStack(), getOutputItemStack(), getInventoryStackLimit());
    }

    @Unique private BlockFurnace highway$block() {
        var tile=(TileEntityFurnace)(Object)this;
        return tile.hasWorldObj() ? tile.getFurnaceBlock() : null;
    }

    @ModifyReturnValue(method="isItemValidForSlot",at=@At("RETURN"))
    private boolean highway$accept(boolean original,int index,ItemStack stack) {
        return original && (index!=0 || MiteRules.acceptsInput(stack,highway$block()));
    }

    @Unique private int highway$duration() {
        var tile=(TileEntityFurnace)(Object)this;
        int ticks = new SmeltingContext(getInputItemStack(),tile.heat_level,highway$block(),
                getOutputItemStack(),getInventoryStackLimit()).cookingTicks();
        return Math.clamp((int)Math.ceil(ticks / highway$fuelSpeed), 1, Short.MAX_VALUE);
    }

    @ModifyConstant(method="getCookProgressScaled",constant=@Constant(intValue=200))
    private int highway$scaleCooking(int original) { return highway$duration(); }

    @ModifyConstant(method="updateEntity",constant=@Constant(intValue=200))
    private int highway$cooking(int original) {
        // R196 compares for equality. A shorter duration must also finish an existing batch.
        return Math.max(((TileEntityFurnace)(Object)this).furnaceCookTime,highway$duration());
    }

    @Inject(method="updateEntity",at=@At(value="FIELD",target="Lnet/minecraft/TileEntityFurnace;heat_level:I",
            opcode=org.objectweb.asm.Opcodes.PUTFIELD,ordinal=1))
    private void highway$beforeFuel(CallbackInfo ci,@Share("fuel") LocalRef<ItemStack> fuel) {
        var profile = furnaceItemStacks[1].get(net.minecraft.core.component.DataComponents.COOKING_FUEL);
        highway$setSpeed(profile == null ? 1 : profile.resolvedSpeedMultiplier());
        fuel.set(furnaceItemStacks[1].copy());
    }

    @Inject(method="updateEntity",at=@At(value="INVOKE",target="Lnet/minecraft/TileEntityFurnace;isBurning()Z"))
    private void highway$afterFuel(CallbackInfo ci,@Share("fuel") LocalRef<ItemStack> fuel) {
        var stack=fuel.get();
        if (stack==null) return;
        var container = stack.getItem().getContainerItem();
        var nativeRemainder = stack.stackSize == 1 ? ItemStack.copyItemStack(furnaceItemStacks[1])
                : container == null ? null : new ItemStack(container);
        var remainder = MiteRules.item(stack).getFuelRemainder(stack,highway$block(),nativeRemainder);
        if (remainder != null && remainder.stackSize <= 0) remainder = null;
        if (stack.stackSize==1) furnaceItemStacks[1]=ItemStack.copyItemStack(remainder);
        else if (remainder!=null) {
            var tile=(TileEntityFurnace)(Object)this;
            var world=tile.getWorldObj();
            world.spawnEntityInWorld(new net.minecraft.EntityItem(world,tile.xCoord+.5,tile.yCoord+.5,tile.zCoord+.5,remainder.copy()));
        }
    }
}
