package org.moddedmite.fishloader.builtin.highway.game.worldgen.biome;

import org.moddedmite.fishloader.builtin.highway.game.worldgen.InlineTypes;
import org.moddedmite.fishloader.builtin.highway.game.worldgen.density.DensityLibrary;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.datafixers.util.Pair;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.biome.*;
import com.mojang.serialization.Codec;
import com.mojang.serialization.JsonOps;
import com.mojang.serialization.MapCodec;
import java.util.List;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Stream;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.Map;
import static org.moddedmite.fishloader.builtin.highway.game.worldgen.JsonFields.*;

/** The caller supplies biome identities and opaque generation settings separately. */
public final class BiomeLibrary<S> {
    /** Unbound configuration. Resolver coordinates and sizes use absolute quarts. */
    public interface BiomeSource {
        Stream<Identifier> collectPossibleBiomes();
        default Set<Identifier> possibleBiomes() {
            return collectPossibleBiomes().collect(java.util.stream.Collectors.toUnmodifiableSet());
        }
        NoiseBiomeResolver<Identifier> createResolver(Climate.Sampler sampler);
        default NoiseBiomeResolver<Identifier> createResolverForChunk(Climate.Sampler sampler,
                int minQuartX, int minQuartY, int minQuartZ, int quartSizeX, int quartSizeY, int quartSizeZ) {
            return createResolver(sampler);
        }
    }

    public interface Definition extends BiomeSource {
        MapCodec<? extends Definition> codec();
    }

    public static final class Types {
        private final InlineTypes<Definition> types = new InlineTypes<>("biome_source",
                Set.of("minecraft:fixed","minecraft:checkerboard","minecraft:multi_noise","minecraft:the_end"),
                Definition::codec);

        public Types register(Identifier key, MapCodec<? extends Definition> codec) {
            types.register(key,codec);
            return this;
        }
        public boolean supports(Identifier key) { return types.supports(key); }
        public Codec<Definition> freeze() { return types.freeze(); }
    }

    private record Source(List<Identifier> keys, Function<Climate.Sampler,NoiseBiomeResolver<Identifier>> bind)
            implements BiomeSource {
        private Source { keys = List.copyOf(keys); }
        public Stream<Identifier> collectPossibleBiomes() { return keys.stream(); }
        public NoiseBiomeResolver<Identifier> createResolver(Climate.Sampler sampler) { return bind.apply(sampler); }
    }

    private final Codec<Definition> types;
    private final Map<Identifier,S> settings;
    private final Map<Identifier,Climate.ParameterList<Identifier>> presets;

    public BiomeLibrary(Map<Identifier,S> settings, Iterable<DensityLibrary.Source> lists) {
        this(settings,lists,new Types().freeze());
    }

    public BiomeLibrary(Map<Identifier,S> settings, Iterable<DensityLibrary.Source> lists, Codec<Definition> types) {
        this.types = types;
        this.settings = Map.copyOf(settings);
        var result = new LinkedHashMap<Identifier,Climate.ParameterList<Identifier>>();
        for (var source : lists) {
            try {
                if (result.containsKey(source.id())) throw new IllegalArgumentException("Duplicate parameter list");
                result.put(source.id(),parameters(source.json().getAsJsonObject()));
            } catch (RuntimeException e) {
                throw new IllegalArgumentException(source.origin() + " [" + source.id() + "] $.biomes " + e.getMessage(),e);
            }
        }
        presets = Map.copyOf(result);
    }

    public S settings(Identifier id) {
        if (!settings.containsKey(id)) throw new IllegalArgumentException("Missing biome " + id);
        return settings.get(id);
    }

    private Identifier biome(JsonElement e) {
        var id = Identifier.parse(string(e,"biome"));
        settings(id);
        return id;
    }

    public NoiseBiomeResolver<Identifier> decode(JsonObject source, Climate.Sampler sampler) {
        return decode(source).createResolver(sampler);
    }

    public BiomeSource decode(JsonObject source) {
        String type = Identifier.parse(string(field(source,"type"),"type")).toString();
        return switch (type) {
            case "minecraft:fixed" -> {
                var fixed = new FixedBiomeSource<>(biome(field(source,"biome")));
                yield new Source(List.of(fixed.biome()),sampler -> fixed);
            }
            case "minecraft:checkerboard" -> {
                var ids = new ArrayList<Identifier>();
                for (var e : array(source,"biomes")) ids.add(biome(e));
                var board = new CheckerboardColumnBiomeSource<>(ids,source.has("scale") ? integer(source,"scale") : 2);
                yield new Source(ids,sampler -> board);
            }
            case "minecraft:multi_noise" -> {
                if (source.has("preset") == source.has("biomes")) throw new IllegalArgumentException("Expected $.preset or $.biomes");
                Climate.ParameterList<Identifier> list;
                if (source.has("preset")) {
                    var id = Identifier.parse(string(source.get("preset"),"preset"));
                    list = presets.get(id);
                    if (list == null) throw new IllegalArgumentException("Missing $.preset " + id);
                } else list = parameters(source);
                yield new Source(list.values().stream().map(Pair::getSecond).toList(),
                        sampler -> new MultiNoiseBiomeSource<>(list,sampler));
            }
            case "minecraft:the_end" -> {
                var keys = List.of(end("the_end"),end("end_highlands"),end("end_midlands"),
                        end("small_end_islands"),end("end_barrens"));
                yield new Source(keys,sampler -> new TheEndBiomeSource<>(keys.get(0),keys.get(1),keys.get(2),
                        keys.get(3),keys.get(4),sampler.erosion()));
            }
            default -> {
                var definition = types.parse(JsonOps.INSTANCE,source).getOrThrow(IllegalArgumentException::new);
                var keys = definition.possibleBiomes();
                if (keys.isEmpty()) throw new IllegalArgumentException("No biomes in " + type);
                keys.forEach(this::settings);
                yield definition;
            }
        };
    }

    private Identifier end(String path) {
        var id = Identifier.parse(path);
        settings(id);
        return id;
    }

    private Climate.ParameterList<Identifier> parameters(JsonObject json) {
        var entries = new ArrayList<Pair<Climate.ParameterPoint,Identifier>>();
        for (var e : array(json,"biomes")) {
            var entry = e.getAsJsonObject();
            var id = biome(field(entry,"biome"));
            var p = field(entry,"parameters").getAsJsonObject();
            float offset = value(p,"offset");
            if (offset < 0 || offset > 1) throw new IllegalArgumentException("$.offset outside [0,1]");
            var point = Climate.parameters(interval(p,"temperature"),interval(p,"humidity"),
                    interval(p,"continentalness"),interval(p,"erosion"),interval(p,"depth"),interval(p,"weirdness"),offset);
            for (var other : entries) {
                if (!other.getSecond().equals(id) && other.getFirst().overlaps(point)) {
                    throw new IllegalArgumentException("Overlapping parameters for " + id + " and " + other.getSecond());
                }
            }
            entries.add(Pair.of(point,id));
        }
        return new Climate.ParameterList<>(entries);
    }

    private static Climate.Parameter interval(JsonObject p, String key) {
        var v = field(p,key);
        float min, max;
        if (v.isJsonArray()) {
            var a = v.getAsJsonArray();
            if (a.size() != 2) throw new IllegalArgumentException("Expected two endpoints at $." + key);
            min = value(a.get(0),key);
            max = value(a.get(1),key);
        } else if (v.isJsonObject()) {
            min = value(v.getAsJsonObject(),"min");
            max = value(v.getAsJsonObject(),"max");
        } else min = max = value(v,key);
        if (min < -2 || max > 2 || min > max) throw new IllegalArgumentException("Invalid interval at $." + key);
        return Climate.Parameter.span(min,max);
    }
}
