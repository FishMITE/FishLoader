package org.moddedmite.fishloader.builtin.highway.game.mixin.serialization;

import net.minecraft.Item;
import net.minecraft.Block;
import org.moddedmite.fishloader.builtin.highway.game.ConstructionContext;
import net.minecraft.ItemMonsterPlacer;
import net.minecraft.ItemStack;
import net.minecraft.NBTTagCompound;
import org.moddedmite.fishloader.builtin.highway.game.serialization.ItemStackSerialization;
import org.moddedmite.fishloader.builtin.highway.game.serialization.MissingRegistryEntryException;
import org.moddedmite.fishloader.builtin.highway.game.serialization.SpawnSerialization;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(ItemStack.class)
public abstract class ItemStackMixin {
    @Shadow public int itemID;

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
