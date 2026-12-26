package net.minecraft.data;

import com.mojang.serialization.JsonOps;
import java.nio.file.*;
import java.util.*;
import net.minecraft.data.loot.*;
import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.moddedmite.fishloader.builtin.highway.api.LootDefinition;
import org.moddedmite.fishloader.builtin.highway.api.LootDefinition.*;
import org.moddedmite.fishloader.builtin.highway.api.LootTables;
import static org.junit.jupiter.api.Assertions.*;

class LootTableTest {
    private final Identifier a = Identifier.parse("test:a"), b = Identifier.parse("test:b");
    private final ChestContext chest = new ChestContext();
    private final Entry item = Entry.item(a,1,3);

    private LootDefinition table(Entry entry, Condition... conditions) {
        return new LootDefinition(List.of(new Pool(1,List.of(entry),List.of(conditions))));
    }

    @Test void replayAndWeights() {
        var root = new LootDefinition(List.of(new Pool(64,List.of(Entry.table(b,2),Entry.empty(1)),List.of())));
        var tables = new LootTables(Map.of(a,root,b,table(item,Condition.chance(1))));
        var drops = tables.roll(a,chest,new Random(123));
        assertEquals(drops,tables.roll(a,chest,new Random(123)));
        assertTrue(drops.size() > 0 && drops.size() < 64);
        assertTrue(drops.stream().allMatch(d -> d.equals(new Drop(a,3))));
        assertTrue(new LootTables(Map.of(a,table(item,Condition.chance(0)))).roll(a,chest,new Random()).isEmpty());
        assertThrows(IllegalArgumentException.class, () -> Entry.empty(0));
        assertThrows(IllegalArgumentException.class, () -> new Pool(1,List.of(item,Entry.empty(Integer.MAX_VALUE)),List.of()));
        assertThrows(IllegalArgumentException.class, () -> Condition.chance(Double.NaN));
        assertThrows(IllegalArgumentException.class, () -> Condition.chance(1.1));
    }

    @Test void badReferencesAndExpansion() {
        var link = table(Entry.table(b,1),Condition.chance(0));
        assertThrows(IllegalArgumentException.class, () -> new LootTables(Map.of(a,link)));
        assertThrows(IllegalArgumentException.class, () -> new LootTables(Map.of(a,link,b,table(Entry.table(a,1)))));
        var huge = new LootDefinition(List.of(new Pool(1024,List.of(Entry.table(b,1)),List.of())));
        var child = new LootDefinition(List.of(new Pool(1024,List.of(item),List.of())));
        assertThrows(IllegalArgumentException.class, () -> new LootTables(Map.of(a,huge,b,child)));
    }

    @Test void contextsAndCodec() {
        var block = table(item,Condition.state("powered","true"),Condition.exploded(false),Condition.tool(a));
        var entity = table(item,Condition.killer(b),Condition.playerKill());
        for (var definition : List.of(block,entity)) {
            var json = LootDefinition.CODEC.encodeStart(JsonOps.INSTANCE,definition).getOrThrow();
            assertEquals(definition,LootDefinition.CODEC.parse(JsonOps.INSTANCE,json).getOrThrow());
        }
        var tables = new LootTables(Map.of(a,block,b,entity));
        var rng = new Random(0);
        assertEquals(1,tables.roll(a,new BlockContext(a,0,false,Map.of("powered","true")),rng).size());
        assertTrue(tables.roll(a,new BlockContext(a,0,false,Map.of("powered","false")),rng).isEmpty());
        assertTrue(tables.roll(b,new EntityContext(a,true),rng).isEmpty());
        assertEquals(1,tables.roll(b,new EntityContext(b,true),rng).size());
        assertThrows(IllegalArgumentException.class, () -> tables.roll(a,chest,rng));
        assertThrows(IllegalArgumentException.class, () -> new LootTables(Map.of(a,table(Entry.table(b,1),Condition.chance(0)),b,entity))
                .roll(a,chest,rng));
    }

    @Test void duplicateProvidersAndWrongContext(@TempDir Path root) {
        LootTableSubProvider provider = output -> output.accept(a,table(item));
        var generator = new DataGenerator(new PackOutput(root.resolve("duplicates")));
        generator.addProvider("server",new LootTableProvider(generator.getPackOutput(),provider,provider));
        assertThrows(IllegalArgumentException.class, () -> generator.run(false));
        var invalid = new DataGenerator(new PackOutput(root.resolve("invalid")));
        invalid.addProvider("server",new LootTableProvider(invalid.getPackOutput(), output ->
                output.accept(Identifier.parse("test:blocks/wrong"),table(item,Condition.playerKill()))));
        assertThrows(IllegalArgumentException.class, () -> invalid.run(false));
    }
}
