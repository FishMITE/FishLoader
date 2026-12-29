package org.moddedmite.fishloader.builtin.highway.game.dimensions;

import java.io.*;
import java.nio.file.*;
import java.nio.file.attribute.*;
import java.util.*;
import net.minecraft.CompressedStreamTools;
import net.minecraft.NBTTagCompound;
import net.minecraft.NBTTagLong;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.chunk.storage.SerializableChunkData.ChunkHeightMigration;
import org.moddedmite.fishloader.builtin.highway.api.dimensions.DimensionManifest;
import org.moddedmite.fishloader.builtin.highway.api.worldgen.HeightRange;
import org.moddedmite.fishloader.builtin.highway.game.serialization.OfflineRegions;
import org.moddedmite.fishloader.builtin.highway.game.serialization.WorldRegistryValidator;

/** MIGRATE is an offline operation. The source and all other dimension directories remain untouched. */
public final class DimensionMigration {
    public record Report(Identifier key,HeightRange before,HeightRange after,int chunks) {}
    private record Stamp(Object key,long size,FileTime time) {}
    private final Identifier key;
    private final DimensionDefinition definition;
    private final ChunkGeneratorFactory code;

    public DimensionMigration(DimensionDefinition target) {
        definition = Objects.requireNonNull(target);
        key = target.key();
        code = null;
    }

    /** Supply a fresh factory, independent of any active server. */
    public DimensionMigration(Identifier key,ChunkGeneratorFactory target) {
        this.key = Objects.requireNonNull(key);
        code = Objects.requireNonNull(target);
        definition = null;
    }

    public Report inspect(Path source) throws IOException {
        return run(source.toRealPath(),null);
    }

    public Report copy(Path source, Path destination) throws IOException {
        var from = source.toRealPath();
        var to = destination.toAbsolutePath().normalize();
        var parent = to.getParent().toRealPath();
        if (parent.startsWith(from) || !Files.notExists(to,LinkOption.NOFOLLOW_LINKS))
            throw new IOException("Expected a new directory outside the source world");
        var baseline = inventory(from);
        var expected = inspect(from);
        var stage = Files.createTempDirectory(parent,".dimension-migration-");
        try {
            var marker = stage.resolve(WorldRegistryValidator.MIGRATING);
            Files.writeString(marker,key+"\n"+from+"\n"+to+"\n",StandardOpenOption.CREATE_NEW);
            var report = run(from,stage);
            if (!expected.equals(report)) throw new IOException("Source changed after inspection");
            WorldRegistryValidator.validate(read(stage.resolve("level.dat")));
            if (!baseline.equals(inventory(from))) throw new IOException("Source changed since inspection");
            // Only a verified, closed copy can survive interruption without the guard.
            Files.delete(marker);
            Files.move(stage,to);
            return report;
        } catch (IOException | RuntimeException failure) {
            throw new IOException("Migration of "+key+" failed in "+stage+": "+failure.getMessage(),failure);
        }
    }

    private static Map<Path,Stamp> inventory(Path source) throws IOException {
        var result = new LinkedHashMap<Path,Stamp>();
        try (var paths = Files.walk(source)) {
            for (var file : (Iterable<Path>)paths::iterator) {
                var stat = Files.readAttributes(file,BasicFileAttributes.class,LinkOption.NOFOLLOW_LINKS);
                if (file.equals(source.resolve(WorldRegistryValidator.MIGRATING)) || (!stat.isDirectory() && !stat.isRegularFile()) || file.toString().endsWith(".wal")
                        || file.getFileName().toString().equals("level.dat_new"))
                    throw new IOException("Unsafe or interrupted save "+file);
                result.put(file,new Stamp(stat.fileKey(),stat.size(),stat.lastModifiedTime()));
            }
        }
        return result;
    }

    private static NBTTagCompound read(Path file) throws IOException {
        try (var in = Files.newInputStream(file)) { return CompressedStreamTools.readCompressed(in); }
    }

    private static void player(NBTTagCompound player,int id,HeightRange range) throws IOException {
        if (player.getInteger("Dimension")==id) ChunkHeightMigration.checkEntity(player,range);
    }

    private Report run(Path source,Path stage) throws IOException {
        var files = inventory(source);
        var catalog = Dimensions.offlineCatalog(source);
        var data = WorldRegistryValidator.validate(read(source.resolve("level.dat")));
        if (data.getInteger("version")!=19133 || !(data.getTag("RandomSeed") instanceof NBTTagLong seed))
            throw new IOException("Unsupported world metadata");
        var old = catalog.entries().get(key);
        if (old==null || old.snapshot().isEmpty()!=(definition==null)) throw new IOException("Wrong dimension type "+key);
        var snapshots = new DimensionSnapshots(stage==null ? source : stage);
        String hash = "";
        var factory = code;
        if (definition!=null) {
            var original = new DimensionSnapshots(source).load(key,old.snapshot());
            if (!original.layout(old.snapshot()).equals(old.layout())) throw new IOException("Invalid snapshot layout");
            original.checkUpgrade(definition);
            hash = original.sameConfiguration(definition) ? old.snapshot() : snapshots.stage(definition);
            factory = definition.factory(definition.layout(hash),Dimensions.generatorTypes());
        }
        var next = catalog.migration(key,factory.layout(),hash).entries().get(key);
        var range = next.layout().physical();
        var region = old.directory(source,key).resolve("region");
        if (data.hasKey("Player")) player(data.getCompoundTag("Player"),old.id(),range);
        for (var file : files.keySet()) {
            if (file.equals(source) || file.equals(source.resolve("session.lock")) || file.startsWith(region)) continue;
            var relative = source.relativize(file);
            if (relative.toString().replace(File.separatorChar,'/').matches("(players|playerdata)/[^/]+[.]dat"))
                try { player(read(file),old.id(),range); }
                catch (IOException | RuntimeException ex) { throw new IOException(key+" player "+relative,ex); }
            if (stage!=null) {
                var copy = Files.copy(file,stage.resolve(relative));
                if (Files.isRegularFile(file) && Files.mismatch(file,copy)!=-1)
                    throw new IOException("Copy mismatch for "+relative);
            }
        }
        var bound = factory;
        int chunks;
        try {
            bound.bind(seed.data,!next.history().isEmpty());
            chunks = OfflineRegions.convert(region,stage==null ? null : stage.resolve(source.relativize(region)),
                    (bytes,x,z) -> ChunkHeightMigration.convert(bytes,key,old,next,x,z,bound::acceptsBiome));
        } catch (IOException | RuntimeException ex) {
            throw new IOException(key+" region conversion failed: "+ex.getMessage(),ex);
        } finally {
            bound.close();
        }
        if (!files.equals(inventory(source))) throw new IOException("Source world changed during migration");
        if (stage!=null) {
            snapshots.publish();
            Dimensions.offlineCatalog(stage).migration(key,next.layout(),hash).commit();
            if (!next.equals(Dimensions.offlineCatalog(stage).entries().get(key))) throw new IOException("Wrong migrated entry");
            if (definition!=null) snapshots.load(key,hash);
        }
        return new Report(key,old.layout().physical(),range,chunks);
    }
}
