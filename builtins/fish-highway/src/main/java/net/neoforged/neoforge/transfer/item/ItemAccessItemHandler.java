package net.neoforged.neoforge.transfer.item;

import java.util.Objects;
import net.minecraft.Item;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.world.item.component.ItemContainerContents;
import net.neoforged.neoforge.transfer.ItemAccessResourceHandler;
import net.neoforged.neoforge.transfer.access.ItemAccess;

/** Every change goes through exchange, so the outer inventory owns the journal. */
public class ItemAccessItemHandler extends ItemAccessResourceHandler<ItemResource> {
    protected final Item validItem;
    protected final DataComponentType<ItemContainerContents> component;

    public ItemAccessItemHandler(ItemAccess access, DataComponentType<ItemContainerContents> component, int size) {
        super(access, size);
        if (size < 0 || size > ItemContainerContents.MAX_SIZE) throw new IllegalArgumentException("Invalid size");
        this.validItem = Objects.requireNonNull(access.getResource().getItem());
        this.component = Objects.requireNonNull(component);
    }

    protected ItemContainerContents getContents(ItemResource owner) {
        return owner.is(validItem) ? owner.getOrDefault(component, ItemContainerContents.EMPTY)
                : ItemContainerContents.EMPTY;
    }

    protected ItemResource getResourceFrom(ItemResource owner, int index) {
        var contents = getContents(owner);
        return index < contents.getSlots() ? contents.getSlot(index).resource() : ItemResource.EMPTY;
    }

    protected int getAmountFrom(ItemResource owner, int index) {
        var contents = getContents(owner);
        return index < contents.getSlots() ? contents.getSlot(index).amount() : 0;
    }

    protected ItemResource update(ItemResource owner, int index, ItemResource resource, int amount) {
        return owner.with(component, getContents(owner).withSlot(index, resource, amount));
    }

    public boolean isValid(int index, ItemResource resource) {
        Objects.checkIndex(index, size);
        return itemAccess.getResource().is(validItem) && (resource.isEmpty()
                || ((net.neoforged.neoforge.common.extensions.IItemStackExtension)(Object)resource.toStack())
                        .canFitInsideContainerItems());
    }

    protected int getCapacity(int index, ItemResource resource) {
        return resource.isEmpty() ? 64 : resource.getMaxStackSize();
    }
}
