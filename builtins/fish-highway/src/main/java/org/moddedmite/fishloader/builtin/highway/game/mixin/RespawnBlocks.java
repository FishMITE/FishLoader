package org.moddedmite.fishloader.builtin.highway.game.mixin;

import net.minecraft.*;
import net.minecraft.core.BlockPos;
import org.moddedmite.fishloader.builtin.highway.game.Highway;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.*;

@Mixin(EntityPlayer.class)
abstract class RespawnBlocks {
    @Inject(method="verifyRespawnCoordinates", at=@At(value="INVOKE",
            target="Lnet/minecraft/World;getBlockId(III)I", ordinal=0), cancellable=true)
    private static void highway$respawn(World world, ChunkCoordinates origin, boolean forced,
                                        CallbackInfoReturnable<ChunkCoordinates> result) {
        var pos = new BlockPos(origin.posX,origin.posY,origin.posZ);
        var target = Highway.getBlockState(world,origin.posX,origin.posY,origin.posZ)
                .getRespawnPosition(world,pos,forced);
        if (target != null && world.isWithinBlockBounds(target.posX,target.posY,target.posZ))
            result.setReturnValue(target);
    }
}
