package org.moddedmite.fishloader.builtin.highway.game.datagen;

import com.mojang.serialization.Codec;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;
import net.minecraft.core.*;
import net.minecraft.data.PackOutput;
import net.minecraft.data.worldgen.BootstrapContext;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.neoforged.neoforge.common.conditions.ICondition;
import net.neoforged.neoforge.common.data.DatapackBuiltinEntriesProvider;
import net.neoforged.neoforge.data.event.DatapackRegistryGatherer;

/** Internal coordinator backing GatherDataRegistryEntriesEvent and GatherDataEvent.subpack. */
public final class RegistryGathererState {
    private final Map<ResourceKey<?>, Codec<?>> codecs = new LinkedHashMap<>();
    private final Map<ResourceKey<?>, List<BootstrapEntry<?>>> bootstraps = new LinkedHashMap<>();
    private final Map<String, ModRecord> mods = new LinkedHashMap<>();

    private record BootstrapEntry<T>(String modId, Consumer<BootstrapContext<T>> bootstrap) {}

    private static final class ModRecord {
        final Set<String> namespaces = new LinkedHashSet<>();
        final Set<ResourceKey<?>> registries = new LinkedHashSet<>();
        final Set<ResourceKey<?>> registeredKeys = new LinkedHashSet<>();
        final Map<ResourceKey<?>, List<ICondition>> conditions = new LinkedHashMap<>();

        ModRecord(String modId) {
            namespaces.add(modId);
        }
    }

    private ModRecord mod(String modId) {
        return mods.computeIfAbsent(modId, ModRecord::new);
    }

    public DatapackRegistryGatherer view(String modId) {
        Objects.requireNonNull(modId, "modId");
        var record = mod(modId);
        return new DatapackRegistryGatherer() {
            @Override
            public <T> DatapackRegistryGatherer add(ResourceKey<? extends Registry<T>> key, Consumer<BootstrapContext<T>> bootstrap) {
                @SuppressWarnings("unchecked")
                var resolved = (Codec<T>) codecs.get(key);
                if (resolved == null) {
                    resolved = DatapackBuiltinEntriesProvider.builtinCodec(key)
                            .orElseThrow(() -> new IllegalArgumentException("No built-in codec for registry " + key + "; pass a Codec explicitly"));
                }
                return add(key, resolved, bootstrap);
            }

            @Override
            public <T> DatapackRegistryGatherer add(ResourceKey<? extends Registry<T>> key, Codec<T> codec, Consumer<BootstrapContext<T>> bootstrap) {
                Objects.requireNonNull(key, "key");
                Objects.requireNonNull(codec, "codec");
                Objects.requireNonNull(bootstrap, "bootstrap");
                var existing = codecs.putIfAbsent(key, codec);
                if (existing != null && existing != codec) {
                    throw new IllegalArgumentException("Conflicting codec for registry " + key);
                }
                record.registries.add(key);
                bootstraps.computeIfAbsent(key, ignored -> new ArrayList<>())
                        .add(new BootstrapEntry<>(modId, bootstrap));
                return this;
            }

            @Override
            public DatapackRegistryGatherer withConditions(ResourceKey<?> entryKey, ICondition... conditions) {
                Objects.requireNonNull(entryKey, "entryKey");
                record.conditions.computeIfAbsent(entryKey, ignored -> new ArrayList<>())
                        .addAll(List.of(conditions));
                return this;
            }

            @Override
            public DatapackRegistryGatherer gatherFor(String extraModId, String... moreModIds) {
                addNamespace(record, extraModId);
                for (var more : moreModIds) addNamespace(record, more);
                return this;
            }
        };
    }

    private static void addNamespace(ModRecord record, String namespace) {
        if (namespace == null || namespace.isEmpty() || !Identifier.isValidNamespace(namespace)) {
            throw new IllegalArgumentException("Invalid namespace: " + namespace);
        }
        record.namespaces.add(namespace);
    }

    public HolderLookup.Provider build() {
        return build(HolderLookup.Provider.EMPTY);
    }

    public HolderLookup.Provider build(HolderLookup.Provider parent) {
        var builder = new RegistrySetBuilder();
        for (var entry : bootstraps.entrySet()) {
            addToBuilder(builder, entry.getKey(), entry.getValue());
        }
        if (parent.listRegistryKeys().noneMatch(bootstraps::containsKey)) return builder.build(parent);

        // A subpack extending an existing table needs a patch. Its inherited entries
        // are available for references but do not belong to the subpack output.
        var context = HolderLookup.Provider.create(parent.listRegistries().filter(r -> !bootstraps.containsKey(r.key())));
        var cloners = new Cloner.Factory();
        codecs.forEach((key, codec) -> addCloner(cloners, key, codec));
        return builder.buildPatch(context, parent, cloners).full();
    }

    @SuppressWarnings("unchecked")
    private static <T> void addCloner(Cloner.Factory factory, ResourceKey<?> key, Codec<T> codec) {
        factory.addCodec((ResourceKey<Registry<T>>) key, codec);
    }

    @SuppressWarnings("unchecked")
    private <T> void addToBuilder(RegistrySetBuilder builder, ResourceKey<?> key, List<BootstrapEntry<?>> entries) {
        var regKey = (ResourceKey<Registry<T>>) key;
        builder.add(regKey, ctx -> {
            for (var entry : entries) {
                var record = mod(entry.modId());
                var typed = (BootstrapEntry<T>) entry;
                typed.bootstrap().accept(new BootstrapContext<>() {
                    @Override
                    public Holder.Reference<T> register(ResourceKey<T> name, T value) {
                        return register(name, value, new ICondition[0]);
                    }

                    @Override
                    public Holder.Reference<T> register(ResourceKey<T> name, T value, ICondition... conditions) {
                        var ref = ctx.register(name, value, conditions);
                        if (conditions.length > 0) record.conditions.put(name, List.of(conditions));
                        record.registeredKeys.add(name);
                        return ref;
                    }

                    @Override
                    public <U> net.minecraft.core.HolderGetter<U> lookup(ResourceKey<? extends Registry<? extends U>> registry) {
                        return ctx.lookup(registry);
                    }

                    @Override
                    public <U> java.util.stream.Stream<Holder.Reference<U>> listContextElements(ResourceKey<? extends Registry<? extends U>> key) {
                        return ctx.listContextElements(key);
                    }

                    @Override
                    public <U> Optional<HolderLookup<U>> holderLookup(ResourceKey<? extends Registry<? extends U>> key) {
                        return ctx.holderLookup(key);
                    }
                });
            }
        });
    }

    public boolean hasEntries(String modId) {
        var record = mods.get(modId);
        return record != null && (!record.registeredKeys.isEmpty() || !record.conditions.isEmpty());
    }

    @SuppressWarnings("unchecked")
    public DatapackBuiltinEntriesProvider createProvider(String modId, PackOutput output, CompletableFuture<HolderLookup.Provider> lookup) {
        var record = mod(modId);
        var provider = new DatapackBuiltinEntriesProvider(output, lookup, record.namespaces, record.registeredKeys);
        for (var regKey : record.registries) {
            var key = (ResourceKey<Registry<Object>>) regKey;
            var codec = (Codec<Object>) codecs.get(regKey);
            provider.add(key, codec);
        }
        record.conditions.forEach((key, guards) -> provider.withConditions(key, guards.toArray(ICondition[]::new)));
        return provider;
    }
}
