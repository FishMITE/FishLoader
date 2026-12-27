package net.minecraft.world.inventory;

import net.minecraft.*;
import net.minecraft.world.inventory.*;
import java.util.ArrayList;
import org.moddedmite.fishloader.builtin.highway.game.network.MenuSync;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerContainerEvent;

public abstract class AbstractContainerMenu extends Container {
    public final int containerId;
    private final MenuType<?> type;
    private final ArrayList<DataSlot> data = new ArrayList<>();
    private int[] sent;
    private long sequence;
    private boolean closed;

    protected AbstractContainerMenu(MenuType<?> type, int id, InventoryPlayer inventory) {
        super(inventory.player);
        this.type = type;
        containerId = windowId = id;
    }

    public final MenuType<?> getType() { return type; }
    public final long sequence() { return sequence; }
    public final void bindWindow(long number) {
        if (sequence != 0 || number <= 0 || closed) throw new IllegalStateException("Reused menu");
        sequence = number;
    }
    protected Slot addSlot(Slot slot) { return addSlotToContainer(slot); }
    protected void addStandardInventorySlots(InventoryPlayer inv, int x, int y) {
        for (int row = 0; row < 4; row++)
            for (int col = 0; col < 9; col++)
                addSlot(new Slot(inv, (row + 1) % 4 * 9 + col, x + col * 18, y + row * 18 + (row == 3 ? 4 : 0)));
    }
    protected boolean moveItemStackTo(ItemStack stack, int start, int end, boolean reverse) {
        java.util.Objects.checkFromToIndex(start, end, inventorySlots.size());
        int before = stack.stackSize;
        // R196 mergeItemStack bypasses placement checks for occupied slots.
        for (int pass = 0; pass < 2 && stack.stackSize > 0; pass++) {
            for (int j = start; j < end && stack.stackSize > 0; j++) {
                Slot slot = getSlot(reverse ? end - 1 - (j - start) : j);
                ItemStack current = slot.getStack();
                if ((pass == 0) != (current != null) || !slot.isItemValid(stack)) continue;
                if (current != null && (!stack.isStackable() ||
                        !ItemStack.areItemStacksEqual(current, stack, true, false, true))) continue;
                int cap = slot instanceof net.neoforged.neoforge.transfer.item.ResourceHandlerSlot resource
                        ? resource.getMaxStackSize(stack) : slot.getSlotStackLimit();
                int count = Math.min(stack.stackSize, Math.min(cap, stack.getMaxStackSize())
                        - (current == null ? 0 : current.stackSize));
                if (count <= 0) continue;
                if (current == null) {
                    var placed = stack.copy();
                    placed.stackSize = count;
                    slot.putStack(placed);
                } else {
                    current.stackSize += count;
                    slot.onSlotChanged();
                }
                stack.stackSize -= count;
            }
        }
        return stack.stackSize != before;
    }
    protected DataSlot addDataSlot(DataSlot slot) {
        if (sequence != 0 || data.size() >= 256) throw new IllegalStateException("Invalid data slot");
        data.add(slot);
        return slot;
    }
    protected void addDataSlots(ContainerData values) {
        for (int j = 0; j < values.getCount(); j++) addDataSlot(DataSlot.forContainer(values, j));
    }
    public int dataCount() { return data.size(); }
    public void setData(int index, int value) { data.get(index).set(value); }
    public abstract boolean stillValid(EntityPlayer viewer);
    public abstract ItemStack quickMoveStack(EntityPlayer viewer, int index);
    public boolean clickMenuButton(EntityPlayer viewer, int button) { return false; }
    public void removed(EntityPlayer viewer) {}
    public final boolean canInteractWith(EntityPlayer viewer) { return !closed && viewer == player && stillValid(viewer); }
    public final ItemStack transferStackInSlot(EntityPlayer viewer, int index) { return quickMoveStack(viewer, index); }

    @Override public void detectAndSendChanges() {
        super.detectAndSendChanges();
        if (closed || sequence == 0 || !(player instanceof ServerPlayer server) || player.openContainer != this) return;
        int[] next = new int[data.size()];
        int[] delta = new int[next.length * 2];
        int count = 0;
        for (int j = 0; j < next.length; j++) {
            next[j] = data.get(j).get();
            if (sent == null || next[j] != sent[j]) {
                delta[count++] = j;
                delta[count++] = next[j];
            }
        }
        if (count > 0) MenuSync.update(server, this, java.util.Arrays.copyOf(delta, count));
        sent = next;
    }

    @Override public final void onContainerClosed(EntityPlayer viewer) {
        if (closed) return;
        closed = true;
        if (viewer instanceof ServerPlayer server) removeCraftingFromCrafters(server);
        super.onContainerClosed(viewer);
        removed(viewer);
        if (viewer instanceof ServerPlayer) NeoForge.EVENT_BUS.post(new PlayerContainerEvent.Close(viewer, this));
    }
}
