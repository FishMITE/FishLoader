package net.neoforged.neoforge.transfer.item;

import java.lang.ref.WeakReference;
import java.util.ArrayDeque;
import java.util.Objects;
import java.util.WeakHashMap;
import net.minecraft.*;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlot;
import net.neoforged.neoforge.common.extensions.IItemStackExtension;
import net.neoforged.neoforge.transfer.*;
import net.neoforged.neoforge.transfer.transaction.*;
import org.moddedmite.fishloader.builtin.highway.game.events.TossHooks;

/** Main inventory and armor share their journals with hand, cursor and item access operations. */
public final class PlayerInventoryWrapper extends CombinedResourceHandler<ItemResource> {
    private static final WeakHashMap<InventoryPlayer, WeakReference<PlayerInventoryWrapper>> CACHE = new WeakHashMap<>();

    public static PlayerInventoryWrapper of(EntityPlayer player) { return of(player.inventory); }

    public static synchronized PlayerInventoryWrapper of(InventoryPlayer inventory) {
        var ref = CACHE.get(inventory);
        var view = ref == null ? null : ref.get();
        if (view == null) {
            view = new PlayerInventoryWrapper(inventory, new Slot[inventory.getSizeInventory()]);
            CACHE.put(inventory, new WeakReference<>(view));
        }
        return view;
    }

    private final InventoryPlayer inventory;
    private final ResourceHandler<ItemResource> main, armor, cursor;
    private final RootCommitJournal changed;
    private final Drops drops = new Drops();

    private PlayerInventoryWrapper(InventoryPlayer inventory, Slot[] slots) {
        super(createSlots(slots));
        this.inventory = inventory;
        for (var slot : slots) slot.owner = this;
        main = RangedResourceHandler.of(this, 0, inventory.mainInventory.length);
        armor = RangedResourceHandler.of(this, inventory.mainInventory.length, size());
        var carried = new Slot(-1);
        carried.owner = this;
        cursor = carried;
        changed = new RootCommitJournal(() -> {
            inventory.onInventoryChanged();
            var player = inventory.player;
            if (!player.worldObj.isRemote && player.openContainer != null) player.openContainer.detectAndSendChanges();
        });
    }

    private static Slot[] createSlots(Slot[] slots) {
        for (int i = 0; i < slots.length; i++) slots[i] = new Slot(i);
        return slots;
    }

    public ResourceHandler<ItemResource> getSlot(int index) {
        return getHandlerFromIndex(Objects.checkIndex(index, size()));
    }

    public ResourceHandler<ItemResource> getMainHandSlot() {
        return getSlot(Objects.checkIndex(inventory.currentItem, InventoryPlayer.getHotbarSize()));
    }

    public ResourceHandler<ItemResource> getHandSlot(InteractionHand hand) {
        return switch (hand) { case MAIN_HAND -> getMainHandSlot(); };
    }

    public ResourceHandler<ItemResource> getHandSlots() { return getMainHandSlot(); }
    public ResourceHandler<ItemResource> getMainSlots() { return main; }
    public ResourceHandler<ItemResource> getArmorSlots() { return armor; }
    public ResourceHandler<ItemResource> getCursorSlot() { return cursor; }

    public ResourceHandler<ItemResource> getArmorSlot(EquipmentSlot slot) {
        if (slot == EquipmentSlot.MAINHAND) throw new IllegalArgumentException("Expected an armor slot");
        return getSlot(main.size() + slot.getIndex());
    }

    @Override
    public int insert(ItemResource resource, int amount, TransactionContext tx) {
        TransferPreconditions.checkNonEmptyNonNegative(resource, amount);
        var hand = getMainHandSlot();
        int added = hand.getResource(0).equals(resource) ? hand.insert(resource, amount, tx) : 0;
        return added + ResourceHandlerUtil.insertStacking(main, resource, amount - added, tx);
    }

    public void placeItemBackInInventory(ItemResource resource, int amount, TransactionContext tx) {
        int left = amount - insert(resource, amount, tx);
        if (left > 0) drop(resource, left, false, false, tx);
    }

    public void drop(ItemResource resource, int amount, boolean dropAround, boolean includeThrowerName, TransactionContext tx) {
        TransferPreconditions.checkNonEmptyNonNegative(resource, amount);
        if (amount == 0 || inventory.player.worldObj.isRemote) return;
        drops.updateSnapshots(tx);
        drops.queue.addLast(new Drop(resource, amount, dropAround, includeThrowerName));
    }

    private record Drop(ItemResource resource, int amount, boolean around, boolean includeThrowerName) {}

    private final class Drops extends SnapshotJournal<Integer> {
        final ArrayDeque<Drop> queue = new ArrayDeque<>();
        protected Integer createSnapshot() { return queue.size(); }
        protected void revertToSnapshot(Integer size) {
            while (queue.size() > size) queue.removeLast();
        }
        protected void onRootCommit(Integer before) {
            while (!queue.isEmpty()) {
                var drop = queue.removeFirst();
                int remaining = drop.amount;
                while (remaining > 0) {
                    int count = Math.min(remaining, drop.resource.getMaxStackSize());
                    var stack = drop.resource.toStack(count);
                    TossHooks.toss(stack, drop.includeThrowerName,
                            () -> inventory.player.dropPlayerItemWithRandomChoice(stack, drop.around));
                    remaining -= count;
                }
            }
        }
    }

    private static final class Slot extends ItemStackResourceHandler {
        final int index;
        PlayerInventoryWrapper owner;
        Slot(int index) { this.index = index; }

        protected ItemStack getStack() {
            var inv = owner.inventory;
            return index < 0 ? inv.getItemStack() : inv.getStackInSlot(index);
        }

        protected void setStack(ItemStack stack) {
            var inv = owner.inventory;
            if (index < 0) inv.setItemStack(stack);
            else if (index < inv.mainInventory.length) inv.mainInventory[index] = stack;
            else inv.armorInventory[index - inv.mainInventory.length] = stack;
        }

        protected boolean isValid(ItemResource resource) {
            if (index < owner.main.size()) return true;
            var slot = EquipmentSlot.fromArmorType(owner.size() - 1 - index);
            return ((IItemStackExtension)(Object)resource.toStack()).canEquip(slot, owner.inventory.player);
        }

        protected int getCapacity(ItemResource resource) {
            return index >= owner.main.size() ? 1 : Math.min(owner.inventory.getInventoryStackLimit(), super.getCapacity(resource));
        }

        public void updateSnapshots(TransactionContext tx) {
            if (org.moddedmite.fishloader.builtin.highway.game.events.WorldChanges.active()!=null)
                throw new IllegalStateException("Player inventory cannot join world transaction");
            super.updateSnapshots(tx);
            owner.changed.updateSnapshots(tx);
        }
    }
}
