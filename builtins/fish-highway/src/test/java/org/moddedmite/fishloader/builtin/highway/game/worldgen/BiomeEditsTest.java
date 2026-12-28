package org.moddedmite.fishloader.builtin.highway.game.worldgen;

import java.util.*;
import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.Test;
import org.moddedmite.fishloader.builtin.highway.api.worldgen.BiomeEdits.*;
import org.moddedmite.fishloader.builtin.highway.game.worldgen.WorldgenRegistries.Biome;
import static org.junit.jupiter.api.Assertions.*;

class BiomeEditsTest {
    private final Identifier biome = Identifier.parse("test:plain");
    private final Identifier ore = Identifier.parse("test:ore");
    private final Identifier cave = Identifier.parse("test:cave");
    private final Identifier tree = Identifier.parse("test:tree");
    private final Biome original = new Biome(List.of(List.of(ore, tree)), List.of(cave));

    @Test void changesAreLocalAndRepeatable() {
        var add = new Edit(6, ore, true, "a:ore");
        var plan = new Plan(List.of(add, add, new Edit(0, ore, false, "b:clear")),
                List.of(new Edit(0,cave,true,"a:cave"), new Edit(0,cave,false,"b:clear")));
        var changed = WorldgenPacks.applyEdits(biome, original, plan, Set.of(ore,tree), Set.of(cave), new HashSet<>());
        assertEquals(List.of(tree), changed.features().getFirst());
        assertEquals(List.of(ore), changed.features().get(6));
        assertTrue(changed.carvers().isEmpty());
        assertEquals(List.of(cave), original.carvers());
        assertEquals(List.of(List.of(ore,tree)), original.features());
        assertEquals(changed, WorldgenPacks.applyEdits(biome, changed, plan, Set.of(ore,tree), Set.of(cave), new HashSet<>()));
    }

    @Test void missingReferencesIdentifyTheRule() {
        for (var plan : List.of(new Plan(List.of(new Edit(0,ore,true,"bad:rule")), List.of()),
                new Plan(List.of(), List.of(new Edit(0,cave,true,"bad:rule"))))) {
            var failure = assertThrows(IllegalArgumentException.class, () ->
                    WorldgenPacks.applyEdits(biome, original, plan, Set.of(), Set.of(), new HashSet<>()));
            assertTrue(failure.getMessage().contains("bad:rule"));
            assertTrue(failure.getMessage().contains("test:plain"));
        }
    }
}
