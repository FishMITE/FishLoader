package net.minecraft.data.tags;

import java.util.Arrays;
import java.util.Collection;
import java.util.function.Function;
import java.util.stream.Stream;
import net.minecraft.references.BlockItemId;
import net.minecraft.tags.BlockItemTagId;
import net.minecraft.Item;
import net.minecraft.Block;

import net.neoforged.neoforge.common.extensions.ICombinedAppenderExtension;

public abstract class BlockItemTagsProvider {
    private final Function<BlockItemTagId, BlockItemTagsProvider.CombinedAppender> tagSupplier;

    protected BlockItemTagsProvider(Function<BlockItemTagId, BlockItemTagsProvider.CombinedAppender> tagSupplier) {
        this.tagSupplier = tagSupplier;
    }

    protected BlockItemTagsProvider.CombinedAppender tag(BlockItemTagId tag) {
        return this.tagSupplier.apply(tag);
    }

    protected abstract void run();

    public static BlockItemTagsProvider.CombinedAppender wrapForBlocks(TagAppender<Block> appender) {
        return new BlockItemTagsProvider.CombinedAppender() {
            @Override
            public BlockItemTagsProvider.CombinedAppender addAll(Stream<BlockItemId> ids) {
                appender.addAll(ids.map(BlockItemId::block));
                return this;
            }

            @Override
            public BlockItemTagsProvider.CombinedAppender addTag(BlockItemTagId id) {
                appender.addTag(id.block());
                return this;
            }

            @Override
            public CombinedAppender addAllOptional(Stream<BlockItemId> ids) {
                ids.forEach(id -> appender.addOptional(id.block()));
                return this;
            }

            @Override
            public CombinedAppender addOptionalTag(BlockItemTagId id) {
                appender.addOptionalTag(id.block());
                return this;
            }

            @Override
            public CombinedAppender replace(boolean value) {
                appender.replace(value);
                return this;
            }

            @Override
            public CombinedAppender removeAll(Stream<BlockItemId> ids) {
                ids.forEach(id -> appender.remove(id.block()));
                return this;
            }

            @Override
            public CombinedAppender removeTag(BlockItemTagId id) {
                appender.remove(id.block());
                return this;
            }
        };
    }

    public static BlockItemTagsProvider.CombinedAppender wrapForItems(TagAppender<Item> appender) {
        return new BlockItemTagsProvider.CombinedAppender() {
            @Override
            public BlockItemTagsProvider.CombinedAppender addAll(Stream<BlockItemId> ids) {
                appender.addAll(ids.map(BlockItemId::item));
                return this;
            }

            @Override
            public BlockItemTagsProvider.CombinedAppender addTag(BlockItemTagId id) {
                appender.addTag(id.item());
                return this;
            }

            @Override
            public CombinedAppender addAllOptional(Stream<BlockItemId> ids) {
                ids.forEach(id -> appender.addOptional(id.item()));
                return this;
            }

            @Override
            public CombinedAppender addOptionalTag(BlockItemTagId id) {
                appender.addOptionalTag(id.item());
                return this;
            }

            @Override
            public CombinedAppender replace(boolean value) {
                appender.replace(value);
                return this;
            }

            @Override
            public CombinedAppender removeAll(Stream<BlockItemId> ids) {
                ids.forEach(id -> appender.remove(id.item()));
                return this;
            }

            @Override
            public CombinedAppender removeTag(BlockItemTagId id) {
                appender.remove(id.item());
                return this;
            }
        };
    }

    public interface CombinedAppender extends ICombinedAppenderExtension {
        BlockItemTagsProvider.CombinedAppender addAll(Stream<BlockItemId> ids);

        BlockItemTagsProvider.CombinedAppender addTag(BlockItemTagId id);

        default BlockItemTagsProvider.CombinedAppender addTag(BlockItemTagId... ids) {
            for (BlockItemTagId id : ids) {
                this.addTag(id);
            }

            return this;
        }

        default BlockItemTagsProvider.CombinedAppender add(BlockItemId... ids) {
            this.addAll(Arrays.stream(ids));
            return this;
        }

        default BlockItemTagsProvider.CombinedAppender addAll(Collection<BlockItemId> ids) {
            this.addAll(ids.stream());
            return this;
        }
    }
}
