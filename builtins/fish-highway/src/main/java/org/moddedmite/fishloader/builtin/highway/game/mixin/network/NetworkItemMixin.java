package org.moddedmite.fishloader.builtin.highway.game.mixin.network;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import java.io.DataInput;
import java.io.DataOutput;
import java.io.IOException;
import net.minecraft.CompressedStreamTools;
import net.minecraft.Item;
import net.minecraft.ItemMonsterPlacer;
import net.minecraft.ItemStack;
import net.minecraft.Packet;
import org.moddedmite.fishloader.builtin.highway.game.network.ComponentNetwork;
import org.moddedmite.fishloader.builtin.highway.game.network.RegistryConnection;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Packet.class)
public abstract class NetworkItemMixin {
    // Translate before constructing ItemStack: type and durability determine the remaining byte count.
    @ModifyExpressionValue(method = "readItemStack", at = @At(value = "INVOKE", ordinal = 0,
            target = "Ljava/io/DataInput;readInt()I"))
    private static int highway$readItem(int slot) {
        if (slot == -1) return -1;
        int local = RegistryConnection.ids().item(slot);
        if (local < 0 || local >= Item.itemsList.length || Item.itemsList[local] == null)
            throw new IllegalArgumentException("Unknown network item " + slot);
        return local;
    }

    @Inject(method = "getPacketSizeOfItemStack", at = @At("RETURN"), cancellable = true)
    private static void highway$stackSize(ItemStack stack, CallbackInfoReturnable<Integer> result) {
        int extra = 2; // Expanded item slot.
        if (stack != null) {
            // R196 omits the shared NBT length and compressed bytes from its estimate.
            extra += 2;
            if (stack.stackTagCompound != null && (stack.getItem().isDamageable() || stack.getItem().getShareTag())) {
                extra += CompressedStreamTools.compress(stack.stackTagCompound).length;
            }
            extra += ComponentNetwork.size(stack.getComponentsPatch());
        }
        result.setReturnValue(result.getReturnValue() + extra);
    }

    @Inject(method = "writeItemStack", at = @At("RETURN"), require = 1)
    private static void highway$writeComponents(ItemStack stack, DataOutput out, CallbackInfo ci) throws IOException {
        if (stack != null) ComponentNetwork.write(out, stack.getComponentsPatch());
    }

    @Inject(method = "readItemStack", at = @At("RETURN"), require = 1)
    private static void highway$readComponents(DataInput in, CallbackInfoReturnable<ItemStack> result) throws IOException {
        if (result.getReturnValue() != null) {
            result.getReturnValue().applyComponents(ComponentNetwork.read(in));
        }
    }

    @ModifyExpressionValue(method = "writeItemStack", at = @At(value = "FIELD",
            target = "Lnet/minecraft/ItemStack;itemID:I"))
    private static int highway$writeItem(int slot) {
        return RegistryConnection.ids().outgoingItem(slot);
    }

    // The first constructor argument is already local. Only eggs use an entity slot as subtype.
    @ModifyArg(method = "readItemStack", index = 2, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/ItemStack;<init>(III)V"))
    private static int highway$readSubtype(int item, int count, int subtype) {
        return Item.itemsList[item] instanceof ItemMonsterPlacer
                ? RegistryConnection.ids().entityType(subtype) : subtype;
    }

    @Redirect(method = "writeItemStack", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/ItemStack;getItemSubtype()I"))
    private static int highway$writeSubtype(ItemStack stack) {
        int subtype = stack.getItemSubtype();
        return stack.getItem() instanceof ItemMonsterPlacer
                ? RegistryConnection.ids().outgoingEntityType(subtype) : subtype;
    }
}
