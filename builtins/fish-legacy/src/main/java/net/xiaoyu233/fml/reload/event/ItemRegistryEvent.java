package net.xiaoyu233.fml.reload.event;

import net.minecraft.*;
import net.xiaoyu233.fml.api.block.IBlock;
import net.xiaoyu233.fml.api.item.IItem;
import org.moddedmite.fishloader.builtin.legacy.game.LegacyRegistryBridge;

/** @deprecated Register new content with {@code Highway.registerItem(id, factory)} in the common initializer. */
@Deprecated(since = "4.1.1", forRemoval = false)
public class ItemRegistryEvent {
    public Item register(String namespace, String resourceLocation, String unlocalizedName, Item item, CreativeTabs tab) {
        register(namespace, resourceLocation, unlocalizedName, item);
        item.setCreativeTab(tab);
        return item;
    }

    public Item register(String namespace, String resourceLocation, Item item, CreativeTabs tab) {
        return register(namespace, resourceLocation, resourceLocation, item, tab);
    }

    public Item register(String namespace, Item item, CreativeTabs tab) {
        register(namespace, item);
        item.setCreativeTab(tab);
        return item;
    }

    public Item register(String namespace, String resourceLocation, Item item) {
        return register(namespace, resourceLocation, resourceLocation, item);
    }

    public Item register(String namespace, String resourceLocation, String unlocalizedName, Item item) {
        LegacyRegistryBridge.checkTarget(item);
        setTexture(item, resourceLocation);
        item.setUnlocalizedName(unlocalizedName);
        LegacyRegistryBridge.itemPath(item, resourceLocation);
        return item;
    }

    public Item register(String namespace, Item item) {
        LegacyRegistryBridge.checkTarget(item);
        LegacyRegistryBridge.item(item, namespace);
        return item;
    }

    private static void setTexture(Item item, String location) {
        IItem extension = (IItem) item;
        extension.setItemTextureName(extension.getTexturePrefix() + location);
    }

    public void registerAnvil(String namespace, String resourceLocation, String unlocalizedName, BlockAnvil blockAnvil) {
        prepareBlock(namespace, resourceLocation, unlocalizedName, blockAnvil);
        finishBlockItem(namespace, blockAnvil, new ItemAnvilBlock(blockAnvil).setUnlocalizedName(unlocalizedName));
    }

    public void registerAnvil(String namespace, String resourceLocation, BlockAnvil blockAnvil) {
        registerAnvil(namespace, resourceLocation, resourceLocation, blockAnvil);
    }

    public void registerAnvil(String namespace, BlockAnvil blockAnvil) {
        ensureNamespace(namespace, blockAnvil);
        finishBlockItem(namespace, blockAnvil, new ItemAnvilBlock(blockAnvil));
    }

    public void registerItemBlock(String namespace, String resourceLocation, String unlocalizedName, Block block) {
        prepareBlock(namespace, resourceLocation, unlocalizedName, block);
        finishBlockItem(namespace, block, new ItemBlock(block).setUnlocalizedName(unlocalizedName));
    }

    public void registerItemBlock(String namespace, String resourceLocation, Block block) {
        registerItemBlock(namespace, resourceLocation, resourceLocation, block);
    }

    public void registerItemBlock(String namespace, Block block) {
        ensureNamespace(namespace, block);
        finishBlockItem(namespace, block, new ItemBlock(block));
    }

    public void registerAnvil(BlockAnvil block, String location) {
        registerLegacyBlockItem(block, location, true);
    }

    public void registerAnvil(BlockAnvil block, String location, int itemId) {
        registerLegacyBlockItem(block, location, true);
    }

    public void registerItemBlock(Block block, String location) {
        registerLegacyBlockItem(block, location, false);
    }

    public void registerItemBlock(Block block, String location, int itemId) {
        registerLegacyBlockItem(block, location, false);
    }

    private static Item registerLegacyBlockItem(Block block, String location, boolean anvil) {
        LegacyRegistryBridge.checkTarget(block);
        if (block.blockID < 0 || block.blockID >= Item.itemsList.length || Item.itemsList[block.blockID] != null) {
            throw new IllegalStateException("Block already has an item form in its MITE slot " + block.blockID);
        }
        block.setUnlocalizedName(location);
        ((IBlock) block).setBlockTextureName(location);
        Item item = anvil ? new ItemAnvilBlock((BlockAnvil) block) : new ItemBlock(block);
        item.setUnlocalizedName(location);
        item.setMaxStackSize(block.getItemStackLimit());
        LegacyRegistryBridge.blockPath(block, location);
        return item;
    }

    private static void prepareBlock(String namespace, String location, String name, Block block) {
        LegacyRegistryBridge.checkTarget(block);
        block.setUnlocalizedName(name);
        LegacyRegistryBridge.blockPath(block, location);
        ((IBlock) block).setBlockTextureName(location);
    }

    private static void ensureNamespace(String namespace, Block block) {
        LegacyRegistryBridge.checkTarget(block);
        LegacyRegistryBridge.block(block, namespace);
    }

    private static void finishBlockItem(String namespace, Block block, Item item) {
        item.setMaxStackSize(block.getItemStackLimit());
        LegacyRegistryBridge.blockItem(block);
    }
}
