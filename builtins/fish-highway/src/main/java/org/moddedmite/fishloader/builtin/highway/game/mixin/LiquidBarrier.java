package org.moddedmite.fishloader.builtin.highway.game.mixin;

import net.minecraft.*;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.material.*;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.*;

@Mixin(BlockFlowing.class)
abstract class LiquidBarrier {

    @Inject(method="liquidCanDisplaceBlock", at=@At("HEAD"), cancellable=true)
    private void fish$protect(World w,int x,int y,int z,CallbackInfoReturnable<Boolean> ci) {
        if (w.getBlock(x,y,z) instanceof LiquidBlock) ci.setReturnValue(false);
    }
}
