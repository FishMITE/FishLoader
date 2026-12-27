package org.moddedmite.fishloader.builtin.highway.api;

import com.mojang.datafixers.util.Pair;
import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import java.util.*;
import java.util.random.RandomGenerator;
import net.minecraft.resources.Identifier;

/** Shared, game-independent loot subset. Conditions apply to a whole pool. */
public record LootDefinition(List<Pool> pools) {
    public LootDefinition { pools = List.copyOf(pools); }
    public enum Kind { BLOCK, ENTITY, CHEST }
    public sealed interface Context {
        Kind kind();
    }
    public record BlockContext(Identifier tool, int metadata, boolean exploded, Map<String,String> properties) implements Context {
        public BlockContext { properties = Map.copyOf(properties); }
        public Kind kind() { return Kind.BLOCK; }
    }
    public record EntityContext(Identifier killer, boolean killedByPlayer) implements Context {
        public Kind kind() { return Kind.ENTITY; }
    }
    public record ChestContext() implements Context {
        public Kind kind() { return Kind.CHEST; }
    }
    public record Drop(Identifier item, int count) {}

    public record Condition(String type, Object value) {
        public Condition {
            boolean valid = switch (type) {
                case "minecraft:random_chance" -> value instanceof Double d && d >= 0 && d <= 1;
                case "fish:tool", "fish:killer" -> value instanceof Identifier;
                case "fish:state" -> value instanceof State;
                case "fish:metadata" -> value instanceof Integer;
                case "fish:exploded" -> value instanceof Boolean;
                case "minecraft:killed_by_player" -> Boolean.TRUE.equals(value);
                default -> false;
            };
            if (!valid) throw new IllegalArgumentException("Invalid loot condition " + type + " " + value);
        }
        public static Condition chance(double p) { return new Condition("minecraft:random_chance", p); }
        public static Condition tool(Identifier id) { return new Condition("fish:tool", id); }
        private record State(String name, String value) {
            State {
                if (name.isBlank() || value.isBlank()) throw new IllegalArgumentException("Empty state condition");
            }
        }
        public static Condition state(String name, String value) { return new Condition("fish:state",new State(name,value)); }
        public static Condition metadata(int state) { return new Condition("fish:metadata", state); }
        public static Condition exploded(boolean flag) { return new Condition("fish:exploded", flag); }
        public static Condition killer(Identifier id) { return new Condition("fish:killer", id); }
        public static Condition playerKill() { return new Condition("minecraft:killed_by_player", true); }

        public boolean matches(Context context, RandomGenerator random) {
            return switch (type) {
                case "minecraft:random_chance" -> random.nextDouble() < (Double)value;
                case "fish:tool" -> value.equals(((BlockContext)context).tool);
                case "fish:state" -> {
                    var expected = (State)value;
                    yield expected.value.equals(((BlockContext)context).properties.get(expected.name));
                }
                case "fish:metadata" -> value.equals(((BlockContext)context).metadata);
                case "fish:exploded" -> value.equals(((BlockContext)context).exploded);
                case "fish:killer" -> value.equals(((EntityContext)context).killer);
                case "minecraft:killed_by_player" -> ((EntityContext)context).killedByPlayer;
                default -> throw new AssertionError(type);
            };
        }
        public static final Codec<Condition> CODEC = Codec.STRING.dispatch("condition", Condition::type, type -> switch (type) {
            case "minecraft:random_chance" -> Codec.DOUBLE.fieldOf("chance").xmap(Condition::chance, c -> (Double)c.value);
            case "fish:tool", "fish:killer" -> Identifier.CODEC.fieldOf("id").xmap(id -> new Condition(type,id), c -> (Identifier)c.value);
            case "fish:state" -> Codec.mapPair(Codec.STRING.fieldOf("property"),Codec.STRING.fieldOf("value"))
                    .xmap(p -> state(p.getFirst(),p.getSecond()), c -> Pair.of(((State)c.value).name,((State)c.value).value));
            case "fish:metadata" -> Codec.INT.fieldOf("value").xmap(Condition::metadata, c -> (Integer)c.value);
            case "fish:exploded" -> Codec.BOOL.fieldOf("value").xmap(Condition::exploded, c -> (Boolean)c.value);
            case "minecraft:killed_by_player" -> MapCodec.unit(playerKill());
            default -> throw new IllegalArgumentException("Unsupported condition " + type);
        });
    }

    public record Entry(String type, Identifier id, int weight, int count) {
        public Entry {
            if (weight <= 0 || count < 1 || count > 64) throw new IllegalArgumentException("Invalid loot weight/count");
            switch (type) {
                case "minecraft:item" -> Objects.requireNonNull(id);
                case "minecraft:loot_table" -> Objects.requireNonNull(id);
                case "minecraft:empty" -> { if (id != null) throw new IllegalArgumentException("Named empty entry"); }
                default -> throw new IllegalArgumentException("Unsupported entry " + type);
            }
            if (count != 1 && !type.equals("minecraft:item")) throw new IllegalArgumentException("Expected item");
        }
        public static Entry item(Identifier id, int weight, int count) { return new Entry("minecraft:item",id,weight,count); }
        public static Entry table(Identifier id, int weight) { return new Entry("minecraft:loot_table",id,weight,1); }
        public static Entry empty(int weight) { return new Entry("minecraft:empty",null,weight,1); }

        private static final MapCodec<Integer> WEIGHT = Codec.INT.optionalFieldOf("weight",1);
        private static final Codec<Integer> COUNT = Codec.mapPair(Codec.STRING.fieldOf("function"), Codec.INT.fieldOf("count"))
                .xmap(p -> {
                    if (!"minecraft:set_count".equals(p.getFirst())) throw new IllegalArgumentException("Unsupported loot function");
                    return p.getSecond();
                }, n -> Pair.of("minecraft:set_count",n)).codec();
        static final Codec<Entry> CODEC = Codec.STRING.dispatch("type", Entry::type, type -> switch (type) {
            case "minecraft:item" -> Codec.mapPair(Identifier.CODEC.fieldOf("name"),
                    Codec.mapPair(WEIGHT, COUNT.listOf(0,1).optionalFieldOf("functions", List.of())))
                    .xmap(p -> item(p.getFirst(),p.getSecond().getFirst(),p.getSecond().getSecond().stream().findFirst().orElse(1)),
                            e -> Pair.of(e.id,Pair.of(e.weight,e.count == 1 ? List.of() : List.of(e.count))));
            case "minecraft:loot_table" -> Codec.mapPair(Identifier.CODEC.fieldOf("value"),WEIGHT)
                    .xmap(p -> table(p.getFirst(),p.getSecond()),e -> Pair.of(e.id,e.weight));
            case "minecraft:empty" -> WEIGHT.xmap(Entry::empty, Entry::weight);
            default -> throw new IllegalArgumentException("Unsupported loot entry " + type);
        });
    }

    public record Pool(int rolls, List<Entry> entries, List<Condition> conditions) {
        public Pool {
            entries = List.copyOf(entries);
            conditions = List.copyOf(conditions);
            if (rolls < 0 || rolls > 1024 || entries.isEmpty()
                    || entries.stream().mapToLong(Entry::weight).sum() > Integer.MAX_VALUE)
                throw new IllegalArgumentException("Invalid loot pool");
        }
        static final Codec<Pool> CODEC = Codec.mapPair(Codec.INT.fieldOf("rolls"), Codec.mapPair(
                Entry.CODEC.listOf().fieldOf("entries"), Condition.CODEC.listOf().optionalFieldOf("conditions",List.of())))
                .xmap(p -> new Pool(p.getFirst(),p.getSecond().getFirst(),p.getSecond().getSecond()),
                        p -> Pair.of(p.rolls,Pair.of(p.entries,p.conditions))).codec();
    }
    public static final Codec<LootDefinition> CODEC = Pool.CODEC.listOf().fieldOf("pools")
            .xmap(LootDefinition::new,LootDefinition::pools).codec();
}
