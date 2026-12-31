package net.neoforged.neoforge.event;

import net.minecraft.Block;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.neoforged.bus.api.Event;
import net.neoforged.fml.event.IModBusEvent;
import org.moddedmite.fishloader.builtin.highway.game.entity.EntityBindings;

import java.util.Collection;
import java.util.Objects;
import java.util.function.BooleanSupplier;

public final class BlockEntityTypeAddBlocksEvent extends Event implements IModBusEvent {
    private final BooleanSupplier open;
    private final Thread owner = Thread.currentThread();

    public BlockEntityTypeAddBlocksEvent(BooleanSupplier open) {
        this.open = Objects.requireNonNull(open);
    }

    private void checkOpen() {
        if (!open.getAsBoolean() || Thread.currentThread() != owner) {
            throw new IllegalStateException("Block entity type modification outside BlockEntityTypeAddBlocksEvent");
        }
    }

    public Collection<BlockEntityType<?>> getAllTypes() {
        return BuiltInRegistries.BLOCK_ENTITY_TYPE.stream().toList();
    }

    public boolean hasBlock(BlockEntityType<?> blockEntityType, Block block) {
        return Objects.requireNonNull(blockEntityType).isValid(block);
    }

    public void modify(BlockEntityType<?> blockEntityType, Block... blocksToAdd) {
        checkOpen();
        EntityBindings.addBlocks(blockEntityType, blocksToAdd);
    }
}
