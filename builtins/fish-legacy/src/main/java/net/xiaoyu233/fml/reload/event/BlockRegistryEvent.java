package net.xiaoyu233.fml.reload.event;

import net.minecraft.Block;
import net.xiaoyu233.fml.api.block.IBlock;
import org.moddedmite.fishloader.builtin.legacy.game.LegacyRegistryBridge;

/** @deprecated Register new content with {@code Highway.registerBlock(id, factory)} in the common initializer. */
@Deprecated(since = "4.1.1", forRemoval = false)
public class BlockRegistryEvent {
    public void registerBlock(Block block, String resourceLocation) {
        LegacyRegistryBridge.checkTarget(block);
        block.setUnlocalizedName(resourceLocation);
        ((IBlock) block).setBlockTextureName(resourceLocation);
        LegacyRegistryBridge.blockItem(block);
    }

    public void registerBlock(String namespace, String resourceLocation, Block block) {
        registerBlock(namespace, resourceLocation, resourceLocation, block);
    }

    public void registerBlock(String namespace, String resourceLocation, String unlocalizedName, Block block) {
        LegacyRegistryBridge.checkTarget(block);
        ((IBlock) block).setNamespace(namespace);
        block.setUnlocalizedName(unlocalizedName);
        LegacyRegistryBridge.block(block, namespace);
        ((IBlock) block).setBlockTextureName(resourceLocation);
    }

    public void registerBlock(String namespace, Block block) {
        LegacyRegistryBridge.checkTarget(block);
        ((IBlock) block).setNamespace(namespace);
        LegacyRegistryBridge.block(block, namespace);
    }
}
