package org.moddedmite.fishloader.builtin.highway.game.worldgen;

import org.moddedmite.fishloader.builtin.highway.api.dimensions.DimensionManifest;

import java.io.IOException;
import java.nio.file.*;
import java.util.*;
import org.moddedmite.fishloader.builtin.highway.api.worldgen.*;
import net.minecraft.resources.Identifier;
import static org.moddedmite.fishloader.builtin.highway.game.worldgen.WorldgenRegistries.*;

/** Stable test layout for exercising key allocation independently of pack contents. */
final class DimensionIds {
    private DimensionIds() {}

    public static Map<Identifier,Integer> bind(Path save, WorldgenPacks.Snapshot<?> snapshot,
                                               Set<Integer> occupied) throws IOException {
        return allocate(save,snapshot.lookup().registryOrThrow(LEVEL_STEM.key()).keySet(),occupied);
    }

    static Map<Identifier,Integer> allocate(Path save, Set<Identifier> active, Set<Integer> occupied) throws IOException {
        var range = new HeightRange(0,256);
        var fixture = new DimensionManifest.Layout(range,range,256,true,false,64,"test:noise",1,1,"a".repeat(64));
        var layouts = new HashMap<Identifier,DimensionManifest.Layout>();
        active.forEach(key -> layouts.put(key,fixture));
        var plan = DimensionManifest.plan(save,layouts,occupied,Identifier::parse);
        plan.commit();
        return plan.ids();
    }
}
