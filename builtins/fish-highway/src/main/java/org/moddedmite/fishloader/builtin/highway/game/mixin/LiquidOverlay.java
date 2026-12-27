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
        return original.call(player,material) || net.neoforged.neoforge.fluids.FluidContact.eye(player)
                instanceof FlowingFluid fluid && net.neoforged.neoforge.client.extensions.common.IClientFluidExtensions
                        .of(fluid).renderOverlay();
    }
}
