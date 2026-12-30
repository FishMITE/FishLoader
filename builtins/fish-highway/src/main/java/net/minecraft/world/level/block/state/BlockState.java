package net.minecraft.world.level.block.state;

import com.mojang.datafixers.util.Either;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.MapCodec;
import java.util.Optional;
import net.minecraft.Block;
import net.minecraft.resources.Identifier;

import java.io.IOException;
import java.util.Objects;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.level.block.state.properties.Property;

import static net.minecraft.core.registries.BuiltInRegistries.BLOCK;

/** A registered block, legacy metadata and extended properties. */
public record BlockState(Block block, int metadata, int extension) implements net.neoforged.neoforge.common.extensions.IBlockStateExtension {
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

    public static final BlockState AIR = new BlockState(net.minecraft.Blocks.AIR, 0);
    private static final Identifier AIR_ID = Identifier.withDefaultNamespace("air");

    public static BlockState defaultState(Block block) {
        if (block == net.minecraft.Blocks.AIR) return AIR;
        return StateDefinition.forBlock(block) == null ? of(block, 0) : ((BlockStateAccess) block).defaultBlockState();
    }

    private static MapCodec<BlockState> stateCodec(Block block) {
        var definition = StateDefinition.forBlock(block);
        var state = defaultState(block);
        if (definition == null || definition.isSingletonState()) return MapCodec.unit(state);
        return definition.propertiesCodec().codec().lenientOptionalFieldOf("properties")
                .xmap(properties -> properties.orElse(state), Optional::of);
    }

    public static final Codec<BlockState> FULL_CODEC = Codec.lazyInitialized(() ->
            BLOCK.byNameCodec().dispatch("id", BlockState::getBlock, BlockState::stateCodec)
                    .validate(state -> StateDefinition.forBlock(state.block) == null && state.metadata != 0
                            ? DataResult.error(() -> "Cannot encode unmapped metadata for " + state.identifier())
                            : DataResult.success(state)).stable());
    private static final Codec<Either<Block, BlockState>> CONSTANT_OR_DISPATCH_CODEC =
            Codec.lazyInitialized(() -> Codec.either(BLOCK.byNameCodec(), FULL_CODEC));
    public static final Codec<BlockState> CODEC = CONSTANT_OR_DISPATCH_CODEC.xmap(
            either -> either.map(BlockState::defaultState, state -> state),
            state -> state.equals(defaultState(state.block)) ? Either.left(state.block) : Either.right(state));

    public static final StreamCodec<StreamCodec.IO, BlockState> STREAM_CODEC = StreamCodec.of((buf, state) -> {
        if (state.isAir()) {
            Identifier.STREAM_CODEC.encode(buf, AIR_ID);
            return;
        }
        Identifier.STREAM_CODEC.encode(buf, state.identifier());
        ByteBufCodecs.VAR_INT.encode(buf, state.getStateIndex());
    }, buf -> {
        Identifier id = Identifier.STREAM_CODEC.decode(buf);
        if (AIR_ID.equals(id)) return AIR;
        Block block = BLOCK.getOptional(id).orElseThrow(() -> new IOException("Unknown block: " + id));
        int index = ByteBufCodecs.VAR_INT.decode(buf);
        try {
            return fromIndex(block, index);
        } catch (IllegalArgumentException ex) {
            throw new IOException("Invalid block state index " + index + " for " + id, ex);
        }
    });

    public BlockState {
        Objects.requireNonNull(block);
        if ((metadata & ~15) != 0 || (block.blockID == 0 && metadata != 0)) {
            throw new IllegalArgumentException("Invalid block metadata " + metadata);
        }
        var definition = StateDefinition.forBlock(block);
        int width = definition == null ? 1 : definition.getExtensionCount();
        if (extension < 0 || extension >= width || (definition != null && !definition.getProperties().isEmpty()
                && metadata >= definition.getStateCount() / width)) {
            throw new IllegalArgumentException("Invalid block state combination");
        }
        if (block.blockID == 0 ? block != net.minecraft.Blocks.AIR : block.blockID < 0 || block.blockID >= Block.blocksList.length
                || Block.blocksList[block.blockID] != block) {
            throw new IllegalArgumentException("Unregistered block at slot " + block.blockID);
        }
    }

    public static BlockState of(Block block, int metadata) {
        return new BlockState(Objects.requireNonNull(block), metadata);
    }

    public java.util.Collection<Property<?>> getProperties() {
        var definition = StateDefinition.forBlock(block);
        return definition == null ? java.util.List.of() : definition.getProperties();
    }

    public boolean hasProperty(Property<?> property) {
        return getProperties().contains(property);
    }

    public <T extends Comparable<T>> BlockState trySetValue(Property<T> property, T value) {
        return hasProperty(property) ? setValue(property, value) : this;
    }

    public BlockState withPropertiesOf(BlockState source) {
        BlockState result = this;
        for (var property : source.getProperties()) {
            if (result.hasProperty(property)) result = result.copyProperty(source, property);
        }
        return result;
    }

    private <T extends Comparable<T>> BlockState copyProperty(BlockState source, Property<T> property) {
        return setValue(property, source.getValue(property));
    }

    public boolean isAir() { return block == net.minecraft.Blocks.AIR; }
    public boolean is(net.minecraft.tags.TagKey<Block> tag) {
        return block.builtInRegistryHolder().is(tag);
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
        return context.resolveModification(this, action, simulate);
    }
}
