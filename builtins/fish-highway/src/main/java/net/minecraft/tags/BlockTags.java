package net.minecraft.tags;

import net.minecraft.Block;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;

public final class BlockTags {
    public static final TagKey<Block> BEACON_BASE_BLOCKS =
            TagKey.create(Registries.BLOCK, Identifier.withDefaultNamespace("beacon_base_blocks"));

    private BlockTags() {}
}
