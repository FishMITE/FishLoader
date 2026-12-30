package net.neoforged.neoforge.transfer.access;

import java.lang.ref.WeakReference;
import java.util.WeakHashMap;
import net.minecraft.Item;
import net.minecraft.ItemStack;
import net.neoforged.neoforge.transfer.item.ItemResource;
import net.neoforged.neoforge.transfer.item.ItemStackResourceHandler;

/** Repeated views of one R196 stack must journal mutations together. */
final class StackItemAccess extends ItemStackResourceHandler {
    private static final WeakHashMap<ItemStack, WeakReference<StackItemAccess>> SLOTS = new WeakHashMap<>();
    private final ItemStack stack;
    private final Item item;

    static synchronized ItemAccess of(ItemStack stack) {
        var ref = SLOTS.get(stack);
        var slot = ref == null ? null : ref.get();
        if (slot == null) {
            slot = new StackItemAccess(stack);
            SLOTS.put(stack, new WeakReference<>(slot));
        }
        return new HandlerItemAccess(slot, 0);
    }

    private StackItemAccess(ItemStack stack) {
        this.stack = stack;
        // Exchange may temporarily drain the stack before inserting its new components.
        this.item = stack.getItem();
    }
    protected ItemStack getStack() { return stack; }
    protected boolean isValid(ItemResource resource) { return resource.is(item); }

    protected void setStack(ItemStack replacement) {
        if (replacement == null) stack.stackSize = 0;
        else replacement.copyOver(stack);
    }
}
