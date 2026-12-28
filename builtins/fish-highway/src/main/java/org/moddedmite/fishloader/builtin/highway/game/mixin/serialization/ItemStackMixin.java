package org.moddedmite.fishloader.builtin.highway.game.mixin.serialization;

import net.minecraft.Block;
import net.minecraft.Item;
import net.minecraft.ItemMonsterPlacer;
import net.minecraft.ItemStack;
import net.minecraft.NBTTagCompound;
import net.minecraft.core.component.DataComponentHolder;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.core.component.MutableDataComponentHolder;
import net.minecraft.core.component.PatchedDataComponentMap;
import org.moddedmite.fishloader.builtin.highway.game.registry.ConstructionContext;
import org.moddedmite.fishloader.builtin.highway.game.serialization.ComponentSerialization;
import org.moddedmite.fishloader.builtin.highway.game.serialization.ItemStackSerialization;
import org.moddedmite.fishloader.builtin.highway.game.serialization.MissingRegistryEntryException;
import org.moddedmite.fishloader.builtin.highway.game.serialization.SpawnSerialization;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ItemStack.class)
public abstract class ItemStackMixin implements MutableDataComponentHolder {
    @Shadow public int itemID;

    @Inject(method = "isEnchantable", at = @At("RETURN"), cancellable = true)
    private void highway$preventReroll(CallbackInfoReturnable<Boolean> ci) {
        if (ci.getReturnValueZ() && !net.minecraft.world.item.enchantment.EnchantmentHelper
                .getDataEnchantments((ItemStack)(Object)this, false).levels().isEmpty()) ci.setReturnValue(false);
    }
    @Unique private PatchedDataComponentMap highway$components;
    @Unique private int highway$componentItem;

    @Unique
    private DataComponentMap highway$defaults() {
        Item item = itemID >= 0 && itemID < Item.itemsList.length ? Item.itemsList[itemID] : null;
        return item == null ? DataComponentMap.EMPTY : ((DataComponentHolder) item).getComponents();
    }

    @Override
    public DataComponentMap highway$view() {
        if (highway$componentItem != itemID) highway$components = null;
        return highway$components == null ? highway$defaults() : highway$mutable();
    }

    @Override
    public PatchedDataComponentMap highway$mutable() {
        if (highway$components == null || highway$componentItem != itemID) {
            highway$components = new PatchedDataComponentMap(highway$defaults());
            highway$componentItem = itemID;
        } else {
            highway$components = highway$components.rebase(highway$defaults());
        }
        return highway$components;
    }

    @Inject(method = "readFromNBT", at = @At("HEAD"), require = 1)
    private void highway$clearComponents(NBTTagCompound tag, CallbackInfo ci) {
        highway$components = null;
    }

    @Inject(method = "writeToNBT", at = @At("RETURN"), require = 1)
    private void highway$writeComponents(NBTTagCompound tag, CallbackInfoReturnable<NBTTagCompound> result) {
        ComponentSerialization.write(result.getReturnValue(), getComponentsPatch());
    }

    @Inject(method = "readFromNBT", at = @At("RETURN"), require = 1)
    private void highway$readComponents(NBTTagCompound tag, CallbackInfo ci) {
        applyComponents(ComponentSerialization.read(tag));
    }

    @Unique
    private void highway$copyInto(ItemStack target) {
        var destination = (ItemStackMixin) (Object) target;
        destination.highway$componentItem = itemID;
        destination.highway$components = highway$components == null || highway$componentItem != itemID
                ? null : highway$components.copy();
    }

    @Inject(method = {"copy", "splitStack"}, at = @At("RETURN"), require = 2)
    private void highway$copyComponents(CallbackInfoReturnable<ItemStack> result) {
        highway$copyInto(result.getReturnValue());
    }

    @Inject(method = "copyOver", at = @At(value = "INVOKE", target =
            "Lnet/minecraft/ItemStack;areItemStackTagsEqual(Lnet/minecraft/ItemStack;Lnet/minecraft/ItemStack;)Z"), require = 1)
    private void highway$overwriteComponents(ItemStack target, CallbackInfoReturnable<ItemStack> result) {
        highway$copyInto(target);
    }

    @Inject(method = "isItemStackEqual", at = @At("RETURN"), cancellable = true, require = 1)
    private void highway$compareComponents(ItemStack other, boolean a, boolean b, boolean c, boolean d,
                                            CallbackInfoReturnable<Boolean> result) {
        if (result.getReturnValueZ() && !getComponentsPatch().equals(
                ((MutableDataComponentHolder) (Object) other).getComponentsPatch())) {
            result.setReturnValue(false);
        }
    }

    @Redirect(method = {"<init>(Lnet/minecraft/Block;I)V", "<init>(Lnet/minecraft/Block;II)V"},
            at = @At(value = "FIELD", target = "Lnet/minecraft/Block;blockID:I"), require = 2)
    private static int highway$formId(Block block) {
        return ConstructionContext.formId(block);
    }

    @Redirect(method = "writeToNBT", at = @At(value = "INVOKE", ordinal = 0,
            target = "Lnet/minecraft/NBTTagCompound;setShort(Ljava/lang/String;S)V"), require = 1)
    private void highway$writeItemId(NBTTagCompound tag, String key, short ignored) {
        if (!"id".equals(key)) throw new IllegalStateException("Unexpected stack field " + key);
        tag.setString(key, ItemStackSerialization.name(itemID));
    }

    @Redirect(method = "readFromNBT", at = @At(value = "INVOKE", ordinal = 0,
            target = "Lnet/minecraft/NBTTagCompound;getShort(Ljava/lang/String;)S"), require = 1)
    private short highway$readItemId(NBTTagCompound tag, String key) {
        if (!"id".equals(key)) throw new IllegalStateException("Unexpected stack field " + key);
        // R196 immediately writes this short to itemID. Resolve the full slot at that write.
        return 0;
    }

    @Redirect(method = "readFromNBT", at = @At(value = "FIELD", opcode = org.objectweb.asm.Opcodes.PUTFIELD,
            target = "Lnet/minecraft/ItemStack;itemID:I", ordinal = 0), require = 1)
    private void highway$restoreItemId(ItemStack stack, int ignored, NBTTagCompound tag) {
        stack.itemID = ItemStackSerialization.readId(tag);
    }

    @Redirect(method = "writeToNBT", at = @At(value = "INVOKE", ordinal = 1,
            target = "Lnet/minecraft/NBTTagCompound;setShort(Ljava/lang/String;S)V"))
    private void highway$writeSubtype(NBTTagCompound tag, String key, short subtype) {
        if (Item.itemsList[itemID] instanceof ItemMonsterPlacer) {
            int slot = ((ItemStack) (Object) this).getItemSubtype();
            tag.setString(key, SpawnSerialization.entityKey(slot));
        } else {
            tag.setShort(key, subtype);
        }
    }

    @Redirect(method = "readFromNBT", at = @At(value = "INVOKE", ordinal = 1,
            target = "Lnet/minecraft/NBTTagCompound;getShort(Ljava/lang/String;)S"))
    private short highway$readSubtype(NBTTagCompound tag, String key) {
        return Item.itemsList[itemID] instanceof ItemMonsterPlacer
                ? SpawnSerialization.entitySlot(tag.getString(key)) : tag.getShort(key);
    }

    @Redirect(method = "loadItemStackFromNBT", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/NBTTagCompound;hasKey(Ljava/lang/String;)Z"), require = 1)
    private static boolean highway$checkStack(NBTTagCompound tag, String key) {
        if (tag.hasKey(key)) return true;
        // MITE uses empty compounds for absent equipment.
        if (!tag.hasNoTags()) throw new MissingRegistryEntryException("Nonempty ItemStack without id");
        return false;
    }

    // Keep MITE's quantity, quality, artifact and release-dependent arithmetic intact.
    @Redirect(method = "calcChecksum", at = @At(value = "FIELD", target = "Lnet/minecraft/ItemStack;itemID:I"), require = 1)
    private int highway$stableIdentity(ItemStack stack) {
        return ItemStackSerialization.checksumIdentity(stack);
    }
}
