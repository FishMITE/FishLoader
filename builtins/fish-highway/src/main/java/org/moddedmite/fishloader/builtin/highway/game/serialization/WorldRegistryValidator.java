package org.moddedmite.fishloader.builtin.highway.game.serialization;

import net.minecraft.NBTTagCompound;
import net.minecraft.NBTTagInt;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

/** Only the world IO boundary owns the Highway data version. Save-list previews stay read-only. */
public final class WorldRegistryValidator {
    private static final String FORMAT = "FishHighway";
    // Version 8 has complete section palettes. Version 9 protects stack components. Version 10 snapshots curse and material registries.
    private static final int DATA_VERSION = 10;

    private WorldRegistryValidator() {}

    // Access only after all registries have frozen. NBT objects are mutable, so never share them across saves.
    private static final class Frozen {
        static final RegistrySnapshot SNAPSHOT = RegistrySnapshot.capture();
    }

    public static void requireReady() {
        BlockSerialization.requireWorldReady();
        ItemStackSerialization.requireWorldReady();
    }

    public static void write(NBTTagCompound data) {
        requireReady();
        var format = new NBTTagCompound();
        format.setInteger("DataVersion", DATA_VERSION);
        Frozen.SNAPSHOT.write(format);
        data.setCompoundTag(FORMAT, format);
    }

    public static NBTTagCompound validate(NBTTagCompound root) {
        var missing = missing(root);
        if (!missing.isEmpty()) throw new MissingRegistryEntryException("Missing registry entries: " + missing);
        return root.getCompoundTag("Data");
    }

    static java.util.List<WorldPreview.Missing> missing(NBTTagCompound root) {
        requireReady();
        if (!(root.getTag("Data") instanceof NBTTagCompound data)
                || !(data.getTag(FORMAT) instanceof NBTTagCompound format)) {
            throw new RegistrySerializationException("Missing Data.FishHighway. Pre-3.2 saves require a new world");
        }
        if (!(format.getTag("DataVersion") instanceof NBTTagInt version)) {
            throw new RegistrySerializationException("Missing or invalid FishHighway.DataVersion");
        }
        if (version.data != 8 && version.data != 9 && version.data != DATA_VERSION) {
            throw new RegistrySerializationException("Unsupported FishHighway.DataVersion " + version.data
                    + " (expected 8, 9 or " + DATA_VERSION + ")");
        }
        return RegistrySnapshot.read(format).missingFrom(Frozen.SNAPSHOT);
    }

    /** SaveHandler creates session.lock and empty data/players directories even for a fresh world. */
    public static final String MIGRATING = ".fish-migration-incomplete";

    public static void checkDirectory(File directory) {
        Path dir = directory.toPath();
        if (!Files.notExists(dir.resolve(MIGRATING),java.nio.file.LinkOption.NOFOLLOW_LINKS))
            throw new RegistrySerializationException("Incomplete dimension migration in "+dir);
        if (present(dir.resolve("level.dat"))) return;
        if (present(dir.resolve("level.dat_new"))) {
            throw new RegistrySerializationException("Interrupted world save in " + dir + ": level.dat_new without level.dat");
        }
        if (present(dir.resolve("level.dat_old"))) return;
        try (var entries = Files.list(dir)) {
            for (Path entry : entries.toList()) {
                String name = entry.getFileName().toString();
                if (name.equals("session.lock") || name.equals(".DS_Store")) continue;
                // Highway validates and reserves slots before the first WorldServer opens.
                if (name.equals("fish-dimensions.tsv") && Files.isRegularFile(entry,java.nio.file.LinkOption.NOFOLLOW_LINKS)) continue;
                if (name.equals("players") || name.equals("data")) {
                    try (var files = Files.list(entry)) {
                        if (files.findAny().isEmpty()) continue;
                    }
                }
                throw new RegistrySerializationException("Missing level.dat in nonempty world " + dir + " (" + name + ")");
            }
        } catch (IOException failure) {
            throw new RegistrySerializationException("Cannot inspect world " + dir, failure);
        }
    }

    private static boolean present(Path path) {
        if (Files.notExists(path)) return false;
        if (!Files.isRegularFile(path) || !Files.isReadable(path)) {
            throw new RegistrySerializationException("Cannot read " + path);
        }
        return true;
    }
}
