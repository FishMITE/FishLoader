package net.minecraft.world.item;

import net.minecraft.CreativeTabs;
import net.minecraft.ItemStack;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;

public final class CreativeModeTabs {
    private CreativeModeTabs() {}

    private static ResourceKey<CreativeModeTab> key(String path) {
        return ResourceKey.create(Registries.CREATIVE_MODE_TAB, Identifier.withDefaultNamespace(path));
    }

    public static final ResourceKey<CreativeModeTab> BUILDING_BLOCKS = key("building_blocks");
    public static final ResourceKey<CreativeModeTab> DECORATIONS = key("decorations");
    public static final ResourceKey<CreativeModeTab> REDSTONE_BLOCKS = key("redstone_blocks");
    public static final ResourceKey<CreativeModeTab> TRANSPORTATION = key("transportation");
    public static final ResourceKey<CreativeModeTab> MISC = key("misc");
    public static final ResourceKey<CreativeModeTab> SEARCH = key("search");
    public static final ResourceKey<CreativeModeTab> FOOD_AND_DRINKS = key("food_and_drinks");
    public static final ResourceKey<CreativeModeTab> TOOLS_AND_UTILITIES = key("tools_and_utilities");
    public static final ResourceKey<CreativeModeTab> COMBAT = key("combat");
    public static final ResourceKey<CreativeModeTab> BREWING = key("brewing");
    public static final ResourceKey<CreativeModeTab> INGREDIENTS = key("ingredients");
    public static final ResourceKey<CreativeModeTab> INVENTORY = key("inventory");

    public static void bootstrap(Registry<CreativeModeTab> registry) {
        bind(registry, BUILDING_BLOCKS, CreativeTabs.tabBlock);
        bind(registry, DECORATIONS, CreativeTabs.tabDecorations);
        bind(registry, REDSTONE_BLOCKS, CreativeTabs.tabRedstone);
        bind(registry, TRANSPORTATION, CreativeTabs.tabTransport);
        bind(registry, MISC, CreativeTabs.tabMisc);
        bind(registry, SEARCH, CreativeTabs.tabAllSearch);
        bind(registry, FOOD_AND_DRINKS, CreativeTabs.tabFood);
        bind(registry, TOOLS_AND_UTILITIES, CreativeTabs.tabTools);
        bind(registry, COMBAT, CreativeTabs.tabCombat);
        bind(registry, BREWING, CreativeTabs.tabBrewing);
        bind(registry, INGREDIENTS, CreativeTabs.tabMaterials);
        bind(registry, INVENTORY, CreativeTabs.tabInventory);
    }

    private static void bind(Registry<CreativeModeTab> registry, ResourceKey<CreativeModeTab> key, CreativeTabs tab) {
        if (registry.size() != tab.getTabIndex()) throw new IllegalStateException("Unexpected creative tab slot " + key);
        Registry.register(registry, key, CreativeModeTab.builder().title(tab.getTranslatedTabLabel())
                .icon(() -> new ItemStack(tab.getTabIconItem())).build());
    }
}
