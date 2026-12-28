package org.moddedmite.fishloader.builtin.highway.game.serialization;

import net.minecraft.world.level.chunk.storage.SerializableChunkData;

import java.io.*;
import java.nio.file.*;
import java.util.*;
import net.minecraft.NBTTagCompound;
import net.minecraft.NBTTagDouble;
import net.minecraft.world.level.chunk.storage.SerializableChunkData.ChunkHeightMigration;
import net.minecraft.NBTTagList;
import net.minecraft.resources.Identifier;
import org.moddedmite.fishloader.builtin.highway.api.dimensions.DimensionManifest;
import org.moddedmite.fishloader.builtin.highway.api.worldgen.HeightRange;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

class RegionFailureTest {
    @TempDir Path dir;

    private static NBTTagCompound metadata(Identifier key,DimensionManifest.Layout layout) {
        var level = new NBTTagCompound();
        level.setInteger("xPos",-1);
        level.setInteger("zPos",3);
        level.setByteArray("Biomes",new byte[256]);
        level.setIntArray("HeightMap",new int[256]);
        var root = new NBTTagCompound();
        level.setCompoundTag(SerializableChunkData.KEY,root);
        root.setString("Dimension",key.toString());
        root.setInteger("MinY",-16);
        root.setInteger("Height",32);
        root.setString("Generator",layout.generatorKey());
        root.setInteger("GenerationVersion",1);
        root.setInteger("ConfigVersion",1);
        root.setString("ConfigDigest",layout.configDigest());
        root.setLong("Revision",1);
        root.setString("Status","full");
        root.setInteger("Version",2);
        StructureStorage.EMPTY.write(root);
        var sections=new NBTTagList();
        root.setTag("Sections",sections);
        for (int sy=-1;sy<1;sy++) {
            var section=new NBTTagCompound();
            section.setInteger("SectionY",sy);
            sections.appendTag(section);
        }
        return level;
    }

    @Test void rejectInvalidMetadataEvenWithFreshChecksum() throws IOException {
        var range = new HeightRange(-16,32);
        var layout = new DimensionManifest.Layout(range,range,32,true,false,0,"test:demo",1,1,"a".repeat(64));
        var key = Identifier.parse("test:demo");
        var level = metadata(key,layout);
        byte[] valid=SerializableChunkData.write(level);
        SerializableChunkData.parse(valid,key,layout,-1,3);
        var next = new DimensionManifest.Layout(range,range,32,true,false,0,"test:demo",2,2,"b".repeat(64));
        var upgraded = new DimensionManifest.Entry(2,next,true,"",List.of(layout.identity()));
        SerializableChunkData.parse(valid,key,upgraded,-1,3);
        assertThrows(RegistrySerializationException.class,() -> SerializableChunkData.parse(valid,key,next,-1,3));
        var mixed = (NBTTagCompound)level.copy();
        mixed.getCompoundTag(SerializableChunkData.KEY).setInteger("GenerationVersion",2);
        var invalid = SerializableChunkData.write(mixed);
        assertThrows(RegistrySerializationException.class,() -> SerializableChunkData.parse(invalid,key,upgraded,-1,3));
        assertThrows(RegistrySerializationException.class,() -> SerializableChunkData.parse(valid,key,layout,-1,4));
        assertThrows(IOException.class,() -> BoundedNbt.parse(Arrays.copyOf(valid,valid.length-1)));
        for (String field : List.of("version","section","checksum","operations")) {
            var copy = (NBTTagCompound)level.copy();
            var data = copy.getCompoundTag(SerializableChunkData.KEY);
            data.removeTag("Checksum");
            if (field.equals("version")) data.setInteger("Version",4);
            if (field.equals("operations")) data.setTag("Operations",new NBTTagList());
            if (field.equals("section")) ((NBTTagCompound)data.getTagList("Sections").tagAt(1)).setInteger("SectionY",-1);
            var bytes = SerializableChunkData.write(copy);
            if (field.equals("checksum")) {
                var parsed = BoundedNbt.parse(bytes);
                parsed.getCompoundTag("Level").setLong("LastUpdate",32);
                var buffer=new ByteArrayOutputStream();
                net.minecraft.NBTBase.writeNamedTag(parsed,new DataOutputStream(buffer));
                bytes=buffer.toByteArray();
            }
            byte[] damaged=bytes;
            var failure=assertThrows(RegistrySerializationException.class,
                    () -> SerializableChunkData.parse(damaged,key,layout,-1,3));
            assertTrue(failure.getMessage().toLowerCase(Locale.ROOT).contains(field),failure.getMessage());
        }
    }

    private static NBTTagCompound entity(double y) {
        var pos = new NBTTagList();
        for (double value : new double[]{0.5,y,0.5}) pos.appendTag(new NBTTagDouble("",value));
        var entity = new NBTTagCompound();
        entity.setTag("Pos",pos);
        return entity;
    }

    @Test void entityAndMountPositionsUseAbsoluteHalfOpenBounds() throws IOException {
        var range = new HeightRange(-32,64);
        ChunkHeightMigration.checkEntity(entity(-32),range);
        ChunkHeightMigration.checkEntity(entity(31.999),range);
        for (double y : new double[]{-32.1,32,Double.NaN}) {
            var player = entity(0);
            player.setCompoundTag("Riding",entity(y));
            assertThrows(IOException.class,() -> ChunkHeightMigration.checkEntity(player,range));
        }
    }

    @Test void croppingRejectsEntitiesTilesAndTicksBeforeRemovingSections() throws IOException {
        var range = new HeightRange(-16,32);
        var smaller = new HeightRange(0,16);
        var key = Identifier.parse("test:moon");
        var old = new DimensionManifest.Layout(range,range,32,true,false,0,"test:demo",1,1,"a".repeat(64));
        var next = new DimensionManifest.Layout(smaller,smaller,16,true,false,0,"test:demo",2,2,"b".repeat(64));
        var source = new DimensionManifest.Entry(2,old,true,"");
        var target = new DimensionManifest.Entry(2,next,true,"",List.of(old.identity()));
        var level = metadata(key,old);
        for (var name : List.of("EntityData","TileEntityData","TileTicks")) {
            var copy = (NBTTagCompound)level.copy();
            var pending = new NBTTagList();
            var entry = entity(-1);
            entry.setInteger("y",-1);
            pending.appendTag(entry);
            copy.setTag(name,pending);
            var bytes = SerializableChunkData.write(copy);
            var error = assertThrows(IOException.class,
                    () -> ChunkHeightMigration.convert(bytes,key,source,target,-1,3,id -> true));
            assertTrue(error.getMessage().contains("outside new height"),error.getMessage());
        }
    }

    @Test void sectorLimitAndReplacement() throws IOException {
        assertEquals(255,RegionStorage.sectors(1044474));
        assertThrows(IOException.class,() -> RegionStorage.sectors(1044475));
        var store = new RegionStorage(dir);
        assertTrue(store.read(-1,-1).isEmpty());
        var a = new byte[10000];
        new Random(42).nextBytes(a);
        store.write(-1,-1,a);
        store.write(-2,-1,new byte[]{7});
        store.write(-1,-1,new byte[]{8});
        assertArrayEquals(new byte[]{7},store.read(-2,-1).orElseThrow());
        assertArrayEquals(new byte[]{8},store.read(-1,-1).orElseThrow());
        var file = dir.resolve("r.-1.-1.mca");
        var before = Files.readAllBytes(file);
        var large = new byte[1100000];
        new Random(42).nextBytes(large);
        assertThrows(IOException.class,() -> store.write(-1,-1,large));
        assertArrayEquals(before,Files.readAllBytes(file));
    }

    @Test void corruptionIsNeverMissingOrOverwritten() throws IOException {
        var store = new RegionStorage(dir);
        store.write(0,0,new byte[]{42});
        var file = dir.resolve("r.0.0.mca");
        byte[] valid = Files.readAllBytes(file);
        for (int offset : new int[]{-1,0,4,8192,8196,8197}) {
            Files.write(file,valid);
            try (var raw = new RandomAccessFile(file.toFile(),"rw")) {
                if (offset==-1) raw.setLength(1024);
                else {
                    raw.seek(offset);
                    raw.writeInt(offset==4 ? 513 : 0x7fffffff);
                }
            }
            var damaged = Files.readAllBytes(file);
            assertThrows(IOException.class,() -> store.read(0,0));
            assertThrows(IOException.class,() -> store.write(0,0,new byte[]{1}));
            assertArrayEquals(damaged,Files.readAllBytes(file));
        }
    }
}
