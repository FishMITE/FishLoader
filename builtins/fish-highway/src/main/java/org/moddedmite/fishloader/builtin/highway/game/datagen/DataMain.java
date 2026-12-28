package org.moddedmite.fishloader.builtin.highway.game.datagen;

import java.nio.file.Path;
import java.util.*;
import net.minecraft.core.RegistrySetBuilder;
import net.minecraft.data.*;
import net.neoforged.neoforge.data.event.GatherDataEvent;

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
        var generator = new DataGenerator(new PackOutput(Objects.requireNonNull(output,"--output")),
                new net.neoforged.neoforge.common.data.ExistingFileHelper(existing));
        var files = generator.getExistingFileHelper();
        files.includeClient(client);
        if (dependencies != null) files.dependencyList(dependencies);
        var mods = new TreeMap<String,DataEntrypoint>();
        for (var entry : ServiceLoader.load(DataEntrypoint.class)) {
            String id = entry.modId();
            if (!id.matches("[a-z0-9_-]+") || mods.putIfAbsent(id,entry) != null)
                throw new IllegalArgumentException("Invalid or duplicate datagen mod " + id);
        }
        if (mods.isEmpty() || mod != null && !mods.containsKey(mod))
            throw new IllegalArgumentException("No matching datagen entrypoint " + mod);
        var conditions = net.neoforged.neoforge.registries.NeoForgeRegistries.CONDITION_SERIALIZERS;
        for (var entry : mods.values()) entry.registerConditions(conditions);
        conditions.freeze();
        var builder = new RegistrySetBuilder();
        for (var entry : mods.values()) entry.bootstrap(builder);
        var lookup = builder.build();
        for (var entry : mods.values()) {
            String id = entry.modId();
            if (mod != null && !mod.equals(id)) continue;
            var bus = org.moddedmite.fishloader.api.event.ModEvents.createBus();
            entry.registerDataListeners(bus);
            if (server) bus.post(new GatherDataEvent.Server(generator,id,lookup));
            if (client) bus.post(new GatherDataEvent.Client(generator,id,lookup));
            if (server) generator.completeScope(id + "/server");
            if (client) generator.completeScope(id + "/client");
        }
        generator.run(check);
        files.diagnostics().forEach(System.out::println);
    }
}
