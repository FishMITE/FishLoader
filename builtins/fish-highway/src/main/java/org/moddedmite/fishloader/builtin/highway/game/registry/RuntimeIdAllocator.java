package org.moddedmite.fishloader.builtin.highway.game.registry;

import java.util.BitSet;
import java.util.function.IntPredicate;

/** Plan a batch against live slots without touching the game arrays. IDs are final array indices. */
final class RuntimeIdAllocator {
    private final IntPredicate occupiedBlock;
    private final IntPredicate occupiedItem;
    private final BitSet blocks = new BitSet();
    private int extended = RuntimeSlots.BLOCK_COUNT;
    private int fallback = RuntimeSlots.ITEM_OFFSET;
    private final BitSet reserved = new BitSet();
    private int block = RuntimeSlots.ITEM_OFFSET;
    private int item = RuntimeSlots.BLOCK_COUNT;

    RuntimeIdAllocator(IntPredicate occupiedBlock, IntPredicate occupiedItem) {
        this.occupiedBlock = occupiedBlock;
        this.occupiedItem = occupiedItem;
    }

    int reserveBlock() {
        while (block < RuntimeSlots.BLOCK_COUNT && (occupiedBlock.test(block) || occupiedItem.test(block))) block++;
        if (block == RuntimeSlots.BLOCK_COUNT) {
            while (fallback < block && (occupiedBlock.test(fallback) || blocks.get(fallback))) fallback++;
            if (fallback == block) {
                while (extended < RuntimeSlots.BLOCK_LIMIT && occupiedBlock.test(extended)) extended++;
                if (extended == RuntimeSlots.BLOCK_LIMIT) throw new IllegalStateException("No free block slot");
                blocks.set(extended);
                return extended++;
            }
            blocks.set(fallback);
            return fallback++;
        }
        blocks.set(block);
        return block++;
    }

    int reserveForm(int slot) {
        if (slot >= RuntimeSlots.BLOCK_COUNT || occupiedItem.test(slot)) return reserveItem();
        reserved.set(slot);
        return slot;
    }

    BitSet blockReservations() { return blocks; }

    int reserveItem() {
        while (item < RuntimeSlots.ITEM_LIMIT && occupiedItem.test(item)) item++;
        if (item == RuntimeSlots.ITEM_LIMIT) throw new IllegalStateException("No free runtime item slot");
        reserved.set(item);
        return item++;
    }

    BitSet reservations() {
        return reserved;
    }
}
