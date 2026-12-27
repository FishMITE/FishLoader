package org.moddedmite.fishloader.builtin.highway.game.mixin;

import net.minecraft.*;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.material.*;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.*;

@Mixin(World.class)
abstract class LiquidConversion {

    @com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation(
            method={"tryConvertLavaToCobblestoneOrObsidian","tryConvertWaterToCobblestone"},
            at=@At(value="INVOKE",target="Lnet/minecraft/World;setBlock(IIIIII)Z"),require=3)
    private boolean fish$convert(World w,int x,int y,int z,int id,int meta,int flags,
            com.llamalad7.mixinextras.injector.wrapoperation.Operation<Boolean> original) {
        var level=(net.minecraft.world.level.WorldBlockStateAccess)w;
        var p=new BlockPos(x,y,z);
        var old=level.getBlockState(p);
        var result=net.minecraft.world.level.block.state.BlockState.of(Block.blocksList[id],meta);
        var event=new net.neoforged.neoforge.event.level.BlockEvent.FluidPlaceBlockEvent(w,p,p,old,result);
        if (net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(event).isCanceled()
                || !level.getBlockState(p).equals(old)) return false;
        return result.equals(event.getNewState()) ? original.call(w,x,y,z,id,meta,flags)
                : level.setBlock(p,event.getNewState(),flags);
    }
}
