package org.moddedmite.fishloader.builtin.highway.game.mixin;

import net.minecraft.*;
import net.neoforged.neoforge.client.extensions.common.IClientFluidExtensions;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.material.*;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.*;

@Mixin(BlockFluid.class)
abstract class LiquidRender {
    @Inject(method="shouldSideBeRendered",at=@At("HEAD"),cancellable=true)
    private void fish$border(IBlockAccess w,int x,int y,int z,int face,CallbackInfoReturnable<Boolean> ci) {
        if ((Object)this instanceof LiquidBlock self) {
            var neighbor=FluidState.read(w,new BlockPos(x,y,z));
            if (neighbor.getType() instanceof FlowingFluid) ci.setReturnValue(!neighbor.is(self.fluid));
        }
    }

    @Inject(method="getFlowDirection", at=@At("HEAD"), cancellable=true)
    private static void fish$angle(IBlockAccess w,int x,int y,int z, Material m, CallbackInfoReturnable<Double> ci) {
        if (!(w.getBlock(x,y,z) instanceof LiquidBlock)) return;
        var p=new BlockPos(x,y,z);
        var v=FluidState.read(w,p).getFlow(w,p);
        ci.setReturnValue(v.x()==0 && v.z()==0 ? -1000d : Math.atan2(v.z(),v.x())-Math.PI/2);
    }
    @Inject(method="colorMultiplier", at=@At("HEAD"), cancellable=true)
    private void fish$tint(IBlockAccess w,int x,int y,int z,CallbackInfoReturnable<Integer> ci) {
        if ((Object)this instanceof LiquidBlock b) ci.setReturnValue(IClientFluidExtensions.of(b.fluid).getTintColor(b.fluid));
    }
    @Inject(method="getRenderBlockPass", at=@At("HEAD"), cancellable=true)
    private void fish$pass(CallbackInfoReturnable<Integer> ci) {
        if ((Object)this instanceof LiquidBlock) ci.setReturnValue(1);
    }
    @Shadow private Icon[] theIcon;
    @Inject(method="registerIcons", at=@At("HEAD"), cancellable=true)
    private void fish$icons(IconRegister atlas,CallbackInfo ci) {
        if ((Object)this instanceof LiquidBlock b) {
            var ext=IClientFluidExtensions.of(b.fluid);
            theIcon=new Icon[]{atlas.registerIcon(ext.getStillTexture(b.fluid)),atlas.registerIcon(ext.getFlowingTexture(b.fluid))};
            ci.cancel();
        }
    }
}
