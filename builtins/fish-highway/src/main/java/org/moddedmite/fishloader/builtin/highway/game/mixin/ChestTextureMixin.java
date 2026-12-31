package org.moddedmite.fishloader.builtin.highway.game.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.ResourceLocation;
import net.minecraft.TileEntityChest;
import net.minecraft.TileEntityChestRenderer;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.block.StrongboxBlock;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

import java.util.HashMap;
import java.util.Map;

@Mixin(TileEntityChestRenderer.class)
abstract class ChestTextureMixin {
    @Unique
    private static final Map<Identifier, ResourceLocation> HIGHWAY_CHEST_TEXTURES = new HashMap<>();

    @WrapOperation(method = "renderTileEntityChestAt", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/TileEntityChestRenderer;bindTexture(Lnet/minecraft/ResourceLocation;)V"))
    private void highway$strongboxTexture(TileEntityChestRenderer instance, ResourceLocation originalTexture,
                                          Operation<Void> original, @Local(argsOnly = true) TileEntityChest tile) {
        if (tile.getBlockType() instanceof StrongboxBlock strongbox) {
            var resolved = HIGHWAY_CHEST_TEXTURES.computeIfAbsent(strongbox.chestTexture(),
                    id -> new ResourceLocation(id.getNamespace(), id.getPath(), false));
            original.call(instance, resolved);
            return;
        }
        original.call(instance, originalTexture);
    }
}
