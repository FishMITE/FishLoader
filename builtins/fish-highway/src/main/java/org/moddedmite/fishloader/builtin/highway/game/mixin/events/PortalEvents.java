package org.moddedmite.fishloader.builtin.highway.game.mixin.events;

import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalBooleanRef;
import net.minecraft.world.level.portal.PortalShape;
import net.minecraft.*;
import net.minecraft.core.BlockPos;
import net.neoforged.neoforge.event.level.BlockEvent;
import org.moddedmite.fishloader.builtin.highway.game.Highway;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.*;

import static net.neoforged.neoforge.common.NeoForge.EVENT_BUS;

@Mixin(BlockPortal.class)
public abstract class PortalEvents {
    @Inject(method = "tryToCreatePortal", at = @At(value = "INVOKE", ordinal = 0,
            target = "Lnet/minecraft/World;setBlock(IIIIII)Z"), cancellable = true)
    private void highway$portal(World world, int x, int y, int z, CallbackInfoReturnable<Boolean> ci,
            @Share("validated") LocalBooleanRef validated) {
        if (validated.get()) return;
        validated.set(true);
        // Vanilla has normalized the arguments to the lower corner by this point.
        var corner = new BlockPos(x, y, z);
        var direction = world.getBlockId(x - 1, y, z) == Block.obsidian.blockID ? EnumFace.EAST : EnumFace.SOUTH;
        var shape = new PortalShape(corner, direction, 2, 3);
        if (EVENT_BUS.post(new BlockEvent.PortalSpawnEvent(world, corner,
                Highway.getBlockState(world, x, y, z), shape)).isCanceled()) ci.setReturnValue(false);
    }
}
