package net.minecraft.world.level.block.state;

import net.minecraft.Block;
import net.minecraft.resources.Identifier;

import java.util.Objects;
import net.minecraft.world.level.block.state.properties.Property;

import static net.minecraft.core.registries.BuiltInRegistries.BLOCK;

/** A registered block, legacy metadata and extended properties. Air has no backing Block. */
public record BlockState(Block block, int metadata, int extension) {
    public net.minecraft.world.level.material.FluidState getFluidState() {
        return isAir() ? net.minecraft.world.level.material.Fluids.EMPTY.defaultFluidState()
                : ((net.neoforged.neoforge.common.extensions.IBlockExtension) block).getFluidState(this);
    }
    public BlockState(Block block, int metadata) {
        this(block, metadata, defaultExtension(block));
    }

    private static int defaultExtension(Block block) {
        var definition = StateDefinition.forBlock(block);
        if (definition == null || definition.getExtensionCount() == 1) return 0;
        return ((BlockStateAccess) block).defaultBlockState().extension();
    }

    public static BlockState fromIndex(Block block, int index) {
        var definition = StateDefinition.forBlock(Objects.requireNonNull(block));
        int width = definition == null ? 1 : definition.getExtensionCount();
        return new BlockState(block, index / width, index % width);
    }

    public int getStateIndex() {
        var definition = StateDefinition.forBlock(block);
        return definition == null ? metadata : metadata * definition.getExtensionCount() + extension;
    }

    public static final BlockState AIR = new BlockState(null, 0);

    public BlockState {
        if ((metadata & ~15) != 0 || (block == null && metadata != 0)) {
            throw new IllegalArgumentException("Invalid block metadata " + metadata);
        }
        var definition = StateDefinition.forBlock(block);
        int width = definition == null ? 1 : definition.getExtensionCount();
        if (extension < 0 || extension >= width || (definition != null && !definition.getProperties().isEmpty()
                && metadata >= definition.getStateCount() / width)) {
            throw new IllegalArgumentException("Invalid block state combination");
        }
        if (block != null && (block.blockID <= 0 || block.blockID >= Block.blocksList.length
                || (BLOCK.byId(block.blockID) != block && Block.blocksList[block.blockID] != block))) {
            throw new IllegalArgumentException("Unregistered block at slot " + block.blockID);
        }
    }

    public static BlockState of(Block block, int metadata) {
        return new BlockState(Objects.requireNonNull(block), metadata);
    }

    public boolean isAir() { return block == null; }
    public boolean is(net.minecraft.tags.TagKey<Block> tag) {
        return !isAir() && BLOCK.wrapAsHolder(block).is(tag);
    }
    public Block getBlock() { return block; }
    public int getMetadata() { return metadata; }
    @SuppressWarnings("unchecked")
    public <T extends Comparable<T>> T getValue(Property<T> property) {
        if (isAir()) throw new IllegalStateException("Air has no block properties");
        var definition = StateDefinition.forBlock(block);
        if (definition == null) throw new IllegalStateException("No state definition for " + identifier());
        return (T) definition.getValue(getStateIndex(), property);
    }
    public <T extends Comparable<T>> BlockState setValue(Property<T> property, T value) {
        if (isAir()) throw new IllegalStateException("Air has no block properties");
        var definition = StateDefinition.forBlock(block);
        if (definition == null) throw new IllegalStateException("No state definition for " + identifier());
        return definition.state(definition.withValue(property, value, getStateIndex()));
    }
    public BlockState cycle(Property<?> property) {
        if (isAir()) throw new IllegalStateException("Air has no block properties");
        var definition = StateDefinition.forBlock(block);
        if (definition == null) throw new IllegalStateException("No state definition for " + identifier());
        return definition.state(definition.cycle(property, getStateIndex()));
    }
    public Identifier identifier() {
        return isAir() ? Identifier.withDefaultNamespace("air") : BLOCK.getKey(block);
    }

    public BlockState getToolModifiedState(net.neoforged.neoforge.common.ToolUseContext context,
                                           net.neoforged.neoforge.common.ItemAbility action, boolean simulate) {
        return isAir() ? null : ((net.neoforged.neoforge.common.extensions.IBlockExtension) block)
                .getToolModifiedState(this, context, action, simulate);
    }
}
