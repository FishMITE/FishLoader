package net.neoforged.neoforge.transfer.item;

import java.util.Objects;
import net.minecraft.ISidedInventory;
import net.minecraft.core.Direction;
import net.neoforged.neoforge.transfer.*;
import net.neoforged.neoforge.transfer.transaction.TransactionContext;

/** Bulk methods deliberately use ResourceHandler defaults so every slot is checked. */
public final class WorldlyContainerWrapper implements ResourceHandler<ItemResource> {
    private final ISidedInventory inventory;
    private final ResourceHandler<ItemResource> base;
    private final int side;
    private final int[] slots;

    public WorldlyContainerWrapper(ISidedInventory inventory, Direction direction) {
        this.inventory = inventory;
        base = VanillaContainerWrapper.of(inventory);
        side = direction == null ? -1 : direction.get3DDataValue();
        slots = direction == null ? null : inventory.getAccessibleSlotsFromSide(side).clone();
    }

    public Object slotIdentity(int index) { return base.slotIdentity(slot(index)); }
    public boolean requiresWorldTransaction() { return base.requiresWorldTransaction(); }
    public boolean supportsWorldTransaction() { return base.supportsWorldTransaction(); }
    private void validate(TransactionContext tx,int index,int real,ItemResource resource,boolean inserting) {
        if (side<0) return;
        tx.beforeCommit(() -> {
            int[] current = inventory.getAccessibleSlotsFromSide(side);
            if (index>=current.length || current[index]!=real || !(inserting
                    ? inventory.canInsertItem(real,resource.toStack(),side)
                    : inventory.canExtractItem(real,resource.toStack(),side)))
                throw new IllegalStateException("Sided inventory access changed");
        });
    }

    public int size() { return slots == null ? base.size() : slots.length; }
    private int slot(int index) {
        Objects.checkIndex(index, size());
        return slots == null ? index : slots[index];
    }
    public ItemResource getResource(int index) { return base.getResource(slot(index)); }
    public long getAmountAsLong(int index) { return base.getAmountAsLong(slot(index)); }
    public long getCapacityAsLong(int index, ItemResource resource) {
        return resource.isEmpty() || isValid(index, resource) ? base.getCapacityAsLong(slot(index), resource) : 0;
    }
    public boolean isValid(int index, ItemResource resource) {
        int real = slot(index);
        return base.isValid(real, resource) && (side < 0 || inventory.canInsertItem(real, resource.toStack(), side));
    }
    public int insert(int index, ItemResource resource, int amount, TransactionContext tx) {
        TransferPreconditions.checkNonEmptyNonNegative(resource, amount);
        if (!isValid(index,resource)) return 0;
        int real = slot(index);
        int moved = base.insert(real,resource,amount,tx);
        if (moved>0) validate(tx,index,real,resource,true);
        return moved;
    }
    public int extract(int index, ItemResource resource, int amount, TransactionContext tx) {
        TransferPreconditions.checkNonEmptyNonNegative(resource, amount);
        int real = slot(index);
        if (side >= 0 && !inventory.canExtractItem(real, resource.toStack(), side)) return 0;
        int moved = base.extract(real,resource,amount,tx);
        if (moved>0) validate(tx,index,real,resource,false);
        return moved;
    }
}
