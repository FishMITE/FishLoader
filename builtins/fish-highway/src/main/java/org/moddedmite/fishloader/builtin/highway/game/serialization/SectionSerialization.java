package org.moddedmite.fishloader.builtin.highway.game.serialization;

import net.minecraft.NBTTagByte;
import net.minecraft.NBTTagByteArray;
import net.minecraft.NBTTagCompound;
import net.minecraft.NBTTagInt;
import net.minecraft.NBTTagIntArray;
import net.minecraft.NBTTagList;
import net.minecraft.NBTTagString;
import org.moddedmite.fishloader.builtin.highway.game.serialization.palette.Palette;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.zip.CRC32C;

/** Translate only the Sections list. Runtime arrays and the source save are never modified. */
public final class SectionSerialization {
    private static final int VERSION = 1;
    private static final String FORMAT = "HighwaySectionVersion";
    private static final String MASK = "HighwaySectionMask";
    private static final List<String> NIBBLES = List.of("Data", "BlockLight", "SkyLight");

    private SectionSerialization() {}

    public static void write(NBTTagCompound level, NBTTagList runtime, int seed) {
        var disk = new NBTTagList();
        int mask = translate(runtime, disk, seed, true);
        level.setInteger(FORMAT, VERSION);
        level.setInteger(MASK, mask);
        level.setTag("Sections", disk);
    }

    public static NBTTagList read(NBTTagCompound level, int seed) {
        if (!(level.getTag(FORMAT) instanceof NBTTagInt version) || version.data != VERSION) {
            throw new RegistrySerializationException("Unsupported or missing " + FORMAT + ". Use a new world");
        }
        if (!(level.getTag("Sections") instanceof NBTTagList disk)) {
            throw new RegistrySerializationException("Missing Sections list");
        }
        var runtime = new NBTTagList();
        int mask = translate(disk, runtime, seed, false);
        if (!(level.getTag(MASK) instanceof NBTTagInt expected) || mask != expected.data) {
            throw new RegistrySerializationException("Section mask mismatch");
        }
        return runtime;
    }

    private static int translate(NBTTagList source, NBTTagList target, int seed, boolean writing) {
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
                else decode(section, out, seed);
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

    private static void encode(NBTTagCompound runtime, NBTTagCompound disk, int seed) {
        var palette = Palette.pack(bytes(runtime, "BlockData", 4096),
                runtime.hasKey("Add") ? bytes(runtime, "Add", 2048) : null, BlockSerialization::name);
        var states = new NBTTagCompound();
        var entries = new NBTTagList();
        for (String name : palette.names()) {
            var entry = new NBTTagCompound();
            entry.setString("Name", name);
            entries.appendTag(entry);
        }
        states.setTag("palette", entries);
        int[] words = palette.indices().getRaw();
        if (words.length > 0) states.setIntArray("data", words);
        disk.setCompoundTag("block_states", states);
        disk.setInteger("Blocks", checksum(seed, disk, palette.names(), words));
    }

    private static void decode(NBTTagCompound disk, NBTTagCompound runtime, int seed) {
        if (disk.hasKey("BlockData") || disk.hasKey("Add")
                || !(disk.getTag("block_states") instanceof NBTTagCompound states)
                || !(states.getTag("palette") instanceof NBTTagList entries)
                || entries.tagCount() < 1 || entries.tagCount() > 4096) {
            throw new IllegalArgumentException("Invalid block_states palette or numeric section");
        }
        int[] slots = new int[entries.tagCount()];
        var names = new ArrayList<String>(slots.length);
        var seen = new HashSet<String>();
        for (int i = 0; i < slots.length; i++) {
            if (!(entries.tagAt(i) instanceof NBTTagCompound entry)
                    || !(entry.getTag("Name") instanceof NBTTagString name) || !seen.add(name.data)) {
                throw new IllegalArgumentException("Invalid or duplicate palette entry " + i);
            }
            names.add(name.data);
            slots[i] = BlockSerialization.readId(name.data);
        }
        if (slots.length == 1 ? states.hasKey("data") : !(states.getTag("data") instanceof NBTTagIntArray)) {
            throw new IllegalArgumentException("Invalid block_states.data");
        }
        int[] words = slots.length == 1 ? new int[0] : states.getIntArray("data");
        var blocks = Palette.unpack(slots, words);
        if (!(disk.getTag("Blocks") instanceof NBTTagInt expected)
                || expected.data != checksum(seed, disk, names, words)) {
            throw new IllegalArgumentException("Section checksum mismatch");
        }
        runtime.setByteArray("BlockData", blocks.low());
        if (blocks.high() != null) runtime.setByteArray("Add", blocks.high());
    }

    // Keep MITE's coordinate/seed component. Cover the disk representation independently of live slots.
    private static int checksum(int seed, NBTTagCompound section, List<String> names, int[] words) {
        var crc = new CRC32C();
        update(crc, seed);
        crc.update(section.getByte("Y"));
        update(crc, names.size());
        for (String name : names) {
            crc.update(name.getBytes(StandardCharsets.UTF_8));
            crc.update(0);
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
