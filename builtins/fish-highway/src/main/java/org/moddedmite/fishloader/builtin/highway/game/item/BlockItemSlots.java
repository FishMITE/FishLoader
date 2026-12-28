package org.moddedmite.fishloader.builtin.highway.game.item;

import net.minecraft.Item;
import net.minecraft.ItemBlock;

/** R196 compares an item ID and then indexes blocksList. Resolve both from the same item form. */
public final class BlockItemSlots {
    private BlockItemSlots() {}

    /** A non-block fails the caller's less-than check and never reaches the array lookup. */
    public static int forComparison(int itemSlot) {
        if (itemSlot < 0 || itemSlot >= Item.itemsList.length) return net.minecraft.Block.blocksList.length;
        Item item = Item.itemsList[itemSlot];
        if (!(item instanceof ItemBlock form)) return net.minecraft.Block.blocksList.length;
        int block = form.getBlockID();
        return block > 0 && block < net.minecraft.Block.blocksList.length ? block : net.minecraft.Block.blocksList.length;
    }
}
