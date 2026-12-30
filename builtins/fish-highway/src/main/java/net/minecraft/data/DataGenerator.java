package net.minecraft.data;

import com.google.common.base.Stopwatch;
import java.io.IOException;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import net.minecraft.WorldVersion;

import net.neoforged.neoforge.data.event.PackGatherer;

public abstract class DataGenerator {
    private static final System.Logger LOGGER = System.getLogger(DataGenerator.class.getName());
    protected final PackOutput vanillaPackOutput;
    protected final Set<String> allProviderIds = new HashSet<>();
    protected final Map<String, DataProvider> providersToRun = new LinkedHashMap<>();
    // A provider name is not a path. Keep its actual pack when merging subpacks.
    private final Map<String, PackOutput> providerOutputs = new LinkedHashMap<>();
    // Fish workers observe even cache hits to revalidate references and record publication ownership.
    @FunctionalInterface
    public interface OutputDecorator {
        CachedOutput wrap(String providerId, PackOutput pack, CachedOutput output);
    }

    private OutputDecorator decorator = (id, pack, output) -> output;

    public final void setOutputDecorator(OutputDecorator decorator) {
        this.decorator = java.util.Objects.requireNonNull(decorator);
    }

    protected final CachedOutput outputFor(String id, CachedOutput output) {
        return decorator.wrap(id, providerOutputs.get(id), output);
    }

    /// Neo: holds the mod ID for which this generator is used
    private final String modId;

    /// @deprecated Neo: use [#DataGenerator(Path, String)] instead
    @Deprecated
    public DataGenerator(Path output) {
        this(output, null);
    }

    /// Neo: constructor overload with mod ID context
    public DataGenerator(Path output, String modId) {
        this.modId = modId;
        if (modId != null) {
            this.vanillaPackOutput = new PackOutput(output).withModId(modId);
        } else
        this.vanillaPackOutput = new PackOutput(output);
    }

    public abstract void run() throws IOException;

    public DataGenerator.PackGenerator getVanillaPack(boolean toRun) {
        return new DataGenerator.PackGenerator(toRun, "vanilla", this.vanillaPackOutput);
    }

    public DataGenerator.PackGenerator getBuiltinDatapack(boolean toRun, String packId) {
        Path packOutputDir = this.vanillaPackOutput.getOutputFolder(PackOutput.Target.DATA_PACK).resolve("minecraft").resolve("datapacks").resolve(packId);
        return new DataGenerator.PackGenerator(toRun, packId, new PackOutput(packOutputDir));
    }

    /// Neo: {@return a pack generator for a builtin datapack with the given pack ID under the given namespace}
    public PackGenerator getBuiltinDatapack(boolean run, String namespace, String packId) {
        Path packPath = this.vanillaPackOutput.getOutputFolder(PackOutput.Target.DATA_PACK).resolve(namespace).resolve("datapacks").resolve(packId);
        return new PackGenerator(run, namespace + '_' + packId, new PackOutput(packPath));
    }

    /// Neo: {@return a pack generator with the given provider prefix, writing to the base output}
    public PackGenerator getPackGenerator(boolean run, String providerPrefix) {
        return this.getPackGenerator(run, providerPrefix, this.vanillaPackOutput);
    }

    /// Neo: {@return a pack generator with the given provider prefix, writing to the given path}
    public PackGenerator getPackGenerator(boolean run, String providerPrefix, String path) {
        return this.getPackGenerator(run, providerPrefix, new PackOutput(this.vanillaPackOutput.getOutputFolder().resolve(path)));
    }

    /// Neo: {@return a pack generator with the given provider prefix, writing to the given output}
    public PackGenerator getPackGenerator(boolean run, String providerPrefix, PackOutput output) {
        return new PackGenerator(run, providerPrefix, output);
    }

    /// Neo: {@return an unmodifiable view of the data providers to be run}
    public Map<String, DataProvider> getProvidersView() {
        return java.util.Collections.unmodifiableMap(this.providersToRun);
    }

    /// Neo: {@return the base output directory for the generator}
    public Path getOutputFolder() {
        return this.vanillaPackOutput.getOutputFolder();
    }

    /// Neo: merge the given data generator into this one
    public void merge(DataGenerator other) {
        other.providersToRun.forEach((id, provider) -> {
            if (!this.allProviderIds.add(id)) {
                throw new IllegalStateException("Duplicate provider: " + id);
            }
            this.providersToRun.put(id, provider);
            this.providerOutputs.put(id, other.providerOutputs.get(id));
        });

        other.providersToRun.clear();
        other.providerOutputs.clear();
        other.allProviderIds.clear();
    }

    /// Use a dedicated generated directory. HashCache removes every file that
    /// does not belong to a registered provider, including unrelated resources.
    public static class Cached extends DataGenerator {
        private final Path rootOutputFolder;
        private final WorldVersion version;
        private final boolean alwaysGenerate;

        /// @deprecated Neo: use [#Cached(Path, WorldVersion, boolean, String)] instead
        @Deprecated
        public Cached(Path output, WorldVersion version, boolean alwaysGenerate) {
            this(output, version, alwaysGenerate, null);
        }

        /// Neo: constructor overload with mod ID context
        public Cached(Path output, WorldVersion version, boolean alwaysGenerate, String modId) {
            super(output, modId);
            this.rootOutputFolder = output;
            this.alwaysGenerate = alwaysGenerate;
            this.version = version;
        }

        @Override
        public void run() throws IOException {
            HashCache cache = new HashCache(this.rootOutputFolder, this.allProviderIds, this.version);
            Stopwatch totalTime = Stopwatch.createStarted();
            Stopwatch stopwatch = Stopwatch.createUnstarted();
            this.providersToRun.forEach((providerId, provider) -> {
                if (!this.alwaysGenerate && !cache.shouldRunInThisVersion(providerId)) {
                    DataGenerator.LOGGER.log(System.Logger.Level.DEBUG, "Generator {0} already run for version {1}", providerId, this.version.name());
                } else {
                    DataGenerator.LOGGER.log(System.Logger.Level.INFO, "Starting provider: {0}", providerId);
                    stopwatch.start();
                    cache.applyUpdate(cache.generateUpdate(providerId, output -> provider.run(outputFor(providerId, output))).join());
                    stopwatch.stop();
                    DataGenerator.LOGGER.log(System.Logger.Level.INFO, "{0} finished after {1} ms", providerId, stopwatch.elapsed(TimeUnit.MILLISECONDS));
                    stopwatch.reset();
                }
            });
            DataGenerator.LOGGER.log(System.Logger.Level.INFO, "All providers took: {0} ms", totalTime.elapsed(TimeUnit.MILLISECONDS));
            cache.purgeStaleAndWrite();
        }
    }

    public class PackGenerator implements PackGatherer {
        private final boolean toRun;
        private final String providerPrefix;
        private final PackOutput output;

        private PackGenerator(boolean toRun, String providerPrefix, PackOutput output) {
            // Neo: augment output with the mod ID owning the enclosing generator
            if (DataGenerator.this.modId != null) {
                output = output.withModId(DataGenerator.this.modId);
            }
            this.toRun = toRun;
            this.providerPrefix = providerPrefix;
            this.output = output;
        }

        public <T extends DataProvider> T addProvider(DataProvider.Factory<T> factory) {
            T provider = factory.create(this.output);
            String providerId = this.providerPrefix + "/" + provider.getName();
            if (!DataGenerator.this.allProviderIds.add(providerId)) {
                throw new IllegalStateException("Duplicate provider: " + providerId);
            }

            if (this.toRun) {
                DataGenerator.this.providersToRun.put(providerId, provider);
                DataGenerator.this.providerOutputs.put(providerId, this.output);
            }

            return provider;
        }
    }

    public static class Uncached extends DataGenerator {
        /// Neo: constructor overload with mod ID context
        public Uncached(Path output, String modId) {
            super(output, modId);
        }

        /// @deprecated Neo: use [#Uncached(Path, String)] instead
        @Deprecated
        public Uncached(Path output) {
            super(output);
        }

        @Override
        public void run() throws IOException {
            Stopwatch totalTime = Stopwatch.createStarted();
            Stopwatch stopwatch = Stopwatch.createUnstarted();
            this.providersToRun.forEach((providerId, provider) -> {
                DataGenerator.LOGGER.log(System.Logger.Level.INFO, "Starting uncached provider: {0}", providerId);
                stopwatch.start();
                provider.run(outputFor(providerId, CachedOutput.NO_CACHE)).join();
                stopwatch.stop();
                DataGenerator.LOGGER.log(System.Logger.Level.INFO, "{0} finished after {1} ms", providerId, stopwatch.elapsed(TimeUnit.MILLISECONDS));
                stopwatch.reset();
            });
            DataGenerator.LOGGER.log(System.Logger.Level.INFO, "All providers took: {0} ms", totalTime.elapsed(TimeUnit.MILLISECONDS));
        }
    }
}
