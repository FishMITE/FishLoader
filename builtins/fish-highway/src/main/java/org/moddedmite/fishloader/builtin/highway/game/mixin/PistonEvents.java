package org.moddedmite.fishloader.builtin.highway.game.mixin;

import net.minecraft.*;
import net.minecraft.core.BlockPos;
import net.neoforged.neoforge.event.level.PistonEvent;
import org.moddedmite.fishloader.builtin.highway.game.Highway;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.*;
import static net.neoforged.neoforge.common.NeoForge.EVENT_BUS;

@Mixin(BlockPistonBase.class)
public abstract class PistonEvents {
    @Inject(method="onBlockEventReceived", at=@At("HEAD"), cancellable=true)
    private void fish$before(World world, int x, int y, int z, int action, int facing, CallbackInfoReturnable<Boolean> ci) {
        if (world.isRemote || (action != 0 && action != 1)) return;
        var state = Highway.getBlockState(world,x,y,z);
        if (!EVENT_BUS.post(new PistonEvent.Pre(world,new BlockPos(x,y,z),state,facing,action==0)).isCanceled()) return;
        // updatePistonState clears the extended bit before scheduling a retraction.
        if (action==1) world.setBlockMetadataWithNotify(x,y,z,facing | 8,2);
        ci.setReturnValue(false);
    }

    @Inject(method="onBlockEventReceived", at=@At("RETURN"))
    private void fish$after(World world, int x, int y, int z, int action, int facing, CallbackInfoReturnable<Boolean> ci) {
        if (!world.isRemote && ci.getReturnValueZ() && (action==0 || action==1))
            EVENT_BUS.post(new PistonEvent.Post(world,new BlockPos(x,y,z),
                    Highway.getBlockState(world,x,y,z),facing,action==0));
    }
}
