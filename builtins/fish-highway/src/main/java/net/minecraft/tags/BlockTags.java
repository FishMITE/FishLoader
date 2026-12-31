package net.minecraft.tags;

import net.minecraft.Block;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;

public final class BlockTags {
    public static final TagKey<Block> BEACON_BASE_BLOCKS =
            TagKey.create(Registries.BLOCK, Identifier.withDefaultNamespace("beacon_base_blocks"));

    public static final TagKey<Block> PATHFINDING_AVOID_IN_AIR = create("pathfinding/avoid_in_air");
    public static final TagKey<Block> PATHFINDING_DAMAGE_CAUTIOUS = create("pathfinding/damage_cautious");
    public static final TagKey<Block> PATHFINDING_DAMAGING = create("pathfinding/damaging");
    public static final TagKey<Block> PATHFINDING_DROP_DOWN = create("pathfinding/drop_down");
    public static final TagKey<Block> PATHFINDING_LEAVES = create("pathfinding/leaves");
    public static final TagKey<Block> PATHFINDING_OPEN = create("pathfinding/open");
    public static final TagKey<Block> PATHFINDING_POWDER_SNOW = create("pathfinding/powder_snow");
    public static final TagKey<Block> PATHFINDING_RAILS = create("pathfinding/rails");
    public static final TagKey<Block> PATHFINDING_STICKY = create("pathfinding/sticky");

    private static TagKey<Block> create(String path) {
        return TagKey.create(Registries.BLOCK, Identifier.withDefaultNamespace(path));
    }

    private BlockTags() {}
}
