package net.minecraft.world.level.storage.loot.entries;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.*;
import java.util.function.Consumer;
import net.minecraft.Item;
import net.minecraft.ItemStack;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.LootRegistries;
import net.minecraft.world.level.storage.loot.functions.LootItemFunction;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;

public final class TagEntry extends LootPoolSingletonContainer {
    public static final MapCodec<TagEntry> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
            TagKey.codec(Registries.ITEM).fieldOf("name").forGetter(e -> e.tag),
            Codec.BOOL.fieldOf("expand").forGetter(e -> e.expand)
    ).and(singletonFields(i)).apply(i, TagEntry::new));

    private final TagKey<Item> tag;
    private final boolean expand;

    private TagEntry(TagKey<Item> tag, boolean expand, int weight, int quality,
                     List<LootItemCondition> conditions, List<LootItemFunction> functions) {
        super(weight, quality, conditions, functions);
        this.tag = tag;
        this.expand = expand;
    }

    public TagKey<Item> tag() { return tag; }

    @Override
    public void createItemStack(Consumer<ItemStack> output, LootContext context) {
        BuiltInRegistries.ITEM.getTag(tag).ifPresent(set -> {
            for (var holder : set) output.accept(new ItemStack(holder.value()));
        });
    }

    @Override
    public boolean expand(LootContext context, Consumer<LootPoolEntry> output) {
        if (!expand) return super.expand(context, output);
        if (!canRun(context)) return false;
        var tagOpt = BuiltInRegistries.ITEM.getTag(tag);
        if (tagOpt.isEmpty()) return false;
        for (var holder : tagOpt.get()) {
            output.accept(new EntryBase() {
                @Override
                public void createItemStack(Consumer<ItemStack> itemOut, LootContext ctx) {
                    decorateOutput(itemOut, ctx).accept(new ItemStack(holder.value()));
                }
            });
        }
        return true;
    }

    @Override public LootPoolEntryType getType() { return LootRegistries.TAG; }

    public static LootPoolSingletonContainer.Builder<?> tagContents(TagKey<Item> tag) {
        return simpleBuilder((w, q, c, f) -> new TagEntry(tag, false, w, q, c, f));
    }

    public static LootPoolSingletonContainer.Builder<?> expandTag(TagKey<Item> tag) {
        return simpleBuilder((w, q, c, f) -> new TagEntry(tag, true, w, q, c, f));
    }
}
