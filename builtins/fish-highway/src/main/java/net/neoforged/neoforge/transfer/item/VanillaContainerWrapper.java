package net.neoforged.neoforge.transfer.item;

import java.lang.ref.WeakReference;
import java.util.WeakHashMap;
import net.minecraft.*;
import net.neoforged.neoforge.transfer.*;
import net.neoforged.neoforge.transfer.transaction.TransactionContext;
import org.moddedmite.fishloader.builtin.highway.game.mixin.runtime.LargeChestAccessor;

/** One journal per physical slot, shared across faces and double-chest views. */
public class VanillaContainerWrapper extends CombinedResourceHandler<ItemResource> {
    private static final WeakHashMap<IInventory, WeakReference<VanillaContainerWrapper>> CACHE = new WeakHashMap<>();

    public static synchronized ResourceHandler<ItemResource> of(IInventory inventory) {
        if (inventory instanceof InventoryPlayer player) return PlayerInventoryWrapper.of(player);
        if (inventory instanceof LargeChestAccessor chest)
            return new CombinedResourceHandler<>(of(chest.highway$upper()), of(chest.highway$lower()));
        return cached(inventory);
    }

    static ResourceHandler<ItemResource> armor(InventoryPlayer player) {
        return RangedResourceHandler.of(cached(player), player.mainInventory.length, player.getSizeInventory());
    }

    private static synchronized VanillaContainerWrapper cached(IInventory inventory) {
        var ref = CACHE.get(inventory);
        var view = ref == null ? null : ref.get();
        if (view == null || view.size() != inventory.getSizeInventory()) {
            view = new VanillaContainerWrapper(inventory);
            CACHE.put(inventory, new WeakReference<>(view));
        }
        return view;
    }

    private VanillaContainerWrapper(IInventory inventory) {
        this(inventory, new Slot[inventory.getSizeInventory()]);
    }

    private VanillaContainerWrapper(IInventory inventory, Slot[] slots) {
        super(createSlots(inventory, slots));
        for (Slot slot : slots) slot.owner = this;
    }

    private static Slot[] createSlots(IInventory inventory, Slot[] slots) {
        for (int i = 0; i < slots.length; i++) slots[i] = new Slot(inventory, i);
        return slots;
    }

    // R196 setters may notify neighbours immediately. Keep tentative writes off the tile.
    private static final class Slot extends ItemStackResourceHandler {
        final IInventory inventory;
        final int index;
        VanillaContainerWrapper owner; // keep the weakly cached wrapper alive during a transaction
        boolean pending;
        ItemStack next;

        Slot(IInventory inventory, int index) {
            this.inventory = inventory;
            this.index = index;
        }

        protected ItemStack getStack() { return pending ? next : inventory.getStackInSlot(index); }
        protected void setStack(ItemStack stack) { pending = true; next = stack; }

        protected void revertToSnapshot(ItemStack stack) {
            pending = isInTransaction();
            next = pending ? stack : null;
        }

        protected boolean isValid(ItemResource resource) {
            if (inventory instanceof InventoryPlayer player && index >= player.mainInventory.length)
                return resource.getItem() instanceof ItemArmor armor && armor.armorType == player.getSizeInventory() - 1 - index;
            return inventory.isItemValidForSlot(index, resource.toStack());
        }

        protected int getCapacity(ItemResource resource) {
            return Math.min(inventory.getInventoryStackLimit(), super.getCapacity(resource));
        }

        public int extract(int slot, ItemResource resource, int amount, TransactionContext tx) {
            if (inventory instanceof TileEntityStrongbox) return 0;
            return super.extract(slot, resource, amount, tx);
        }

        protected void onRootCommit(ItemStack before) {
            var result = next;
            pending = false;
            next = null;
            inventory.setInventorySlotContents(index, result);
            if (inventory instanceof TileEntityHopper hopper && result != null
                    && (before == null || result.stackSize > before.stackSize))
                hopper.setTransferCooldown(8);
            if (!(inventory instanceof TileEntityChest || inventory instanceof TileEntityDispenser)) inventory.onInventoryChanged();
        }
    }
}
