package org.moddedmite.fishloader.builtin.highway.game.mixin;

import net.minecraft.*;
import net.minecraft.core.BlockPos;
import org.moddedmite.fishloader.builtin.highway.game.client.ClientEnvironment;
import static net.minecraft.world.attribute.EnvironmentAttributes.WATER_FOG_COLOR;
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
            com.llamalad7.mixinextras.injector.wrapoperation.Operation<Void> original, float tick) {
        if (mc.renderViewEntity != null && mc.renderViewEntity.isInsideOfMaterial(Material.water)
                && ClientEnvironment.has(WATER_FOG_COLOR)) {
            var c = ClientEnvironment.value(WATER_FOG_COLOR, tick);
            red = fogColorRed = c.x();
            green = fogColorGreen = c.y();
            blue = fogColorBlue = c.z();
        }
        if (mc.renderViewEntity!=null && net.neoforged.neoforge.fluids.FluidContact.eye(mc.renderViewEntity) instanceof FlowingFluid fluid) {
            var ext = net.neoforged.neoforge.client.extensions.common.IClientFluidExtensions.of(fluid);
            int color = ext.modifyFogColor(fluid, mc.renderViewEntity, tick, ext.getFogColor(fluid));
            fogColorRed=((color>>16)&255)/255f;
            fogColorGreen=((color>>8)&255)/255f;
            fogColorBlue=(color&255)/255f;
            red=fogColorRed;
            green=fogColorGreen;
            blue=fogColorBlue;
        }
        var camera = mc.renderViewEntity;
        if (camera != null && camera.worldObj != null) {
            var pos = new BlockPos((int)Math.floor(camera.posX), (int)Math.floor(camera.posY + camera.getEyeHeight()),
                    (int)Math.floor(camera.posZ));
            var state = org.moddedmite.fishloader.builtin.highway.game.Highway.getBlockState(
                    camera.worldObj,pos.getX(),pos.getY(),pos.getZ());
            if (!state.isAir()) {
                var color = net.neoforged.neoforge.client.extensions.common.IClientBlockExtensions.of(state)
                        .getFogColor(state,camera.worldObj,pos,camera,Vec3.createVectorHelper(red,green,blue),tick);
                red = fogColorRed = (float)color.xCoord;
                green = fogColorGreen = (float)color.yCoord;
                blue = fogColorBlue = (float)color.zCoord;
            }
        }
        var event=net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(
                new net.neoforged.neoforge.client.event.RenderEvent.FogColor(tick,red,green,blue));
        original.call(fogColorRed=event.red,fogColorGreen=event.green,fogColorBlue=event.blue,alpha);
    }

    @Inject(method = "setupFog", at = @At("RETURN"))
    private void highway$fog(int mode, float tick, CallbackInfo ci) {
        var camera = mc.renderViewEntity;
        if (camera != null && net.neoforged.neoforge.fluids.FluidContact.eye(camera) instanceof FlowingFluid fluid)
            net.neoforged.neoforge.client.extensions.common.IClientFluidExtensions.of(fluid)
                    .modifyFogRender(fluid, camera, mode, tick);
    }
}
