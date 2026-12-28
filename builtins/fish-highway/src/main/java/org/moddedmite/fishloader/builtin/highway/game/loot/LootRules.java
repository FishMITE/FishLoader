package org.moddedmite.fishloader.builtin.highway.game.loot;

import org.moddedmite.fishloader.builtin.highway.game.reload.modifier.ModifierPacks;

import com.mojang.serialization.*;
import com.google.gson.JsonObject;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.*;
import java.util.function.ToIntFunction;
import java.util.random.RandomGenerator;
import net.minecraft.resources.Identifier;
import net.neoforged.neoforge.common.RegisterModifierTypesEvent;
import net.neoforged.neoforge.common.loot.IGlobalLootModifier;
import org.moddedmite.fishloader.builtin.highway.api.LootDefinition.*;
import org.moddedmite.fishloader.builtin.highway.api.LootTables;

/** One pass per root roll. Extra tables only use the raw evaluator. */
public final class LootRules {
    private enum Action { ADD, REMOVE, REPLACE, TABLE }

    private record Filter(Optional<Identifier> target, Optional<Identifier> block, Optional<Identifier> entity,
                          Optional<Condition> condition, List<Condition> conditions, int priority) {
        static final MapCodec<Filter> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
                Identifier.CODEC.optionalFieldOf("target_table").forGetter(Filter::target),
                Identifier.CODEC.optionalFieldOf("block").forGetter(Filter::block),
                Identifier.CODEC.optionalFieldOf("entity").forGetter(Filter::entity),
                Condition.CODEC.optionalFieldOf("condition").forGetter(Filter::condition),
                Condition.CODEC.listOf().optionalFieldOf("conditions", List.of()).forGetter(Filter::conditions),
                Codec.INT.optionalFieldOf("priority", IGlobalLootModifier.DEFAULT_PRIORITY).forGetter(Filter::priority)
        ).apply(i, Filter::new));

        Filter {
            if (block.isPresent() && entity.isPresent()) throw new IllegalArgumentException("Conflicting loot targets");
            if (condition.isPresent() && !conditions.isEmpty()) throw new IllegalArgumentException("Ambiguous conditions");
            conditions = List.copyOf(conditions);
        }

        boolean selects(Identifier table, Kind kind, Identifier source) {
            if (target.isPresent() && !target.get().equals(table)) return false;
            if (block.isPresent()) return kind == Kind.BLOCK && block.get().equals(source);
            if (entity.isPresent()) return kind == Kind.ENTITY && entity.get().equals(source);
            return table != null;
        }

        List<Condition> checks() { return condition.map(List::of).orElse(conditions); }

        boolean matches(Context context, RandomGenerator random) {
            for (var c : checks()) {
                boolean valid = switch (c.type()) {
                    case "minecraft:random_chance" -> true;
                    case "fish:killer", "minecraft:killed_by_player" -> context.kind() == Kind.ENTITY;
                    default -> context.kind() == Kind.BLOCK;
                };
                if (!valid) return false;
            }
            for (var c : checks()) if (!c.matches(context, random)) return false;
            return true;
        }
    }

    private record Rule(Filter filter, Action action, Identifier item, Identifier replacement, int count)
            implements IGlobalLootModifier {
        public int priority() { return filter.priority; }

        public List<Drop> apply(List<Drop> drops, Identifier table, Context context, RandomGenerator random) {
            if (!filter.matches(context, random)) return drops;
            var out = new ArrayList<Drop>();
            switch (action) {
                case ADD -> {
                    out.addAll(drops);
                    out.add(new Drop(item, count));
                }
                case TABLE -> {
                    out.addAll(drops);
                    out.addAll(PASS.get().tables.roll(item, context, random));
                }
                case REMOVE, REPLACE -> {
                    for (var drop : drops) {
                        if (!item.equals(drop.item())) out.add(drop);
                        else if (action == Action.REPLACE) {
                            var next = new Drop(replacement, drop.count());
                            PASS.get().replaced.accept(drop, next);
                            out.add(next);
                        }
                    }
                }
            }
            return out;
        }
    }

    public static void validateFields(Object value, MapCodec<?> codec, JsonObject body) {
        if (!(value instanceof Rule)) return;
        var fields = new HashSet<>(body.keySet());
        fields.remove("type");
        codec.keys(JsonOps.INSTANCE).forEach(key -> fields.remove(key.getAsString()));
        if (!fields.isEmpty()) throw new IllegalArgumentException("Unknown loot modifier fields " + fields);
    }

    public static void register(RegisterModifierTypesEvent event) {
        event.registerLoot(Identifier.parse("fish:add_item"), RecordCodecBuilder.<Rule>mapCodec(i -> i.group(
                Filter.CODEC.forGetter(Rule::filter), Identifier.CODEC.fieldOf("item").forGetter(Rule::item),
                Codec.intRange(1, 64).optionalFieldOf("count", 1).forGetter(Rule::count)
        ).apply(i, (f, item, n) -> new Rule(f, Action.ADD, item, null, n))));
        event.registerLoot(Identifier.parse("fish:replace_item"), RecordCodecBuilder.<Rule>mapCodec(i -> i.group(
                Filter.CODEC.forGetter(Rule::filter), Identifier.CODEC.fieldOf("item").forGetter(Rule::item),
                Identifier.CODEC.fieldOf("replacement").forGetter(Rule::replacement)
        ).apply(i, (f, item, to) -> new Rule(f, Action.REPLACE, item, to, 1))));
        for (var action : List.of(Action.REMOVE, Action.TABLE)) {
            boolean table = action == Action.TABLE;
            event.registerLoot(Identifier.parse(table ? "fish:add_table" : "fish:remove_item"),
                    RecordCodecBuilder.<Rule>mapCodec(i -> i.group(Filter.CODEC.forGetter(Rule::filter),
                            Identifier.CODEC.fieldOf(table ? "table" : "item").forGetter(Rule::item)
                    ).apply(i, (f, item) -> new Rule(f, action, item, null, 1))));
        }
    }

    private record Pass(LootTables tables, java.util.function.BiConsumer<Drop, Drop> replaced) {}
    private static final ScopedValue<Pass> PASS = ScopedValue.newInstance();
    private final LootTables tables;
    private final Set<Identifier> nativeBlocks = new HashSet<>();
    private final Set<Identifier> nativeEntities = new HashSet<>();
    private final List<ModifierPacks.Entry<IGlobalLootModifier>> rules;

    LootRules(LootTables tables, ModifierPacks.Snapshot snapshot, ToIntFunction<Identifier> maxStack,
              java.util.function.Consumer<Identifier> block, java.util.function.Consumer<Identifier> entity) {
        this.tables = tables;
        rules = snapshot.loot();
        long work = 0;
        for (var entry : rules) {
            if (!(entry.value() instanceof Rule r)) continue;
            try {
                r.filter.block.ifPresent(block);
                r.filter.entity.ifPresent(entity);
                r.filter.target.ifPresent(tables::work);
                if (r.filter.target.isEmpty()) {
                    r.filter.block.ifPresent(nativeBlocks::add);
                    r.filter.entity.ifPresent(nativeEntities::add);
                }
                for (var c : r.filter.checks()) {
                    if (c.type().equals("fish:tool")) maxStack.applyAsInt((Identifier)c.value());
                    if (c.type().equals("fish:killer")) entity.accept((Identifier)c.value());
                }
                if (r.action == Action.TABLE) {
                    work += tables.work(r.item);
                    if (work > 65536) throw new IllegalArgumentException("Excessive extra table work");
                    if (r.filter.block.isPresent()) tables.require(r.item, Kind.BLOCK);
                    if (r.filter.entity.isPresent()) tables.require(r.item, Kind.ENTITY);
                } else {
                    if (maxStack.applyAsInt(r.item) < r.count) throw new IllegalArgumentException("Oversized " + r.item);
                    if (r.replacement != null) maxStack.applyAsInt(r.replacement);
                }
            } catch (RuntimeException e) {
                throw new IllegalArgumentException(entry.origin() + " " + e.getMessage(), e);
            }
        }
    }

    boolean nativeTarget(Kind kind, Identifier source) {
        return kind == Kind.BLOCK && nativeBlocks.contains(source)
                || kind == Kind.ENTITY && nativeEntities.contains(source);
    }

    List<Drop> roll(Identifier table, Identifier source, Context context, RandomGenerator random) {
        return modify(tables.roll(table, context, random), table, source, context, random);
    }

    List<Drop> modify(List<Drop> raw, Identifier table, Identifier source, Context context, RandomGenerator random) {
        return modify(raw, table, source, context, random, (from, to) -> {});
    }

    List<Drop> modify(List<Drop> raw, Identifier table, Identifier source, Context context, RandomGenerator random,
                      java.util.function.BiConsumer<Drop, Drop> replaced) {
        if (rules.isEmpty()) return raw;
        if (PASS.isBound()) throw new IllegalStateException("Recursive loot modifier");
        return ScopedValue.where(PASS, new Pass(tables, replaced)).call(() -> {
            var drops = List.copyOf(raw);
            for (var entry : rules) {
                if (entry.value() instanceof Rule r) {
                    if (!r.filter.selects(table, context.kind(), source)) continue;
                    if (r.action == Action.TABLE && !tables.supports(r.item, context.kind())) continue;
                } else if (table == null) continue;
                try {
                    drops = List.copyOf(entry.value().apply(drops, table, context, random));
                    if (drops.size() > 65536) throw new IllegalArgumentException("Excessive loot");
                } catch (RuntimeException e) {
                    throw new IllegalStateException(entry.origin() + " [" + entry.id() + "]", e);
                }
            }
            return drops;
        });
    }
}
