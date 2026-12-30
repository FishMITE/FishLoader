/*
 * Copyright (c) NeoForged and contributors
 * SPDX-License-Identifier: LGPL-2.1-only
 */

package net.neoforged.neoforge.data.event;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.stream.Collectors;
import net.minecraft.SharedConstants;
import net.minecraft.core.HolderLookup;
import net.minecraft.data.DataGenerator;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.PathPackResources;
import net.minecraft.server.packs.resources.MultiPackResourceManager;
import net.minecraft.server.packs.resources.CloseableResourceManager;
import net.minecraft.server.packs.resources.ResourceManager;
import net.neoforged.neoforge.resource.ResourcePackLoader;

public final class DataGeneratorConfig implements AutoCloseable {
    private final Set<String> mods;
    private final Path path;
    private final Collection<Path> inputs;
    final CompletableFuture<HolderLookup.Provider> worldLookupProvider;
    final boolean dev;
    final boolean reports;
    final boolean validate;
    private final boolean flat;
    private final List<DataGenerator> generators = new ArrayList<>();
    final CloseableResourceManager clientResourceManager;
    final CloseableResourceManager serverResourceManager;

    public DataGeneratorConfig(
            final Set<String> mods,
            final Path path,
            final Collection<Path> inputs,
            final CompletableFuture<HolderLookup.Provider> worldLookupProvider,
            final boolean dev,
            final boolean reports,
            final boolean validate,
            final boolean flat,
            final DataGenerator vanillaGenerator,
            Collection<Path> existingPacks,
            Consumer<Consumer<PackResources>> vanillaClientAssets) {
        this.mods = Set.copyOf(mods);
        this.path = path;
        this.inputs = List.copyOf(inputs);
        this.worldLookupProvider = worldLookupProvider;
        this.dev = dev;
        this.reports = reports;
        this.validate = validate;
        this.flat = flat;
        SharedConstants.tryDetectVersion();
        this.clientResourceManager = createResourceManager(PackType.CLIENT_RESOURCES, existingPacks, vanillaClientAssets);
        try {
            this.serverResourceManager = createResourceManager(PackType.SERVER_DATA, existingPacks,
                    sink -> ResourcePackLoader.openVanillaPack(PackType.SERVER_DATA).ifPresent(sink));
        } catch (RuntimeException | Error failure) {
            closeAfterFailure(clientResourceManager, failure);
            throw failure;
        }

        if (mods.contains("minecraft") || mods.isEmpty()) {
            this.generators.add(vanillaGenerator);
        }
    }

    public ResourceManager getResourceManager(PackType type) {
        return switch (type) {
            case CLIENT_RESOURCES -> clientResourceManager;
            case SERVER_DATA -> serverResourceManager;
        };
    }

    public Collection<Path> getInputs() {
        return this.inputs;
    }

    public Set<String> getMods() {
        return this.mods;
    }

    public boolean isFlat() {
        return this.flat || getMods().size() == 1;
    }

    public DataGenerator makeGenerator(final Function<Path, Path> pathEnhancer, boolean uncached, String modId) {
        Path path = pathEnhancer.apply(this.path);
        final DataGenerator generator = uncached ? new DataGenerator.Uncached(path, modId) : new DataGenerator.Cached(path, SharedConstants.getCurrentVersion(), true, modId);
        this.generators.add(generator);
        return generator;
    }

    public void runAll() {
        Map<Path, List<DataGenerator>> paths = this.generators.stream().collect(Collectors.groupingBy(DataGenerator::getOutputFolder, LinkedHashMap::new, Collectors.toList()));

        paths.values().forEach(lst -> {
            DataGenerator parent = lst.getFirst();
            for (int x = 1; x < lst.size(); x++) {
                parent.merge(lst.get(x));
            }
            try {
                parent.run();
            } catch (IOException ex) {
                throw new UncheckedIOException(ex);
            }
        });
    }

    private CloseableResourceManager createResourceManager(PackType type, Collection<Path> existingPacks,
            Consumer<Consumer<PackResources>> vanilla) {
        List<PackResources> packs = new ArrayList<>();
        try {
            vanilla.accept(packs::add);
            for (Path root : existingPacks) {
                packs.add(new PathPackResources(root.getFileName().toString(), Optional.empty(), root));
            }
            packs.addAll(ResourcePackLoader.openModPacks(type, mods));
            return new MultiPackResourceManager(type, packs);
        } catch (RuntimeException | Error failure) {
            packs.forEach(pack -> closeAfterFailure(pack, failure));
            throw failure;
        }
    }

    private static void closeAfterFailure(AutoCloseable resource, Throwable failure) {
        try {
            resource.close();
        } catch (Exception | Error cleanup) {
            if (failure != cleanup) failure.addSuppressed(cleanup);
        }
    }

    @Override
    public void close() {
        try (clientResourceManager; serverResourceManager) {
            // Close in reverse creation order and retain both failures.
        }
    }
}
