package org.moddedmite.fishloader.builtin.worldgen.game;

import java.io.IOException;
import java.nio.file.*;
import java.util.*;
import net.minecraft.resources.Identifier;
import static org.moddedmite.fishloader.builtin.worldgen.game.WorldgenRegistries.*;

/** Call with the save lock held, after successful registry validation and before opening chunks. */
public final class DimensionIds {
    private DimensionIds() {}

    public static Map<Identifier,Integer> bind(Path save, WorldgenPacks.Snapshot<?> snapshot,
                                               Set<Integer> occupied) throws IOException {
        return allocate(save,snapshot.lookup().registryOrThrow(LEVEL_STEM.key()).keySet(),occupied);
    }

    static Map<Identifier,Integer> allocate(Path save, Set<Identifier> active, Set<Integer> occupied) throws IOException {
        return org.moddedmite.fishloader.builtin.worldgen.api.DimensionManifest.allocate(save,active,occupied,Identifier::parse);
    }
}
