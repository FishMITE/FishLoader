package org.moddedmite.fishloader.builtin.highway.game.serialization;

import net.minecraft.CompressedStreamTools;
import net.minecraft.NBTTagCompound;
import net.minecraft.NBTTagInt;
import net.minecraft.NBTTagList;
import net.minecraft.NBTTagLong;
import net.minecraft.NBTTagString;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;

import java.io.ByteArrayInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.GZIPInputStream;
import java.util.zip.InflaterInputStream;

import static net.minecraft.core.registries.BuiltInRegistries.BLOCK;
import static net.minecraft.core.registries.BuiltInRegistries.BLOCK_ENTITY_TYPE;

/** Read-only inspection of a closed world copy. Never constructs a SaveHandler, World or RegionFile. */
public final class WorldPreview {
    public record Missing(String registry, String namespace, List<String> keys) {}

    public record Placeholder(int x, int y, int z, String name, int meta, Map<String, String> properties,
                              String tileType, NBTTagCompound tile) {
        public Placeholder {
            properties = Map.copyOf(properties);
            tile = tile == null ? null : (NBTTagCompound) tile.copy();
        }

        @Override public NBTTagCompound tile() {
            return tile == null ? null : (NBTTagCompound) tile.copy();
        }
    }

    private final Path directory;
    private final long seed;
    private final long creation;
    private final List<Missing> missing;

    private WorldPreview(Path directory, NBTTagCompound root) {
        this.directory = directory;
        missing = WorldRegistryValidator.missing(root);
        var data = root.getCompoundTag("Data");
        if (!(data.getTag("RandomSeed") instanceof NBTTagLong)
                || (data.hasKey("world_creation_time") && !(data.getTag("world_creation_time") instanceof NBTTagLong))
                || data.getInteger("version") != 19133)
            throw new RegistrySerializationException("Missing or unsupported Anvil world metadata");
        seed = data.getLong("RandomSeed");
        // WorldInfoShared omits this field when the creation time is zero.
        creation = data.getLong("world_creation_time");
    }

    public static WorldPreview open(Path directory) throws IOException {
        try (var input = Files.newInputStream(directory.resolve("level.dat"))) {
            return new WorldPreview(directory, CompressedStreamTools.readCompressed(input));
        }
    }

    public List<Missing> missing() { return missing; }

    /** Coordinates are chunk indices. Dimension 0 is the overworld. */
    public List<Placeholder> chunk(int dimension, int x, int z) throws IOException {
        if (x < (Integer.MIN_VALUE >> 4) || x > (Integer.MAX_VALUE >> 4)
                || z < (Integer.MIN_VALUE >> 4) || z > (Integer.MAX_VALUE >> 4))
            throw new IllegalArgumentException("Chunk outside block coordinate range");
        Path base = dimension == 0 ? directory : directory.resolve("DIM" + dimension);
        var root = readRegion(base.resolve("region"), x, z);
        return inspect(root.getCompoundTag("Level"), x, z, component(dimension, x, z));
    }

    int component(int dimension, int x, int z) {
        // R196 AnvilChunkLoader.calcXZAndSeedChecksumComponent, including Java int overflow.
        return x * 73 + z * 211 + (Integer.MAX_VALUE - (int) seed) * 301
                + (dimension == 0 ? (int) creation * 813 : 0);
    }

    static NBTTagCompound readRegion(Path region, int x, int z) throws IOException {
        Path path = region.resolve("r." + (x >> 5) + "." + (z >> 5) + ".mca");
        try (var file = new RandomAccessFile(path.toFile(), "r")) {
            file.seek(((x & 31) + (z & 31) * 32) * 4L);
            int header = file.readInt();
            if (header == 0) throw new IOException("Chunk not generated: " + x + ", " + z);
            long offset = (header >>> 8) * 4096L;
            int capacity = (header & 255) * 4096;
            if (offset < 8192 || capacity == 0 || offset + capacity > file.length())
                throw new IOException("Invalid region sector span");
            file.seek(offset);
            int size = file.readInt();
            if (size < 2 || size > capacity - 4) throw new IOException("Invalid region record size");
            int codec = file.readUnsignedByte();
            byte[] payload = new byte[size - 1];
            file.readFully(payload);
            var source = new ByteArrayInputStream(payload);
            try (var input = new DataInputStream(switch (codec) {
                case 1 -> new GZIPInputStream(source);
                case 2 -> new InflaterInputStream(source);
                default -> throw new IOException("Unknown region compression " + codec);
            })) {
                var root = CompressedStreamTools.read(input);
                if (!(root.getTag("Level") instanceof NBTTagCompound level)) throw new IOException("Missing Level");
                if (coordinate(level, "xPos") != x || coordinate(level, "zPos") != z)
                    throw new IOException("Wrong chunk coordinates at " + x + "," + z);
                return root;
            }
        }
    }

    private static int coordinate(NBTTagCompound tag, String key) {
        if (tag.getTag(key) instanceof NBTTagInt field) return field.data;
        throw new RegistrySerializationException("Missing coordinate " + key);
    }

    private static List<Placeholder> inspect(NBTTagCompound level, int x, int z, int component) {
        if (coordinate(level, "xPos") != x || coordinate(level, "zPos") != z)
            throw new RegistrySerializationException("Wrong chunk coordinates");
        if (!(level.getTag("TileEntityData") instanceof NBTTagList tiles))
            throw new RegistrySerializationException("Missing TileEntityData");
        var byPosition = new HashMap<BlockPos, NBTTagCompound>();
        for (int i = 0; i < tiles.tagCount(); i++) {
            if (!(tiles.tagAt(i) instanceof NBTTagCompound tile) || !(tile.getTag("id") instanceof NBTTagString id))
                throw new RegistrySerializationException("Invalid TileEntityData at " + i);
            RegistrySerialization.parse(id.data);
            var pos = new BlockPos(coordinate(tile, "x"), coordinate(tile, "y"), coordinate(tile, "z"));
            if (pos.getX() >> 4 != x || pos.getZ() >> 4 != z || pos.getY() < 0 || pos.getY() >= 256
                    || byPosition.put(pos, tile) != null)
                throw new RegistrySerializationException("Invalid or duplicate block entity at " + pos);
        }
        var result = new ArrayList<Placeholder>();
        SectionSerialization.read(level, component, (sectionY, palette, indices) -> {
            boolean[] absent = new boolean[palette.size()];
            for (int i = 0; i < palette.size(); i++) {
                var state = palette.get(i);
                absent[i] = !BlockSerialization.AIR.equals(state.name())
                        && BLOCK.getOptional(Identifier.parse(state.name())).isEmpty();
                if (!absent[i]) state.resolve();
            }
            for (int i = 0; i < 4096; i++) {
                int index = indices.get(i);
                if (!absent[index] && byPosition.isEmpty()) continue;
                int bx = x * 16 + (i & 15), by = sectionY * 16 + (i >>> 8), bz = z * 16 + (i >> 4 & 15);
                var tile = byPosition.remove(new BlockPos(bx, by, bz));
                String type = tile == null ? null : tile.getString("id");
                if (!absent[index] && (type == null || BLOCK_ENTITY_TYPE.getValue(Identifier.parse(type)) != null)) continue;
                var state = palette.get(index);
                result.add(new Placeholder(bx, by, bz, state.name(), state.meta(), state.properties(), type, tile));
            }
        });
        if (!byPosition.isEmpty()) throw new RegistrySerializationException("Orphan block entity at " + byPosition.keySet());
        return List.copyOf(result);
    }
}
