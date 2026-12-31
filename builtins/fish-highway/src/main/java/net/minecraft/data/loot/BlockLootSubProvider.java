package net.minecraft.data.loot;

import java.util.*;
import net.minecraft.Block;
import net.minecraft.Item;
import net.minecraft.advancements.predicates.DataComponentMatchers;
import net.minecraft.advancements.predicates.EnchantmentPredicate;
import net.minecraft.advancements.predicates.ItemPredicate;
import net.minecraft.advancements.predicates.MinMaxBounds;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.storage.loot.LootPool;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.entries.*;
import net.minecraft.world.level.storage.loot.functions.*;
import net.minecraft.world.level.storage.loot.predicates.*;
import net.minecraft.world.level.storage.loot.providers.number.ConstantValue;
import net.minecraft.world.level.storage.loot.providers.number.NumberProvider;

public abstract class BlockLootSubProvider implements LootTableSubProvider {
    protected static final Identifier SILK_TOUCH = Identifier.withDefaultNamespace("silk_touch");
    protected static final Identifier FORTUNE = Identifier.withDefaultNamespace("fortune");

    protected final Set<Identifier> explosionResistant;
    protected final LootTableSubProvider.Context output;
    private final Map<ResourceKey<LootTable>, LootTable.Builder> map = new LinkedHashMap<>();

    protected BlockLootSubProvider(LootTableSubProvider.Context output) {
        this(Set.of(), output);
    }

    protected BlockLootSubProvider(Set<Identifier> explosionResistant, LootTableSubProvider.Context output) {
        this.explosionResistant = Set.copyOf(explosionResistant);
        this.output = Objects.requireNonNull(output);
    }

    protected abstract void generate();

    @Override
    public void run() {
        map.clear();
        generate();
        map.forEach(output::accept);
    }

    protected static ResourceKey<LootTable> blockTableKey(Object block) {
        var id = resolveId(block);
        return ResourceKey.create(Registries.LOOT_TABLE, Identifier.fromNamespaceAndPath(id.getNamespace(), "blocks/" + id.getPath()));
    }

    protected static Identifier resolveId(Object obj) {
        if (obj instanceof Identifier id) return id;
        if (obj instanceof ResourceKey<?> key) return key.identifier();
        if (obj instanceof net.minecraft.core.Holder<?> holder) return holder.unwrapKey().orElseThrow().identifier();
        if (obj instanceof java.util.function.Supplier<?> sup) return resolveId(sup.get());
        return Runtime.idOf(obj);
    }

    private static final class Runtime {
        static Identifier idOf(Object obj) {
            if (obj instanceof Block b) return BuiltInRegistries.BLOCK.getKey(b);
            if (obj instanceof Item i) return BuiltInRegistries.ITEM.getKey(i);
            throw new IllegalArgumentException("Unsupported block/item reference: " + obj);
        }
    }

    protected final void add(Object block, LootTable.Builder table) {
        var key = blockTableKey(block);
        if (map.putIfAbsent(key, table) != null) {
            throw new IllegalArgumentException("Duplicate block loot table " + key);
        }
    }

    protected final LootItemCondition.Builder hasSilkTouch() {
        return MatchTool.toolMatches(ItemPredicate.Builder.item().withComponents(
                DataComponentMatchers.builder()
                        .enchantments(List.of(new EnchantmentPredicate(SILK_TOUCH, MinMaxBounds.Ints.atLeast(1))))
                        .build()));
    }

    protected final LootItemCondition.Builder doesNotHaveSilkTouch() {
        return hasSilkTouch().invert();
    }

    protected <T extends FunctionUserBuilder<T>> T applyExplosionDecay(Object item, FunctionUserBuilder<T> function) {
        return !explosionResistant.contains(resolveId(item))
                ? function.apply(ApplyExplosionDecay.explosionDecay()) : function.unwrap();
    }

    protected <T extends ConditionUserBuilder<T>> T applyExplosionCondition(Object item, ConditionUserBuilder<T> condition) {
        return !explosionResistant.contains(resolveId(item))
                ? condition.when(ExplosionCondition.survivesExplosion()) : condition.unwrap();
    }

    protected LootTable.Builder createSingleItemTable(Object item) {
        return LootTable.lootTable().withPool(applyExplosionCondition(item,
                LootPool.lootPool().setRolls(ConstantValue.exactly(1.0F)).add(LootItem.lootTableItem(item))));
    }

    protected LootTable.Builder createSingleItemTable(Object item, NumberProvider count) {
        return LootTable.lootTable().withPool(LootPool.lootPool().setRolls(ConstantValue.exactly(1.0F))
                .add(applyExplosionDecay(item, LootItem.lootTableItem(item).apply(SetItemCountFunction.setCount(count)))));
    }

    protected LootTable.Builder createSilkTouchDispatchTable(Object block, LootPoolEntryContainer.Builder<?> builder) {
        return LootTable.lootTable().withPool(LootPool.lootPool().setRolls(ConstantValue.exactly(1.0F))
                .add(LootItem.lootTableItem(block).when(hasSilkTouch()).otherwise(builder)));
    }

    protected LootTable.Builder createSilkTouchOnlyTable(Object item) {
        return LootTable.lootTable().withPool(LootPool.lootPool().when(hasSilkTouch())
                .setRolls(ConstantValue.exactly(1.0F)).add(LootItem.lootTableItem(item)));
    }

    protected LootTable.Builder createSingleItemTableWithSilkTouch(Object block, Object other) {
        return createSilkTouchDispatchTable(block, applyExplosionCondition(block, LootItem.lootTableItem(other)));
    }

    protected LootTable.Builder createOreDrop(Object block, Object item) {
        return createSilkTouchDispatchTable(block,
                applyExplosionDecay(block, LootItem.lootTableItem(item).apply(ApplyBonusCount.addOreBonusCount(FORTUNE))));
    }

    protected void dropSelf(Object block) { dropOther(block, block); }
    protected void dropOther(Object block, Object item) { add(block, createSingleItemTable(item)); }
    protected void dropWhenSilkTouch(Object block) { add(block, createSilkTouchOnlyTable(block)); }
}
