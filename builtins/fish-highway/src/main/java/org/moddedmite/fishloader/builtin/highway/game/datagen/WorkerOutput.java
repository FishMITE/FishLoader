package org.moddedmite.fishloader.builtin.highway.game.datagen;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.data.CachedOutput;
import net.minecraft.data.DataGenerator;
import net.minecraft.data.PackOutput;
import net.minecraft.resources.Identifier;
import net.neoforged.neoforge.common.conditions.ICondition;
import net.neoforged.neoforge.common.data.ExistingFileHelper;

/** Observes a single merged generator. Files are written only by its CachedOutput. */
public final class WorkerOutput implements DataGenerator.OutputDecorator {
    private final String side;
    private final PackOutput root;
    private final ExistingFileHelper existing;
    private final SharedOutput paths;
    private final Map<Path, SharedOutput.Entry> entries = new ConcurrentHashMap<>();

    WorkerOutput(Path directory, ExistingFileHelper existing, String side) {
        this.side = side;
        root = new PackOutput(directory.toAbsolutePath().normalize());
        this.existing = existing;
        paths = new SharedOutput(root);
    }

    @Override
    public CachedOutput wrap(String owner, PackOutput pack, CachedOutput output) {
        if (owner.isBlank() || owner.matches("(?s).*[\\r\\n\\t].*")) throw new IllegalArgumentException(owner);
        Path base = root.getOutputFolder();
        Path target = pack.getOutputFolder().toAbsolutePath().normalize();
        Path prefix = target.equals(base) ? null : base.relativize(paths.checked(target));
        String source = side == null ? owner : pack.getModIdOrThrow() + "/" + side + "/" + owner;
        CachedOutput writer = (path, bytes, hash) -> {
            Path key = paths.checked(path);
            if (key.startsWith(base.resolve(".cache"))) throw new IllegalArgumentException("Reserved cache path " + key);
            var entry = new SharedOutput.Entry(source, SharedOutput.hash(bytes), key);
            var old = entries.putIfAbsent(key, entry);
            if (old != null) throw new IllegalStateException("Duplicate output " + key + " by " + old.owner() + " and " + owner);
            output.writeIfNeeded(key, bytes, hash);
        };
        return tracking(owner, prefix, writer, List.of());
    }

    public static void runValidated(DataGenerator generator, ExistingFileHelper files) throws IOException {
        files.resetReferences();
        var worker = new WorkerOutput(generator.getOutputFolder(), files, null);
        generator.setOutputDecorator(worker);
        generator.run();
        worker.validate();
    }

    void validate() {
        existing.validate(root, Set.copyOf(entries.keySet()));
        existing.diagnostics().forEach(System.out::println);
    }

    java.util.Collection<SharedOutput.Entry> entries() {
        return entries.values();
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
                // Shared registry entries run on both sides. Only the server worker generates data tags.
                if (tag && "client".equals(side)) return;
                existing.registry(owner + " " + source + " " + field, registry, id, tag, optional, conditions);
            }
        };
    }
}
