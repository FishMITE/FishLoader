package org.moddedmite.fishloader.builtin.highway.game.mixin.events;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.ModelSkeletonHead;
import net.minecraft.ResourceLocation;
import net.minecraft.TileEntitySkullRenderer;
import net.neoforged.neoforge.client.event.EntityRenderersEvent.CreateSkullModels;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(TileEntitySkullRenderer.class)
public abstract class SkullModelEvents {
    // Unknown types share the skeleton branch. Keep vanilla placement, rotation and player skin lookup.
    @ModifyExpressionValue(method = "func_82393_a", at = @At(value = "FIELD",
            target = "Lnet/minecraft/TileEntitySkullRenderer;field_82396_c:Lnet/minecraft/ModelSkeletonHead;"))
    private ModelSkeletonHead highway$model(ModelSkeletonHead original, @Local(argsOnly = true, ordinal = 1) int type) {
        return CreateSkullModels.model(type, original);
    }

    @ModifyExpressionValue(method = "func_82393_a", at = @At(value = "FIELD",
            target = "Lnet/minecraft/TileEntitySkullRenderer;field_110642_c:Lnet/minecraft/ResourceLocation;"))
    private ResourceLocation highway$texture(ResourceLocation original, @Local(argsOnly = true, ordinal = 1) int type) {
        return CreateSkullModels.texture(type, original);
    }
}
