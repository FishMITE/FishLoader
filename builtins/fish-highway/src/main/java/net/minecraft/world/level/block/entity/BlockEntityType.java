package net.minecraft.world.level.block.entity;

import net.minecraft.Block;
import net.minecraft.TileEntity;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;

import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Objects;
import java.util.Set;
import java.util.function.Supplier;

public final class BlockEntityType<T extends TileEntity> {
    private final Class<T> implementation;
    private final ResourceKey<BlockEntityType<?>> key;
    private final Supplier<T> factory;
    private final Set<Block> blocks;
    private final Set<Block> validBlocksView;

    private BlockEntityType(ResourceKey<BlockEntityType<?>> key, Builder<T> builder, Class<T> implementation) {
        this.implementation = implementation;
        if (!key.isFor(Registries.BLOCK_ENTITY_TYPE)) throw new IllegalArgumentException("Wrong registry for " + key);
        this.key = key;
        factory = builder.factory;
        blocks = new LinkedHashSet<>(builder.blocks);
        validBlocksView = Collections.unmodifiableSet(blocks);
    }

    // The old event supplies no valid block list. Placement remains with ITileEntityProvider.
    public static <T extends TileEntity> BlockEntityType<T> legacy(ResourceKey<BlockEntityType<?>> key, Supplier<T> factory) {
        return new BlockEntityType<>(key, new Builder<>(factory, new Block[0]), null);
    }

    /** Null for definitions without an automatic R196 class binding. */
    public Class<T> implementation() { return implementation; }
    public ResourceKey<BlockEntityType<?>> key() { return key; }
    public String getDescriptionId() { return key.identifier().toLanguageKey("block"); }
    public Set<Block> getValidBlocks() { return validBlocksView; }
    public boolean isValid(Block block) { return block != null && blocks.contains(block); }

    public void highway$addValidBlock(Block block) {
        org.moddedmite.fishloader.builtin.highway.game.entity.EntityBindings.checkExtending();
        blocks.add(Objects.requireNonNull(block));
    }

    public T create() {
        T result = Objects.requireNonNull(factory.get(), "Empty block entity factory result for " + key);
        if (implementation != null && result.getClass() != implementation) {
            throw new IllegalStateException("Expected " + implementation + " for " + key + ", got " + result.getClass());
        }
        return result;
    }

    public static final class Builder<T extends TileEntity> {
        private final Supplier<T> factory;
        private final Set<Block> blocks;

        private Builder(Supplier<T> factory, Block[] blocks) {
            this.factory = Objects.requireNonNull(factory);
            this.blocks = Set.of(blocks);
        }

        public static <T extends TileEntity> Builder<T> of(Supplier<T> factory, Block... blocks) {
            if (blocks.length == 0) throw new IllegalArgumentException("Missing valid blocks");
            return new Builder<>(factory, blocks);
        }

        public BlockEntityType<T> build(ResourceKey<BlockEntityType<?>> key) {
            return new BlockEntityType<>(key, this, null);
        }

        public BlockEntityType<T> build(ResourceKey<BlockEntityType<?>> key, Class<T> implementation) {
            return new BlockEntityType<>(key, this, Objects.requireNonNull(implementation));
        }
    }
}
