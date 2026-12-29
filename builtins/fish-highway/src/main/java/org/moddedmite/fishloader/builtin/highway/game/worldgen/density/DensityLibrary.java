package org.moddedmite.fishloader.builtin.highway.game.worldgen.density;

import org.moddedmite.fishloader.builtin.highway.game.worldgen.JsonFields;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.serialization.JsonOps;
import net.minecraft.world.level.levelgen.NoiseRouter;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.WorldgenRandom;
import net.minecraft.world.level.levelgen.synth.NormalNoise;
import net.minecraft.world.level.levelgen.densityfunction.DensityFunction;
import net.minecraft.world.level.levelgen.densityfunction.DensityFunctionCompiler;
import java.util.IdentityHashMap;
import java.util.List;
import net.minecraft.core.Registry;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.levelgen.densityfunction.DensitySampler;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/** Loads caller-selected resources. Only a fully resolved set replaces the current snapshot. */
public final class DensityLibrary {
    public static final ResourceKey<Registry<DensitySampler>> DENSITY_FUNCTION =
            ResourceKey.createRegistryKey(Identifier.parse("worldgen/density_function"));

    public record Source(Identifier id, String origin, JsonElement json) {
        public Source {
            Objects.requireNonNull(id);
            Objects.requireNonNull(origin);
            Objects.requireNonNull(json);
            if (id.getPath().isEmpty()) throw new IllegalArgumentException("Empty key in " + origin);
        }

        private String location() { return origin + " [" + id + "] $"; }
    }

    public static final class Snapshot {
        private final DensityTypes types;
        private final RandomState state;
        private final Map<Identifier, DensityFunction> nodes;
        private final Map<Identifier, JsonElement> encoded;
        private final Map<Identifier, DensitySampler> values;
        private final DensityFunctionCompiler compiler;

        private Snapshot(DensityTypes types, RandomState state, Map<Identifier, DensityFunction> nodes,
                         Map<Identifier, JsonElement> encoded, DensityFunctionCompiler compiler) {
            this.types = types;
            this.state = state;
            this.nodes = Map.copyOf(nodes);
            this.encoded = Map.copyOf(encoded);
            this.compiler = compiler;
            var bound = new IdentityHashMap<DensityFunction, DensitySampler>();
            var samplers = new HashMap<Identifier, DensitySampler>();
            nodes.forEach((key, node) -> samplers.put(key, bound.computeIfAbsent(node, compiler::getSampler)));
            values = Map.copyOf(samplers);
        }

        public Snapshot bind(DensityFunctionCompiler compiler) {
            return new Snapshot(types, state, nodes, encoded, compiler);
        }

        public RandomState randomState() { return state; }
        public Set<Identifier> keys() { return values.keySet(); }

        public DensitySampler get(Identifier id) {
            var sampler = values.get(id);
            if (sampler == null) throw new IllegalArgumentException("Missing density function " + id);
            return sampler;
        }

        public DensitySampler get(ResourceKey<DensitySampler> key) {
            if (!key.isFor(DENSITY_FUNCTION)) throw new IllegalArgumentException("Foreign key " + key);
            return get(key.identifier());
        }

        public DensitySampler decode(JsonElement json) {
            if (isReference(json)) return get(Identifier.parse(json.getAsString()));
            var decoder = new DensityDecoder(types, state, id -> {
                if (!nodes.containsKey(id)) throw new IllegalArgumentException("Missing density function " + id);
                return nodes.get(id);
            });
            return compiler.getSampler(decoder.decode(json));
        }

        public NoiseRouter router(JsonObject json) {
            return new NoiseRouter(channel(json,"temperature"), channel(json,"vegetation"), channel(json,"continents"),
                    channel(json,"erosion"), channel(json,"depth"), channel(json,"ridges"),
                    channel(json,"chunk_surface_level"), channel(json,"final_density"));
        }

        private DensitySampler channel(JsonObject o, String name) {
            try {
                return decode(JsonFields.field(o,name));
            } catch (RuntimeException e) {
                throw new IllegalArgumentException("$." + name + " " + e.getMessage(), e);
            }
        }

        public JsonElement encode(Identifier id) {
            get(id);
            return encoded.get(id).deepCopy();
        }
    }

    private final DensityTypes types;
    private volatile Snapshot current;

    public DensityLibrary(DensityTypes types) {
        this.types = types;
        current = new Snapshot(types, new RandomState(0, WorldgenRandom.Algorithm.XOROSHIRO, Map.of()),
                Map.of(), Map.of(), new DensityFunctionCompiler());
    }

    public Snapshot snapshot() { return current; }

    private static boolean isReference(JsonElement json) {
        return json.isJsonPrimitive() && json.getAsJsonPrimitive().isString();
    }

    private static Map<Identifier, Source> collect(Iterable<Source> sources) {
        var definitions = new LinkedHashMap<Identifier, Source>();
        for (Source source : sources) {
            Source previous = definitions.putIfAbsent(source.id(), source);
            if (previous != null) {
                throw new IllegalArgumentException(source.location() + " duplicate, first defined in " + previous.origin());
            }
        }
        return definitions;
    }

    public Snapshot reload(Iterable<Source> sources) {
        return reload(0, WorldgenRandom.Algorithm.XOROSHIRO, List.of(), sources);
    }

    public synchronized Snapshot reload(long seed, WorldgenRandom.Algorithm algorithm,
                                        Iterable<Source> noises, Iterable<Source> functions) {
        var parameters = new HashMap<Identifier, NormalNoise>();
        for (Source source : collect(noises).values()) {
            try {
                parameters.put(source.id(), NormalNoise.CODEC.parse(JsonOps.INSTANCE, source.json())
                        .getOrThrow(IllegalArgumentException::new));
            } catch (RuntimeException e) {
                throw new IllegalArgumentException(source.location() + " " + e.getMessage(), e);
            }
        }
        var state = new RandomState(seed, algorithm, parameters);
        var definitions = collect(functions);
        var resolver = new Resolver(definitions, state);
        definitions.keySet().forEach(resolver::resolve);
        current = new Snapshot(types, state, resolver.nodes, resolver.encoded, new DensityFunctionCompiler());
        return current;
    }

    private final class Resolver {
        final Map<Identifier, Source> definitions;
        final Map<Identifier, DensityFunction> nodes = new HashMap<>();
        final Map<Identifier, JsonElement> encoded = new HashMap<>();
        final LinkedHashSet<Identifier> path = new LinkedHashSet<>();
        final DensityDecoder decoder;

        Resolver(Map<Identifier, Source> definitions, RandomState state) {
            this.definitions = definitions;
            decoder = new DensityDecoder(types, state, this::resolve);
        }

        DensityFunction resolve(Identifier id) {
            if (nodes.containsKey(id)) return nodes.get(id);
            Source source = definitions.get(id);
            int depth = path.size();
            try {
                // Alias chains are iterative, including aliases inside a composite node.
                while (!nodes.containsKey(id)) {
                    if (!path.add(id)) throw new IllegalArgumentException("Cycle back to " + id);
                    Source next = definitions.get(id);
                    if (next == null) throw new IllegalArgumentException("Missing reference " + id);
                    source = next;
                    JsonElement json = source.json();
                    if (!isReference(json)) {
                        DensityFunction node = decoder.decode(json);
                        nodes.put(id, node);
                        boolean graph = json.isJsonObject() && DensityDecoder.reserved(
                                Identifier.parse(json.getAsJsonObject().get("type").getAsString()));
                        encoded.put(id, !graph && node instanceof DensityFunction.Leaf leaf && types.canEncode(leaf.sampler())
                                ? types.encode(leaf.sampler()) : json.deepCopy());
                        break;
                    }
                    encoded.put(id, json);
                    id = Identifier.parse(json.getAsString());
                }
                DensityFunction node = nodes.get(id);
                while (path.size() > depth) nodes.put(path.removeLast(), node);
                return node;
            } catch (RuntimeException e) {
                String chain = path.stream().map(Identifier::toString).collect(Collectors.joining(" -> "));
                String where = source == null ? "" : source.location();
                throw new IllegalArgumentException(where + " via " + chain + ": " + e.getMessage(), e);
            }
        }
    }
}
