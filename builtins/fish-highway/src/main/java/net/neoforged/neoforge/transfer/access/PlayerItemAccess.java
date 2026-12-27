package net.neoforged.neoforge.transfer.access;

import java.lang.ref.WeakReference;
import java.util.WeakHashMap;
import net.minecraft.InventoryPlayer;
import net.minecraft.ItemStack;
import net.neoforged.neoforge.transfer.CombinedResourceHandler;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.ResourceHandlerUtil;
import net.neoforged.neoforge.transfer.TransferPreconditions;
import net.neoforged.neoforge.transfer.item.ItemResource;
import net.neoforged.neoforge.transfer.item.ItemStackResourceHandler;
import net.neoforged.neoforge.transfer.transaction.RootCommitJournal;
import net.neoforged.neoforge.transfer.transaction.TransactionContext;

/** Replacement overflow stays in the main inventory. A full inventory aborts exchange. */
public final class PlayerItemAccess extends HandlerItemAccess {
    private static final WeakHashMap<InventoryPlayer, WeakReference<View>> VIEWS = new WeakHashMap<>();
    private final View view;

    PlayerItemAccess(InventoryPlayer inventory, int index) {
        this(view(inventory), index);
    }

    private PlayerItemAccess(View view, int index) {
        super(index == -1 ? view.cursor : view.main, index == -1 ? 0 : index);
        this.view = view;
    }

    @Override
    public int insert(ItemResource resource, int amount, TransactionContext tx) {
        int inserted = handler.insert(index, resource, amount, tx);
        return inserted == amount ? inserted : inserted + view.main.insert(resource, amount - inserted, tx);
    }

    static ItemAccess infinite(InventoryPlayer inventory, ItemStack contents) {
        var main = view(inventory).main;
        return new Creative(main, ItemResource.of(contents), contents == null ? 0 : contents.stackSize);
    }

    private record Creative(ResourceHandler<ItemResource> main, ItemResource getResource, int getAmount)
            implements ItemAccess {
        public int insert(ItemResource resource, int amount, TransactionContext tx) {
            TransferPreconditions.checkNonEmptyNonNegative(resource, amount);
            if (amount > 0 && !ResourceHandlerUtil.contains(main, resource)) main.insert(resource, 1, tx);
            return amount;
        }

        public int extract(ItemResource resource, int amount, TransactionContext tx) {
            TransferPreconditions.checkNonEmptyNonNegative(resource, amount);
            return resource.equals(getResource) ? amount : 0;
        }
    }

    public static ResourceHandler<ItemResource> mainSlots(InventoryPlayer inventory) {
        return view(inventory).main;
    }

    private static synchronized View view(InventoryPlayer inventory) {
        var ref = VIEWS.get(inventory);
        var view = ref == null ? null : ref.get();
        if (view == null) {
            view = new View(inventory);
            VIEWS.put(inventory, new WeakReference<>(view));
        }
        return view;
    }

    // Each journal retains the shared view until its transaction finishes.
    private static final class View {
        final InventoryPlayer inventory;
        final RootCommitJournal changed;
        final ResourceHandler<ItemResource> main;
        final Slot cursor;

        View(InventoryPlayer inventory) {
            this.inventory = inventory;
            changed = new RootCommitJournal(inventory::onInventoryChanged);
            var slots = new Slot[inventory.mainInventory.length];
            for (int i = 0; i < slots.length; i++) slots[i] = new Slot(i);
            main = new CombinedResourceHandler<>(slots);
            cursor = new Slot(-1);
        }

        private final class Slot extends ItemStackResourceHandler {
            final int index;
            Slot(int index) { this.index = index; }
            protected ItemStack getStack() {
                return index < 0 ? inventory.getItemStack() : inventory.mainInventory[index];
            }
            protected void setStack(ItemStack stack) {
                if (index < 0) inventory.setItemStack(stack);
                else inventory.mainInventory[index] = stack;
            }
            protected int getCapacity(ItemResource resource) {
                return Math.min(inventory.getInventoryStackLimit(), super.getCapacity(resource));
            }
            public void updateSnapshots(TransactionContext tx) {
                super.updateSnapshots(tx);
                changed.updateSnapshots(tx);
            }
        }
    }
}
