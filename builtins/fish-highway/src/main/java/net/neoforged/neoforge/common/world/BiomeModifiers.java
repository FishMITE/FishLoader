package net.neoforged.neoforge.common.world;

import com.mojang.datafixers.util.Either;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.*;
import java.util.function.Function;
import net.minecraft.resources.Identifier;
import net.neoforged.neoforge.common.RegisterModifierTypesEvent;
import org.moddedmite.fishloader.builtin.highway.api.worldgen.BiomeEdits;

public final class BiomeModifiers {
    private BiomeModifiers() {}

    static <T> Codec<List<T>> many(Codec<T> codec) {
        return Codec.either(codec.listOf(), codec).xmap(e -> e.map(List::copyOf, List::of), Either::left);
    }

    public record Target(Identifier id, boolean tag) {
        static final Codec<Target> CODEC = Codec.STRING.xmap(s -> new Target(
                Identifier.parse(s.startsWith("#") ? s.substring(1) : s), s.startsWith("#")),
                t -> (t.tag ? "#" : "") + t.id);
    }

    public record Spawn(Identifier type, int weight, int min, int max) {
        public Spawn {
            if (weight <= 0 || min < 1 || max < min || max > 128) throw new IllegalArgumentException("Invalid spawn " + type);
        }
        static final Codec<Spawn> CODEC = RecordCodecBuilder.create(i -> i.group(
                Identifier.CODEC.fieldOf("type").forGetter(Spawn::type),
                Codec.intRange(1, 1000000).fieldOf("weight").forGetter(Spawn::weight),
                Codec.INT.fieldOf("minCount").forGetter(Spawn::min),
                Codec.INT.fieldOf("maxCount").forGetter(Spawn::max)).apply(i, Spawn::new));
    }

    private static final Codec<Identifier> STEP = Identifier.CODEC.xmap(id -> {
        if (!id.getNamespace().equals("minecraft") || !BiomeEdits.STEPS.contains(id.getPath()))
            throw new IllegalArgumentException("Unknown decoration step " + id);
        return id;
    }, Function.identity());

    public record Rule(List<Target> biomes, Phase when, String field, List<Identifier> values,
                       List<Identifier> steps, List<Spawn> spawns) implements BiomeModifier {
        public Rule {
            biomes = List.copyOf(biomes);
            values = List.copyOf(values);
            steps = List.copyOf(steps);
            spawns = List.copyOf(spawns);
        }
        public void modify(Identifier id, Phase phase, Builder out) {
            if (phase != when || biomes.stream().noneMatch(t -> t.tag ? out.inTag(t.id) : id.equals(t.id))) return;
            for (var s : spawns) out.addSpawn(s.type, s.weight, s.min, s.max);
            for (var value : values) switch (field) {
                case "entity_types" -> out.removeSpawn(value);
                case "carvers" -> {
                    if (phase == Phase.ADD) out.addCarver(value);
                    else out.removeCarver(value);
                }
                case "features" -> {
                    for (var step : steps) {
                        if (phase == Phase.ADD) out.addFeature(step, value);
                        else out.removeFeature(step, value);
                    }
                }
                default -> throw new IllegalArgumentException(field);
            }
        }
    }

    public record SpawnCost(double charge, double energyBudget) {
        public SpawnCost {
            if (!Double.isFinite(charge) || charge < 0 || !Double.isFinite(energyBudget) || energyBudget < 0)
                throw new IllegalArgumentException("Invalid spawn cost");
        }
        public static final Codec<SpawnCost> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.DOUBLE.fieldOf("charge").forGetter(SpawnCost::charge),
                Codec.DOUBLE.fieldOf("energy_budget").forGetter(SpawnCost::energyBudget)).apply(i, SpawnCost::new));
    }

    public record SpawnCosts(List<Target> biomes, List<Target> entityTypes, Optional<SpawnCost> cost) implements BiomeModifier {
        public SpawnCosts {
            biomes = List.copyOf(biomes);
            entityTypes = List.copyOf(entityTypes);
            Objects.requireNonNull(cost);
        }
        public void modify(Identifier id, Phase phase, Builder out) {
            if (phase != (cost.isPresent() ? Phase.ADD : Phase.REMOVE)
                    || biomes.stream().noneMatch(t -> t.tag ? out.inTag(t.id) : id.equals(t.id))) return;
            for (var target : entityTypes) {
                if (!target.tag) apply(out, target.id);
                else {
                    var registry = net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE;
                    var tag = net.minecraft.tags.TagKey.create(registry.key(), target.id);
                    for (var holder : registry.getTag(tag).orElseThrow(() ->
                            new IllegalArgumentException("Missing entity type tag " + target.id)))
                        apply(out, holder.unwrapKey().orElseThrow().identifier());
                }
            }
        }
        private void apply(Builder out, Identifier id) {
            cost.ifPresentOrElse(c -> out.addSpawnCost(id, c.charge, c.energyBudget), () -> out.removeSpawnCost(id));
        }
    }

    public static void register(RegisterModifierTypesEvent event) {
        var biomes = many(Target.CODEC).fieldOf("biomes").forGetter(SpawnCosts::biomes);
        var entities = many(Target.CODEC).fieldOf("entity_types").forGetter(SpawnCosts::entityTypes);
        var addCosts = RecordCodecBuilder.<SpawnCosts>mapCodec(i -> i.group(biomes, entities,
                SpawnCost.CODEC.fieldOf("spawn_cost").forGetter(r -> r.cost.orElseThrow()))
                .apply(i, (b, e, c) -> new SpawnCosts(b, e, Optional.of(c))));
        var removeCosts = RecordCodecBuilder.<SpawnCosts>mapCodec(i -> i.group(biomes, entities)
                .apply(i, (b, e) -> new SpawnCosts(b, e, Optional.empty())));
        for (String namespace : List.of("fish", "neoforge")) {
            event.registerBiome(Identifier.parse(namespace + ":add_spawn_costs"), addCosts);
            event.registerBiome(Identifier.parse(namespace + ":remove_spawn_costs"), removeCosts);
        }
        var targets = many(Target.CODEC).fieldOf("biomes").forGetter(Rule::biomes);
        var all = BiomeEdits.STEPS.stream().map(Identifier::parse).toList();
        for (boolean add : List.of(true, false)) {
            var phase = add ? BiomeModifier.Phase.ADD : BiomeModifier.Phase.REMOVE;
            var prefix = add ? "fish:add_" : "fish:remove_";
            var steps = add ? STEP.fieldOf("step").xmap(List::of, List<Identifier>::getFirst)
                    : many(STEP).optionalFieldOf("steps", all);
            event.registerBiome(Identifier.parse(prefix + "features"), RecordCodecBuilder.<Rule>mapCodec(i -> i.group(
                    targets, many(Identifier.CODEC).fieldOf("features").forGetter(Rule::values),
                    steps.forGetter(Rule::steps)).apply(i, (b, v, s) -> new Rule(b, phase, "features", v, s, List.of()))));
            event.registerBiome(Identifier.parse(prefix + "carvers"), RecordCodecBuilder.<Rule>mapCodec(i -> i.group(
                    targets, many(Identifier.CODEC).fieldOf("carvers").forGetter(Rule::values))
                    .apply(i, (b, v) -> new Rule(b, phase, "carvers", v, List.of(), List.of()))));
        }
        event.registerBiome(Identifier.parse("fish:add_spawns"), RecordCodecBuilder.<Rule>mapCodec(i -> i.group(
                targets, many(Spawn.CODEC).fieldOf("spawners").forGetter(Rule::spawns))
                .apply(i, (b, v) -> new Rule(b, BiomeModifier.Phase.ADD, "spawners", List.of(), List.of(), v))));
        event.registerBiome(Identifier.parse("fish:remove_spawns"), RecordCodecBuilder.<Rule>mapCodec(i -> i.group(
                targets, many(Identifier.CODEC).fieldOf("entity_types").forGetter(Rule::values))
                .apply(i, (b, v) -> new Rule(b, BiomeModifier.Phase.REMOVE, "entity_types", v, List.of(), List.of()))));
    }

    /** Check the active biome budget without inserting the candidate into its world. */
    public static boolean checkSpawnCosts(net.minecraft.EntityLiving candidate) {
        return org.moddedmite.fishloader.builtin.highway.game.worldgen.modifier.BiomeRules.allowsSpawn(candidate);
    }
}
