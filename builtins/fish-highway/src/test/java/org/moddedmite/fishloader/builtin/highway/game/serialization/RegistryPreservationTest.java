package org.moddedmite.fishloader.builtin.highway.game.serialization;

import java.io.*;
import java.nio.file.*;
import java.util.*;
import net.minecraft.CompressedStreamTools;
import net.minecraft.NBTTagCompound;
import net.minecraft.NBTTagList;
import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.moddedmite.fishloader.builtin.highway.api.dimensions.DimensionManifest;
import org.moddedmite.fishloader.builtin.highway.api.worldgen.HeightRange;
import static org.junit.jupiter.api.Assertions.*;

class RegistryPreservationTest {
    @TempDir Path save;
    private static final Identifier KEY = Identifier.parse("test:moon");
    private static final Set<String> MISSING = Set.of("gone:tool","gone:animal","gone:ore","gone:chest");

    private static Map<Identifier,DimensionManifest.Entry> entries(boolean named) {
        var range = new HeightRange(0,256);
        var layout = new DimensionManifest.Layout(range,range,256,true,false,64,"test:generator",1,1,"a".repeat(64));
        return Map.of(KEY,new DimensionManifest.Entry(2,layout,named,""));
    }

    private static NBTTagCompound inventory(String id) {
        var stack = new NBTTagCompound();
        stack.setString("id",id);
        var items = new NBTTagList();
        items.appendTag(stack);
        var player = new NBTTagCompound();
        player.setTag("Inventory",items);
        return player;
    }

    private static byte[] record(String id) throws IOException {
        var bytes = new ByteArrayOutputStream();
        CompressedStreamTools.write(inventory(id),new DataOutputStream(bytes));
        return bytes.toByteArray();
    }

    @Test void onlyTheAffectedDimensionIsBlockedAndOriginalPayloadSurvives() throws IOException {
        for (boolean named : List.of(true,false)) {
            var world = Files.createTempDirectory(save,"world");
            var entries = entries(named);
            var region = entries.get(KEY).directory(world,KEY).resolve("region");
            var store = new RegionStorage(region);
            for (var id : MISSING) {
                store.write(-4,0,record(id));
                var file = region.resolve("r.-1.0.mca");
                var before = Files.readAllBytes(file);
                assertEquals(Set.of(KEY),RegistryPreservation.inspect(world,entries,MISSING));
                assertArrayEquals(before,Files.readAllBytes(file));
                assertTrue(RegistryPreservation.inspect(world,entries,Set.of("other:tool")).isEmpty());
            }
        }
    }

    @Test void overworldAndPlayerReferencesCannotBeDiscarded() throws IOException {
        var file = Files.createDirectories(save.resolve("players")).resolve("test.dat");
        try (var out = Files.newOutputStream(file)) { CompressedStreamTools.writeCompressed(inventory("gone:tool"),out); }
        assertThrows(MissingRegistryEntryException.class,() -> RegistryPreservation.inspect(save,entries(true),MISSING));
        try (var out = Files.newOutputStream(file)) { CompressedStreamTools.writeCompressed(inventory("test:ok"),out); }
        var store = new RegionStorage(save.resolve("region"));
        store.write(1,2,record("gone:animal"));
        assertThrows(IOException.class,() -> RegistryPreservation.inspect(save,entries(true),MISSING));
        assertArrayEquals(record("gone:animal"),store.read(1,2).orElseThrow());
    }
}
