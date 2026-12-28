package org.moddedmite.fishloader.builtin.highway.game.serialization;

import net.minecraft.CompressedStreamTools;
import net.minecraft.NBTTagCompound;
import net.minecraft.RegionFile;

import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.regex.Pattern;

/** Offline conversion of a closed Highway 8 save. Only new files in a separate directory are written. */
public final class WorldMigration {
    private static final Pattern REGION = Pattern.compile("(?:(?:DIM(-?[0-9]+))/)?region/r[.](-?[0-9]+)[.](-?[0-9]+)[.]mca");
    private static final String HISTORY = "fish-highway-migrations.txt";
    public record Report(String version, int chunks, long changedRecords) {}

    private WorldMigration() {}

    public static Report inspect(Path source, MigrationPlan plan) throws IOException {
        return run(source.toRealPath(), null, plan);
    }

    public static Report copy(Path source, Path destination, MigrationPlan plan) throws IOException {
        Path from = source.toRealPath();
        Path to = destination.toAbsolutePath().normalize();
        Path parent = to.getParent().toRealPath();
        if (parent.startsWith(from) || Files.exists(to, java.nio.file.LinkOption.NOFOLLOW_LINKS))
            throw new IOException("Expected a new directory outside the source world");
        var expected = run(from, null, plan);
        Path staged = Files.createTempDirectory(parent, ".highway-migration-");
        try {
            var actual = run(from, staged, plan);
            if (!actual.equals(expected) || !WorldPreview.open(staged).missing().isEmpty())
                throw new IOException("Migration verification failed");
            Files.writeString(staged.resolve(HISTORY), plan.version + "\n",
                    java.nio.file.StandardOpenOption.CREATE, java.nio.file.StandardOpenOption.APPEND);
            Files.move(staged, to);
            return actual;
        } catch (IOException | RuntimeException error) {
            throw new IOException("Incomplete migration in " + staged + ": " + error.getMessage(), error);
        }
    }

    private static NBTTagCompound read(Path file) throws IOException {
        try (var input = Files.newInputStream(file)) {
            return CompressedStreamTools.readCompressed(input);
        }
    }

    private static void write(Path file, NBTTagCompound tag) throws IOException {
        try (var out = Files.newOutputStream(file, java.nio.file.StandardOpenOption.CREATE_NEW)) {
            CompressedStreamTools.writeCompressed(tag, out);
        }
        if (!read(file).equals(tag)) throw new IOException("NBT verification failed at " + file);
    }

    private static Report run(Path source, Path dest, MigrationPlan plan) throws IOException {
        var world = WorldPreview.open(source);
        if (Files.exists(source.resolve("level.dat_new"))) throw new IOException("Interrupted save");
        if (Files.exists(source.resolve(HISTORY)) && Files.readAllLines(source.resolve(HISTORY)).contains(plan.version))
            throw new IOException("Migration already applied: " + plan.version);
        var root = read(source.resolve("level.dat"));
        var data = root.getCompoundTag("Data");
        plan.validate(RegistrySnapshot.read(data.getCompoundTag("FishHighway")));
        var records = new MigrationRecords(plan);
        if (data.getTag("Player") instanceof NBTTagCompound player) records.player(player);
        WorldRegistryValidator.write(data);
        WorldRegistryValidator.validate(root);
        int chunks = 0;
        try (var paths = Files.walk(source)) {
            for (var file : (Iterable<Path>) paths::iterator) {
                if (file.equals(source)) continue;
                Path relative = source.relativize(file);
                String name = relative.toString().replace(java.io.File.separatorChar, '/');
                Path target = dest == null ? null : dest.resolve(relative);
                if (Files.isSymbolicLink(file)) throw new IOException("Symbolic link in world: " + name);
                if (Files.isDirectory(file)) {
                    if (target != null) Files.createDirectory(target);
                    continue;
                }
                if (!Files.isRegularFile(file)) throw new IOException("Unexpected file: " + name);
                if (name.equals("session.lock") || name.equals("level.dat_old") || name.equals("level.dat")) continue;
                try {
                    var match = REGION.matcher(name);
                    if (match.matches()) {
                        chunks += region(file, target, world, records,
                                match.group(1) == null ? 0 : Integer.parseInt(match.group(1)),
                                Integer.parseInt(match.group(2)), Integer.parseInt(match.group(3)));
                    } else if (name.endsWith(".mca") || name.endsWith(".mcr") || name.endsWith(".wal")) {
                        throw new IOException("Unsupported region layout");
                    } else if (name.matches("(players|playerdata)/[^/]+[.]dat") || name.matches("(DIM-?[0-9]+/)?data/Village[.]dat")) {
                        var tag = read(file);
                        if (name.startsWith("player")) records.player(tag);
                        else records.village(tag);
                        if (target != null) write(target, tag);
                    } else if (target != null) Files.copy(file, target);
                } catch (RuntimeException | IOException error) {
                    throw new IOException(name + ": " + error.getMessage(), error);
                }
            }
        }
        if (dest != null) write(dest.resolve("level.dat"), root);
        return new Report(plan.version, chunks, records.changes);
    }

    private static int region(Path file, Path target, WorldPreview world, MigrationRecords records,
                              int dimension, int rx, int rz) throws IOException {
        int count = 0;
        var output = target == null ? null : new RegionFile(target.toFile());
        try (var header = new RandomAccessFile(file.toFile(), "r")) {
            if (header.length() < 8192) throw new IOException("Truncated region header");
            for (int i = 0; i < 1024; i++) {
                if (header.readInt() == 0) continue;
                int x = Math.addExact(Math.multiplyExact(rx, 32), i & 31);
                int z = Math.addExact(Math.multiplyExact(rz, 32), i >>> 5);
                try {
                    var root = WorldPreview.readRegion(file.getParent(), x, z);
                    records.chunk(root.getCompoundTag("Level"), world.component(dimension, x, z));
                    if (output != null) {
                        try (var stream = output.getChunkDataOutputStream(x & 31, z & 31)) {
                            CompressedStreamTools.write(root, stream);
                        }
                        if (!root.equals(WorldPreview.readRegion(target.getParent(), x, z)))
                            throw new IOException("Region verification failed");
                    }
                    count++;
                } catch (RuntimeException | IOException error) {
                    throw new IOException("Chunk [" + x + ", " + z + "]: " + error.getMessage(), error);
                }
            }
        } finally {
            if (output != null) output.close();
        }
        return count;
    }
}
