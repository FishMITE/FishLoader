package org.moddedmite.fishloader.builtin.highway.game.dimensions;

import java.io.IOException;
import java.nio.file.*;
import java.util.*;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.levelgen.WorldgenRandom;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.moddedmite.fishloader.builtin.highway.game.worldgen.WorldgenPacks;
import org.moddedmite.fishloader.builtin.highway.game.worldgen.density.DensityTypes;
import static org.junit.jupiter.api.Assertions.*;
import static org.moddedmite.fishloader.builtin.highway.game.worldgen.WorldgenRegistries.*;

class DimensionSnapshotsTest {
    @TempDir Path save;
    private final Identifier key = Identifier.parse("probe:ridge");
    private final Path data = Path.of(System.getProperty("fish.test.dimensions")).resolve("data");

    @Test void snapshotSurvivesPackRemovalAndRejectsCorruption() throws IOException {
        var override = Files.createDirectories(save.resolve("addon/probe/dimension_type")).resolve("scaled.json");
        Files.writeString(override,Files.readString(data.resolve("probe/dimension_type/scaled.json"))
                .replace("0.35","0.65"));
        var packs = List.of(new WorldgenPacks.Pack("base",data,0),
                new WorldgenPacks.Pack("override",save.resolve("addon"),1));
        var settings = new DimensionDefinition.Settings(64,Map.of(Identifier.parse("probe:plain"),Identifier.parse("plains")));
        var store = new DimensionSnapshots(save);
        var definition = DimensionDefinition.capture(key,settings,packs);
        var hash = store.stage(definition);
        var path = save.resolve("fish-worldgen/"+hash+".json");
        assertFalse(Files.exists(path));
        store.publish();
        Files.delete(override);
        var reopened = new DimensionSnapshots(save);
        var value = reopened.load(key,hash);
        assertEquals(hash,value.layout(hash).configDigest());
        assertEquals(settings,value.settings());
        assertTrue(value.sameConfiguration(definition));
        var changed = DimensionDefinition.capture(key,settings,packs);
        assertFalse(value.sameConfiguration(changed));
        value.checkUpgrade(changed);
        var remapped = new DimensionDefinition.Settings(64,Map.of(Identifier.parse("probe:plain"),Identifier.parse("desert")));
        assertThrows(IOException.class,() -> value.checkUpgrade(new DimensionDefinition(key,remapped,value.resources())));
        Files.writeString(override,Files.readString(data.resolve("probe/dimension_type/scaled.json"))
                .replace("2.0","3.0"));
        var scaled = DimensionDefinition.capture(key,settings,packs);
        assertThrows(IOException.class,() -> value.checkUpgrade(scaled));
        assertEquals(Set.of(key),value.resources().registries().get(LEVEL_STEM.key().identifier()).keySet());
        var loader = new WorldgenPacks<String>(Identifier::getPath,DensityTypes::new);
        var snapshot = loader.restore(42,WorldgenRandom.Algorithm.LEGACY,value.resources());
        var type = snapshot.lookup().registryOrThrow(DIMENSION_TYPE.key()).getValueOrThrow(Identifier.parse("probe:scaled"));
        assertEquals(0.65f,type.ambientLight());
        assertEquals(42,snapshot.densities().randomState().seed());
        assertThrows(IOException.class,() -> reopened.load(Identifier.parse("probe:other"),hash));
        Files.writeString(path,"{}");
        assertThrows(IOException.class,() -> reopened.load(key,hash));
        Files.delete(path);
        assertThrows(IOException.class,() -> reopened.load(key,hash));
        Files.createSymbolicLink(path,data.resolve("probe/dimension/ridge.json"));
        assertThrows(IOException.class,() -> reopened.load(key,hash));
    }
}
