package org.moddedmite.fishloader.builtin.highway.game.mixin.network;

import java.io.DataInput;
import java.io.DataOutput;
import java.io.IOException;
import net.minecraft.Item;
import net.minecraft.ItemMonsterPlacer;
import net.minecraft.ItemStack;
import net.minecraft.Packet;
import net.minecraft.core.component.MiteDataComponents;
import org.moddedmite.fishloader.builtin.highway.game.network.ComponentNetwork;
import org.moddedmite.fishloader.builtin.highway.game.network.RegistryConnection;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Packet.class)
public abstract class NetworkItemMixin {
    // Protocol 13. Never infer the width of damage from a prototype on the receiving end.
    @Inject(method = "getPacketSizeOfItemStack", at = @At("HEAD"), cancellable = true, require = 1)
    private static void highway$size(ItemStack stack, CallbackInfoReturnable<Integer> result) {
        result.setReturnValue(stack == null ? 4 : 9 + ComponentNetwork.size(
                stack.getComponentsPatch().without(MiteDataComponents.SUBTYPE)));
    }

    @Inject(method = "writeItemStack", at = @At("HEAD"), cancellable = true, require = 1)
    private static void highway$write(ItemStack stack, DataOutput out, CallbackInfo ci) throws IOException {
        ci.cancel();
        if (stack == null) {
            out.writeInt(-1);
            return;
        }
        var ids = RegistryConnection.ids();
        out.writeInt(ids.outgoingItem(stack.itemID));
        out.writeByte(stack.stackSize);
        int subtype = stack.getItemSubtype();
        out.writeInt(stack.getItem() instanceof ItemMonsterPlacer ? ids.outgoingEntityType(subtype) : subtype);
        ComponentNetwork.write(out, stack.getComponentsPatch().without(MiteDataComponents.SUBTYPE));
    }

    @Inject(method = "readItemStack", at = @At("HEAD"), cancellable = true, require = 1)
    private static void highway$read(DataInput in, CallbackInfoReturnable<ItemStack> result) throws IOException {
        int slot = in.readInt();
        if (slot == -1) {
            result.setReturnValue(null);
            return;
        }
        var ids = RegistryConnection.ids();
        int local = ids.item(slot);
        if (local < 0 || local >= Item.itemsList.length || Item.itemsList[local] == null)
            throw new IOException("Unknown network item " + slot);
        int count = in.readByte();
        int subtype = in.readInt();
        if (Item.itemsList[local] instanceof ItemMonsterPlacer) subtype = ids.entityType(subtype);
        if (subtype < 0 || subtype > Short.MAX_VALUE) throw new IOException("Invalid subtype " + subtype);
        var patch = ComponentNetwork.read(in);
        if (patch.get(MiteDataComponents.SUBTYPE) != null) throw new IOException("Duplicate subtype");
        var stack = new ItemStack(local, count, subtype);
        try {
            stack.applyComponents(patch);
        } catch (IllegalArgumentException ex) {
            throw new IOException("Invalid item components", ex);
        }
        result.setReturnValue(stack);
    }
}
