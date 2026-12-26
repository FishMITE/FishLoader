package org.moddedmite.fishloader.builtin.highway.game.serialization;

import net.minecraft.NBTTagByte;
import net.minecraft.NBTTagByteArray;
import net.minecraft.NBTTagCompound;
import net.minecraft.NBTTagInt;
import net.minecraft.NBTTagIntArray;
import net.minecraft.NBTTagList;
import net.minecraft.world.level.block.state.BlockState;
import java.util.HashMap;
import org.moddedmite.fishloader.builtin.highway.game.serialization.palette.SimpleBitStorage;
import org.moddedmite.fishloader.builtin.highway.game.serialization.palette.Palette;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.zip.CRC32C;

/** Translate only the Sections list. Runtime arrays and the source save are never modified. */
public final class SectionSerialization {
    // Transient bridge for the R196 Anvil loop. Never emitted on disk.
    public static final String WIDE = "HighwayRuntimeBlocks";
    public static final String EXTENSIONS = "HighwayRuntimeExtensions";
    private static final int VERSION = 2;
    private static final String FORMAT = "HighwaySectionVersion";
    private static final String MASK = "HighwaySectionMask";
    private static final List<String> NIBBLES = List.of("BlockLight", "SkyLight");

    private SectionSerialization() {}

    public static void write(NBTTagCompound level, NBTTagList runtime, int seed) {
        var disk = new NBTTagList();
        int mask = translate(runtime, disk, seed, true, null);
        level.setInteger(FORMAT, VERSION);
        level.setInteger(MASK, mask);
        level.setTag("Sections", disk);
    }

    public static NBTTagList read(NBTTagCompound level, int seed) {
        return read(level, seed, null);
    }

    interface Inspector {
        void inspect(int sectionY, List<StoredState> palette, SimpleBitStorage indices);
    }

    static NBTTagList read(NBTTagCompound level, int seed, Inspector inspector) {
        if (!(level.getTag(FORMAT) instanceof NBTTagInt version) || version.data != VERSION) {
            throw new RegistrySerializationException("Unsupported or missing " + FORMAT + ". Use a new world");
        }
        if (!(level.getTag("Sections") instanceof NBTTagList disk)) {
            throw new RegistrySerializationException("Missing Sections list");
        }
        var runtime = new NBTTagList();
        int mask;
        try {
            mask = translate(disk, runtime, seed, false, inspector);
        } catch (RegistrySerializationException failure) {
            String message = "Chunk [" + level.getInteger("xPos") + ", " + level.getInteger("zPos") + "]: " + failure.getMessage();
            if (failure instanceof MissingRegistryEntryException)
                throw new MissingRegistryEntryException(message, failure);
            throw new RegistrySerializationException(message, failure);
        }
        if (!(level.getTag(MASK) instanceof NBTTagInt expected) || mask != expected.data) {
            throw new RegistrySerializationException("Section mask mismatch");
        }
        return runtime;
    }

    private static int translate(NBTTagList source, NBTTagList target, int seed, boolean writing, Inspector inspector) {
        int mask = 0;
        for (int i = 0; i < source.tagCount(); i++) {
            if (!(source.tagAt(i) instanceof NBTTagCompound section)
                    || !(section.getTag("Y") instanceof NBTTagByte y) || y.data < 0 || y.data > 15
                    || (mask & (1 << y.data)) != 0) {
                throw new RegistrySerializationException("Invalid or duplicate section Y at index " + i);
            }
            mask |= 1 << y.data;
            var out = new NBTTagCompound();
            out.setByte("Y", y.data);
            try {
                for (String key : NIBBLES) out.setByteArray(key, bytes(section, key, 2048).clone());
                if (writing) encode(section, out, seed);
                else decode(section, out, seed, inspector);
            } catch (MissingRegistryEntryException missing) {
                throw new MissingRegistryEntryException("Section Y=" + y.data + ": " + missing.getMessage(), missing);
            } catch (IllegalArgumentException invalid) {
                throw new RegistrySerializationException("Section Y=" + y.data + ": " + invalid.getMessage(), invalid);
            }
            target.appendTag(out);
        }
        return mask;
    }

    private static byte[] bytes(NBTTagCompound tag, String key, int length) {
        if (!(tag.getTag(key) instanceof NBTTagByteArray) || tag.getByteArray(key).length != length) {
            throw new IllegalArgumentException("Expected " + length + " bytes in " + key);
        }
        return tag.getByteArray(key);
    }

    private record Cell(int slot, int meta, int extension) {}

    private static int nibble(byte[] data, int index) {
        return data == null ? 0 : (data[index >> 1] >>> (4 * (index & 1))) & 15;
    }

    private static void encode(NBTTagCompound runtime, NBTTagCompound disk, int seed) {
        int[] wide = runtime.hasKey(WIDE) ? runtime.getIntArray(WIDE) : null;
        int[] extensions = runtime.hasKey(EXTENSIONS) ? runtime.getIntArray(EXTENSIONS) : null;
        if ((wide != null && wide.length != 4096) || (extensions != null && extensions.length != 4096))
            throw new IllegalArgumentException("Invalid runtime section length");
        var low = wide == null ? bytes(runtime, "BlockData", 4096) : null;
        var high = runtime.hasKey("Add") ? bytes(runtime, "Add", 2048) : null;
        var metadata = bytes(runtime, "Data", 2048);
        var byCell = new HashMap<Cell, Integer>();
        var byState = new HashMap<StoredState, Integer>();
        var palette = new ArrayList<StoredState>();
        var local = new short[4096];
        for (int i = 0; i < local.length; i++) {
            int slot = wide == null ? (low[i] & 255) | nibble(high, i) << 8 : wide[i];
            var cell = new Cell(slot, nibble(metadata, i), extensions == null ? 0 : extensions[i]);
            local[i] = byCell.computeIfAbsent(cell, c -> {
                var state = StoredState.capture(c.slot(), c.meta(), c.extension());
                return byState.computeIfAbsent(state, key -> {
                    palette.add(key);
                    return palette.size() - 1;
                });
            }).shortValue();
        }
        var indices = new SimpleBitStorage(palette.size(), null);
        if (palette.size() > 1) for (int i = 0; i < local.length; i++) indices.set(i, local[i]);
        var states = new NBTTagCompound();
        var entries = new NBTTagList();
        for (var state : palette) entries.appendTag(state.write());
        states.setTag("palette", entries);
        int[] words = indices.getRaw();
        if (words.length > 0) states.setIntArray("data", words);
        disk.setCompoundTag("block_states", states);
        disk.setInteger("Blocks", checksum(seed, disk, palette, words));
    }

    private static void decode(NBTTagCompound disk, NBTTagCompound runtime, int seed, Inspector inspector) {
        if (disk.hasKey(WIDE) || disk.hasKey(EXTENSIONS) || disk.hasKey("Data")
                || disk.hasKey("BlockData") || disk.hasKey("Add")
                || !(disk.getTag("block_states") instanceof NBTTagCompound states)
                || !(states.getTag("palette") instanceof NBTTagList entries)
                || entries.tagCount() < 1 || entries.tagCount() > 4096) {
            throw new IllegalArgumentException("Invalid block_states palette or numeric section");
        }
        int[] slots = new int[entries.tagCount()];
        var palette = new ArrayList<StoredState>(slots.length);
        var seen = new HashSet<StoredState>();
        for (int i = 0; i < slots.length; i++) {
            if (!(entries.tagAt(i) instanceof NBTTagCompound entry))
                throw new IllegalArgumentException("Invalid palette entry " + i);
            StoredState state;
            try {
                state = StoredState.read(entry);
            } catch (IllegalArgumentException invalid) {
                throw new IllegalArgumentException("Palette entry " + i + ": " + invalid.getMessage(), invalid);
            }
            if (!seen.add(state)) throw new IllegalArgumentException("Invalid duplicate palette entry " + i);
            palette.add(state);
        }
        if (slots.length == 1 ? states.hasKey("data") : !(states.getTag("data") instanceof NBTTagIntArray))
            throw new IllegalArgumentException("Invalid block_states.data");
        int[] words = slots.length == 1 ? new int[0] : states.getIntArray("data");
        var indices = new SimpleBitStorage(slots.length, words);
        for (int i = 0; i < 4096; i++) indices.get(i);
        if (!(disk.getTag("Blocks") instanceof NBTTagInt expected)
                || expected.data != checksum(seed, disk, palette, words))
            throw new IllegalArgumentException("Section checksum mismatch");

        if (inspector != null) {
            inspector.inspect(disk.getByte("Y"), palette, indices);
            return;
        }
        var meta = new byte[slots.length];
        var extra = new int[slots.length];
        boolean wide = false;
        for (int i = 0; i < slots.length; i++) {
            BlockState state;
            try {
                state = palette.get(i).resolve();
            } catch (MissingRegistryEntryException missing) {
                throw new MissingRegistryEntryException("Palette entry " + i + ": " + missing.getMessage(), missing);
            } catch (IllegalArgumentException invalid) {
                throw new IllegalArgumentException("Palette entry " + i + ": " + invalid.getMessage(), invalid);
            }
            if (state.isAir()) continue;
            slots[i] = state.getBlock().blockID;
            wide |= slots[i] > 4095;
            meta[i] = (byte) state.getMetadata();
            if (state.extension() != BlockState.of(state.getBlock(), meta[i]).extension())
                extra[i] = state.extension() + 1;
        }
        var metadata = new byte[2048];
        int[] extensions = null;
        for (int i = 0; i < 4096; i++) {
            int index = indices.get(i);
            metadata[i >> 1] |= (byte) (meta[index] << (4 * (i & 1)));
            if (extra[index] != 0) {
                if (extensions == null) extensions = new int[4096];
                extensions[i] = extra[index];
            }
        }
        if (extensions != null) runtime.setIntArray(EXTENSIONS, extensions);
        runtime.setByteArray("Data", metadata);
        if (wide) {
            runtime.setIntArray(WIDE, Palette.unpackWide(slots, words));
            runtime.setByteArray("BlockData", new byte[4096]);
        } else {
            var blocks = Palette.unpack(slots, words);
            runtime.setByteArray("BlockData", blocks.low());
            if (blocks.high() != null) runtime.setByteArray("Add", blocks.high());
        }
    }

    /** Work only on a detached copy. Verify original checksums before replacing any entry. */
    static void migrate(NBTTagCompound level, int seed, java.util.function.UnaryOperator<StoredState> convert) {
        var replacements = new HashMap<Integer, List<StoredState>>();
        read(level, seed, (y, palette, indices) -> {
            var mapped = palette.stream().map(convert).toList();
            if (new HashSet<>(mapped).size() != mapped.size())
                throw new IllegalArgumentException("Migration merges distinct states");
            if (!mapped.equals(palette)) replacements.put(y, mapped);
        });
        var sections = level.getTagList("Sections");
        for (int i = 0; i < sections.tagCount(); i++) {
            var section = (NBTTagCompound) sections.tagAt(i);
            var mapped = replacements.get((int) section.getByte("Y"));
            if (mapped == null) continue;
            var states = section.getCompoundTag("block_states");
            var entries = new NBTTagList();
            for (var state : mapped) entries.appendTag(state.write());
            states.setTag("palette", entries);
            section.setInteger("Blocks", checksum(seed, section, mapped, states.getIntArray("data")));
        }
        read(level, seed);
    }

    private static void update(CRC32C crc, String text) {
        var bytes = text.getBytes(StandardCharsets.UTF_8);
        update(crc, bytes.length);
        crc.update(bytes);
    }

    // Keep MITE's coordinate/seed component. Cover the disk representation independently of live slots.
    private static int checksum(int seed, NBTTagCompound section, List<StoredState> palette, int[] words) {
        var crc = new CRC32C();
        update(crc, seed);
        crc.update(section.getByte("Y"));
        update(crc, palette.size());
        for (var state : palette) {
            update(crc, state.name());
            update(crc, state.meta());
            update(crc, state.properties().size());
            state.properties().forEach((name, value) -> {
                update(crc, name);
                update(crc, value);
            });
        }
        for (int word : words) update(crc, word);
        for (String key : NIBBLES) crc.update(section.getByteArray(key));
        return (int) crc.getValue();
    }

    private static void update(CRC32C crc, int word) {
        crc.update(word);
        crc.update(word >>> 8);
        crc.update(word >>> 16);
        crc.update(word >>> 24);
    }
}
