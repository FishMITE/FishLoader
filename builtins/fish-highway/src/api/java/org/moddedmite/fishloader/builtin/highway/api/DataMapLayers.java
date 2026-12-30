package org.moddedmite.fishloader.builtin.highway.api;

import com.mojang.datafixers.util.Either;
import com.mojang.serialization.Codec;
import java.util.*;
import java.util.function.Consumer;
import net.minecraft.core.*;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.TagKey;
import net.neoforged.neoforge.common.conditions.ConditionalOps;
import net.neoforged.neoforge.registries.datamaps.*;

/** Shared decoder. World registries keep all mutable layer state in the pending snapshot. */
public final class DataMapLayers {
    private DataMapLayers() {}
    private static volatile List<DataMapType<?, ?>> dynamic = List.of();

    public static void bindDynamic(List<DataMapType<?, ?>> types) { dynamic = List.copyOf(types); }
    public static List<DataMapType<?, ?>> dynamic() { return dynamic; }

    public static Identifier path(DataMapType<?, ?> type) {
        var id = type.registryKey().identifier();
        return type.id().withPrefix((id.getNamespace().equals("minecraft") ? "" : id.getNamespace() + "/")
                + id.getPath() + "/");
    }

    public record Change(String target, String selector, String operation) {}

    public static final class Layer<R, T> {
        final MappedRegistry<R> registry;
        final DataMapType<R, T> type;
        final Codec<DataMapFile<T, R>> codec;
        final DataMapValueMerger<R, T> merger;
        final Map<ResourceKey<R>, T> values = new HashMap<>();
        final Map<ResourceKey<R>, Either<TagKey<R>, ResourceKey<R>>> sources = new HashMap<>();

        public Layer(MappedRegistry<R> registry, DataMapType<R, T> type) {
            this.registry = registry;
            this.type = type;
            codec = DataMapFile.codec(type.registryKey(), type);
            merger = type instanceof AdvancedDataMapType<R, T, ?> advanced
                    ? advanced.merger() : DataMapValueMerger.defaultMerger();
        }

        public void seed(ResourceKey<R> key, T value) {
            if (!registry.containsKey(key)) throw new IllegalArgumentException("Unknown data map default " + key);
            values.put(key, value);
            sources.put(key, Either.right(key));
        }

        public DataMapType<R,T> type() { return type; }

        public void stage(MappedRegistry.DataMaps.Batch batch) { batch.put(registry, type, values); }

        void resolve(ConditionalOps<?> ops, Either<TagKey<R>, ResourceKey<R>> source, boolean required, Consumer<ResourceKey<R>> action) {
            source.ifLeft(tag -> {
                if (required && type instanceof AdvancedDataMapType<R, T, ?> advanced && !advanced.supportsTags())
                    throw new IllegalArgumentException(type.id() + ": " + advanced.getNoTagsReason());
                var members = ops.conditionContext() instanceof net.neoforged.neoforge.common.conditions.ConditionContext context
                        ? context.getTag(tag) : registry.getTagOrEmpty(tag);
                for (var holder : members) action.accept(holder.unwrapKey().orElseThrow());
            }).ifRight(key -> {
                if (registry.containsKey(key)) action.accept(registry.resolve(key));
                else if (required) throw new IllegalArgumentException("Unknown target " + key + " for " + type.id());
            });
        }

        public <A> void apply(ConditionalOps<A> ops, A json) {
            apply(ops, json, ignored -> {});
        }

        public <A> void apply(ConditionalOps<A> ops, A json, Consumer<Change> trace) {
            var file = codec.parse(ops, json).getOrThrow();
            if (file.replace()) {
                trace.accept(new Change("*", "*", "clear"));
                values.clear();
                sources.clear();
            }
            // Tags first, then explicit IDs. JSON member order is irrelevant.
            var keys = new ArrayList<>(file.values().keySet());
            keys.sort(Comparator.comparing(k -> k.map(t -> "#" + t.location(), id -> "@" + id.identifier())));
            for (var source : keys) {
                var entry = file.values().get(source);
                String selector = source.map(t -> "#" + t.location(), k -> k.identifier().toString());
                if (entry.isEmpty()) {
                    trace.accept(new Change(selector, selector, "skip"));
                    continue;
                }
                var incoming = entry.get().carrier();
                resolve(ops, source, true, key -> {
                    var previous = values.get(key);
                    var value = previous == null || incoming.replace() ? incoming.value()
                            : merger.merge(registry, sources.get(key), previous, source, incoming.value());
                    values.put(key, Objects.requireNonNull(value, "Null data map result"));
                    sources.put(key, source);
                    trace.accept(new Change(key.identifier().toString(), selector, previous == null ? "add"
                            : incoming.replace() || !(type instanceof AdvancedDataMapType) ? "replace" : "merge"));
                });
            }
            for (var removal : file.removals()) {
                resolve(ops, removal.key(), false, key -> {
                    var previous = values.get(key);
                    if (previous == null) return;
                    var rest = removal.remover().flatMap(r -> r.remove(previous, registry, sources.get(key),
                            registry.getValueOrThrow(key)));
                    trace.accept(new Change(key.identifier().toString(), removal.key().map(t -> "#" + t.location(),
                            k -> k.identifier().toString()), rest.isPresent() ? "partial_remove" : "remove"));
                    if (rest.isPresent()) values.put(key, rest.get());
                    else {
                        values.remove(key);
                        sources.remove(key);
                    }
                });
            }
        }
    }
}
