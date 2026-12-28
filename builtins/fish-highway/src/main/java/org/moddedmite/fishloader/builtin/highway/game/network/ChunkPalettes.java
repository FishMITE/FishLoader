package org.moddedmite.fishloader.builtin.highway.game.network;

import net.minecraft.Chunk;
import net.minecraft.world.level.block.state.BlockState;
import org.moddedmite.fishloader.builtin.highway.game.block.state.RuntimeStates;
import net.minecraft.ExtendedBlockStorage;
import org.moddedmite.fishloader.builtin.highway.game.chunk.WideSection;
import org.moddedmite.fishloader.builtin.highway.game.serialization.palette.SimpleBitStorage;

import java.io.DataInput;
import java.io.DataOutput;
import java.io.IOException;
import java.util.HashMap;

/** Protocol 8 appends complete states for promoted or extended sections. The original payload still owns metadata and lighting. */
public final class ChunkPalettes {
    public interface Carrier {
        ChunkPalettes highway$palettes(int index);
    }

    private static final ScopedValue<ChunkPalettes> ACTIVE = ScopedValue.newInstance();
    // Most chunks have no promoted sections. Never mutate this shared instance.
    private static final ChunkPalettes EMPTY = new ChunkPalettes();
    private final int[][] palettes = new int[16][];
    private final SimpleBitStorage[] indices = new SimpleBitStorage[16];
    private int mask;

    private ChunkPalettes() {}

    public static ChunkPalettes capture(Chunk chunk, int included) {
        var sections = chunk.getBlockStorageArray();
        var result = EMPTY;
        for (int y = 0; y < 16; y++) {
            if ((included & 1 << y) == 0 || sections[y] == null) continue;
            var access = (WideSection) (Object) sections[y];
            if (!access.highway$hasPalette()) continue;
            int[] ids = new int[4096];
            for (int i = 0; i < ids.length; i++)
                ids[i] = RuntimeStates.get().encode(access.highway$state(i & 15, i >>> 8, (i >>> 4) & 15));
            if (result == EMPTY) result = new ChunkPalettes();
            var local = new HashMap<Integer, Integer>();
            for (int id : ids) local.putIfAbsent(id, local.size());
            int[] palette = new int[local.size()];
            local.forEach((id, index) -> palette[index] = id);
            var storage = new SimpleBitStorage(palette.length, null);
            for (int i = 0; i < ids.length; i++) storage.set(i, local.get(ids[i]));
            result.mask |= 1 << y;
            result.palettes[y] = palette;
            result.indices[y] = storage;
        }
        return result;
    }

    public int size() {
        int bytes = 2;
        for (int y = 0; y < 16; y++) {
            if (palettes[y] != null) bytes += 2 + 4 * palettes[y].length + 4 * indices[y].getRaw().length;
        }
        return bytes;
    }

    public void write(DataOutput out) throws IOException {
        out.writeShort(mask);
        for (int y = 0; y < 16; y++) {
            if (palettes[y] == null) continue;
            out.writeShort(palettes[y].length);
            for (int id : palettes[y]) out.writeInt(id);
            for (int word : indices[y].getRaw()) out.writeInt(word);
        }
    }

    public static ChunkPalettes read(DataInput in, int included) throws IOException {
        int mask = in.readUnsignedShort();
        if (mask == 0) return EMPTY;
        var result = new ChunkPalettes();
        result.mask = mask;
        if ((result.mask & ~included) != 0) throw new IOException("Unexpected wide section");
        for (int y = 0; y < 16; y++) {
            if ((result.mask & 1 << y) == 0) continue;
            int count = in.readUnsignedShort();
            if (count == 0 || count > 4096) throw new IOException("Invalid block palette size " + count);
            int[] palette = new int[count];
            var seen = new java.util.HashSet<Integer>();
            for (int i = 0; i < count; i++) {
                int id = in.readInt();
                try {
                    RuntimeStates.get().decode(id);
                } catch (IllegalArgumentException invalid) {
                    throw new IOException("Unknown state " + id, invalid);
                }
                if (!seen.add(id))
                    throw new IOException("Invalid or duplicate palette block " + id);
                palette[i] = id;
            }
            int[] words = new SimpleBitStorage(count, null).getRaw();
            for (int i = 0; i < words.length; i++) words[i] = in.readInt();
            try {
                var storage = new SimpleBitStorage(count, words);
                for (int i = 0; i < 4096; i++) storage.get(i);
                result.indices[y] = storage;
                result.palettes[y] = palette;
            } catch (IllegalArgumentException invalid) {
                throw new IOException("Invalid wide section " + y, invalid);
            }
        }
        return result;
    }

    public void fill(Chunk chunk, byte[] bytes, int primary, int extra, boolean full) {
        // R196 stores all low byte arrays first, then all metadata arrays. Validate before fillChunk mutates anything.
        int offset = Integer.bitCount(primary & 65535) * 4096;
        for (int y = 0; y < 16; y++) {
            if ((primary & (1 << y)) == 0) continue;
            if (palettes[y] != null) {
                int[] meta = new int[palettes[y].length];
                for (int i = 0; i < meta.length; i++) meta[i] = RuntimeStates.get().decode(palettes[y][i]).getMetadata();
                if (bytes.length < offset + 2048) throw new IllegalArgumentException("Missing section metadata");
                for (int i = 0; i < 4096; i++) {
                    int actual = (bytes[offset + (i >> 1)] >>> ((i & 1) * 4)) & 15;
                    if (actual != meta[indices[y].get(i)])
                        throw new IllegalArgumentException("Inconsistent metadata in section " + y + " at " + i);
                }
            }
            offset += 2048;
        }
        ScopedValue.where(ACTIVE, this).run(() -> chunk.fillChunk(bytes, primary, extra, full));
    }

    public static boolean restore(ExtendedBlockStorage section) {
        return ACTIVE.isBound() && ACTIVE.get().apply(section);
    }

    private boolean apply(ExtendedBlockStorage section) {
        int y = section.getYLocation() >>> 4;
        if (palettes[y] == null) return false;
        var local = new BlockState[palettes[y].length];
        var extra = new int[local.length];
        for (int i = 0; i < local.length; i++) {
            var state = local[i] = RuntimeStates.get().decode(palettes[y][i]);
            if (!state.isAir() && state.extension() != BlockState.of(state.getBlock(), state.getMetadata()).extension())
                extra[i] = state.extension() + 1;
        }
        int[] blocks = new int[4096];
        for (int i = 0; i < blocks.length; i++) {
            var state = local[indices[y].get(i)];
            blocks[i] = state.isAir() ? 0 : state.getBlock().blockID;
        }
        var access = (WideSection) (Object) section;
        access.highway$load(blocks);
        for (int i = 0; i < blocks.length; i++) {
            int value = extra[indices[y].get(i)];
            if (value != 0) access.highway$extension(i, value);
        }
        return true;
    }
}
