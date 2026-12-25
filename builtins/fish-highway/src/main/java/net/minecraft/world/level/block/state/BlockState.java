package net.minecraft.world.level.block.state;

import net.minecraft.Block;
import net.minecraft.resources.Identifier;

import java.util.Objects;
import net.minecraft.world.level.block.state.properties.Property;

import static net.minecraft.core.registries.BuiltInRegistries.BLOCK;

/** R196 state: a registered block and its four metadata bits. Air has no backing Block. */
public record BlockState(Block block, int metadata) {
    public static final BlockState AIR = new BlockState(null, 0);

    public BlockState {
        if ((metadata & ~15) != 0 || (block == null && metadata != 0)) {
            throw new IllegalArgumentException("Invalid block metadata " + metadata);
        }
        if (block != null && (block.blockID <= 0 || block.blockID > 4095
                || (BLOCK.byId(block.blockID) != block && Block.blocksList[block.blockID] != block))) {
            throw new IllegalArgumentException("Unregistered block at slot " + block.blockID);
        }
    }

    public static BlockState of(Block block, int metadata) {
        return new BlockState(Objects.requireNonNull(block), metadata);
    }

    public boolean isAir() { return block == null; }
    public Block getBlock() { return block; }
    public int getMetadata() { return metadata; }
    @SuppressWarnings("unchecked")
    public <T extends Comparable<T>> T getValue(Property<T> property) {
        if (isAir()) throw new IllegalStateException("Air has no block properties");
        var definition = StateDefinition.forBlock(block);
        if (definition == null) throw new IllegalStateException("No state definition for " + identifier());
        return (T) definition.getValue(metadata, property);
    }
    public <T extends Comparable<T>> BlockState setValue(Property<T> property, T value) {
        if (isAir()) throw new IllegalStateException("Air has no block properties");
        var definition = StateDefinition.forBlock(block);
        if (definition == null) throw new IllegalStateException("No state definition for " + identifier());
        return of(block, definition.getMetadataFor(property, value, metadata));
    }
    public BlockState cycle(Property<?> property) {
        if (isAir()) throw new IllegalStateException("Air has no block properties");
        var definition = StateDefinition.forBlock(block);
        if (definition == null) throw new IllegalStateException("No state definition for " + identifier());
        return of(block, definition.cycle(property, metadata));
    }
    public Identifier identifier() {
        return isAir() ? Identifier.withDefaultNamespace("air") : BLOCK.getKey(block);
    }
}
