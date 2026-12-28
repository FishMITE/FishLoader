package org.moddedmite.fishloader.builtin.highway.game.worldgen;

import java.io.*;
import java.nio.file.Path;
import java.nio.file.Files;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.moddedmite.fishloader.builtin.highway.api.dimensions.DimensionManifest;
import static org.junit.jupiter.api.Assertions.*;

class ClassicWorldgenBaselineTest {
    @TempDir Path save;

    private static NBTTagCompound fixture() {
        var root = new NBTTagCompound();
        var level = new NBTTagCompound();
        root.setCompoundTag("Level", level);
        level.setInteger("xPos", -1);
        level.setInteger("zPos", -1);
        byte[] columns = new byte[256];
        for (int i = 0; i < columns.length; i++) columns[i] = (byte)(1 + i % 2);
        level.setByteArray("Biomes", columns);
        var sections = new NBTTagList();
        for (int y = 0; y < 16; y++) {
            var section = new NBTTagCompound();
            section.setByte("Y", (byte)y);
            var blocks = new byte[4096];
            blocks[0xf43] = 1;
            section.setByteArray("Blocks", blocks);
            for (String key : List.of("Data", "BlockLight", "SkyLight"))
                section.setByteArray(key, new byte[2048]);
            sections.appendTag(section);
        }
        level.setTag("Sections", sections);
        return root;
    }

    private static WorldgenDigest snapshot(NBTTagCompound root) {
        var level = root.getCompoundTag("Level");
        assertFalse(level.hasKey("HighwayWorldgen"));
        var digest = new WorldgenDigest();
        var columns = level.getByteArray("Biomes");
        assertEquals(256, columns.length);
        for (int i = 0; i < columns.length; i++)
            digest.put("biome/" + i, switch (columns[i]) {
                case 1 -> "minecraft:plains";
                case 2 -> "minecraft:desert";
                default -> throw new AssertionError(i);
            });
        var sections = level.getTagList("Sections");
        assertEquals(16, sections.tagCount());
        for (int i = 0; i < sections.tagCount(); i++) {
            var section = (NBTTagCompound)sections.tagAt(i);
            assertEquals(i, section.getByte("Y"));
            assertEquals(1, section.getByteArray("Blocks")[0xf43]);
            digest.put("block/3/" + (16*i + 15) + "/4", "minecraft:stone");
        }
        return digest;
    }

    @Test void reopenVanillaRegion() throws Exception {
        var expected = fixture();
        var before = snapshot(expected);
        var file = save.resolve("r.-1.-1.mca");
        var writer = new RegionFile(file.toFile());
        try (var out = writer.getChunkDataOutputStream(31,31)) {
            CompressedStreamTools.write(expected, out);
        } finally {
            writer.close();
        }
        var copy = Files.copy(file, save.resolve("copy.mca"));
        var reader = new RegionFile(copy.toFile());
        try (var in = reader.getChunkDataInputStream(31,31)) {
            var actual = CompressedStreamTools.read(in);
            var after = snapshot(actual);
            assertEquals(before.sha256(), after.sha256(), () -> before.firstDifference(after).toString());
            assertEquals(expected, actual);
        } finally {
            reader.close();
        }
        assertEquals(-1L, Files.mismatch(file, copy));
    }

    @Test void corruptAndAbsentRecordsBothReturnNull() throws Exception {
        var file = save.resolve("r.0.0.mca").toFile();
        try (var raw = new RandomAccessFile(file, "rw")) {
            raw.setLength(3 * 4096);
            raw.writeInt((3 << 8) | 1); // First sector points beyond EOF.
        }
        var region = new RegionFile(file);
        try {
            assertTrue(region.isChunkSaved(0,0));
            assertNull(region.getChunkDataInputStream(0,0));
            assertFalse(region.isChunkSaved(1,0));
            assertNull(region.getChunkDataInputStream(1,0));
        } finally {
            region.close();
        }
    }

    private static <P extends Packet> P roundTrip(P packet, P decoded) throws IOException {
        var bytes = new ByteArrayOutputStream();
        packet.writePacketData(new DataOutputStream(bytes));
        decoded.readPacketData(new DataInputStream(new ByteArrayInputStream(bytes.toByteArray())));
        return decoded;
    }

    @Test void oldPacketsTruncateAbsoluteY() throws IOException {
        for (int y : new int[]{-64,-1,0,255,256,319}) {
            var dig = new Packet14BlockDig(0,3,y,4,EnumFace.TOP);
            var place = new Packet15Place(3,y,4,EnumFace.TOP,null,0,0,0);
            var change = new Packet53BlockChange();
            change.yPosition = y;
            assertEquals(y & 255, roundTrip(dig,new Packet14BlockDig()).yPosition);
            assertEquals(y & 255, roundTrip(place,new Packet15Place()).getYPosition());
            assertEquals(y & 255, roundTrip(change,new Packet53BlockChange()).yPosition);
        }
    }
}
