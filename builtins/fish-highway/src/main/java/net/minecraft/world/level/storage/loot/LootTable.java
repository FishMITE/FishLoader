package net.minecraft.world.level.storage.loot;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import java.util.*;
import net.neoforged.neoforge.common.conditions.ICondition;
import java.util.function.BiFunction;
import java.util.function.Consumer;
import net.minecraft.IInventory;
import net.minecraft.ItemStack;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.levelgen.LegacyRandomSource;
import net.minecraft.world.level.storage.loot.functions.FunctionUserBuilder;
import net.minecraft.world.level.storage.loot.functions.LootItemFunction;
import net.minecraft.world.level.storage.loot.functions.LootItemFunctions;
import net.minecraft.util.context.ContextKeySet;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;

/** Full NeoForge 26.4 LootTable with type, random_sequence, pools, functions, mutability until frozen, and GLM execution. */
public final class LootTable {
    public static final LootTable EMPTY = new LootTable(LootContextParamSets.EMPTY, Optional.empty(), List.of(), List.of());

    public static final Codec<net.minecraft.core.HolderSet<LootTable>> LIST_CODEC =
            net.minecraft.core.registries.codec.RegistryCodecs.holderSet(net.minecraft.core.registries.Registries.LOOT_TABLE);
    public static final Codec<LootTable> DIRECT_CODEC = RecordCodecBuilder.create(i -> i.group(
            LootContextParamSets.CODEC.optionalFieldOf("type", LootContextParamSets.ALL_PARAMS).forGetter(LootTable::getParamSet),
            Identifier.CODEC.optionalFieldOf("random_sequence").forGetter(t -> t.randomSequence),
            LootPool.CODEC.listOf().optionalFieldOf("pools", List.of()).forGetter(t -> t.pools),
            LootItemFunctions.ROOT_CODEC.listOf().optionalFieldOf("functions", List.of()).forGetter(t -> t.functions)
    ).apply(i, LootTable::new));

    private final ContextKeySet paramSet;
    private final Optional<Identifier> randomSequence;
    private final List<LootPool> pools;
    private final List<LootItemFunction> functions;
    private final BiFunction<ItemStack, LootContext, ItemStack> compositeFunction;
    private boolean isFrozen;
    private Identifier lootTableId;

    LootTable(ContextKeySet paramSet, Optional<Identifier> randomSequence,
              List<LootPool> pools, List<LootItemFunction> functions) {
        this.paramSet = paramSet;
        this.randomSequence = randomSequence;
        this.pools = new ArrayList<>(pools);
        this.functions = List.copyOf(functions);
        this.compositeFunction = LootItemFunctions.compose(this.functions);
    }

    public ContextKeySet getParamSet() { return paramSet; }
    public Optional<Identifier> getRandomSequence() { return randomSequence; }
    public List<LootPool> getPools() { return isFrozen ? Collections.unmodifiableList(pools) : pools; }
    public List<LootItemFunction> getFunctions() { return functions; }

    public Identifier getLootTableId() { return lootTableId; }
    public void setLootTableId(Identifier id) {
        if (lootTableId != null && !lootTableId.equals(id)) {
            throw new IllegalStateException("Attempted to rename loot table from " + lootTableId + " to " + id);
        }
        lootTableId = id;
    }

    public void freeze() {
        isFrozen = true;
        for (var pool : pools) pool.freeze();
    }
    public boolean isFrozen() { return isFrozen; }
    private void checkFrozen() { if (isFrozen) throw new IllegalStateException("LootTable is frozen"); }

    public LootPool getPool(String name) {
        for (var pool : pools) if (Objects.equals(name, pool.getName())) return pool;
        return null;
    }

    public LootPool removePool(String name) {
        checkFrozen();
        for (var it = pools.iterator(); it.hasNext();) {
            var pool = it.next();
            if (Objects.equals(name, pool.getName())) {
                it.remove();
                return pool;
            }
        }
        return null;
    }

    public void addPool(LootPool pool) {
        checkFrozen();
        if (pool.getName() != null && getPool(pool.getName()) != null) {
            throw new IllegalArgumentException("Duplicate pool name: " + pool.getName());
        }
        pools.add(Objects.requireNonNull(pool));
    }

    /** Creates stack-splitting consumer per Vanilla LootTable.createStackSplitter. */
    public static Consumer<ItemStack> createStackSplitter(Consumer<ItemStack> output) {
        return stack -> {
            if (stack == null || stack.stackSize <= 0) return;
            int max = stack.getMaxStackSize();
            if (max <= 0 || stack.stackSize <= max) {
                output.accept(stack);
            } else {
                int left = stack.stackSize;
                while (left > 0) {
                    var split = stack.copy();
                    split.stackSize = Math.min(max, left);
                    left -= split.stackSize;
                    output.accept(split);
                }
            }
        };
    }

    /** Executes pools and table functions WITHOUT running global loot modifiers. */
    public void getRandomItemsRaw(LootContext context, Consumer<ItemStack> output) {
        if (!context.pushVisitedElement(this)) return;
        try {
            var wrapped = LootItemFunction.decorate(compositeFunction, output, context);
            for (var pool : pools) pool.addRandomItems(wrapped, context);
        } finally {
            context.popVisitedElement(this);
        }
    }

    /** Executes pools, table functions, AND applies all active Global Loot Modifiers. */
    public void getRandomItems(LootContext context, Consumer<ItemStack> output) {
        if (this == EMPTY) return;
        if (lootTableId != null) context.setQueriedLootTableId(lootTableId);
        var generated = new ObjectArrayList<ItemStack>();
        getRandomItemsRaw(context, createStackSplitter(generated::add));
        generated = org.moddedmite.fishloader.builtin.highway.game.loot.LootPacks.applyModifiers(generated, context);
        generated.forEach(output);
    }

    public ObjectArrayList<ItemStack> getRandomItems(LootContext context) {
        var result = new ObjectArrayList<ItemStack>();
        getRandomItems(context, result::add);
        return result;
    }

    public ObjectArrayList<ItemStack> getRandomItems(LootParams params) {
        return getRandomItems(new LootContext.Builder(params)
                .withQueriedLootTableId(lootTableId).create(randomSequence));
    }

    public ObjectArrayList<ItemStack> getRandomItems(LootParams params, long seed) {
        return getRandomItems(new LootContext.Builder(params)
                .withOptionalRandomSeed(seed)
                .withQueriedLootTableId(lootTableId).create(randomSequence));
    }

    public void getRandomItems(LootParams params, long seed, Consumer<ItemStack> output) {
        getRandomItems(new LootContext.Builder(params)
                .withOptionalRandomSeed(seed)
                .withQueriedLootTableId(lootTableId).create(randomSequence), output);
    }

    /** Fills an IInventory container randomly without overwriting occupied slots. */
    public boolean fill(IInventory container, LootParams params, long seed) {
        var ctx = new LootContext.Builder(params)
                .withOptionalRandomSeed(seed)
                .withQueriedLootTableId(lootTableId).create(randomSequence);
        var drops = getRandomItems(ctx);
        var emptySlots = new ArrayList<Integer>();
        for (int i = 0; i < container.getSizeInventory(); i++) {
            if (container.getStackInSlot(i) == null) emptySlots.add(i);
        }
        if (drops.size() > emptySlots.size()) return false;
        var rand = seed != 0L ? new Random(seed) : new Random();
        Collections.shuffle(emptySlots, rand);
        var chosen = new ArrayList<Integer>();
        for (var stack : drops) {
            if (stack.stackSize > container.getInventoryStackLimit()) return false;
            var slot = emptySlots.stream().filter(i -> container.isItemValidForSlot(i, stack)).findFirst();
            if (slot.isEmpty()) return false;
            chosen.add(slot.get());
            emptySlots.remove(slot.get());
        }
        for (int i = 0; i < drops.size(); i++) container.setInventorySlotContents(chosen.get(i), drops.get(i));
        container.onInventoryChanged();
        return true;
    }

    public void validate(ValidationContext context) {
        var scoped = context.setContextKeySet(paramSet);
        for (int i = 0; i < pools.size(); i++) pools.get(i).validate(scoped.forChild(".pools[" + i + "]"));
        for (int i = 0; i < functions.size(); i++) functions.get(i).validate(scoped.forChild(".functions[" + i + "]"));
    }

    public static Builder lootTable() { return new Builder(); }

    public static final class Builder implements FunctionUserBuilder<Builder> {
        private final List<ICondition> conditions = new ArrayList<>();
        private final List<LootPool> pools = new ArrayList<>();
        private final List<LootItemFunction> functions = new ArrayList<>();
        private ContextKeySet paramSet = LootContextParamSets.ALL_PARAMS;
        private Optional<Identifier> randomSequence = Optional.empty();

        public Builder withPool(LootPool.Builder pool) { pools.add(pool.build()); return this; }
        public Builder setParamSet(ContextKeySet paramSet) { this.paramSet = Objects.requireNonNull(paramSet); return this; }
        public Builder setRandomSequence(Identifier id) { this.randomSequence = Optional.of(id); return this; }
        @Override public Builder apply(LootItemFunction.Builder function) { functions.add(function.build()); return this; }
        @Override public Builder unwrap() { return this; }

        public LootTable build() {
            return new LootTable(paramSet, randomSequence, pools, functions);
        }

        public LootTable.Builder withCondition(ICondition condition) {
            this.conditions.add(condition);
            return this;
        }

        public LootTable.Builder withConditions(List<ICondition> conditions) {
            this.conditions.addAll(conditions);
            return this;
        }

        public List<ICondition> buildConditions() {
            return List.copyOf(this.conditions);
        }
    }
}
