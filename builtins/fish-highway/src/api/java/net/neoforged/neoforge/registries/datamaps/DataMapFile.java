package net.neoforged.neoforge.registries.datamaps;

import com.mojang.datafixers.util.Either;
import com.mojang.datafixers.util.Pair;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import java.util.function.Function;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.minecraft.core.Registry;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.TagKey;
import net.neoforged.neoforge.common.conditions.ConditionalOps;
import net.neoforged.neoforge.common.conditions.WithConditions;

/** One resource layer. Empty optionals are entries filtered by their conditions. */
public record DataMapFile<T, R>(
        boolean replace,
        Map<Either<TagKey<R>, ResourceKey<R>>, Optional<WithConditions<DataMapEntry<T>>>> values,
        List<DataMapEntry.Removal<T, R>> removals) {
    public DataMapFile {
        values = Map.copyOf(values);
        removals = List.copyOf(removals);
    }

    public static <T, R> Codec<DataMapFile<T, R>> codec(ResourceKey<Registry<R>> registry, DataMapType<R, T> type) {
        if (!registry.equals(type.registryKey())) throw new IllegalArgumentException("Foreign data map " + type.id());
        var key = Codec.either(TagKey.hashedCodec(registry), ResourceKey.codec(registry)
                .validate(k -> k.identifier().getPath().isEmpty()
                        ? DataResult.error(() -> "Empty data map target")
                        : DataResult.success(k)));
        var value = ConditionalOps.createConditionalCodecWithConditions(DataMapEntry.codec(type));
        Codec<DataMapEntry.Removal<T, R>> removal = key.xmap(DataMapEntry.Removal::new, DataMapEntry.Removal::key);
        Codec<List<DataMapEntry.Removal<T, R>>> removals = removal.listOf();
        if (type instanceof AdvancedDataMapType<R, T, ?> advanced) {
            var keyed = Codec.unboundedMap(key, DataMapEntry.Removal.removerCodec(advanced));
            var list = Codec.either(DataMapEntry.Removal.codec(key, type), removal)
                    .xmap(e -> e.map(Function.identity(), Function.identity()), Either::left).listOf();
            removals = Codec.either(list, keyed).xmap(e -> e.map(Function.identity(), map ->
                    map.entrySet().stream().map(row -> new DataMapEntry.Removal<T, R>(
                            row.getKey(), Optional.of(row.getValue()))).toList()), Either::left);
        }
        return Codec.mapPair(Codec.BOOL.optionalFieldOf("replace", false),
                Codec.mapPair(Codec.unboundedMap(key, value).fieldOf("values"),
                        removals.optionalFieldOf("remove", List.of()))).codec().xmap(
                pair -> new DataMapFile<>(pair.getFirst(), pair.getSecond().getFirst(), pair.getSecond().getSecond()),
                file -> Pair.of(file.replace, Pair.of(file.values, file.removals)));
    }
}
