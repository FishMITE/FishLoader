package net.xiaoyu233.fml.reload.event;

import net.minecraft.Block;
import net.xiaoyu233.fml.api.block.IBlock;
import org.moddedmite.fishloader.builtin.legacy.game.LegacyRegistryBridge;

/** @deprecated Register new content with {@code Highway.registerBlock(id, factory)} in the common initializer. */
@Deprecated(since = "4.1.1", forRemoval = false)
public class BlockRegistryEvent {
    public void registerBlock(Block block, String resourceLocation) {
        LegacyRegistryBridge.checkTarget(block);
        LegacyRegistryBridge.blockPath(block, resourceLocation);
        block.setUnlocalizedName(resourceLocation);
        ((IBlock) block).setBlockTextureName(resourceLocation);
    }

    public void registerBlock(String namespace, String resourceLocation, Block block) {
        registerBlock(namespace, resourceLocation, resourceLocation, block);
    }

    public void registerBlock(String namespace, String resourceLocation, String unlocalizedName, Block block) {
        LegacyRegistryBridge.checkTarget(block);
        block.setUnlocalizedName(unlocalizedName);
        LegacyRegistryBridge.blockPath(block, resourceLocation);
        ((IBlock) block).setBlockTextureName(resourceLocation);
    }

    public void registerBlock(String namespace, Block block) {
        LegacyRegistryBridge.checkTarget(block);
        LegacyRegistryBridge.block(block, namespace);
    }
}
