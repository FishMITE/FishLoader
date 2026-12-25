package net.minecraft.world.level.block.state;

import net.minecraft.Block;
import net.minecraft.resources.Identifier;

import java.util.Objects;

import static net.minecraft.core.registries.BuiltInRegistries.BLOCK;

/** R196 state: a registered block and its four metadata bits. Air has no backing Block. */
public record BlockState(Block block, int metadata) {
    public static final BlockState AIR = new BlockState(null, 0);

    public BlockState {
        if ((metadata & ~15) != 0 || (block == null && metadata != 0)) {
            throw new IllegalArgumentException("Invalid block metadata " + metadata);
        }
        if (block != null && (block.blockID <= 0 || block.blockID > 4095 || BLOCK.byId(block.blockID) != block)) {
            throw new IllegalArgumentException("Unregistered block at slot " + block.blockID);
        }
    }

    public static BlockState of(Block block, int metadata) {
        return new BlockState(Objects.requireNonNull(block), metadata);
    }

    public boolean isAir() { return block == null; }
    public Block getBlock() { return block; }
    public int getMetadata() { return metadata; }
    public Identifier identifier() {
        return isAir() ? Identifier.withDefaultNamespace("air") : BLOCK.getKey(block);
    }
}
