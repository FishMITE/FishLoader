package net.neoforged.neoforge.registries;

import java.util.HashMap;
import java.util.Map;
import net.minecraft.Block;
import net.minecraft.Item;
import net.minecraft.ItemBlock;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import org.moddedmite.fishloader.builtin.highway.game.item.NativeItemDefaults;
import net.minecraft.resources.ResourceKey;
import net.neoforged.neoforge.registries.callback.AddCallback;

public final class NeoForgeRegistryCallbacks {
    private NeoForgeRegistryCallbacks() {}

    public static final class ItemCallbacks implements AddCallback<Item> {
        public static final ItemCallbacks INSTANCE = new ItemCallbacks();
        static final Map<Block, Item> BLOCK_TO_ITEM_MAP = new HashMap<>();

        private ItemCallbacks() {}

        @Override
        public void onAdd(Registry<Item> registry, int id, ResourceKey<Item> key, Item item) {
            if (item instanceof ItemBlock blockItem) blockItem.registerBlocks(BLOCK_TO_ITEM_MAP, item);
            // Native R196 constructors only acquire a key on registration. Their field-derived
            // defaults fill gaps left by the declarations registered in Item(Properties).
            BuiltInRegistries.DATA_COMPONENT_INITIALIZERS.add(key, (builder, context, itemKey) -> {
                var nativeDefaults = NativeItemDefaults.nativeValues(item);
                if (nativeDefaults.isEmpty()) nativeDefaults = DataComponents.defaults(item, DataComponentMap.EMPTY);
                for (var entry : nativeDefaults) {
                    if (builder.get(entry.type()) == null) builder.set(entry);
                }
            });
        }
    }
}
