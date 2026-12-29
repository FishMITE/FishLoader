package net.minecraft.world.level.storage.loot.entries;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.*;
import java.util.function.Consumer;
import net.minecraft.Block;
import net.minecraft.Item;
import net.minecraft.ItemStack;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.LootRegistries;
import net.minecraft.world.level.storage.loot.functions.LootItemFunction;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;

public final class LootItem extends LootPoolSingletonContainer {
    public static final MapCodec<LootItem> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
            Identifier.CODEC.fieldOf("name").forGetter(e -> e.item)
    ).and(singletonFields(i)).apply(i, LootItem::new));

    private final Identifier item;

    private LootItem(Identifier item, int weight, int quality,
                     List<LootItemCondition> conditions, List<LootItemFunction> functions) {
        super(weight, quality, conditions, functions);
        this.item = item;
    }

    public Identifier itemId() { return item; }

    @Override
    public void createItemStack(Consumer<ItemStack> output, LootContext context) {
        output.accept(new ItemStack(BuiltInRegistries.ITEM.getValueOrThrow(item)));
    }

    @Override public LootPoolEntryType getType() { return LootRegistries.ITEM; }

    public static LootPoolSingletonContainer.Builder<?> lootTableItem(Object item) {
        Identifier id = resolveId(item);
        return simpleBuilder((w, q, c, f) -> new LootItem(id, w, q, c, f));
    }

    private static Identifier resolveId(Object item) {
        if (item instanceof Identifier id) return id;
        if (item instanceof net.minecraft.resources.ResourceKey<?> key) return key.identifier();
        if (item instanceof net.minecraft.core.Holder<?> holder) return holder.unwrapKey().orElseThrow().identifier();
        if (item instanceof java.util.function.Supplier<?> sup) return resolveId(sup.get());
        return Runtime.idOf(item);
    }

    private static final class Runtime {
        static Identifier idOf(Object obj) {
            if (obj instanceof Item i) return BuiltInRegistries.ITEM.getKey(i);
            if (obj instanceof Block b) return BuiltInRegistries.ITEM.getKey(Item.itemsList[b.blockID]);
            throw new IllegalArgumentException("Unsupported loot item reference: " + obj);
        }
    }
}
