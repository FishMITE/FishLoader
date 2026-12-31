package org.moddedmite.fishloader.builtin.highway.game.mixin;

import net.minecraft.*;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.*;
import static net.neoforged.neoforge.common.NeoForge.EVENT_BUS;
import org.moddedmite.fishloader.builtin.highway.game.crafting.BrewingBatch;
import org.moddedmite.fishloader.builtin.highway.game.reload.HighwayResourceReload;
import net.neoforged.neoforge.event.brewing.*;

@Mixin(TileEntityBrewingStand.class)
public abstract class BrewStand implements org.moddedmite.fishloader.builtin.highway.game.crafting.BrewingBatch.Stand {
    @Unique private final ItemStack[] fish$products = new ItemStack[3];
    @Unique private NBTTagCompound fish$saved;
    public boolean fish$claim(int slot, ItemStack taken) {
        if (slot < 0 || slot >= 3 || taken == null) return false;
        int mask = 1 << slot;
        if ((fish$finished & mask) == 0) return false;
        fish$finished &= ~mask;
        var product = fish$products[slot];
        fish$products[slot] = null;
        var copy = taken.copy();
        copy.stackSize = 1;
        return product != null && ItemStack.areItemStacksEqual(product,copy);
    }
    public int fish$total() { return fish$batch == null ? 400 : fish$batch.time(); }
    @Shadow private ItemStack[] brewingItemStacks;
    @Shadow private int brewTime, ingredientID;
    @Shadow protected abstract void brewPotions();
    @Shadow protected abstract boolean canBrew();
    @Unique private BrewingBatch fish$batch;
    @Unique private ItemStack[] fish$inputs;
    @Unique private Object fish$manager;
    @Unique private boolean fish$blocked, fish$simulate;
    @Unique private int fish$finished;

    @Inject(method="updateEntity",at=@At("HEAD"))
    private void fish$refresh(CallbackInfo ci) {
        var stand = (TileEntityBrewingStand)(Object)this;
        if (stand.getWorldObj().isRemote) return;
        var manager = HighwayResourceReload.currentRecipes();
        if (fish$manager == manager && BrewingBatch.same(fish$inputs,brewingItemStacks)) return;
        var previous = fish$batch == null ? fish$saved : fish$batch.signature(fish$inputs);
        fish$saved = null;
        // Native batches use R196's canBrew and ingredientID checks, including mid-brew refills.
        boolean nativeRunning = fish$inputs != null && previous == null;
        fish$manager = manager;
        fish$inputs = BrewingBatch.copy(brewingItemStacks);
        fish$batch = BrewingBatch.plan(manager,fish$inputs,stand.getWorldObj());
        if (brewTime > 0 && !java.util.Objects.equals(previous,fish$batch == null ? null : fish$batch.signature(fish$inputs)))
            brewTime = 0;
        fish$blocked = false;
        if (brewTime > 0 && !nativeRunning) {
            if (brewingItemStacks[3] == null || !canBrew() || brewTime > fish$total()) brewTime = 0;
            else ingredientID = brewingItemStacks[3].itemID;
        }
    }

    @ModifyConstant(method="updateEntity",constant=@Constant(intValue=400))
    private int fish$time(int vanilla) { return fish$batch == null ? vanilla : fish$batch.time(); }

    @Inject(method="canBrew",at=@At("HEAD"),cancellable=true)
    private void fish$can(CallbackInfoReturnable<Boolean> ci) {
        if (fish$blocked || fish$batch != null) ci.setReturnValue(!fish$blocked);
    }

    @Inject(method="brewPotions",at=@At("HEAD"),cancellable=true)
    private void fish$brew(CallbackInfo ci) {
        if (fish$simulate) return;
        ci.cancel();
        var stand = (TileEntityBrewingStand)(Object)this;
        if (stand.getWorldObj().isRemote || !canBrew()) return;
        ItemStack[] live = brewingItemStacks;
        ItemStack[] out;
        if (fish$batch != null) out = BrewingBatch.copy(fish$batch.outputs());
        else {
            // Run the original potion rules against detached slots, including catalyst containers.
            fish$simulate = true;
            try {
                brewingItemStacks = BrewingBatch.copy(live);
                brewPotions();
                out = brewingItemStacks;
            } finally {
                brewingItemStacks = live;
                fish$simulate = false;
            }
        }
        fish$blocked = true;
        var pre = EVENT_BUS.post(new PotionBrewEvent.Pre(stand,BrewingBatch.copy(live),out));
        if (pre.isCanceled() || !BrewingBatch.same(fish$inputs,live) || fish$manager != HighwayResourceReload.currentRecipes()) return;
        for (int i = 0; i < 4; i++) {
            if (out[i] != null && (out[i].stackSize < 1 || out[i].stackSize > (i == 3 ? 64 : 1))) return;
        }
        for (int i = 0; i < 3; i++) if (!ItemStack.areItemStacksEqual(live[i],out[i])) {
            fish$products[i] = ItemStack.copyItemStack(out[i]);
            if (out[i] == null) fish$finished &= ~(1 << i);
            else fish$finished |= 1 << i;
        }
        System.arraycopy(BrewingBatch.copy(out),0,live,0,4);
        EVENT_BUS.post(new PotionBrewEvent.Post(stand,BrewingBatch.copy(fish$inputs),BrewingBatch.copy(live)));
    }

    @Inject(method="isItemValidForSlot",at=@At("RETURN"),cancellable=true)
    private void fish$slot(int index,ItemStack stack,CallbackInfoReturnable<Boolean> ci) {
        if (!ci.getReturnValueZ() && index >= 0 && index <= 3 && BrewingBatch.accepts(stack,index == 3)) ci.setReturnValue(true);
    }

    @Inject(method="setInventorySlotContents",at=@At("HEAD"))
    private void fish$replace(int slot,ItemStack stack,CallbackInfo ci) {
        if (stack != null && slot >= 0 && slot < 3) {
            fish$finished &= ~(1 << slot);
            fish$products[slot] = null;
        }
    }
    @Inject(method="writeToNBT",at=@At("RETURN"))
    private void fish$save(NBTTagCompound tag,CallbackInfo ci) {
        int bits = 0;
        for (int i=0;i<3;i++) if (fish$products[i]!=null && ItemStack.areItemStacksEqual(fish$products[i],brewingItemStacks[i])) {
            bits |= 1 << i;
            tag.setCompoundTag("fish:Product"+i,fish$products[i].writeToNBT(new NBTTagCompound()));
        }
        tag.setInteger("fish:Brewed",bits);
        var signature = fish$batch == null ? fish$saved : fish$batch.signature(fish$inputs);
        if (brewTime > 0 && signature != null) tag.setCompoundTag("fish:Batch",signature);
    }
    @Inject(method="readFromNBT",at=@At("RETURN"))
    private void fish$load(NBTTagCompound tag,CallbackInfo ci) {
        fish$inputs = null;
        fish$batch = null;
        fish$saved = tag.hasKey("fish:Batch") ? tag.getCompoundTag("fish:Batch") : null;
        fish$finished = tag.getInteger("fish:Brewed") & 7;
        for (int i=0;i<3;i++) {
            fish$products[i] = (fish$finished & (1 << i)) == 0 ? null : tag.hasKey("fish:Product"+i)
                    ? ItemStack.loadItemStackFromNBT(tag.getCompoundTag("fish:Product"+i))
                    : ItemStack.copyItemStack(brewingItemStacks[i]);
        }
    }


    @Redirect(method="canBrew", at=@At(value="FIELD",target="Lnet/minecraft/ItemStack;itemID:I",ordinal=1))
    private int highway$input(ItemStack stack) {
        if (stack.getItem() == Item.potion) {
            var contents = stack.get(net.minecraft.core.component.DataComponents.POTION_CONTENTS);
            if (contents == null || (contents.potion().isEmpty() && !contents.isBase(stack.getItemSubtype())) || contents.brewingValue(stack.getItemSubtype()) < 0) return -1;
        }
        return stack.itemID;
    }

    @Redirect(method="brewPotions", at=@At(value="FIELD",target="Lnet/minecraft/ItemStack;itemID:I",ordinal=0))
    private int highway$output(ItemStack stack) { return highway$input(stack); }

    @Redirect(method={"canBrew","brewPotions"}, at=@At(value="INVOKE",
            target="Lnet/minecraft/ItemStack;getItemSubtype()I"), require=2)
    private int highway$formula(ItemStack stack) {
        return stack.get(net.minecraft.core.component.DataComponents.POTION_CONTENTS).brewingValue(stack.getItemSubtype());
    }

    @Redirect(method="brewPotions", at=@At(value="INVOKE",
            target="Lnet/minecraft/ItemStack;setItemSubtype(I)Lnet/minecraft/ItemStack;"), require=2)
    private ItemStack highway$brewResult(ItemStack stack, int value) {
        var key = net.minecraft.core.component.DataComponents.POTION_CONTENTS;
        var contents = stack.get(key);
        if (!stack.hasNonDefault(key) && contents.isBase(stack.getItemSubtype())) return stack.setItemSubtype(value);
        var brewed = new net.minecraft.world.item.component.PotionContents(
                net.minecraft.world.item.component.PotionContents.base(value).potion(),
                contents.customColor(), contents.customEffects(), contents.customName());
        stack.applyComponents(net.minecraft.core.component.DataComponentPatch.builder()
                .set(net.minecraft.core.component.MiteDataComponents.SUBTYPE, value).set(key, brewed).build());
        return stack;
    }
}
