package org.moddedmite.fishloader.builtin.highway.game.datagen;

import java.nio.file.Path;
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
public final class DataMain {
    private DataMain() {}

    public static void main(String[] args) throws Exception {
        var options = new ArrayDeque<>(List.of(args));
        boolean server = false, client = false, check = false;
        var targets = new LinkedHashSet<String>();
        boolean flat = false, uncached = false;
        var existing = new ArrayList<Path>();
        var inputs = new ArrayList<Path>();
        boolean dev = false, reports = false;
        Path output = null;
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
                case "--existing" -> existing.add(Path.of(options.remove()));
                case "--mod" -> SharedOutput.addMods(targets, options.remove());
                case "--flat" -> flat = true;
                case "--uncached" -> uncached = true;
                default -> throw new IllegalArgumentException("Unknown option " + option);
            }
        }
        if (server == client) throw new IllegalArgumentException("Specify exactly one of --server and --client");
        if (targets.isEmpty() || targets.contains("minecraft"))
            throw new UnsupportedOperationException("R196 has no vanilla data generator. Specify --mod for mod generation.");
        String side = server ? "server" : "client";
        Path root = Objects.requireNonNull(output, "--output").toAbsolutePath().normalize();
        // HashCache purges everything under its root. Protocol 3 launches each side in its own work directory.
        if (root.getNameCount() < 4 || !root.equals(Path.of("resources").toAbsolutePath().normalize())
                || !root.getParent().endsWith(side) || !root.getParent().getParent().getParent().endsWith("datagen-workers"))
            throw new IllegalArgumentException("Expected an isolated datagen worker output, got " + root);
        var publication = new SharedOutput(new PackOutput(root));
        publication.checked(root.resolve(".cache"));
        publication.invalidate();

        var aliases = new HashMap<String, String>();
        RegistryBootstrap.beginDataGeneration(() -> {
            for (var entry : ServiceLoader.load(DataEntrypoint.class)) {
                String id = entry.modId();
                if (!id.matches("[a-z0-9_-]+") || aliases.putIfAbsent(entry.modContainerId(), id) != null)
                    throw new IllegalArgumentException("Invalid or duplicate datagen entrypoint " + id);
                entry.registerDataListeners(ModEvents.get(entry.modContainerId()));
            }
        });

        var owners = new LinkedHashMap<String, ModContainer>();
        var selected = new LinkedHashSet<String>();
        var registryState = new RegistryGathererState();
        ModEvents.broadcastWithOwner(container -> {
            String id = aliases.getOrDefault(container, container);
            var owner = ModEvents.container(container);
            if (owners.putIfAbsent(id, owner) != null) throw new IllegalArgumentException("Duplicate datagen mod " + id);
            if (targets.contains(id)) selected.add(container);
            return new GatherDataRegistryEntriesEvent(owner, registryState.view(id));
        });
        if (!owners.keySet().containsAll(targets)) {
            targets.removeAll(owners.keySet());
            throw new IllegalArgumentException("Unknown datagen mods " + targets);
        }

        var lookup = registryState.build(HolderLookup.Provider.builtins());
        var lookupFuture = CompletableFuture.completedFuture(lookup);
        var workers = new LinkedHashMap<Path, WorkerOutput>();
        try (var config = new DataGeneratorConfig(selected, root, inputs, lookupFuture, dev, reports, check,
                flat, null, existing, sink -> ResourcePackLoader.openVanillaPack(PackType.CLIENT_RESOURCES).ifPresent(sink))) {
            for (var entry : owners.entrySet()) {
                String id = entry.getKey();
                if (!targets.contains(id)) continue;
                var owner = entry.getValue();
                var generator = config.makeGenerator(p -> config.isFlat() ? p : p.resolve(id), uncached, id);
                Path directory = generator.getOutputFolder();
                publication.checked(directory.resolve(".cache"));
                var worker = workers.computeIfAbsent(directory, path -> {
                    var files = new ExistingFileHelper(existing);
                    files.includeClient(side.equals("client"));
                    files.useResourceManager(config::getResourceManager);
                    files.useRegistration(lookup, org.moddedmite.fishloader.api.Loader.getInstance()::hasMod);
                    return new WorkerOutput(path, files, side);
                });
                generator.setOutputDecorator(worker);
                var mainPack = generator.getPackGenerator(true, id + "-global");
                if (registryState.hasEntries(id)) {
                    mainPack.addProvider(pack -> registryState.createProvider(id, pack, lookupFuture));
                }
                if (server) owner.getEventBus().post(new GatherDataEvent.Server(owner, generator, id, mainPack, config));
                else owner.getEventBus().post(new GatherDataEvent.Client(owner, generator, id, mainPack, config));
            }
            config.runAll();
            for (var worker : workers.values()) worker.validate();
        }
        publication.writeManifest(workers.values().stream().flatMap(worker -> worker.entries().stream()).toList());
    }
}
