package org.moddedmite.fishloader.builtin.highway.game.mixin;

import net.minecraft.*;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.material.*;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.*;

@Mixin(ItemRenderer.class)
abstract class LiquidOverlay {

    @com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation(method="renderOverlays",
            at=@At(value="INVOKE",target="Lnet/minecraft/EntityClientPlayerMP;isInsideOfMaterial(Lnet/minecraft/Material;)Z"))
    private boolean fish$overlay(EntityClientPlayerMP player, Material material,
            com.llamalad7.mixinextras.injector.wrapoperation.Operation<Boolean> original) {
        if (net.neoforged.neoforge.fluids.FluidContact.eye(player) instanceof FlowingFluid fluid)
            return net.neoforged.neoforge.client.extensions.common.IClientFluidExtensions.of(fluid).renderOverlay();
        return original.call(player,material);
    }

    @Inject(method = "renderWarpedTextureOverlay", at = @At("HEAD"), cancellable = true)
    private void highway$overlay(float tick, CallbackInfo ci) {
        var mc = Minecraft.getMinecraft();
        if (net.neoforged.neoforge.fluids.FluidContact.eye(mc.thePlayer) instanceof FlowingFluid fluid
                && net.neoforged.neoforge.client.extensions.common.IClientFluidExtensions.of(fluid)
                        .extractOverlay(mc, mc.thePlayer, tick)) ci.cancel();
    }

    @ModifyArg(method = "renderWarpedTextureOverlay", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/TextureManager;bindTexture(Lnet/minecraft/ResourceLocation;)V"))
    private ResourceLocation highway$texture(ResourceLocation original) {
        var mc = Minecraft.getMinecraft();
        return net.neoforged.neoforge.fluids.FluidContact.eye(mc.thePlayer) instanceof FlowingFluid fluid
                ? net.neoforged.neoforge.client.extensions.common.IClientFluidExtensions.of(fluid)
                        .getRenderOverlayTexture(mc, original) : original;
    }
}
