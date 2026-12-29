package org.moddedmite.fishloader.builtin.highway.game.mixin.events;

import net.minecraft.*;
import net.minecraft.core.BlockPos;
import net.neoforged.neoforge.event.level.BlockEvent;
import org.moddedmite.fishloader.builtin.highway.game.Highway;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.*;

import static net.neoforged.neoforge.common.NeoForge.EVENT_BUS;

@Mixin(BlockFarmland.class)
public abstract class FarmlandEvents {
    // Vanilla has accepted the fall. Veto before either the crop or the soil changes.
    @Inject(method = "onFallenUpon", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/World;getBlock(III)Lnet/minecraft/Block;"), cancellable = true)
    private void highway$trample(World world, int x, int y, int z, Entity entity, float distance, CallbackInfo ci) {
        var pos = new BlockPos(x, y, z);
        var state = Highway.getBlockState(world, x, y, z);
        if (!((net.neoforged.neoforge.common.extensions.IEntityExtension)entity).canTrample(state, pos, distance, world)
                || EVENT_BUS.post(new BlockEvent.FarmlandTrampleEvent(world, pos, state, distance, entity)).isCanceled()) ci.cancel();
    }
}
