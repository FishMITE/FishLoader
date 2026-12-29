package net.neoforged.neoforge.transfer.access;

import net.minecraft.InventoryPlayer;
import net.minecraft.ItemStack;
import net.neoforged.neoforge.transfer.*;
import net.neoforged.neoforge.transfer.item.*;
import net.neoforged.neoforge.transfer.transaction.TransactionContext;

final class PlayerItemAccess extends HandlerItemAccess {
    private final PlayerInventoryWrapper inventory;

    PlayerItemAccess(PlayerInventoryWrapper inventory, ResourceHandler<ItemResource> slot) {
        super(slot, 0);
        this.inventory = inventory;
    }

    @Override
    public int insert(ItemResource resource, int amount, TransactionContext tx) {
        int inserted = handler.insert(index, resource, amount, tx);
        if (inserted < amount) inventory.placeItemBackInInventory(resource, amount - inserted, tx);
        return amount;
    }

    static ItemAccess infinite(InventoryPlayer inventory, ItemStack contents) {
        var main = PlayerInventoryWrapper.of(inventory).getMainSlots();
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
}
