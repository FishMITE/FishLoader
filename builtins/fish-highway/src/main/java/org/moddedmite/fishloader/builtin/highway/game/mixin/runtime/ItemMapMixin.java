package org.moddedmite.fishloader.builtin.highway.game.mixin.runtime;

import net.minecraft.ItemMap;
import net.minecraft.ItemStack;
import net.minecraft.World;
import net.minecraft.WorldSavedData;
import net.minecraft.core.component.DataComponents;
import org.spongepowered.asm.mixin.injection.Redirect;
import net.minecraft.EntityPlayer;
import net.minecraft.Packet;
import org.moddedmite.fishloader.builtin.highway.game.network.MapItemSlot;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import org.spongepowered.asm.mixin.Mixin;
import com.llamalad7.mixinextras.sugar.Local;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;

@Mixin(ItemMap.class)
public abstract class ItemMapMixin {
    // Removing MAP_ID must not expose map_0. Let the native server allocate a fresh map on first use.
    @Redirect(method="getMapData", at=@At(value="INVOKE",
            target="Lnet/minecraft/World;loadItemData(Ljava/lang/Class;Ljava/lang/String;)Lnet/minecraft/WorldSavedData;"))
    private WorldSavedData highway$lookup(World world, Class<?> type, String name, ItemStack stack, World level) {
        return stack.has(DataComponents.MAP_ID) ? world.loadItemData(type, name) : null;
    }

    @Inject(method = "createMapDataPacket", at = @At("RETURN"))
    private void highway$mapItem(ItemStack stack, World world, EntityPlayer player, CallbackInfoReturnable<Packet> result) {
        if (result.getReturnValue() instanceof MapItemSlot packet) packet.highway$mapItem(stack.itemID);
    }

    // Each pixel samples at most width squared columns, regardless of the highest registered ID.
    @ModifyConstant(method = "updateMapData", constant = @Constant(intValue = 256, ordinal = 0))
    private int highway$sampleCapacity(int original, @Local(index = 6) int width) {
        return Math.addExact(1, Math.multiplyExact(2, Math.multiplyExact(width, width)));
    }

    // HighwayPacketFields has already selected the winner from the compact histogram.
    @ModifyConstant(method = "updateMapData", constant = @Constant(intValue = 256, ordinal = 1))
    private int highway$skipDenseScan(int original) { return 0; }
}
