package net.minecraft.world.level.storage.loot;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import java.util.*;
import java.util.function.Consumer;
import net.minecraft.Entity;
import net.minecraft.ItemStack;
import net.minecraft.World;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.levelgen.LegacyRandomSource;
import net.minecraft.world.level.storage.loot.functions.LootItemFunction;
import net.minecraft.world.level.storage.loot.parameters.LootContextParam;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;

public final class LootContext {
    public enum EntityTarget {
        THIS("this"),
        ATTACKER("attacker"),
        DIRECT_ATTACKER("direct_attacker"),
        ATTACKING_PLAYER("attacker_player");

        private final String name;

        public static final Codec<EntityTarget> CODEC = Codec.STRING.comapFlatMap(
                EntityTarget::fromName, EntityTarget::getSerializedName);

        EntityTarget(String name) {
            this.name = name;
        }

        public String getSerializedName() { return name; }
        public LootContextParam<? extends Entity> getParam() {
            return switch (this) {
                case THIS -> LootContextParams.THIS_ENTITY;
                case ATTACKER -> LootContextParams.ATTACKING_ENTITY;
                case DIRECT_ATTACKER -> LootContextParams.DIRECT_ATTACKING_ENTITY;
                case ATTACKING_PLAYER -> LootContextParams.LAST_DAMAGE_PLAYER;
            };
        }

        public static DataResult<EntityTarget> fromName(String name) {
            for (var target : values()) if (target.name.equals(name)) return DataResult.success(target);
            if ("killer".equals(name)) return DataResult.success(ATTACKER);
            if ("direct_killer".equals(name)) return DataResult.success(DIRECT_ATTACKER);
            if ("killer_player".equals(name)) return DataResult.success(ATTACKING_PLAYER);
            return DataResult.error(() -> "Invalid entity target: " + name);
        }
    }

    private final LootParams params;
    private final RandomSource random;
    private final HolderLookup.Provider registries;
    private final Set<VisitedEntry<?>> visited = new HashSet<>();
    private Identifier queriedLootTableId;

    private record VisitedEntry<T>(LootDataType<T> type, T value) {}
    public record LootDataType<T>(String name) {
        public static final LootDataType<LootTable> TABLE = new LootDataType<>("loot_table");
        public static final LootDataType<LootItemCondition> PREDICATE = new LootDataType<>("predicate");
        public static final LootDataType<LootItemFunction> MODIFIER = new LootDataType<>("item_modifier");
    }

    LootContext(LootParams params, RandomSource random, HolderLookup.Provider registries) {
        this.params = Objects.requireNonNull(params);
        this.random = Objects.requireNonNull(random);
        this.registries = registries == null ? HolderLookup.Provider.EMPTY : registries;
    }

    public boolean hasParameter(LootContextParam<?> param) { return params.hasParameter(param); }
    public <T> T getParameter(LootContextParam<T> param) { return params.getParameter(param); }
    public <T> T getOptionalParameter(LootContextParam<T> param) { return params.getOptionalParameter(param); }
    public void addDynamicDrops(Identifier id, Consumer<ItemStack> output) { params.addDynamicDrops(id, output); }

    public World getLevel() { return params.getLevel(); }
    public RandomSource getRandom() { return random; }
    public float getLuck() { return params.getLuck(); }
    public HolderLookup.Provider getResolver() { return registries; }

    public Optional<LootTable> lookupLootTable(ResourceKey<LootTable> key) {
        var fromRegs = registries.lookupRegistry(Registries.LOOT_TABLE).map(r -> r.getValue(key.identifier()));
        if (fromRegs.isPresent()) return fromRegs;
        return org.moddedmite.fishloader.builtin.highway.game.loot.LootPacks.table(key.identifier());
    }

    public Optional<LootItemCondition> lookupPredicate(Identifier id) {
        if (id == null) return Optional.empty();
        var fromRegs = registries.lookupRegistry(Registries.PREDICATE).map(r -> r.getValue(id));
        if (fromRegs.isPresent()) return fromRegs;
        return org.moddedmite.fishloader.builtin.highway.game.loot.LootPacks.predicate(id);
    }

    public Optional<LootItemFunction> lookupItemModifier(Identifier id) {
        if (id == null) return Optional.empty();
        var fromRegs = registries.lookupRegistry(Registries.ITEM_MODIFIER).map(r -> r.getValue(id));
        if (fromRegs.isPresent()) return fromRegs;
        return org.moddedmite.fishloader.builtin.highway.game.loot.LootPacks.itemModifier(id);
    }

    public <T> boolean pushVisitedElement(LootDataType<T> type, T value) {
        return visited.add(new VisitedEntry<>(type, value));
    }
    public <T> void popVisitedElement(LootDataType<T> type, T value) {
        visited.remove(new VisitedEntry<>(type, value));
    }
    public <T> boolean hasVisitedElement(LootDataType<T> type, T value) {
        return visited.contains(new VisitedEntry<>(type, value));
    }

    public boolean pushVisitedElement(LootTable table) { return pushVisitedElement(LootDataType.TABLE, table); }
    public void popVisitedElement(LootTable table) { popVisitedElement(LootDataType.TABLE, table); }
    public boolean hasVisitedElement(LootTable table) { return hasVisitedElement(LootDataType.TABLE, table); }

    public Identifier getQueriedLootTableId() { return queriedLootTableId; }
    public void setQueriedLootTableId(Identifier id) {
        if (queriedLootTableId == null && id != null) queriedLootTableId = id;
    }
    /** Internal helper used when applying a nested/override table with a fresh id. */
    public void forceQueriedLootTableId(Identifier id) { queriedLootTableId = id; }

    public static final class Builder {
        private final LootParams params;
        private RandomSource random;
        private Identifier queriedLootTableId;
        private HolderLookup.Provider registries;

        public Builder(LootParams params) { this.params = Objects.requireNonNull(params); }

        public Builder withOptionalRandomSeed(long seed) {
            if (seed != 0L) random = new LegacyRandomSource(seed);
            return this;
        }
        public Builder withRandom(RandomSource random) { this.random = random; return this; }
        public Builder withQueriedLootTableId(Identifier id) { this.queriedLootTableId = id; return this; }
        public Builder withRegistries(HolderLookup.Provider registries) { this.registries = registries; return this; }

        public LootContext create(Optional<Identifier> sequence) {
            var level = params.getLevel();
            RandomSource src = random != null ? random
                    : level != null ? new LegacyRandomSource(level.rand.nextLong())
                    : new LegacyRandomSource(System.nanoTime());
            var lookup = registries != null ? registries
                    : org.moddedmite.fishloader.builtin.highway.game.reload.HighwayResourceReload.currentRegistries();
            var ctx = new LootContext(params, src, lookup);
            if (queriedLootTableId != null) ctx.setQueriedLootTableId(queriedLootTableId);
            return ctx;
        }
    }
}
