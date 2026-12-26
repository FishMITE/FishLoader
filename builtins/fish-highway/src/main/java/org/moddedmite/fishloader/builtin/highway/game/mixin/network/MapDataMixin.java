package org.moddedmite.fishloader.builtin.highway.game.mixin.network;

import net.minecraft.Packet131MapData;
import org.moddedmite.fishloader.builtin.highway.game.network.MapItemSlot;
import org.moddedmite.fishloader.builtin.highway.game.network.RegistryConnection;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import org.spongepowered.asm.mixin.injection.Redirect;

import java.io.DataInput;
import java.io.DataOutput;
import java.io.IOException;

@Mixin(Packet131MapData.class)
public abstract class MapDataMixin implements MapItemSlot {
    @Shadow public short itemID;
    @Unique private int highway$extended = -1;

    @Override public int highway$mapItem() {
        return itemID == Short.MIN_VALUE && highway$extended > Short.MAX_VALUE ? highway$extended : itemID;
    }

    @Override public void highway$mapItem(int slot) {
        if (slot < Short.MIN_VALUE) throw new IllegalArgumentException("Invalid map item " + slot);
        highway$extended = slot;
        itemID = slot > Short.MAX_VALUE ? Short.MIN_VALUE : (short) slot;
    }

    // Only the first short identifies an item. The second is the map save index.
    @Redirect(method = "readPacketData", at = @At(value = "INVOKE", ordinal = 0,
            target = "Ljava/io/DataInput;readShort()S"))
    private short highway$readItem(DataInput input) throws IOException {
        int wire = input.readInt();
        if (wire < Short.MIN_VALUE) throw new IOException("Invalid map item " + wire);
        highway$mapItem(wire < 0 ? wire : RegistryConnection.ids().item(wire));
        return itemID;
    }

    @Redirect(method = "writePacketData", at = @At(value = "INVOKE", ordinal = 0,
            target = "Ljava/io/DataOutput;writeShort(I)V"))
    private void highway$writeItem(DataOutput output, int ignored) throws IOException {
        int slot = highway$mapItem();
        output.writeInt(slot < 0 ? slot : RegistryConnection.ids().outgoingItem(slot));
    }

    // Four bytes for the item, two for the map index and two for the payload length.
    @ModifyConstant(method = "getPacketSize", constant = @Constant(intValue = 4), require = 1)
    private int highway$header(int original) { return 8; }
}
