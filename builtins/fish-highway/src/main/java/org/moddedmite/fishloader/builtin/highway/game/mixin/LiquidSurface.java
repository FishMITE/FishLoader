package org.moddedmite.fishloader.builtin.highway.game.mixin;

import net.minecraft.*;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.material.*;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.*;

@Mixin(RenderBlocks.class)
abstract class LiquidSurface {

    @Shadow public IBlockAccess blockAccess;

    @com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation(method="renderBlockFluids",
            at=@At(value="INVOKE",target="Lnet/minecraft/RenderBlocks;getFluidHeight(IIILnet/minecraft/Material;)F"))
    private float fish$corner(RenderBlocks renderer,int x,int y,int z,Material material,
            com.llamalad7.mixinextras.injector.wrapoperation.Operation<Float> original,
            @com.llamalad7.mixinextras.sugar.Local(argsOnly=true) Block rendered) {
        if (!(rendered instanceof LiquidBlock self)) return original.call(renderer,x,y,z,material);
        float sum=0;
        int weight=0;
        for (int i=0;i<4;i++) {
            int bx=x-(i&1), bz=z-(i>>1);
            if (blockAccess.getBlock(bx,y,bz)==self) {
                if (y<255 && blockAccess.getBlock(bx,y+1,bz)==self) return 1;
                var state=self.fluid.state(blockAccess.getBlockMetadata(bx,y,bz));
                int factor=state.getAmount()==8 ? 11 : 1;
                sum+=factor*state.getOwnHeight();
                weight+=factor;
            } else if (blockAccess.getBlockId(bx,y,bz)==0) weight++;
        }
        return weight==0 ? 0 : sum/weight;
    }
}
