package org.moddedmite.fishloader.builtin.highway.game.datagen;

import com.mojang.serialization.Codec;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import net.minecraft.core.registries.Registries;
import net.minecraft.core.registries.EmptyTagLookupWrapper;
import net.minecraft.core.registries.SingleRegistryBootstrap;
import net.minecraft.core.registries.MultiRegistryBootstrap;
import net.minecraft.core.*;
import net.minecraft.data.PackOutput;
import net.minecraft.data.worldgen.BootstrapContext;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.neoforged.neoforge.common.conditions.ICondition;
import net.neoforged.neoforge.common.data.DatapackBuiltinEntriesProvider;
import net.neoforged.neoforge.data.event.DatapackRegistryGatherer;
import net.neoforged.neoforge.data.event.GlobalDatapackRegistryGatherer;
import org.moddedmite.fishloader.builtin.highway.game.reload.DatapackRegistries;

/** Internal coordinator backing GatherDataRegistryEntriesEvent and GatherDataEvent.subpack. */
public final class RegistryGathererState {
    private final Map<ResourceKey<?>, Codec<?>> codecs = new LinkedHashMap<>();
    private Map<ResourceKey<? extends Registry<?>>, Map<ResourceKey<?>, List<ICondition>>> conditions = Map.of();
    private final RegistrySetBuilder builder = new RegistrySetBuilder();
    private final Map<String, ModRecord> mods = new LinkedHashMap<>();

    private static boolean reloadable(ResourceKey<? extends Registry<?>> key) {
        return key.equals(Registries.RECIPE) || key.equals(Registries.LOOT_TABLE)
                || key.equals(Registries.ADVANCEMENT) || DatapackRegistries.INSTANCE.reloadable(key);
    }

    @SuppressWarnings("unchecked")
    private static Codec<?> codec(ResourceKey<? extends Registry<?>> registryKey) {
        var key = (ResourceKey<Registry<Object>>) registryKey;
        return DatapackBuiltinEntriesProvider.builtinCodec(key)
                .or(() -> DatapackRegistries.INSTANCE.codec(key))
                .orElseThrow(() -> new IllegalArgumentException("Not a datapack registry: " + key
                        + ". Declare custom registries in NewDatapackRegistryEvent."));
    }

    private static final class ModRecord {
        final Set<String> namespaces = new LinkedHashSet<>();
        final Set<ResourceKey<?>> registries = new LinkedHashSet<>();
        final Set<ResourceKey<?>> registeredKeys = new LinkedHashSet<>();

        ModRecord(String modId) {
            namespaces.add(modId);
        }
    }

    private ModRecord mod(String modId) {
        return mods.computeIfAbsent(modId, ModRecord::new);
    }

    public GlobalDatapackRegistryGatherer view(String modId) {
        return view(modId, Set.of(modId));
    }

    private GlobalDatapackRegistryGatherer view(String modId, Set<String> namespaces) {
        Objects.requireNonNull(modId, "modId");
        var record = mod(modId);
        return new GlobalDatapackRegistryGatherer() {
            @Override
            public <T> DatapackRegistryGatherer add(ResourceKey<? extends Registry<T>> key, SingleRegistryBootstrap<T> bootstrap) {
                Objects.requireNonNull(bootstrap);
                codecs.computeIfAbsent(key, ignored -> codec(key));
                record.registries.add(key);
                builder.add(key, ctx -> bootstrap.run(tracking(ctx, record, namespaces)));
                return this;
            }

            @Override
            public DatapackRegistryGatherer add(MultiRegistryBootstrap bootstrap) {
                var keys = Set.copyOf(bootstrap.requestedRegistries());
                if (keys.stream().map(RegistryGathererState::reloadable).distinct().count() > 1)
                    throw new IllegalArgumentException("Requested registries must all be in the same layer: " + keys);
                var requested = new LinkedHashMap<ResourceKey<?>, Codec<?>>();
                for (var key : keys) requested.put(key, codec(key));
                codecs.putAll(requested);
                record.registries.addAll(keys);
                builder.add(new MultiRegistryBootstrap() {
                    public Set<ResourceKey<? extends Registry<?>>> requestedRegistries() { return keys; }

                    public void run(BootstrapGetter getter) {
                        bootstrap.run(new BootstrapGetter() {
                            public <T> BootstrapContext<T> get(ResourceKey<? extends Registry<T>> key) {
                                if (!keys.contains(key)) throw new IllegalArgumentException("Undeclared registry " + key);
                                return tracking(getter.get(key), record, namespaces);
                            }
                        });
                    }
                });
                return this;
            }

            @Override
            public DatapackRegistryGatherer gatherFor(String extraModId, String... moreModIds) {
                var selected = new LinkedHashSet<String>();
                addNamespace(selected, extraModId);
                for (var more : moreModIds) addNamespace(selected, more);
                record.namespaces.addAll(selected);
                return view(modId, Set.copyOf(selected));
            }
        };
    }

    private static void addNamespace(Set<String> namespaces, String namespace) {
        if (namespace == null || namespace.isEmpty() || !Identifier.isValidNamespace(namespace)) {
            throw new IllegalArgumentException("Invalid namespace: " + namespace);
        }
        namespaces.add(namespace);
    }

    public HolderLookup.Provider build() {
        return build(HolderLookup.Provider.EMPTY);
    }

    public HolderLookup.Provider build(HolderLookup.Provider parent) {
        if (codecs.isEmpty()) return parent;
        if (codecs.containsKey(Registries.ADVANCEMENT) && parent.lookup(Registries.DAMAGE_TYPE).isEmpty()) {
            var damage = new MappedRegistry<>(Registries.DAMAGE_TYPE);
            net.minecraft.world.damagesource.DamageTypes.builtins().forEach((key, message) ->
                    Registry.register(damage, key, new net.minecraft.world.damagesource.DamageType(message,
                            net.minecraft.world.damagesource.DamageScaling.WHEN_CAUSED_BY_LIVING_NON_PLAYER, 0)));
            parent = HolderLookup.Provider.create(damage.freeze()).withFallback(parent);
        }

        // A subpack extending an existing table needs a patch. Its inherited entries
        // are available for references but do not belong to the subpack output.
        var context = HolderLookup.Provider.create(parent.listRegistries().filter(r -> !codecs.containsKey(r.key())));
        var cloners = new Cloner.Factory();
        codecs.forEach((key, codec) -> addCloner(cloners, key, codec));
        var patch = builder.buildPatch(EmptyTagLookupWrapper.wrap(context), parent, cloners);
        for (var table : patch.patches().listRegistries().filter(r -> codecs.containsKey(r.key())).toList()) {
            table.listElements().filter(holder -> !holder.isBound()).findFirst().ifPresent(holder -> {
                throw new IllegalStateException("No value registered for " + holder.key());
            });
        }
        conditions = patch.patchesWithConditions().conditionsByRegistry();
        return patch.full();
    }

    @SuppressWarnings("unchecked")
    private static <T> void addCloner(Cloner.Factory factory, ResourceKey<?> key, Codec<T> codec) {
        factory.addCodec((ResourceKey<Registry<T>>) key, codec);
    }

    private static <T> BootstrapContext<T> tracking(BootstrapContext<T> ctx, ModRecord record, Set<String> namespaces) {
        return new BootstrapContext<>() {
            @Override
            public Holder.Reference<T> register(ResourceKey<T> name, T value) {
                return register(name, value, new ICondition[0]);
            }

            @Override
            public Holder.Reference<T> register(ResourceKey<T> name, T value, ICondition... conditions) {
                var ref = ctx.register(name, value, conditions);
                if (!namespaces.contains(name.identifier().getNamespace())) return ref;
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
        };
    }

    public boolean hasEntries(String modId) {
        var record = mods.get(modId);
        return record != null && !record.registeredKeys.isEmpty();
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
        for (var key : record.registeredKeys) {
            var guards = conditions.getOrDefault(key.registryKey(), Map.of()).get(key);
            if (guards != null) provider.withConditions(key, guards.toArray(ICondition[]::new));
        }
        return provider;
    }
}
