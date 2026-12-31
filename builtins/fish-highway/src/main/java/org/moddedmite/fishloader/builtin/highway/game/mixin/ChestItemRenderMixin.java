package org.moddedmite.fishloader.builtin.highway.game.mixin;

import net.minecraft.Block;
import net.minecraft.BlockChest;
import net.minecraft.BlockStrongbox;
import net.minecraft.ChestItemRenderHelper;
import net.minecraft.TileEntityChest;
import net.minecraft.TileEntityRenderer;
import net.minecraft.TileEntityStrongbox;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.IdentityHashMap;
import java.util.Map;

@Mixin(ChestItemRenderHelper.class)
abstract class ChestItemRenderMixin {
    @Unique
    private final Map<Block, TileEntityChest> highway$dummies = new IdentityHashMap<>();

    @Inject(method = "renderChest", at = @At("HEAD"), cancellable = true)
    private void highway$customChestItem(Block block, int metadata, float light, CallbackInfo ci) {
        if (block instanceof BlockChest chest && !highway$isVanillaChest(block)) {
            var dummy = highway$dummies.computeIfAbsent(block, b -> b instanceof BlockStrongbox
                    ? new TileEntityStrongbox(chest.chest_type, b)
                    : new TileEntityChest(chest.chest_type, b));
            TileEntityRenderer.instance.renderTileEntityAt(dummy, 0.0D, 0.0D, 0.0D, 0.0F);
            ci.cancel();
        }
    }

    @Unique
    private static boolean highway$isVanillaChest(Block block) {
        return block == Block.chest
                || block == Block.chestTrapped
                || block == Block.chestCopper
                || block == Block.chestSilver
                || block == Block.chestGold
                || block == Block.chestIron
                || block == Block.chestMithril
                || block == Block.chestAdamantium
                || block == Block.chestAncientMetal;
    }
}
