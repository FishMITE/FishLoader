package org.moddedmite.fishloader.builtin.highway.game.mixin;

import net.minecraft.*;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.material.*;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.*;

@Mixin(Entity.class)
abstract class LiquidContact {

    @Inject(method="onEntityUpdate",at=@At("RETURN"))
    private void fish$contact(CallbackInfo ci) {
        net.neoforged.neoforge.fluids.FluidContact.apply((Entity)(Object)this);
    }
}
