package net.minecraft.world.level.storage.loot.entries;

import com.mojang.datafixers.util.Either;
import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.*;
import java.util.function.Consumer;
import net.minecraft.ItemStack;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.storage.loot.*;
import net.minecraft.world.level.storage.loot.functions.LootItemFunction;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;

/** Full 26.4 NestedLootTable supporting both ResourceKey<LootTable> reference and inline LootTable. */
public final class NestedLootTable extends LootPoolSingletonContainer {
    private static final Codec<Either<ResourceKey<LootTable>, LootTable>> VALUE_CODEC = Codec.either(
            ResourceKey.codec(Registries.LOOT_TABLE),
            LootTable.DIRECT_CODEC
    );

    public static final MapCodec<NestedLootTable> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
            VALUE_CODEC.fieldOf("value").forGetter(e -> e.contents)
    ).and(singletonFields(i)).apply(i, NestedLootTable::new));

    private final Either<ResourceKey<LootTable>, LootTable> contents;

    private NestedLootTable(Either<ResourceKey<LootTable>, LootTable> contents, int weight, int quality,
                            List<LootItemCondition> conditions, List<LootItemFunction> functions) {
        super(weight, quality, conditions, functions);
        this.contents = contents;
    }

    public Either<ResourceKey<LootTable>, LootTable> contents() { return contents; }

    @Override
    public void createItemStack(Consumer<ItemStack> output, LootContext context) {
        var table = contents.map(k -> context.lookupLootTable(k).orElse(LootTable.EMPTY), t -> t);
        if (table != null && table != LootTable.EMPTY) {
            table.getRandomItemsRaw(context, output);
        }
    }

    @Override
    public void validate(ValidationContext context) {
        super.validate(context);
        if (context.depth() >= 32) {
            context.reportProblem("Loot table nesting exceeds maximum depth 32");
            return;
        }
        contents.ifLeft(key -> {
            if (context.hasVisitedElement(key)) {
                context.reportProblem("Table " + key.identifier() + " is recursively called");
            } else {
                var target = context.lookupTable(key);
                target.ifPresent(table -> table.validate(context.enterElement("->{" + key.identifier() + "}", key)));
            }
        }).ifRight(inline -> inline.validate(context.forChild(".inline")));
    }

    @Override public LootPoolEntryType getType() { return LootRegistries.LOOT_TABLE; }

    public static LootPoolSingletonContainer.Builder<?> lootTableReference(ResourceKey<LootTable> table) {
        return simpleBuilder((w, q, c, f) -> new NestedLootTable(Either.left(table), w, q, c, f));
    }

    public static LootPoolSingletonContainer.Builder<?> inlineLootTable(LootTable table) {
        return simpleBuilder((w, q, c, f) -> new NestedLootTable(Either.right(table), w, q, c, f));
    }
}
