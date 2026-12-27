package org.moddedmite.fishloader.builtin.highway.game.mixin;

import net.minecraft.*;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.material.*;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.*;

@Mixin(targets="net.minecraft.DispenserBehaviorEmptyBucket")
abstract class LiquidDispense {

    @Inject(method="dispenseStack", at=@At("HEAD"), cancellable=true)
    private void fish$bucket(IBlockSource src,ItemStack stack,CallbackInfoReturnable<ItemStack> ci) {
        var result=net.neoforged.neoforge.transfer.fluid.FluidDispenser.attempt(src,stack);
        if (result!=null) ci.setReturnValue(result);
    }
}
