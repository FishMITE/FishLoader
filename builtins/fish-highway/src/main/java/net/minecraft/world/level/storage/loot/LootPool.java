package net.minecraft.world.level.storage.loot;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.*;
import java.util.function.BiFunction;
import java.util.function.Consumer;
import java.util.function.Predicate;
import net.minecraft.ItemStack;
import net.minecraft.world.level.storage.loot.entries.LootPoolEntries;
import net.minecraft.world.level.storage.loot.entries.LootPoolEntry;
import net.minecraft.world.level.storage.loot.entries.LootPoolEntryContainer;
import net.minecraft.world.level.storage.loot.functions.FunctionUserBuilder;
import net.minecraft.world.level.storage.loot.functions.LootItemFunction;
import net.minecraft.world.level.storage.loot.functions.LootItemFunctions;
import net.minecraft.world.level.storage.loot.predicates.ConditionUserBuilder;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;
import net.minecraft.world.level.storage.loot.predicates.LootItemConditions;
import net.minecraft.world.level.storage.loot.providers.number.ConstantValue;
import net.minecraft.world.level.storage.loot.providers.number.NumberProvider;
import net.minecraft.world.level.storage.loot.providers.number.NumberProviders;

/** Full NeoForge 26.4 LootPool with optional name, bonus_rolls, pool-level conditions and functions. */
public final class LootPool {
    public static final Codec<LootPool> CODEC = RecordCodecBuilder.create(i -> i.group(
            LootPoolEntries.CODEC.listOf().fieldOf("entries").forGetter(p -> p.entries),
            LootItemCondition.DIRECT_CODEC.listOf().optionalFieldOf("conditions", List.of()).forGetter(p -> p.conditions),
            LootItemFunctions.ROOT_CODEC.listOf().optionalFieldOf("functions", List.of()).forGetter(p -> p.functions),
            NumberProviders.CODEC.fieldOf("rolls").forGetter(p -> p.rolls),
            NumberProviders.CODEC.optionalFieldOf("bonus_rolls", ConstantValue.exactly(0.0F)).forGetter(p -> p.bonusRolls),
            Codec.STRING.optionalFieldOf("name").forGetter(p -> Optional.ofNullable(p.name))
    ).apply(i, LootPool::new));

    private final List<LootPoolEntryContainer> entries;
    private final List<LootItemCondition> conditions;
    private final Predicate<LootContext> compositeCondition;
    private final List<LootItemFunction> functions;
    private final BiFunction<ItemStack, LootContext, ItemStack> compositeFunction;
    private NumberProvider rolls;
    private NumberProvider bonusRolls;
    private final String name;
    private boolean isFrozen;

    LootPool(List<LootPoolEntryContainer> entries, List<LootItemCondition> conditions,
             List<LootItemFunction> functions, NumberProvider rolls, NumberProvider bonusRolls,
             Optional<String> name) {
        this.entries = List.copyOf(entries);
        this.conditions = List.copyOf(conditions);
        this.compositeCondition = LootItemConditions.andConditions(this.conditions);
        this.functions = List.copyOf(functions);
        this.compositeFunction = LootItemFunctions.compose(this.functions);
        this.rolls = rolls;
        this.bonusRolls = bonusRolls;
        this.name = name.orElse(null);
    }

    public String getName() { return name; }
    public NumberProvider getRolls() { return rolls; }
    public void setRolls(NumberProvider value) { checkFrozen(); rolls = Objects.requireNonNull(value); }
    public NumberProvider getBonusRolls() { return bonusRolls; }
    public void setBonusRolls(NumberProvider value) { checkFrozen(); bonusRolls = Objects.requireNonNull(value); }
    public List<LootPoolEntryContainer> getEntries() { return entries; }
    public List<LootItemCondition> getConditions() { return conditions; }
    public List<LootItemFunction> getFunctions() { return functions; }
    public void freeze() { isFrozen = true; }
    public boolean isFrozen() { return isFrozen; }
    private void checkFrozen() { if (isFrozen) throw new IllegalStateException("LootPool is frozen"); }

    private void addRandomItem(Consumer<ItemStack> output, LootContext context) {
        var expanded = new ArrayList<LootPoolEntry>();
        int totalWeight = 0;
        float luck = context.getLuck();
        for (var container : entries) {
            container.expand(context, entry -> {
                int w = entry.getWeight(luck);
                if (w > 0) expanded.add(entry);
            });
        }
        for (var entry : expanded) totalWeight += entry.getWeight(luck);
        if (totalWeight == 0 || expanded.isEmpty()) return;
        if (expanded.size() == 1) {
            expanded.getFirst().createItemStack(output, context);
            return;
        }
        int ticket = context.getRandom().nextInt(totalWeight);
        for (var entry : expanded) {
            ticket -= entry.getWeight(luck);
            if (ticket < 0) {
                entry.createItemStack(output, context);
                return;
            }
        }
    }

    public void addRandomItems(Consumer<ItemStack> output, LootContext context) {
        if (!compositeCondition.test(context)) return;
        var wrapped = LootItemFunction.decorate(compositeFunction, output, context);
        int totalRolls = rolls.getInt(context) + (int) Math.floor(bonusRolls.getFloat(context) * context.getLuck());
        for (int i = 0; i < totalRolls; i++) addRandomItem(wrapped, context);
    }

    public void validate(ValidationContext context) {
        for (int i = 0; i < conditions.size(); i++) conditions.get(i).validate(context.forChild(".condition[" + i + "]"));
        for (int i = 0; i < functions.size(); i++) functions.get(i).validate(context.forChild(".functions[" + i + "]"));
        for (int i = 0; i < entries.size(); i++) entries.get(i).validate(context.forChild(".entries[" + i + "]"));
        rolls.validate(context.forChild(".rolls"));
        bonusRolls.validate(context.forChild(".bonusRolls"));
    }

    public static Builder lootPool() { return new Builder(); }

    public static final class Builder implements FunctionUserBuilder<Builder>, ConditionUserBuilder<Builder> {
        private final List<LootPoolEntryContainer> entries = new ArrayList<>();
        private final List<LootItemCondition> conditions = new ArrayList<>();
        private final List<LootItemFunction> functions = new ArrayList<>();
        private NumberProvider rolls = ConstantValue.exactly(1.0F);
        private NumberProvider bonusRolls = ConstantValue.exactly(0.0F);
        private String name;

        public Builder setRolls(NumberProvider rolls) { this.rolls = Objects.requireNonNull(rolls); return this; }
        public Builder setBonusRolls(NumberProvider bonusRolls) { this.bonusRolls = Objects.requireNonNull(bonusRolls); return this; }
        public Builder name(String name) { this.name = name; return this; }
        public Builder add(LootPoolEntryContainer.Builder<?> entry) { entries.add(entry.build()); return this; }
        @Override public Builder when(LootItemCondition.Builder condition) { conditions.add(condition.build()); return this; }
        @Override public Builder apply(LootItemFunction.Builder function) { functions.add(function.build()); return this; }
        @Override public Builder unwrap() { return this; }
        public LootPool build() {
            return new LootPool(entries, conditions, functions, rolls, bonusRolls, Optional.ofNullable(name));
        }
    }
}
