package org.moddedmite.fishloader.builtin.highway.game.mixin;

import net.minecraft.*;
import org.moddedmite.fishloader.builtin.highway.game.client.model.*;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.*;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;

@Mixin(WorldRenderer.class)
abstract class TerrainBuild {
    @WrapMethod(method="updateRenderer")
    private void highway$build(Operation<Void> original) {
        TerrainFaces.compile((WorldRenderer)(Object)this,()->original.call());
    }

    @Inject(method="updateRenderer",at=@At(value="INVOKE",target="Lnet/minecraft/Tessellator;startDrawingQuads()V"))
    private void highway$pass(CallbackInfo ci,@com.llamalad7.mixinextras.sugar.Local(index=13) int pass) {
        TerrainFaces.pass(pass);
    }

    @Inject(method={"setDontDraw","stopRendering"},at=@At("HEAD"))
    private void highway$discard(CallbackInfo ci) {
        TerrainFaces.discard((WorldRenderer)(Object)this);
    }
}
