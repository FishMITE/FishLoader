package org.moddedmite.fishloader.builtin.highway.game;

import java.util.BitSet;
import java.util.function.IntPredicate;

/** Plan a batch against live slots without touching the game arrays. IDs are final array indices. */
final class RuntimeIdAllocator {
    private final IntPredicate occupiedBlock;
    private final IntPredicate occupiedItem;
    private final BitSet reserved = new BitSet();
    private int block = RuntimeSlots.ITEM_OFFSET;
    private int item = RuntimeSlots.BLOCK_COUNT;

    RuntimeIdAllocator(IntPredicate occupiedBlock, IntPredicate occupiedItem) {
        this.occupiedBlock = occupiedBlock;
        this.occupiedItem = occupiedItem;
    }

    int reserveBlock() {
        while (block < RuntimeSlots.BLOCK_COUNT && (occupiedBlock.test(block) || occupiedItem.test(block))) block++;
        if (block == RuntimeSlots.BLOCK_COUNT) throw new IllegalStateException("No free paired block/item slot in 256..4095");
        reserved.set(block);
        return block++;
    }

    int reserveItem() {
        while (item < RuntimeSlots.ITEM_COUNT && occupiedItem.test(item)) item++;
        if (item == RuntimeSlots.ITEM_COUNT) throw new IllegalStateException("No free item slot in 4096..31999");
        reserved.set(item);
        return item++;
    }

    BitSet reservations() {
        return reserved;
    }
}
