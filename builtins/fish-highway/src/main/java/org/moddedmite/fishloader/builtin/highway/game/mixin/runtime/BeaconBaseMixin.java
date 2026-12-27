package org.moddedmite.fishloader.builtin.highway.game.mixin.runtime;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.Block;
import net.minecraft.TileEntityBeacon;
import net.minecraft.World;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.tags.BlockTags;
import org.moddedmite.fishloader.builtin.highway.game.RegistryBootstrap;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(TileEntityBeacon.class)
public abstract class BeaconBaseMixin {
    @WrapOperation(method = "updateState",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/World;getBlockId(III)I"))
    private int highway$beaconBaseTag(World world, int x, int y, int z, Operation<Integer> original) {
        int id = original.call(world, x, y, z);
        if (id > 0 && RegistryBootstrap.frozen()) {
            var holder = BuiltInRegistries.BLOCK.getHolder(id).orElse(null);
            if (holder != null && holder.is(BlockTags.BEACON_BASE_BLOCKS)) {
                return Block.blockEmerald.blockID;
            }
        }
        return id;
    }
}
