package net.neoforged.neoforge.transfer.item;

import java.util.Objects;
import net.minecraft.ItemStack;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.TransferPreconditions;
import net.neoforged.neoforge.transfer.transaction.SnapshotJournal;
import net.neoforged.neoforge.transfer.transaction.TransactionContext;

/** A single physical slot. setStack must not publish changes before root commit. */
public abstract class ItemStackResourceHandler extends SnapshotJournal<ItemStack> implements ResourceHandler<ItemResource> {
    protected abstract ItemStack getStack();
    protected abstract void setStack(ItemStack stack);
    protected boolean isValid(ItemResource resource) { return true; }
    protected int getCapacity(ItemResource resource) { return resource.isEmpty() ? 64 : resource.getMaxStackSize(); }
    public final int size() { return 1; }

    public ItemResource getResource(int index) {
        Objects.checkIndex(index, 1);
        return ItemResource.of(getStack());
    }

    public long getAmountAsLong(int index) {
        Objects.checkIndex(index, 1);
        var current = getStack();
        return current == null ? 0 : Math.max(0, current.stackSize);
    }

    public long getCapacityAsLong(int index, ItemResource resource) {
        Objects.checkIndex(index, 1);
        return resource.isEmpty() || isValid(resource) ? getCapacity(resource) : 0;
    }

    public boolean isValid(int index, ItemResource resource) {
        Objects.checkIndex(index, 1);
        TransferPreconditions.checkNonEmpty(resource);
        return isValid(resource);
    }

    public int insert(int index, ItemResource resource, int amount, TransactionContext tx) {
        TransferPreconditions.checkNonEmptyNonNegative(resource, amount);
        int current = getAmountAsInt(index);
        if (current > 0 && !resource.matches(getStack())) return 0;
        int accepted = Math.min(amount, getCapacityAsInt(index, resource) - current);
        if (accepted <= 0) return 0;
        updateSnapshots(tx);
        setStack(resource.toStack(current + accepted));
        return accepted;
    }

    public int extract(int index, ItemResource resource, int amount, TransactionContext tx) {
        TransferPreconditions.checkNonEmptyNonNegative(resource, amount);
        int current = getAmountAsInt(index);
        int taken = Math.min(current, amount);
        if (taken == 0 || !resource.matches(getStack())) return 0;
        updateSnapshots(tx);
        setStack(resource.toStack(current - taken));
        return taken;
    }

    protected ItemStack createSnapshot() {
        var stack = getStack();
        return stack == null ? null : stack.copy();
    }

    protected void revertToSnapshot(ItemStack snapshot) { setStack(snapshot); }
}
