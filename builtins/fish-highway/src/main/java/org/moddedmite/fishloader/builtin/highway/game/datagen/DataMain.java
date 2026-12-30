package org.moddedmite.fishloader.builtin.highway.game.datagen;

import java.nio.file.Path;
import java.io.IOException;
import net.minecraft.resources.Identifier;
import net.neoforged.neoforge.common.conditions.ICondition;
import net.neoforged.neoforge.common.data.ExistingFileHelper;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import net.minecraft.data.*;
import net.minecraft.core.HolderLookup;
import net.minecraft.server.packs.PackType;
import net.neoforged.fml.ModContainer;
import net.neoforged.neoforge.data.event.DataGeneratorConfig;
import net.neoforged.neoforge.resource.ResourcePackLoader;
import org.moddedmite.fishloader.api.event.ModEvents;
import org.moddedmite.fishloader.builtin.highway.game.registry.RegistryBootstrap;
import net.neoforged.neoforge.data.event.GatherDataEvent;
import net.neoforged.neoforge.data.event.GatherDataRegistryEntriesEvent;

/** Runs one side in its own JVM. Publication is a separate build task. */
public final class DataMain extends DataGenerator {
    private final ExistingFileHelper existing;
    private final boolean check;
    private final Set<String> complete = new HashSet<>();
    private final Map<String, Path> prefixes = new HashMap<>();

    public DataMain(Path root, ExistingFileHelper existing, boolean check) {
        super(root.toAbsolutePath().normalize(), null);
        this.existing = existing;
        this.check = check;
    }

    @Override
    public PackGenerator getPackGenerator(boolean run, String prefix, PackOutput output) {
        Path root = getOutputFolder();
        Path target = output.getOutputFolder().toAbsolutePath().normalize();
        if (!target.startsWith(root)) throw new IllegalArgumentException("Unsafe subpack path " + target);
        if (!target.equals(root)) prefixes.put(prefix, root.relativize(target));
        return super.getPackGenerator(run, prefix, output);
    }

    @Override
    public void run() throws IOException {
        var batch = new SharedOutput(vanillaPackOutput);
        existing.resetReferences();
        getProvidersView().forEach((id, provider) -> {
            Path subpack = prefixes.entrySet().stream()
                    .filter(entry -> id.startsWith(entry.getKey() + "/"))
                    .max(Comparator.comparingInt(entry -> entry.getKey().length()))
                    .map(Map.Entry::getValue).orElse(null);
            provider.run(tracking(id, subpack, batch.forProvider(id), List.of())).join();
        });
        existing.validate(vanillaPackOutput, batch.generated());
        batch.finish(getProvidersView().keySet(), complete, check);
    }

    private CachedOutput tracking(String owner, Path subpackPrefix, CachedOutput delegate, List<ICondition> conditions) {
        return new CachedOutput() {
            public CachedOutput withConditions(List<ICondition> extra) {
                return extra.isEmpty() ? this : tracking(owner, subpackPrefix, delegate,
                        java.util.stream.Stream.concat(conditions.stream(), extra.stream()).toList());
            }
            public void writeIfNeeded(Path path, byte[] bytes, com.google.common.hash.HashCode hash) throws IOException {
                delegate.writeIfNeeded(path, bytes, hash);
            }
            public void file(Identifier source, String field, Path path) {
                existing.file(owner + " " + source + " " + field, path, conditions, subpackPrefix);
            }
            public void registry(Identifier source, String field, String registry, Identifier id, boolean tag, boolean optional) {
                existing.registry(owner + " " + source + " " + field, registry, id, tag, optional, conditions);
            }
        };
    }

    public static final class Registered {
        public static void main(String[] args) throws Exception {
            RegistryBootstrap.beginDataGeneration();
            generate(args, HolderLookup.Provider.builtins());
        }
    }

    // Protocol 2 standalone workers do not have a game classpath.
    public static void main(String[] args) throws Exception {
        generate(args, null);
    }

    private static void generate(String[] args, HolderLookup.Provider registered) throws Exception {
        net.minecraft.SharedConstants.tryDetectVersion();
        var options = new ArrayDeque<>(List.of(args));
        boolean server = false, client = false, check = false;
        String mod = null;
        var existing = new ArrayList<Path>();
        var inputs = new ArrayList<Path>();
        boolean dev = false, reports = false;
        Path output = null, dependencies = null;
        while (!options.isEmpty()) {
            String option = options.remove();
            switch (option) {
                case "--server" -> server = true;
                case "--client" -> client = true;
                case "--input" -> inputs.add(Path.of(options.remove()));
                case "--dev" -> dev = true;
                case "--reports" -> reports = true;
                case "--validate" -> check = true;
                case "--output" -> output = Path.of(options.remove());
                case "--dependencies" -> dependencies = Path.of(options.remove());
                case "--existing" -> existing.add(Path.of(options.remove()));
                case "--mod" -> mod = options.remove();
                default -> throw new IllegalArgumentException("Unknown option " + option);
            }
        }
        if (server == client) throw new IllegalArgumentException("Specify exactly one of --server and --client");
        var files = new ExistingFileHelper(existing);
        var generator = new DataMain(Objects.requireNonNull(output, "--output"), files, false);
        var rootOutput = generator.vanillaPackOutput;
        files.includeClient(client);
        if (dependencies != null) {
            if (registered != null) throw new IllegalArgumentException("--dependencies requires standalone generation");
            files.dependencyList(dependencies);
        }
        var mods = new TreeMap<String, DataEntrypoint>();
        for (var entry : ServiceLoader.load(DataEntrypoint.class)) {
            String id = entry.modId();
            if (!id.matches("[a-z0-9_-]+") || mods.putIfAbsent(id, entry) != null)
                throw new IllegalArgumentException("Invalid or duplicate datagen mod " + id);
        }
        if (mods.isEmpty() || mod != null && !mods.containsKey(mod))
            throw new IllegalArgumentException("No matching datagen entrypoint " + mod);
        if (registered == null) {
            ModEvents.initialize(List.copyOf(mods.keySet()));
            var conditions = net.neoforged.neoforge.registries.NeoForgeRegistries.CONDITION_SERIALIZERS;
            for (var entry : mods.values()) entry.registerConditions(conditions);
            conditions.freeze();
        }

        var owners = new LinkedHashMap<String, ModContainer>();
        var selected = new LinkedHashSet<String>();
        var registryState = new RegistryGathererState();
        for (var entry : mods.values()) {
            String id = entry.modId();
            var owner = ModEvents.container(registered == null ? id : entry.modContainerId());
            owners.put(id, owner);
            if (mod == null || mod.equals(id)) selected.add(owner.getModId());
            var bus = owner.getEventBus();
            entry.registerDataListeners(bus);
            bus.post(new GatherDataRegistryEntriesEvent(id, registryState.view(id)));
        }
        var lookup = registryState.build(registered == null ? files.registrationLookup() : registered);
        var lookupFuture = CompletableFuture.completedFuture(lookup);
        try (var config = new DataGeneratorConfig(selected, output, inputs, lookupFuture, dev, reports, check,
                true, generator, existing, sink -> ResourcePackLoader.openVanillaPack(PackType.CLIENT_RESOURCES).ifPresent(sink))) {
            if (registered != null) files.useRegistration(lookup, config::getResourceManager);
            for (var entry : owners.entrySet()) {
                String id = entry.getKey();
                if (mod != null && !mod.equals(id)) continue;
                var owner = entry.getValue();
                var modOutput = rootOutput.withModId(id);
                if (server) {
                    if (registryState.hasEntries(id)) {
                        generator.getPackGenerator(true, id + "/server", modOutput)
                                .addProvider(pack -> registryState.createProvider(id, pack, lookupFuture));
                    }
                    owner.getEventBus().post(new GatherDataEvent.Server(owner, generator, id, modOutput, config));
                } else {
                    owner.getEventBus().post(new GatherDataEvent.Client(owner, generator, id, modOutput, config));
                }
            }
            generator.complete.add("");
            generator.run();
        }
        files.diagnostics().forEach(System.out::println);
    }
}
