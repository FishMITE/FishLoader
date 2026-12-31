package net.minecraft.world.item;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.*;
import net.minecraft.advancements.predicates.BlockPredicate;

public record AdventureModePredicate(List<BlockPredicate> predicates) {
    public static final Codec<AdventureModePredicate> CODEC = RecordCodecBuilder.create(i -> i.group(
            BlockPredicate.CODEC.listOf(0, 256).fieldOf("predicates").forGetter(AdventureModePredicate::predicates)
    ).apply(i, AdventureModePredicate::new));

    public AdventureModePredicate {
        predicates = List.copyOf(predicates);
        if (predicates.size() > 256) throw new IllegalArgumentException("Too many block predicates");
    }
    public boolean test(net.minecraft.World world, int x, int y, int z) {
        if (!world.blockExists(x, y, z)) return false;
        var pos = new net.minecraft.core.BlockPos(x,y,z);
        var lookup = net.minecraft.core.HolderLookup.Provider.builtins();
        for (var predicate : predicates) if (predicate.matches(world, pos, lookup)) return true;
        return false;
    }
}
