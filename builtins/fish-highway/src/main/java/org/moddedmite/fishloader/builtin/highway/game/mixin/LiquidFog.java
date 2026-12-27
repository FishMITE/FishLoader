package org.moddedmite.fishloader.builtin.highway.game.mixin;

import net.minecraft.*;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.material.*;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.*;

@Mixin(EntityRenderer.class)
abstract class LiquidFog {

    @Shadow private Minecraft mc;
    @Shadow float fogColorRed;
    @Shadow float fogColorGreen;
    @Shadow float fogColorBlue;

    @com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation(method="updateFogColor", at=@At(value="INVOKE",
            target="Lorg/lwjgl/opengl/GL11;glClearColor(FFFF)V"))
    private void fish$fog(float red,float green,float blue,float alpha,
            com.llamalad7.mixinextras.injector.wrapoperation.Operation<Void> original) {
        if (mc.renderViewEntity!=null && net.neoforged.neoforge.fluids.FluidContact.eye(mc.renderViewEntity) instanceof FlowingFluid fluid) {
            int color=net.neoforged.neoforge.client.extensions.common.IClientFluidExtensions.of(fluid).getFogColor(fluid);
            fogColorRed=((color>>16)&255)/255f;
            fogColorGreen=((color>>8)&255)/255f;
            fogColorBlue=(color&255)/255f;
            red=fogColorRed;
            green=fogColorGreen;
            blue=fogColorBlue;
        }
        original.call(red,green,blue,alpha);
    }
}
