package net.neoforged.neoforge.transfer.item;

import net.minecraft.world.item.component.ItemContainerContents;
import com.mojang.serialization.MapCodec;
import net.neoforged.neoforge.transfer.resource.ResourceStack;
import java.util.*;
import net.minecraft.ItemStack;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.transaction.Transaction;
import net.neoforged.neoforge.transfer.transaction.TransactionContext;

public class ItemStacksResourceHandler implements ResourceHandler<ItemResource>, net.neoforged.neoforge.common.util.ValueIOSerializable {
    public static final String VALUE_IO_KEY = "stacks";
    private final Slot[] slots;

    private static final MapCodec<List<ResourceStack<ItemResource>>> CONTENTS =
            ItemContainerContents.SLOT_CODEC.listOf().fieldOf(VALUE_IO_KEY);

    public ItemStacksResourceHandler(int size) {
        if (size < 0) throw new IllegalArgumentException("Negative inventory size");
        slots = new Slot[size];
        Arrays.setAll(slots, Slot::new);
    }

    public ItemStacksResourceHandler(List<ItemStack> stacks) {
        this(stacks.size());
        for (int i = 0; i < size(); i++) slots[i].stack = copyOf(stacks.get(i));
    }

    private final class Slot extends ItemStackResourceHandler {
        final int index;
        ItemStack stack;
        Slot(int index) { this.index = index; }
        protected ItemStack getStack() { return stack; }
        protected void setStack(ItemStack stack) { this.stack = stack; }
        protected int getCapacity(ItemResource resource) {
            return ItemStacksResourceHandler.this.getCapacity(index, resource);
        }
        protected boolean isValid(ItemResource resource) {
            return ItemStacksResourceHandler.this.isValid(index, resource);
        }
        protected void onRootCommit(ItemStack previous) { onContentsChanged(index, previous); }
    }

    public int size() { return slots.length; }
    public ItemResource getResourceFrom(ItemStack stack) { return ItemResource.of(stack); }
    public int getAmountFrom(ItemStack stack) { return stack == null ? 0 : Math.max(0, stack.stackSize); }
    protected ItemStack getStackFrom(ItemResource resource, int amount) { return resource.toStack(amount); }
    protected ItemStack copyOf(ItemStack stack) { return stack == null ? null : stack.copy(); }
    public boolean matches(ItemStack stack, ItemResource resource) { return resource.matches(stack); }
    public ItemResource getResource(int index) { return getResourceFrom(slots[index].stack); }
    public long getAmountAsLong(int index) { return getAmountFrom(slots[index].stack); }
    public long getCapacityAsLong(int index, ItemResource resource) { return slots[index].getCapacityAsLong(0, resource); }
    public boolean isValid(int index, ItemResource resource) {
        Objects.checkIndex(index, size());
        return true;
    }

    protected int getCapacity(int index, ItemResource resource) {
        return resource.isEmpty() ? 64 : resource.getMaxStackSize();
    }

    protected void onContentsChanged(int index, ItemStack previousContents) {}

    public int insert(int index, ItemResource resource, int amount, TransactionContext tx) {
        return slots[index].insert(0, resource, amount, tx);
    }

    public int extract(int index, ItemResource resource, int amount, TransactionContext tx) {
        return slots[index].extract(0, resource, amount, tx);
    }

    public void set(int index, ItemResource resource, int amount) {
        checkDirectWrite();
        if (amount < 0 || amount > 0 && resource.isEmpty()) throw new IllegalArgumentException("Invalid stack");
        var previous = slots[index].stack;
        slots[index].stack = getStackFrom(resource, amount);
        onContentsChanged(index, previous);
    }

    private static void checkDirectWrite() {
        if (Transaction.getLifecycle() != Transaction.Lifecycle.NONE)
            throw new IllegalStateException("Use transactional insert/extract during transfer");
    }

    public List<ItemStack> copyToList() {
        var result = new ArrayList<ItemStack>(size());
        for (var slot : slots) result.add(copyOf(slot.stack));
        return result;
    }

    public void serialize(ValueOutput output) {
        var entries = new ArrayList<ResourceStack<ItemResource>>(size());
        for (int i = 0; i < size(); i++) entries.add(new ResourceStack<>(getResource(i), getAmountAsInt(i)));
        output.store(CONTENTS, entries);
    }

    public void deserialize(ValueInput input) {
        checkDirectWrite();
        input.read(CONTENTS).ifPresent(entries -> {
            if (entries.size() != size()) throw new IllegalArgumentException("Inventory size mismatch");
            var decoded = new ItemStack[size()];
            for (int i = 0; i < size(); i++) {
                var entry = entries.get(i);
                decoded[i] = getStackFrom(entry.resource(), entry.amount());
            }
            for (int i = 0; i < size(); i++) slots[i].stack = decoded[i];
        });
    }
}
