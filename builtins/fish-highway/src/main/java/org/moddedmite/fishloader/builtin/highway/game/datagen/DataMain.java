package org.moddedmite.fishloader.builtin.highway.game.datagen;

import java.nio.file.Path;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import net.minecraft.data.*;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.data.event.GatherDataEvent;
import net.neoforged.neoforge.data.event.GatherDataRegistryEntriesEvent;

public final class DataMain {
    public static void main(String[] args) throws Exception {
        var options = new ArrayDeque<>(List.of(args));
        boolean server = false, client = false, check = false;
        String mod = null;
        var existing = new ArrayList<Path>();
        Path output = null, dependencies = null;
        while (!options.isEmpty()) {
            String option = options.remove();
            switch (option) {
                case "--server" -> server = true;
                case "--client" -> client = true;
                case "--all" -> server = client = true;
                case "--validate" -> check = true;
                case "--output" -> output = Path.of(options.remove());
                case "--dependencies" -> dependencies = Path.of(options.remove());
                case "--existing" -> existing.add(Path.of(options.remove()));
                case "--mod" -> mod = options.remove();
                default -> throw new IllegalArgumentException("Unknown option " + option);
            }
        }
        if (!server && !client) server = client = true;
        var rootOutput = new PackOutput(Objects.requireNonNull(output, "--output"));
        var generator = new DataGenerator(rootOutput,
                new net.neoforged.neoforge.common.data.ExistingFileHelper(existing));
        var files = generator.getExistingFileHelper();
        files.includeClient(client);
        if (dependencies != null) files.dependencyList(dependencies);
        var mods = new TreeMap<String, DataEntrypoint>();
        for (var entry : ServiceLoader.load(DataEntrypoint.class)) {
            String id = entry.modId();
            if (!id.matches("[a-z0-9_-]+") || mods.putIfAbsent(id, entry) != null)
                throw new IllegalArgumentException("Invalid or duplicate datagen mod " + id);
        }
        if (mods.isEmpty() || mod != null && !mods.containsKey(mod))
            throw new IllegalArgumentException("No matching datagen entrypoint " + mod);
        var conditions = net.neoforged.neoforge.registries.NeoForgeRegistries.CONDITION_SERIALIZERS;
        for (var entry : mods.values()) entry.registerConditions(conditions);
        conditions.freeze();

        var buses = new LinkedHashMap<String, IEventBus>();
        var registryState = new RegistryGathererState();
        for (var entry : mods.values()) {
            String id = entry.modId();
            var bus = org.moddedmite.fishloader.api.event.ModEvents.createBus();
            entry.registerDataListeners(bus);
            buses.put(id, bus);
            bus.post(new GatherDataRegistryEntriesEvent(id, registryState.view(id)));
        }
        var lookup = registryState.build(files.registrationLookup());
        var lookupFuture = CompletableFuture.completedFuture(lookup);

        for (var entry : mods.values()) {
            String id = entry.modId();
            if (mod != null && !mod.equals(id)) continue;
            var bus = buses.get(id);
            var modOutput = rootOutput.withModId(id);
            if (server) {
                if (registryState.hasEntries(id)) {
                    generator.addProvider(id + "/server", registryState.createProvider(id, modOutput, lookupFuture));
                }
                bus.post(new GatherDataEvent.Server(generator, id, modOutput, lookup, check));
                generator.completeScope(id + "/server");
            }
            if (client) {
                bus.post(new GatherDataEvent.Client(generator, id, modOutput, lookup, check));
                generator.completeScope(id + "/client");
            }
        }
        generator.run(check);
        files.diagnostics().forEach(System.out::println);
    }
}
