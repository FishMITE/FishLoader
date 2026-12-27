package net.neoforged.neoforge.transfer.item;

import java.util.Objects;
import net.minecraft.*;
import net.neoforged.neoforge.transfer.IndexModifier;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.transaction.Transaction;

/** R196 menus mutate the stack returned by getStack and then call onSlotChanged. */
public class ResourceHandlerSlot extends Slot {
    private final ResourceHandler<ItemResource> handler;
    private final IndexModifier<ItemResource> modifier;
    private final int index;
    private ItemResource observed = ItemResource.EMPTY;
    private int count;
    private ItemStack mirror;

    public ResourceHandlerSlot(ItemStacksResourceHandler handler, int index, int x, int y) {
        this(handler, handler::set, index, x, y);
    }

    public ResourceHandlerSlot(ResourceHandler<ItemResource> handler, IndexModifier<ItemResource> modifier,
                               int index, int x, int y) {
        super(new InventoryBasic("transfer", false, 1), 0, x, y, true);
        this.handler = Objects.requireNonNull(handler);
        this.modifier = Objects.requireNonNull(modifier);
        this.index = Objects.checkIndex(index, handler.size());
    }

    public ResourceHandler<ItemResource> getResourceHandler() { return handler; }
    public int getSlotIndex() { return index; }
    public boolean isSameInventory(Slot other) {
        return other instanceof ResourceHandlerSlot slot && slot.handler == handler;
    }

    @Override public ItemStack getStack() {
        var item = handler.getResource(index);
        int amount = handler.getAmountAsInt(index);
        if (amount != count || !observed.equals(item)) {
            observed = item;
            count = amount;
            mirror = item.toStack(amount);
        }
        return mirror;
    }

    @Override public boolean isItemValid(ItemStack stack) {
        return stack != null && stack.stackSize > 0 && super.isItemValid(stack)
                && handler.isValid(index, ItemResource.of(stack));
    }

    @Override public int getSlotStackLimit() { return handler.getCapacityAsInt(index, ItemResource.EMPTY); }
    public int getMaxStackSize(ItemStack stack) { return handler.getCapacityAsInt(index, ItemResource.of(stack)); }

    @Override public boolean canTakeStack(EntityPlayer player) {
        if (!super.canTakeStack(player)) return false;
        var resource = handler.getResource(index);
        if (resource.isEmpty()) return false;
        try (var tx = Transaction.openRoot()) {
            return handler.extract(index, resource, 1, tx) == 1;
        }
    }

    @Override public ItemStack decrStackSize(int amount) {
        var resource = handler.getResource(index);
        if (locked || resource.isEmpty() || amount <= 0) return null;
        try (var tx = Transaction.openRoot()) {
            int taken = handler.extract(index, resource, amount, tx);
            if (taken == 0) return null;
            tx.commit();
            getStack();
            return resource.toStack(taken);
        }
    }

    @Override public void putStack(ItemStack stack) {
        getStack();
        mirror = stack;
        onSlotChanged();
    }

    @Override public void onSlotChanged() {
        if (count == handler.getAmountAsInt(index) && observed.equals(handler.getResource(index))) {
            var item = ItemResource.of(mirror);
            int amount = item.isEmpty() ? 0 : mirror.stackSize;
            if (amount != count || !observed.equals(item)) {
                modifier.set(index, item, amount);
                count = -1;
            }
        }
        getStack();
        if (getContainer() != null) super.onSlotChanged();
    }
}
