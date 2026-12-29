package net.neoforged.neoforge.transfer.item;

import java.lang.ref.WeakReference;
import java.util.WeakHashMap;
import net.minecraft.*;
import net.neoforged.neoforge.transfer.*;
import net.neoforged.neoforge.transfer.transaction.*;
import org.moddedmite.fishloader.builtin.highway.game.events.WorldChanges;
import org.moddedmite.fishloader.builtin.highway.game.events.Placement;
import org.moddedmite.fishloader.builtin.highway.game.mixin.runtime.LargeChestAccessor;
import org.moddedmite.fishloader.builtin.highway.game.mixin.runtime.HorseInventoryAccessor;

/** One journal per physical slot, shared across faces and double-chest views. */
public class VanillaContainerWrapper extends CombinedResourceHandler<ItemResource> {
    private static final WeakHashMap<IInventory, WeakReference<VanillaContainerWrapper>> CACHE = new WeakHashMap<>();

    public static synchronized ResourceHandler<ItemResource> of(IInventory inventory) {
        if (inventory instanceof InventoryPlayer player) return PlayerInventoryWrapper.of(player);
        if (inventory instanceof LargeChestAccessor chest)
            return new CombinedResourceHandler<>(of(chest.highway$upper()), of(chest.highway$lower()));
        return cached(inventory);
    }

    private EntityHorse horse;
    private final RootCommitJournal changed;
    private static final ScopedValue<IInventory> WRITING = ScopedValue.newInstance();
    public static boolean writing(Object inventory) { return WRITING.isBound() && WRITING.get()==inventory; }

    private static void publish(IInventory inventory,Runnable effect) {
        if (inventory instanceof TileEntity tile && tile.getWorldObj()!=null)
            Placement.afterCommit(tile.getWorldObj(),() -> {
                if (!tile.isInvalid() && tile.getWorldObj().getBlockTileEntity(tile.xCoord,tile.yCoord,tile.zCoord)==tile)
                    effect.run();
            });
        else effect.run();
    }

    /** R196 replaces the entire chest when a horse gains or loses storage. */
    public static ResourceHandler<ItemResource> of(EntityHorse horse) {
        return new DelegatingResourceHandler<>(() -> {
            var chest = ((HorseInventoryAccessor)horse).highway$inventory();
            if (chest == null) return EmptyResourceHandler.instance();
            var wrapper = cached(chest);
            wrapper.horse = horse;
            return wrapper;
        });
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
        changed = new RootCommitJournal(() -> publish(inventory,inventory::onInventoryChanged));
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
            if (owner.horse != null) {
                if (index == 0) return resource.is(Item.saddle);
                if (index == 1) return owner.horse.isNormalHorse() && EntityHorse.func_110211_v(resource.getItem().itemID);
            }
            return inventory.isItemValidForSlot(index, resource.toStack());
        }

        protected int getCapacity(ItemResource resource) {
            if (owner.horse != null && index < 2) return 1;
            return Math.min(inventory.getInventoryStackLimit(), super.getCapacity(resource));
        }

        public int extract(int slot, ItemResource resource, int amount, TransactionContext tx) {
            if (inventory instanceof TileEntityStrongbox) return 0;
            return super.extract(slot, resource, amount, tx);
        }

        public boolean requiresWorldTransaction() { return WorldChanges.active()!=null; }
        public boolean supportsWorldTransaction() { return inventory instanceof TileEntity; }

        public void updateSnapshots(TransactionContext tx) {
            var world = WorldChanges.active();
            tx.beforeCommit(() -> {
                if (WorldChanges.active()!=world) throw new IllegalStateException("Transfer crossed world transaction");
            });
            super.updateSnapshots(tx);
            owner.changed.updateSnapshots(tx);
        }

        protected void validateRootCommit(ItemStack before) {
            if (inventory.getSizeInventory()!=owner.size() ||
                    !ItemStack.areItemStacksEqual(before,inventory.getStackInSlot(index)) ||
                    owner.horse!=null && ((HorseInventoryAccessor)owner.horse).highway$inventory()!=inventory)
                throw new IllegalStateException("Inventory changed during transfer");
            if (inventory instanceof TileEntity tile && tile.getWorldObj()!=null &&
                    (tile.isInvalid() || tile.getWorldObj().getBlockTileEntity(tile.xCoord,tile.yCoord,tile.zCoord)!=tile))
                throw new IllegalStateException("Inventory detached during transfer");
            if (next!=null && (before==null || !ItemResource.of(before).matches(next) || next.stackSize>before.stackSize)
                    && (!isValid(ItemResource.of(next)) || next.stackSize>getCapacity(ItemResource.of(next))))
                throw new IllegalStateException("Slot no longer accepts insertion");
            if (WorldChanges.active()!=null && (!(inventory instanceof TileEntity tile) || !WorldChanges.enlist(tile)))
                throw new IllegalStateException("Inventory cannot join world transaction");
        }

        protected boolean applyBeforeNotifications() { return true; }
        protected void onRootCommit(ItemStack before) {
            var result = next;
            pending = false;
            next = null;
            if (ItemStack.areItemStacksEqual(before,result)) return;
            ScopedValue.where(WRITING,inventory).run(() -> inventory.setInventorySlotContents(index,result));
            if (inventory instanceof TileEntityHopper hopper && result != null
                    && (before == null || result.stackSize > before.stackSize))
                publish(inventory,() -> hopper.setTransferCooldown(8));
        }
    }
}
