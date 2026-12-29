package org.moddedmite.fishloader.builtin.highway.game.mixin;

import net.minecraft.*;
import net.minecraft.core.BlockPos;
import org.moddedmite.fishloader.builtin.highway.game.Highway;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.*;

@Mixin(BlockRedstoneWire.class)
abstract class WireConnections {
    @Inject(method="isPowerProviderOrWire", at=@At(value="INVOKE",
            target="Lnet/minecraft/Block;canProvidePower()Z"), cancellable=true)
    private static void highway$wire(IBlockAccess view, int x, int y, int z, int direction,
                                     CallbackInfoReturnable<Boolean> result) {
        result.setReturnValue(Highway.getBlockState(view,x,y,z)
                .canConnectRedstone(view,new BlockPos(x,y,z),direction));
    }
}
